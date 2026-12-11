package cz.st79453.carrental.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cz.st79453.carrental.model.Customer
import cz.st79453.carrental.ui.formatPrice
import cz.st79453.carrental.viewmodel.CustomerForm
import cz.st79453.carrental.viewmodel.CustomerFormErrors
import cz.st79453.carrental.viewmodel.ProfileUiState
import cz.st79453.carrental.viewmodel.ProfileViewModel

// Obrazovka Profil: údaje zákazníka, statistika, tmavý režim a správa dat
@Composable
fun ProfileScreen(
    onManageVehicles: () -> Unit,
    viewModel: ProfileViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showResetDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message -> snackbarHostState.showSnackbar(message) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0)
    ) { padding ->
        val customer = state.customer
        if (state.isLoading || customer == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            ProfileContent(
                state = state,
                customer = customer,
                viewModel = viewModel,
                onManageVehicles = onManageVehicles,
                onResetClick = { showResetDialog = true },
                modifier = Modifier.padding(padding)
            )
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Obnovit ukázková data?") },
            text = { Text("Všechny změny (rezervace, hodnocení, nová vozidla, úpravy profilu) se smažou a nahradí původními ukázkovými daty.") },
            confirmButton = {
                TextButton(onClick = {
                    showResetDialog = false
                    viewModel.resetSampleData()
                }) { Text("Obnovit", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text("Zrušit") }
            }
        )
    }
}

// Obsah profilu (posuvný sloupec karet)
@Composable
private fun ProfileContent(
    state: ProfileUiState,
    customer: Customer,
    viewModel: ProfileViewModel,
    onManageVehicles: () -> Unit,
    onResetClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Profil", style = MaterialTheme.typography.headlineMedium)

        // Údaje: buď jen zobrazení, nebo editační formulář
        val form = state.editForm
        if (form == null) {
            CustomerInfoCard(customer = customer, onEdit = viewModel::startEditing)
        } else {
            CustomerEditCard(
                form = form,
                errors = state.formErrors,
                onFormChange = viewModel::onFormChange,
                onCancel = viewModel::cancelEditing,
                onSave = viewModel::saveProfile
            )
        }

        StatisticsCard(state)

        DarkThemeCard(
            isDarkTheme = state.isDarkTheme,
            onDarkThemeChange = viewModel::setDarkTheme
        )

        // Správa – mimo hlavní zákaznický tok, proto až na konci
        Text("Správa", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = onManageVehicles, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.DirectionsCar, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Správa vozidel")
        }
        TextButton(onClick = onResetClick, modifier = Modifier.fillMaxWidth()) {
            Text("Obnovit ukázková data", color = MaterialTheme.colorScheme.error)
        }
    }
}

// Zobrazení údajů zákazníka
@Composable
private fun CustomerInfoCard(customer: Customer, onEdit: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Kolečko s iniciálami místo profilové fotky
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "${customer.firstName.take(1)}${customer.lastName.take(1)}",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
                Spacer(Modifier.width(16.dp))
                Text(customer.fullName, style = MaterialTheme.typography.titleLarge)
            }
            InfoRow("Telefon", customer.phone)
            InfoRow("E-mail", customer.email)
            InfoRow("Číslo ŘP", customer.driverLicenseNumber)
            TextButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Upravit údaje")
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row {
        Text(
            label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp)
        )
        Text(value)
    }
}

// Editační formulář; chyby se ukazují přímo pod jednotlivými poli
@Composable
private fun CustomerEditCard(
    form: CustomerForm,
    errors: CustomerFormErrors,
    onFormChange: (CustomerForm) -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Úprava údajů", style = MaterialTheme.typography.titleMedium)
            FormField("Jméno", form.firstName, errors.firstName) { onFormChange(form.copy(firstName = it)) }
            FormField("Příjmení", form.lastName, errors.lastName) { onFormChange(form.copy(lastName = it)) }
            FormField("Telefon", form.phone, errors.phone, KeyboardType.Phone) {
                onFormChange(form.copy(phone = it))
            }
            FormField("E-mail", form.email, errors.email, KeyboardType.Email) {
                onFormChange(form.copy(email = it))
            }
            FormField(
                label = "Číslo ŘP",
                value = form.driverLicenseNumber,
                error = errors.driverLicenseNumber,
                capitalization = KeyboardCapitalization.Characters
            ) { onFormChange(form.copy(driverLicenseNumber = it)) }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                TextButton(onClick = onCancel) { Text("Zrušit") }
                Button(onClick = onSave) { Text("Uložit") }
            }
        }
    }
}

// Jedno textové pole s popiskem a případnou chybou pod ním (použije i Přidat vozidlo)
@Composable
fun FormField(
    label: String,
    value: String,
    error: String?,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = if (error != null) { { Text(error) } } else null,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, capitalization = capitalization),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

// Základní statistika zákazníka
@Composable
private fun StatisticsCard(state: ProfileUiState) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp)) {
            StatItem("Výpůjčky", state.rentalCount.toString(), Modifier.weight(1f))
            StatItem("Ukončené jízdy", state.finishedCount.toString(), Modifier.weight(1f))
            StatItem("Celková útrata", formatPrice(state.totalSpent), Modifier.weight(1f))
        }
    }
}

@Composable
private fun StatItem(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// Přepínač tmavého režimu; bez ruční volby se řídí systémem
@Composable
private fun DarkThemeCard(isDarkTheme: Boolean?, onDarkThemeChange: (Boolean?) -> Unit) {
    // Co je právě zapnuté: ruční volba, nebo nastavení systému
    val isDarkNow = isDarkTheme ?: isSystemInDarkTheme()

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Tmavý režim", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (isDarkTheme == null) "Podle nastavení systému" else "Ruční volba",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = isDarkNow, onCheckedChange = { onDarkThemeChange(it) })
            }
            if (isDarkTheme != null) {
                TextButton(onClick = { onDarkThemeChange(null) }) { Text("Řídit se systémem") }
            }
        }
    }
}
