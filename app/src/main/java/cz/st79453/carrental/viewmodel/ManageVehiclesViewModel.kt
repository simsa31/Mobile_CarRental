package cz.st79453.carrental.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cz.st79453.carrental.CarRentalApplication
import cz.st79453.carrental.data.OperationResult
import cz.st79453.carrental.model.Vehicle
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// Vozidlo v seznamu správy + jestli ho jde smazat
data class ManagedVehicle(
    val vehicle: Vehicle,
    val canDelete: Boolean   // false = má probíhající nebo naplánovanou výpůjčku
)

data class ManageVehiclesUiState(
    val isLoading: Boolean = true,
    val vehicles: List<ManagedVehicle> = emptyList()
)

// ViewModel obrazovky Správa vozidel: seznam, mazání (úprava a přidání jdou přes formulář)
class ManageVehiclesViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = getApplication<CarRentalApplication>().repository

    val uiState: StateFlow<ManageVehiclesUiState> = repository.data
        .map { data ->
            if (data == null) {
                ManageVehiclesUiState(isLoading = true)
            } else {
                ManageVehiclesUiState(
                    isLoading = false,
                    vehicles = data.vehicles
                        .sortedWith(compareBy({ it.brand }, { it.model }))
                        .map { ManagedVehicle(it, canDelete = !repository.hasUpcomingRentals(data, it.id)) }
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ManageVehiclesUiState())

    private val messageChannel = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = messageChannel.receiveAsFlow()

    fun deleteVehicle(vehicleId: Int) {
        viewModelScope.launch {
            when (val result = repository.deleteVehicle(vehicleId)) {
                OperationResult.Success -> messageChannel.send("Vozidlo bylo smazáno.")
                is OperationResult.Error -> messageChannel.send(result.message)
            }
        }
    }
}
