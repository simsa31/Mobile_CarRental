package cz.st79453.carrental.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cz.st79453.carrental.CarRentalApplication
import cz.st79453.carrental.data.OperationResult
import cz.st79453.carrental.data.Validators
import cz.st79453.carrental.model.AppData
import cz.st79453.carrental.model.Customer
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

// Hodnoty v editačním formuláři profilu (vše jako text, tak jak je uživatel píše)
data class CustomerForm(
    val firstName: String = "",
    val lastName: String = "",
    val phone: String = "",
    val email: String = "",
    val driverLicenseNumber: String = ""
)

// Chybová hláška u každého pole (null = pole je v pořádku)
data class CustomerFormErrors(
    val firstName: String? = null,
    val lastName: String? = null,
    val phone: String? = null,
    val email: String? = null,
    val driverLicenseNumber: String? = null
) {
    val hasAny: Boolean
        get() = listOf(firstName, lastName, phone, email, driverLicenseNumber).any { it != null }
}

// Vše, co zobrazuje obrazovka Profil
data class ProfileUiState(
    val isLoading: Boolean = true,
    val customer: Customer? = null,
    val rentalCount: Int = 0,          // všechny moje výpůjčky
    val finishedCount: Int = 0,        // z toho ukončené jízdy
    val totalSpent: Double = 0.0,      // součet cen všech mých výpůjček
    val isDarkTheme: Boolean? = null,  // null = podle systému
    val editForm: CustomerForm? = null,  // null = needitujeme, jen zobrazujeme
    val formErrors: CustomerFormErrors = CustomerFormErrors()
)

// ViewModel obrazovky Profil: údaje zákazníka, statistika a nastavení
class ProfileViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = getApplication<CarRentalApplication>().repository

    private val editForm = MutableStateFlow<CustomerForm?>(null)
    private val formErrors = MutableStateFlow(CustomerFormErrors())

    val uiState: StateFlow<ProfileUiState> =
        combine(repository.data, editForm, formErrors) { data, form, errors ->
            buildState(data, form, errors)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileUiState())

    private val messageChannel = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = messageChannel.receiveAsFlow()

    private fun buildState(data: AppData?, form: CustomerForm?, errors: CustomerFormErrors): ProfileUiState {
        if (data == null) return ProfileUiState(isLoading = true)
        val now = LocalDateTime.now()
        val myRentals = data.rentals.filter { it.customerId == data.loggedInCustomerId }

        return ProfileUiState(
            isLoading = false,
            customer = repository.currentCustomer(data),
            rentalCount = myRentals.size,
            finishedCount = myRentals.count { it.status(now) == RentalStatus.FINISHED },
            totalSpent = myRentals.sumOf { it.totalPrice },
            isDarkTheme = data.isDarkTheme,
            editForm = form,
            formErrors = errors
        )
    }

    // ---------- Úprava údajů ----------

    // Přepne do editace a předvyplní formulář aktuálními údaji
    fun startEditing() {
        val customer = uiState.value.customer ?: return
        editForm.value = CustomerForm(
            firstName = customer.firstName,
            lastName = customer.lastName,
            phone = customer.phone,
            email = customer.email,
            driverLicenseNumber = customer.driverLicenseNumber
        )
        formErrors.value = CustomerFormErrors()
    }

    fun cancelEditing() {
        editForm.value = null
        formErrors.value = CustomerFormErrors()
    }

    // Při psaní smažeme staré chyby, znovu se zkontroluje až při uložení
    fun onFormChange(form: CustomerForm) {
        editForm.value = form
        formErrors.value = CustomerFormErrors()
    }

    // Kontrola jednotlivých polí (stejná pravidla jako v C# AddCustomerWindow)
    private fun validate(form: CustomerForm) = CustomerFormErrors(
        firstName = if (form.firstName.isBlank()) "Vyplňte jméno." else null,
        lastName = if (form.lastName.isBlank()) "Vyplňte příjmení." else null,
        phone = when {
            form.phone.isBlank() -> "Vyplňte telefon."
            !Validators.isValidPhone(form.phone) -> "Telefon musí mít 9 číslic, předvolba +420 je volitelná."
            else -> null
        },
        email = when {
            form.email.isBlank() -> "Vyplňte e-mail."
            !Validators.isValidEmail(form.email) -> "Neplatný e-mail (např. jmeno@domena.cz)."
            else -> null
        },
        driverLicenseNumber = when {
            form.driverLicenseNumber.isBlank() -> "Vyplňte číslo ŘP."
            !Validators.isValidDriverLicense(form.driverLicenseNumber) ->
                "Číslo ŘP má 2 písmena a 6 číslic (např. EA123456)."
            else -> null
        }
    )

    fun saveProfile() {
        val form = editForm.value ?: return
        val customer = uiState.value.customer ?: return

        val errors = validate(form)
        if (errors.hasAny) {
            formErrors.value = errors   // chyby se ukážou přímo pod poli
            return
        }

        viewModelScope.launch {
            val updated = customer.copy(
                firstName = form.firstName,
                lastName = form.lastName,
                phone = form.phone,
                email = form.email,
                driverLicenseNumber = form.driverLicenseNumber
            )
            when (val result = repository.updateCustomer(updated)) {
                OperationResult.Success -> {
                    editForm.value = null
                    messageChannel.send("Údaje byly uloženy.")
                }
                is OperationResult.Error -> messageChannel.send(result.message)
            }
        }
    }

    // ---------- Nastavení ----------

    // true/false = ruční volba, null = zpět na nastavení systému
    fun setDarkTheme(isDark: Boolean?) {
        viewModelScope.launch { repository.setDarkTheme(isDark) }
    }

    fun resetSampleData() {
        viewModelScope.launch {
            repository.resetSampleData()
            editForm.value = null
            messageChannel.send("Ukázková data byla obnovena.")
        }
    }
}
