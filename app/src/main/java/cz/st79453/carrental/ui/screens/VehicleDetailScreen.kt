package cz.st79453.carrental.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cz.st79453.carrental.model.Driver
import cz.st79453.carrental.model.Vehicle
import cz.st79453.carrental.ui.formatDate
import cz.st79453.carrental.ui.formatDateTime
import cz.st79453.carrental.ui.formatHour
import cz.st79453.carrental.ui.formatPrice
import cz.st79453.carrental.ui.formatRate
import cz.st79453.carrental.ui.formatRating
import cz.st79453.carrental.viewmodel.DetailEvent
import cz.st79453.carrental.viewmodel.DetailUiState
import androidx.lifecycle.viewmodel.compose.viewModel
import cz.st79453.carrental.viewmodel.VehicleDetailViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

// Obrazovka detailu vozidla s rezervačním formulářem
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleDetailScreen(
    onBack: () -> Unit,
    // Po nové rezervaci jde z dialogu rovnou přejít do záložky Výpůjčky
    onShowRentals: () -> Unit = onBack,
    // ViewModel si vehicleId přečte sám z argumentu navigace (SavedStateHandle)
    viewModel: VehicleDetailViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showSuccessDialog by rememberSaveable { mutableStateOf(false) }

    // Jednorázové události z ViewModelu: chyba -> Snackbar, úspěch -> dialog
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is DetailEvent.Error -> snackbarHostState.showSnackbar(event.message)
                DetailEvent.Saved -> showSuccessDialog = true
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val name = state.vehicle?.let { "${it.brand} ${it.model}" }
                    Text(
                        when {
                            state.isEditing -> "Úprava výpůjčky"
                            name != null -> name
                            else -> "Detail vozidla"
                        }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zpět")
                    }
                },
                // Okraje systému už řeší hlavní Scaffold v AppNavigation
                windowInsets = WindowInsets(0)
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0)
    ) { padding ->
        val vehicle = state.vehicle
        when {
            // Dokud ViewModel nepřepne formulář na tohle auto, ukazujeme načítání
            state.isLoading ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

            vehicle == null ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Vozidlo nebylo nalezeno.")
                }

            else -> DetailContent(
                state = state,
                vehicle = vehicle,
                viewModel = viewModel,
                modifier = Modifier.padding(padding)
            )
        }
    }

    if (showSuccessDialog) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(if (state.isEditing) "Změny uloženy" else "Rezervace vytvořena") },
            text = { Text("Výpůjčku najdete v záložce Výpůjčky.") },
            confirmButton = {
                TextButton(onClick = {
                    showSuccessDialog = false
                    onBack()
                }) { Text("OK") }
            },
            // U nové rezervace nabídneme zkratku do Výpůjček (při úpravě tam uživatel už je)
            dismissButton = if (state.isEditing) null else {
                {
                    TextButton(onClick = {
                        showSuccessDialog = false
                        onShowRentals()
                    }) { Text("Moje výpůjčky") }
                }
            }
        )
    }
}

@Composable
private fun DetailContent(
    state: DetailUiState,
    vehicle: Vehicle,
    viewModel: VehicleDetailViewModel,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())   // formulář je delší než displej (hlavně na šířku)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        VehicleInfoCard(vehicle, state.isFreeNow)

        // ----- Termín -----
        SectionTitle("Termín výpůjčky")
        DateTimeRow(
            label = "Od",
            date = state.form.startDate,
            hour = state.form.startHour,
            onDateChange = viewModel::onStartDateChange,
            onHourChange = viewModel::onStartHourChange
        )
        DateTimeRow(
            label = "Do",
            date = state.form.endDate,
            hour = state.form.endHour,
            onDateChange = viewModel::onEndDateChange,
            onHourChange = viewModel::onEndHourChange
        )

        // Obsazené termíny – aby uživatel věděl, kdy auto volné není
        if (state.busySlots.isNotEmpty()) {
            Column {
                Text(
                    "Obsazené termíny tohoto vozidla:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                state.busySlots.forEach { rental ->
                    Text(
                        "• ${formatDateTime(rental.startDateTime)} – ${formatDateTime(rental.endDateTime)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        HorizontalDivider()

        // ----- Řidič -----
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Smluvní přeprava (s řidičem)",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            Switch(checked = state.form.withDriver, onCheckedChange = viewModel::onWithDriverChange)
        }
        if (state.form.withDriver) {
            if (state.availableDrivers.isEmpty()) {
                Text("V tomto termínu není volný žádný řidič.", color = MaterialTheme.colorScheme.error)
            }
            state.availableDrivers.forEach { driver ->
                DriverRow(
                    driver = driver,
                    selected = state.selectedDriver?.id == driver.id,
                    onSelect = { viewModel.onDriverSelected(driver.id) }
                )
            }
        }

        HorizontalDivider()

        // ----- Cena -----
        PriceCard(state, vehicle)

        state.validationError?.let { error ->
            Text(error, color = MaterialTheme.colorScheme.error)
        }

        Button(
            onClick = viewModel::save,
            enabled = state.canReserve,
            modifier = Modifier.fillMaxWidth()
        ) {
            // Během ukládání malé kolečko místo textu
            if (state.isSaving) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Text(if (state.isEditing) "Uložit změny" else "Rezervovat")
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun VehicleInfoCard(vehicle: Vehicle, isFreeNow: Boolean) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${vehicle.brand} ${vehicle.model}", style = MaterialTheme.typography.headlineSmall)
            Text("SPZ: ${vehicle.licensePlate}")
            Text("Kategorie: ${vehicle.category}")
            Text("Sazba: ${formatRate(vehicle.hourRate)}")
            Text(
                if (isFreeNow) "Právě teď volné" else "Právě teď půjčené",
                color = if (isFreeNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

// Jeden řádek „Od: [datum] [hodina]“
@Composable
private fun DateTimeRow(
    label: String,
    date: LocalDate,
    hour: Int,
    onDateChange: (LocalDate) -> Unit,
    onHourChange: (Int) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, modifier = Modifier.width(32.dp))
        DateButton(date = date, onDateSelected = onDateChange, modifier = Modifier.weight(1f))
        HourButton(hour = hour, onHourSelected = onHourChange, modifier = Modifier.weight(1f))
    }
}

// Tlačítko s datem; po kliknutí otevře kalendář (Material 3 DatePicker)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateButton(
    date: LocalDate,
    onDateSelected: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    var showPicker by remember { mutableStateOf(false) }

    OutlinedButton(onClick = { showPicker = true }, modifier = modifier) {
        Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(formatDate(date))
    }

    if (showPicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.toUtcMillis(),
            selectableDates = TodayAndFutureDates
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { onDateSelected(it.toLocalDate()) }
                    showPicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("Zrušit") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

// Tlačítko s hodinou; po kliknutí rozbalí seznam 00:00 až 23:00 (jako ComboBox v C#)
@Composable
private fun HourButton(
    hour: Int,
    onHourSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier) {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(formatHour(hour))
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 280.dp)
        ) {
            (0..23).forEach { h ->
                DropdownMenuItem(
                    text = { Text(formatHour(h)) },
                    onClick = {
                        onHourSelected(h)
                        expanded = false
                    }
                )
            }
        }
    }
}

// Řidič s hodnocením; celý řádek je klikací (selectable) a chová se jako přepínač
@Composable
private fun DriverRow(driver: Driver, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)   // klik řeší celý řádek
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(driver.fullName, style = MaterialTheme.typography.bodyLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Star,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    if (driver.ratings.isEmpty()) "Zatím bez hodnocení"
                    else "${formatRating(driver.averageRating)} (${driver.ratings.size}×)",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        Text("+ ${formatRate(driver.hourlyRate)}", style = MaterialTheme.typography.bodyMedium)
    }
}

// Živý výpočet ceny – přepočítá se při každé změně formuláře
@Composable
private fun PriceCard(state: DetailUiState, vehicle: Vehicle) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Počet hodin: ${state.hours}")
            Text("Vozidlo: ${formatRate(vehicle.hourRate)}")
            state.selectedDriver?.let { Text("Řidič: ${formatRate(it.hourlyRate)}") }
            Text(
                "Celkem: ${formatPrice(state.totalPrice)}",
                style = MaterialTheme.typography.titleLarge
            )
        }
    }
}

// ----- Převody mezi LocalDate a milisekundami, se kterými pracuje DatePicker (vždy v UTC) -----

private fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

// V kalendáři jde vybrat jen dnešek a budoucí dny
@OptIn(ExperimentalMaterial3Api::class)
private object TodayAndFutureDates : SelectableDates {
    override fun isSelectableDate(utcTimeMillis: Long): Boolean =
        utcTimeMillis.toLocalDate() >= LocalDate.now()
}