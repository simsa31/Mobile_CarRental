package cz.st79453.carrental.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cz.st79453.carrental.CarRentalApplication
import cz.st79453.carrental.data.OperationResult
import cz.st79453.carrental.model.AppData
import cz.st79453.carrental.model.Rental
import cz.st79453.carrental.model.RentalStatus
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDateTime

// Filtr seznamu výpůjček (stejné dvě skupiny jako v C#)
enum class RentalFilter(val label: String) {
    CURRENT("Aktivní a nadcházející"),
    HISTORY("Historie")
}

// Jedna výpůjčka v seznamu + co s ní uživatel může udělat
data class RentalItem(
    val rental: Rental,
    val status: RentalStatus,
    val canCancel: Boolean,   // jen naplánovaná (ještě nezačala)
    val canRate: Boolean      // jen ukončená, s řidičem a ještě nehodnocená
)

// Vše, co zobrazuje obrazovka Moje výpůjčky
data class RentalsUiState(
    val isLoading: Boolean = true,
    val filter: RentalFilter = RentalFilter.CURRENT,
    val rentals: List<RentalItem> = emptyList(),
    val selectedRental: RentalItem? = null   // výpůjčka otevřená v dialogu (null = žádná)
)

// ViewModel obrazovky Moje výpůjčky: filtr, zrušení rezervace a hodnocení řidiče
class RentalsViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = getApplication<CarRentalApplication>().repository

    private val filter = MutableStateFlow(RentalFilter.CURRENT)
    private val selectedRentalId = MutableStateFlow<Int?>(null)

    val uiState: StateFlow<RentalsUiState> =
        combine(repository.data, filter, selectedRentalId) { data, filter, selectedId ->
            buildState(data, filter, selectedId)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RentalsUiState())

    // Krátké zprávy pro Snackbar (úspěch i chyba)
    private val messageChannel = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = messageChannel.receiveAsFlow()

    private fun buildState(data: AppData?, filter: RentalFilter, selectedId: Int?): RentalsUiState {
        if (data == null) return RentalsUiState(isLoading = true, filter = filter)
        val now = LocalDateTime.now()

        // Jen výpůjčky přihlášeného zákazníka, převedené na RentalItem
        val myRentals = data.rentals
            .filter { it.customerId == data.loggedInCustomerId }
            .map { rental ->
                val status = rental.status(now)
                RentalItem(
                    rental = rental,
                    status = status,
                    canCancel = status == RentalStatus.PLANNED,
                    canRate = status == RentalStatus.FINISHED &&
                            rental.hasDriver && rental.driverRating == null
                )
            }

        // Aktivní a nadcházející: nejbližší nahoře; Historie: nejnovější nahoře
        val visible = when (filter) {
            RentalFilter.CURRENT -> myRentals
                .filter { it.status != RentalStatus.FINISHED }
                .sortedBy { it.rental.startDateTime }
            RentalFilter.HISTORY -> myRentals
                .filter { it.status == RentalStatus.FINISHED }
                .sortedByDescending { it.rental.startDateTime }
        }

        return RentalsUiState(
            isLoading = false,
            filter = filter,
            rentals = visible,
            // hledáme ve všech mých výpůjčkách, aby dialog nezmizel při přepnutí filtru
            selectedRental = myRentals.find { it.rental.id == selectedId }
        )
    }

    // ---------- Události z UI ----------

    fun onFilterChange(newFilter: RentalFilter) {
        filter.value = newFilter
    }

    fun onRentalClick(rentalId: Int) {
        selectedRentalId.value = rentalId
    }

    fun onDismissDetail() {
        selectedRentalId.value = null
    }

    fun cancelRental(rentalId: Int) {
        viewModelScope.launch {
            when (val result = repository.cancelRental(rentalId)) {
                OperationResult.Success -> {
                    selectedRentalId.value = null
                    messageChannel.send("Rezervace byla zrušena.")
                }
                is OperationResult.Error -> messageChannel.send(result.message)
            }
        }
    }

    fun rateDriver(rentalId: Int, stars: Int) {
        viewModelScope.launch {
            when (val result = repository.rateDriver(rentalId, stars)) {
                OperationResult.Success -> {
                    selectedRentalId.value = null
                    messageChannel.send("Děkujeme za hodnocení!")
                }
                is OperationResult.Error -> messageChannel.send(result.message)
            }
        }
    }
}
