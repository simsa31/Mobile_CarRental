package cz.st79453.carrental.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cz.st79453.carrental.data.CarRentalRepository
import cz.st79453.carrental.data.OperationResult
import cz.st79453.carrental.model.AppData
import cz.st79453.carrental.model.Driver
import cz.st79453.carrental.model.Rental
import cz.st79453.carrental.model.Vehicle
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

// Jedna položka katalogu: vozidlo + informace, jestli je právě teď volné
data class VehicleItem(
    val vehicle: Vehicle,
    val isFreeNow: Boolean
)

// Vše, co potřebuje obrazovka Katalogu, v jednom neměnném objektu
data class CatalogUiState(
    val isLoading: Boolean = true,
    val vehicles: List<VehicleItem> = emptyList(),
    val categories: List<String> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: String? = null   // null = všechny kategorie
)

// Co uživatel vyplnil v rezervačním formuláři na detailu vozidla
data class ReservationForm(
    val vehicleId: Int = 0,
    val startDate: LocalDate = LocalDate.now(),
    val startHour: Int = 0,
    val endDate: LocalDate = LocalDate.now(),
    val endHour: Int = 0,
    val withDriver: Boolean = false,
    val driverId: Int? = null
) {
    // Datum + hodina složené do LocalDateTime (minuty jsou vždy 00, stejně jako v C#)
    val start: LocalDateTime get() = startDate.atTime(startHour, 0)
    val end: LocalDateTime get() = endDate.atTime(endHour, 0)
}

// Vše, co zobrazuje obrazovka Detailu vozidla
data class DetailUiState(
    val isLoading: Boolean = true,
    val vehicle: Vehicle? = null,
    val isFreeNow: Boolean = false,
    val form: ReservationForm = ReservationForm(),
    val availableDrivers: List<Driver> = emptyList(),   // jen řidiči volní ve zvoleném termínu
    val selectedDriver: Driver? = null,
    val hours: Long = 0,
    val totalPrice: Double = 0.0,
    val busySlots: List<Rental> = emptyList(),           // probíhající a budoucí výpůjčky tohoto auta
    val validationError: String? = null                  // null = formulář je v pořádku
) {
    val canReserve: Boolean get() = vehicle != null && validationError == null
}

// Jednorázové události pro Detail (nemají být součástí stavu, mají se stát jen jednou)
sealed interface DetailEvent {
    data class Error(val message: String) : DetailEvent
    data object Reserved : DetailEvent
}

// Hlavní ViewModel propojující datovou vrstvu (Repository) s obrazovkami v Compose.
// AndroidViewModel dostane Application, kterou potřebuje repository kvůli filesDir.
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = CarRentalRepository(application)

    // Celá data aplikace (null = ještě se načítají)
    val appData: StateFlow<AppData?> = repository.data

    // Stav filtrů katalogu – mění ho jen UI přes funkce níže
    private val searchQuery = MutableStateFlow("")
    private val selectedCategory = MutableStateFlow<String?>(null)

    // Stav Katalogu se přepočítá pokaždé, když se změní data, hledaný text nebo kategorie
    val catalogState: StateFlow<CatalogUiState> =
        combine(repository.data, searchQuery, selectedCategory) { data, query, category ->
            if (data == null) {
                CatalogUiState(isLoading = true, searchQuery = query, selectedCategory = category)
            } else {
                val filtered = data.vehicles.filter { vehicle ->
                    val matchesCategory = category == null || vehicle.category == category
                    val matchesQuery = query.isBlank() ||
                            "${vehicle.brand} ${vehicle.model} ${vehicle.licensePlate}"
                                .contains(query.trim(), ignoreCase = true)
                    matchesCategory && matchesQuery
                }
                CatalogUiState(
                    isLoading = false,
                    vehicles = filtered.map { VehicleItem(it, repository.isVehicleFreeNow(data, it.id)) },
                    categories = data.vehicles.map { it.category }.distinct().sorted(),
                    searchQuery = query,
                    selectedCategory = category
                )
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = CatalogUiState()
        )

    // ---------- Detail vozidla a rezervace ----------

    private val reservationForm = MutableStateFlow(ReservationForm())

    // Po úspěšné rezervaci se formulář při dalším otevření detailu vyplní znovu
    private var formWasUsed = false

    // Stav Detailu se přepočítá při každé změně dat nebo formuláře (živá cena a kontrola kolizí)
    val detailState: StateFlow<DetailUiState> =
        combine(repository.data, reservationForm) { data, form -> buildDetailState(data, form) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailUiState())

    // Channel = fronta událostí; každou událost obrazovka přečte právě jednou
    private val detailEventChannel = Channel<DetailEvent>(Channel.BUFFERED)
    val detailEvents: Flow<DetailEvent> = detailEventChannel.receiveAsFlow()

    private fun buildDetailState(data: AppData?, form: ReservationForm): DetailUiState {
        if (data == null) return DetailUiState(isLoading = true, form = form)
        val vehicle = data.vehicles.find { it.id == form.vehicleId }
            ?: return DetailUiState(isLoading = false, form = form)

        val start = form.start
        val end = form.end
        val now = LocalDateTime.now()
        val isRangeValid = end > start

        val drivers = if (isRangeValid) {
            repository.availableDrivers(data, start, end).sortedByDescending { it.averageRating }
        } else {
            emptyList()
        }
        // Když vybraný řidič po změně termínu přestane být volný, výběr se tím zruší
        val selectedDriver = if (form.withDriver) drivers.find { it.id == form.driverId } else null

        // Stejné kontroly jako v repository, jen je ukazujeme hned při vyplňování
        val error = when {
            !isRangeValid -> "Konec výpůjčky musí být po začátku."
            start < now.truncatedTo(ChronoUnit.HOURS) -> "Začátek výpůjčky nemůže být v minulosti."
            !repository.isVehicleAvailable(data, vehicle.id, start, end) ->
                "Vozidlo je v tomto termínu již rezervované."
            form.withDriver && drivers.isEmpty() -> "V tomto termínu není volný žádný řidič."
            form.withDriver && selectedDriver == null -> "Vyberte řidiče."
            else -> null
        }

        return DetailUiState(
            isLoading = false,
            vehicle = vehicle,
            isFreeNow = repository.isVehicleFreeNow(data, vehicle.id, now),
            form = form,
            availableDrivers = drivers,
            selectedDriver = selectedDriver,
            hours = if (isRangeValid) Duration.between(start, end).toHours() else 0,
            totalPrice = if (isRangeValid) repository.calculatePrice(vehicle, selectedDriver, start, end) else 0.0,
            busySlots = data.rentals
                .filter { it.vehicleId == vehicle.id && it.endDateTime > now }
                .sortedBy { it.startDateTime },
            validationError = error
        )
    }

    // Volá se při otevření detailu. Formulář se předvyplní jen pro jiné auto (nebo po rezervaci),
    // takže se při otočení displeje nic neztratí.
    fun openVehicleDetail(vehicleId: Int) {
        if (reservationForm.value.vehicleId == vehicleId && !formWasUsed) return
        formWasUsed = false
        // Výchozí termín: od příští celé hodiny na 2 hodiny
        val start = LocalDateTime.now().truncatedTo(ChronoUnit.HOURS).plusHours(1)
        val end = start.plusHours(2)
        reservationForm.value = ReservationForm(
            vehicleId = vehicleId,
            startDate = start.toLocalDate(),
            startHour = start.hour,
            endDate = end.toLocalDate(),
            endHour = end.hour
        )
    }

    // Při změně začátku posuneme konec, pokud by byl před začátkem (pohodlnější vyplňování)
    private fun updateStart(change: (ReservationForm) -> ReservationForm) {
        val changed = change(reservationForm.value)
        reservationForm.value = if (changed.end <= changed.start) {
            val newEnd = changed.start.plusHours(2)
            changed.copy(endDate = newEnd.toLocalDate(), endHour = newEnd.hour)
        } else {
            changed
        }
    }

    fun onStartDateChange(date: LocalDate) = updateStart { it.copy(startDate = date) }
    fun onStartHourChange(hour: Int) = updateStart { it.copy(startHour = hour) }

    fun onEndDateChange(date: LocalDate) {
        reservationForm.value = reservationForm.value.copy(endDate = date)
    }

    fun onEndHourChange(hour: Int) {
        reservationForm.value = reservationForm.value.copy(endHour = hour)
    }

    fun onWithDriverChange(withDriver: Boolean) {
        reservationForm.value = reservationForm.value.copy(
            withDriver = withDriver,
            driverId = if (withDriver) reservationForm.value.driverId else null
        )
    }

    fun onDriverSelected(driverId: Int) {
        reservationForm.value = reservationForm.value.copy(driverId = driverId)
    }

    // Odeslání rezervace – repository vše ještě jednou zkontroluje a uloží do JSONu
    fun reserve() {
        val form = reservationForm.value
        viewModelScope.launch {
            val result = repository.createRental(
                vehicleId = form.vehicleId,
                driverId = if (form.withDriver) form.driverId else null,
                start = form.start,
                end = form.end
            )
            when (result) {
                OperationResult.Success -> {
                    formWasUsed = true
                    detailEventChannel.send(DetailEvent.Reserved)
                }
                is OperationResult.Error -> detailEventChannel.send(DetailEvent.Error(result.message))
            }
        }
    }

    init {
        // Načtení JSONu hned při vytvoření ViewModelu (běží na pozadí v korutině)
        viewModelScope.launch { repository.load() }
    }

    // ---------- Události z UI ----------

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    // Opětovné kliknutí na vybranou kategorii filtr zruší
    fun onCategorySelected(category: String?) {
        selectedCategory.value = if (selectedCategory.value == category) null else category
    }
}
