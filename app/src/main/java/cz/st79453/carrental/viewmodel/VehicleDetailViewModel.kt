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
    // Datum + hodina složené do LocalDateTime (minuty jsou vždy 00, stejně jako v C#)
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
    val validationError: String? = null                  // null = formulář je v pořádku
) {
    val canReserve: Boolean get() = vehicle != null && validationError == null
}

// Jednorázové události pro Detail (nemají být součástí stavu, mají se stát jen jednou)
sealed interface DetailEvent {
    data class Error(val message: String) : DetailEvent
    data object Reserved : DetailEvent
}

// ViewModel obrazovky Detail vozidla.
// Každé otevření detailu dostane vlastní instanci (je navázaná na položku v navigaci),
// takže formulář začíná vždy čistý a po otočení displeje se neztratí.
class VehicleDetailViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {

    private val repository = getApplication<CarRentalApplication>().repository

    // Argument z trasy "vehicle/{vehicleId}" – Navigation ho sám vloží do SavedStateHandle
    private val vehicleId: Int = savedStateHandle.get<Int>(VEHICLE_ID_ARG) ?: 0

    private val form = MutableStateFlow(ReservationForm.default())

    // Stav se přepočítá při každé změně dat nebo formuláře (živá cena a kontrola kolizí)
    val uiState: StateFlow<DetailUiState> =
        combine(repository.data, form) { data, form -> buildState(data, form) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailUiState())

    // Channel = fronta událostí; každou událost obrazovka přečte právě jednou
    private val eventChannel = Channel<DetailEvent>(Channel.BUFFERED)
    val events: Flow<DetailEvent> = eventChannel.receiveAsFlow()

    private fun buildState(data: AppData?, form: ReservationForm): DetailUiState {
        if (data == null) return DetailUiState(isLoading = true, form = form)
        val vehicle = data.vehicles.find { it.id == vehicleId }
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

    // ---------- Události z UI ----------

    // Při změně začátku posuneme konec, pokud by byl před začátkem (pohodlnější vyplňování)
    private fun updateStart(change: (ReservationForm) -> ReservationForm) {
        val changed = change(form.value)
        form.value = if (changed.end <= changed.start) {
            val newEnd = changed.start.plusHours(2)
            changed.copy(endDate = newEnd.toLocalDate(), endHour = newEnd.hour)
        } else {
            changed
        }
    }

    fun onStartDateChange(date: LocalDate) = updateStart { it.copy(startDate = date) }
    fun onStartHourChange(hour: Int) = updateStart { it.copy(startHour = hour) }

    fun onEndDateChange(date: LocalDate) {
        form.value = form.value.copy(endDate = date)
    }

    fun onEndHourChange(hour: Int) {
        form.value = form.value.copy(endHour = hour)
    }

    fun onWithDriverChange(withDriver: Boolean) {
        form.value = form.value.copy(
            withDriver = withDriver,
            driverId = if (withDriver) form.value.driverId else null
        )
    }

    fun onDriverSelected(driverId: Int) {
        form.value = form.value.copy(driverId = driverId)
    }

    // Odeslání rezervace – repository vše ještě jednou zkontroluje a uloží do JSONu
    fun reserve() {
        val current = form.value
        viewModelScope.launch {
            val result = repository.createRental(
                vehicleId = vehicleId,
                driverId = if (current.withDriver) current.driverId else null,
                start = current.start,
                end = current.end
            )
            when (result) {
                OperationResult.Success -> eventChannel.send(DetailEvent.Reserved)
                is OperationResult.Error -> eventChannel.send(DetailEvent.Error(result.message))
            }
        }
    }

    companion object {
        // Název argumentu v trase – používá ho i AppNavigation
        const val VEHICLE_ID_ARG = "vehicleId"
    }
}
