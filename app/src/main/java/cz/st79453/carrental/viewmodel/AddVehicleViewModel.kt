package cz.st79453.carrental.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cz.st79453.carrental.CarRentalApplication
import cz.st79453.carrental.data.OperationResult
import cz.st79453.carrental.data.Validators
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// Hodnoty ve formuláři nového vozidla (sazba je text, převádí se až při uložení)
data class VehicleForm(
    val licensePlate: String = "",
    val brand: String = "",
    val model: String = "",
    val category: String = "",
    val hourRate: String = ""
)

data class VehicleFormErrors(
    val licensePlate: String? = null,
    val brand: String? = null,
    val model: String? = null,
    val category: String? = null,
    val hourRate: String? = null
) {
    val hasAny: Boolean
        get() = listOf(licensePlate, brand, model, category, hourRate).any { it != null }
}

data class AddVehicleUiState(
    val form: VehicleForm = VehicleForm(),
    val errors: VehicleFormErrors = VehicleFormErrors(),
    val existingCategories: List<String> = emptyList()   // nabídka pro rychlé vyplnění kategorie
)

sealed interface AddVehicleEvent {
    data object Saved : AddVehicleEvent
    data class Error(val message: String) : AddVehicleEvent
}

// ViewModel obrazovky Přidat vozidlo
class AddVehicleViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = getApplication<CarRentalApplication>().repository

    private val form = MutableStateFlow(VehicleForm())
    private val errors = MutableStateFlow(VehicleFormErrors())

    val uiState: StateFlow<AddVehicleUiState> =
        combine(repository.data, form, errors) { data, form, errors ->
            AddVehicleUiState(
                form = form,
                errors = errors,
                existingCategories = data?.vehicles?.map { it.category }?.distinct()?.sorted().orEmpty()
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AddVehicleUiState())

    private val eventChannel = Channel<AddVehicleEvent>(Channel.BUFFERED)
    val events: Flow<AddVehicleEvent> = eventChannel.receiveAsFlow()

    fun onFormChange(newForm: VehicleForm) {
        form.value = newForm
        errors.value = VehicleFormErrors()
    }

    // Desetinnou čárku (česká klávesnice) převedeme na tečku: "249,5" -> 249.5
    private fun parseRate(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()

    // Kontrola polí (stejná pravidla jako v C# AddVehicleWindow)
    private fun validate(form: VehicleForm): VehicleFormErrors {
        val rate = parseRate(form.hourRate)
        return VehicleFormErrors(
            licensePlate = when {
                form.licensePlate.isBlank() -> "Vyplňte SPZ."
                !Validators.isValidLicensePlate(form.licensePlate) -> "Neplatná SPZ (např. 1AB 2345)."
                else -> null
            },
            brand = if (form.brand.isBlank()) "Vyplňte značku." else null,
            model = if (form.model.isBlank()) "Vyplňte model." else null,
            category = if (form.category.isBlank()) "Vyplňte kategorii." else null,
            hourRate = when {
                form.hourRate.isBlank() -> "Vyplňte hodinovou sazbu."
                rate == null || rate <= 0 -> "Sazba musí být kladné číslo."
                else -> null
            }
        )
    }

    fun save() {
        val current = form.value
        val fieldErrors = validate(current)
        if (fieldErrors.hasAny) {
            errors.value = fieldErrors
            return
        }

        viewModelScope.launch {
            val result = repository.addVehicle(
                licensePlate = current.licensePlate,
                brand = current.brand,
                model = current.model,
                category = current.category,
                hourRate = parseRate(current.hourRate)
            )
            when (result) {
                OperationResult.Success -> eventChannel.send(AddVehicleEvent.Saved)
                // např. „Vozidlo s touto SPZ už existuje.“ – to umí poznat jen repository
                is OperationResult.Error -> eventChannel.send(AddVehicleEvent.Error(result.message))
            }
        }
    }
}
