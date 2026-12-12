package cz.st79453.carrental.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import cz.st79453.carrental.CarRentalApplication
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
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

// Co uživatel vyplnil v rezervačním formuláři
data class ReservationForm(
    val startDate: LocalDate,
    val startHour: Int,
    val endDate: LocalDate,
    val endHour: Int,
    val withDriver: Boolean = false,
    val driverId: Int? = null
) {
    // Datum + hodina složené do LocalDateTime (minuty jsou vždy 00)
    val start: LocalDateTime get() = startDate.atTime(startHour, 0)
    val end: LocalDateTime get() = endDate.atTime(endHour, 0)

    companion object {
        // Výchozí termín: od příští celé hodiny na 2 hodiny
        fun default(): ReservationForm {
            val start = LocalDateTime.now().truncatedTo(ChronoUnit.HOURS).plusHours(1)
            val end = start.plusHours(2)
            return ReservationForm(start.toLocalDate(), start.hour, end.toLocalDate(), end.hour)
        }
    }
}

// Vše, co zobrazuje obrazovka Detailu vozidla
data class DetailUiState(
    val isLoading: Boolean = true,
    val vehicle: Vehicle? = null,
    val isFreeNow: Boolean = false,
    val form: ReservationForm = ReservationForm.default(),
    val availableDrivers: List<Driver> = emptyList(),   // jen řidiči volní ve zvoleném termínu
    val selectedDriver: Driver? = null,
    val hours: Long = 0,
    val totalPrice: Double = 0.0,
    val busySlots: List<Rental> = emptyList(),           // probíhající a budoucí výpůjčky tohoto auta
    val validationError: String? = null,                 // null = formulář je v pořádku
    val isEditing: Boolean = false,                      // true = upravujeme existující výpůjčku
    val isSaving: Boolean = false                        // true = právě se ukládá (tlačítko je zablokované)
) {
    // Při ukládání tlačítko zablokujeme, aby dvojí klepnutí nevytvořilo dvě rezervace
    val canReserve: Boolean get() = vehicle != null && validationError == null && !isSaving
}

// Jednorázové události pro Detail (nemají být součástí stavu, mají se stát jen jednou)
sealed interface DetailEvent {
    data class Error(val message: String) : DetailEvent
    data object Saved : DetailEvent   // rezervace vytvořena nebo upravena
}

// ViewModel obrazovky Detail vozidla s rezervačním formulářem.
// Slouží pro dvě trasy:
//  - "vehicle/{vehicleId}"      = nová rezervace vybraného vozidla,
//  - "rental_edit/{rentalId}"   = úprava existující nadcházející výpůjčky (termín a řidič).
// Každé otevření dostane vlastní instanci (je navázaná na položku v navigaci).
class VehicleDetailViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {

    private val repository = getApplication<CarRentalApplication>().repository

    // Argumenty z trasy – Navigation je sám vloží do SavedStateHandle.
    // Každá trasa má jen jeden z nich, druhý je null.
    private val vehicleIdArg: Int? = savedStateHandle.get<Int>(VEHICLE_ID_ARG)
    private val editedRentalId: Int? = savedStateHandle.get<Int>(RENTAL_ID_ARG)

    // null = formulář ještě není připravený (při úpravě čekáme na načtení výpůjčky)
    private val form = MutableStateFlow(if (editedRentalId == null) ReservationForm.default() else null)

    // true = čekáme na uložení do JSONu
    private val isSaving = MutableStateFlow(false)

    // Stav se přepočítá při každé změně dat nebo formuláře (živá cena a kontrola kolizí)
    val uiState: StateFlow<DetailUiState> =
        combine(repository.data, form, isSaving) { data, form, saving ->
            buildState(data, form).copy(isSaving = saving)
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailUiState())

    // Channel = fronta událostí; každou událost obrazovka přečte právě jednou
    private val eventChannel = Channel<DetailEvent>(Channel.BUFFERED)
    val events: Flow<DetailEvent> = eventChannel.receiveAsFlow()

    init {
        // Při úpravě předvyplníme formulář hodnotami z výpůjčky, jakmile jsou data načtená
        if (editedRentalId != null) {
            viewModelScope.launch {
                val data = repository.data.filterNotNull().first()
                val rental = data.rentals.find { it.id == editedRentalId }
                form.value = if (rental == null) {
                    ReservationForm.default()
                } else {
                    ReservationForm(
                        startDate = rental.startDateTime.toLocalDate(),
                        startHour = rental.startDateTime.hour,
                        endDate = rental.endDateTime.toLocalDate(),
                        endHour = rental.endDateTime.hour,
                        withDriver = rental.driverId != null,
                        driverId = rental.driverId
                    )
                }
            }
        }
    }

    private fun buildState(data: AppData?, form: ReservationForm?): DetailUiState {
        if (data == null || form == null) return DetailUiState(isLoading = true)

        // Při úpravě zjistíme vozidlo z výpůjčky, jinak z argumentu trasy
        val vehicleId = editedRentalId
            ?.let { id -> data.rentals.find { it.id == id }?.vehicleId }
            ?: vehicleIdArg
        val vehicle = data.vehicles.find { it.id == vehicleId }
            ?: return DetailUiState(isLoading = false, form = form, isEditing = editedRentalId != null)

        val start = form.start
        val end = form.end
        val now = LocalDateTime.now()
        val isRangeValid = end > start

        // editedRentalId se při kontrole kolizí ignoruje – výpůjčka nesmí kolidovat sama se sebou
        val drivers = if (isRangeValid) {
            repository.availableDrivers(data, start, end, editedRentalId).sortedByDescending { it.averageRating }
        } else {
            emptyList()
        }
        // Když vybraný řidič po změně termínu přestane být volný, výběr se tím zruší
        val selectedDriver = if (form.withDriver) drivers.find { it.id == form.driverId } else null

        // Stejné kontroly jako v repository, jen je ukazujeme hned při vyplňování
        val error = when {
            !isRangeValid -> "Konec výpůjčky musí být po začátku."
            start < now.truncatedTo(ChronoUnit.HOURS) -> "Začátek výpůjčky nemůže být v minulosti."
            !repository.isVehicleAvailable(data, vehicle.id, start, end, editedRentalId) ->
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
            // upravovanou výpůjčku mezi obsazenými termíny neukazujeme
            busySlots = data.rentals
                .filter { it.vehicleId == vehicle.id && it.endDateTime > now && it.id != editedRentalId }
                .sortedBy { it.startDateTime },
            validationError = error,
            isEditing = editedRentalId != null
        )
    }

    // ---------- Události z UI ----------

    // Pomocná funkce: změní formulář, pokud už je připravený
    private fun changeForm(change: (ReservationForm) -> ReservationForm) {
        val current = form.value ?: return
        form.value = change(current)
    }

    // Při změně začátku posuneme konec, pokud by byl před začátkem (pohodlnější vyplňování)
    private fun updateStart(change: (ReservationForm) -> ReservationForm) = changeForm { current ->
        val changed = change(current)
        if (changed.end <= changed.start) {
            val newEnd = changed.start.plusHours(2)
            changed.copy(endDate = newEnd.toLocalDate(), endHour = newEnd.hour)
        } else {
            changed
        }
    }

    fun onStartDateChange(date: LocalDate) = updateStart { it.copy(startDate = date) }
    fun onStartHourChange(hour: Int) = updateStart { it.copy(startHour = hour) }

    fun onEndDateChange(date: LocalDate) = changeForm { it.copy(endDate = date) }
    fun onEndHourChange(hour: Int) = changeForm { it.copy(endHour = hour) }

    fun onWithDriverChange(withDriver: Boolean) = changeForm {
        it.copy(withDriver = withDriver, driverId = if (withDriver) it.driverId else null)
    }

    fun onDriverSelected(driverId: Int) = changeForm { it.copy(driverId = driverId) }

    // Uložení – nová rezervace, nebo úprava existující. Repository vše ještě jednou zkontroluje.
    fun save() {
        val current = form.value ?: return
        val vehicleId = uiState.value.vehicle?.id ?: return
        if (isSaving.value) return   // ukládání už běží (dvojí klepnutí)
        val driverId = if (current.withDriver) current.driverId else null

        isSaving.value = true
        viewModelScope.launch {
            val result = if (editedRentalId == null) {
                repository.createRental(vehicleId, driverId, current.start, current.end)
            } else {
                repository.updateRental(editedRentalId, driverId, current.start, current.end)
            }
            when (result) {
                // Po úspěchu necháme isSaving = true – obrazovka se stejně zavře
                OperationResult.Success -> eventChannel.send(DetailEvent.Saved)
                is OperationResult.Error -> {
                    isSaving.value = false   // chyba – uživatel může termín upravit a zkusit znovu
                    eventChannel.send(DetailEvent.Error(result.message))
                }
            }
        }
    }

    companion object {
        // Názvy argumentů v trasách – používá je i AppNavigation
        const val VEHICLE_ID_ARG = "vehicleId"
        const val RENTAL_ID_ARG = "rentalId"
    }
}