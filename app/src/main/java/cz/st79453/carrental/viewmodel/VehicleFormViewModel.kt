package cz.st79453.carrental.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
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
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// Hodnoty ve formuláři vozidla (sazba je text, převádí se až při uložení)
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

data class VehicleFormUiState(
    val isLoading: Boolean = false,
    val isEditing: Boolean = false,                      // false = nové vozidlo, true = úprava
    val form: VehicleForm = VehicleForm(),
    val errors: VehicleFormErrors = VehicleFormErrors(),
    val existingCategories: List<String> = emptyList(),  // nabídka pro rychlé vyplnění kategorie
    val isSaving: Boolean = false,                       // true = právě se ukládá
    val hasChanges: Boolean = false                      // true = formulář se liší od původních hodnot
)

sealed interface VehicleFormEvent {
    data object Saved : VehicleFormEvent
    data class Error(val message: String) : VehicleFormEvent
}

// ViewModel formuláře vozidla – stejný formulář pro přidání i úpravu.
// Trasa "vehicle_form?vehicleId={vehicleId}": bez vehicleId (nebo -1) = nové vozidlo.
class VehicleFormViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {

    private val repository = getApplication<CarRentalApplication>().repository

    // Kladné ID = upravujeme existující vozidlo, jinak přidáváme nové
    private val editedVehicleId: Int? = savedStateHandle.get<Int>(VEHICLE_FORM_ID_ARG)?.takeIf { it > 0 }

    // null = formulář ještě není připravený (při úpravě čekáme na načtení vozidla)
    private val form = MutableStateFlow(if (editedVehicleId == null) VehicleForm() else null)
    private val errors = MutableStateFlow(VehicleFormErrors())
    private val isSaving = MutableStateFlow(false)

    // Hodnoty, se kterými formulář začínal – podle nich poznáme neuložené změny
    private var initialForm: VehicleForm? = if (editedVehicleId == null) VehicleForm() else null

    val uiState: StateFlow<VehicleFormUiState> =
        combine(repository.data, form, errors, isSaving) { data, form, errors, saving ->
            VehicleFormUiState(
                isLoading = form == null,
                isEditing = editedVehicleId != null,
                form = form ?: VehicleForm(),
                errors = errors,
                existingCategories = data?.vehicles?.map { it.category }?.distinct()?.sorted().orEmpty(),
                isSaving = saving,
                hasChanges = form != null && form != initialForm
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VehicleFormUiState(isLoading = true))

    private val eventChannel = Channel<VehicleFormEvent>(Channel.BUFFERED)
    val events: Flow<VehicleFormEvent> = eventChannel.receiveAsFlow()

    init {
        // Při úpravě předvyplníme formulář údaji vozidla, jakmile jsou data načtená
        if (editedVehicleId != null) {
            viewModelScope.launch {
                val data = repository.data.filterNotNull().first()
                val vehicle = data.vehicles.find { it.id == editedVehicleId }
                val loaded = if (vehicle == null) {
                    VehicleForm()
                } else {
                    VehicleForm(
                        licensePlate = vehicle.licensePlate,
                        brand = vehicle.brand,
                        model = vehicle.model,
                        category = vehicle.category,
                        // 250.0 -> "250", 249.5 -> "249.5" (bez zbytečného ".0")
                        hourRate = if (vehicle.hourRate % 1.0 == 0.0) {
                            vehicle.hourRate.toLong().toString()
                        } else {
                            vehicle.hourRate.toString()
                        }
                    )
                }
                initialForm = loaded   // musí být nastavené dřív než form, aby hasChanges vyšlo false
                form.value = loaded
            }
        }
    }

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
        val current = form.value ?: return
        if (isSaving.value) return   // ukládání už běží (dvojí klepnutí)
        val fieldErrors = validate(current)
        if (fieldErrors.hasAny) {
            errors.value = fieldErrors
            return
        }

        isSaving.value = true
        viewModelScope.launch {
            val rate = parseRate(current.hourRate)
            val result = if (editedVehicleId == null) {
                repository.addVehicle(current.licensePlate, current.brand, current.model, current.category, rate)
            } else {
                repository.updateVehicle(
                    editedVehicleId, current.licensePlate, current.brand, current.model, current.category, rate
                )
            }
            when (result) {
                // Po úspěchu isSaving necháme true – obrazovka se zavře a druhé klepnutí už nic neudělá
                OperationResult.Success -> eventChannel.send(VehicleFormEvent.Saved)
                // např. „Vozidlo s touto SPZ už existuje.“ – to umí poznat jen repository
                is OperationResult.Error -> {
                    isSaving.value = false
                    eventChannel.send(VehicleFormEvent.Error(result.message))
                }
            }
        }
    }

    companion object {
        // Název nepovinného argumentu v trase formuláře – používá ho i AppNavigation
        const val VEHICLE_FORM_ID_ARG = "vehicleId"
    }
}