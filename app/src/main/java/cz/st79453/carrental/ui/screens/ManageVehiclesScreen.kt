package cz.st79453.carrental.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cz.st79453.carrental.ui.components.EmptyState
import cz.st79453.carrental.ui.formatRate
import cz.st79453.carrental.viewmodel.ManageVehiclesViewModel
import cz.st79453.carrental.viewmodel.ManagedVehicle

// Správa vozidel: seznam všech aut s tlačítky Upravit a Smazat, přidání přes plovoucí tlačítko
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageVehiclesScreen(
    onBack: () -> Unit,
    onAddVehicle: () -> Unit,
    onEditVehicle: (Int) -> Unit,
    viewModel: ManageVehiclesViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    // ID vozidla, u kterého se ptáme na smazání (null = dialog není otevřený)
    var vehicleToDelete by rememberSaveable { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message -> snackbarHostState.showSnackbar(message) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Správa vozidel") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zpět")
                    }
                },
                windowInsets = WindowInsets(0)
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddVehicle) {
                Icon(Icons.Filled.Add, contentDescription = "Přidat vozidlo")
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0)
    ) { padding ->
        if (state.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (state.vehicles.isEmpty()) {
            // Všechna vozidla jsou smazaná – místo prázdné obrazovky nabídneme přidání
            EmptyState(
                icon = Icons.Filled.DirectionsCar,
                title = "Zatím tu nejsou žádná vozidla",
                message = "Přidejte první vozidlo, aby se zobrazilo v katalogu.",
                actionLabel = "Přidat vozidlo",
                onAction = onAddVehicle,
                modifier = Modifier.padding(padding)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                // dole místo navíc, aby poslední kartu nezakrylo plovoucí tlačítko
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.vehicles, key = { it.vehicle.id }) { item ->
                    ManagedVehicleCard(
                        item = item,
                        onEdit = { onEditVehicle(item.vehicle.id) },
                        onDelete = { vehicleToDelete = item.vehicle.id }
                    )
                }
            }
        }
    }

    // Potvrzení smazání
    val deleteItem = state.vehicles.find { it.vehicle.id == vehicleToDelete }
    if (deleteItem != null) {
        AlertDialog(
            onDismissRequest = { vehicleToDelete = null },
            title = { Text("Smazat vozidlo?") },
            text = { Text("Opravdu chcete smazat vozidlo ${deleteItem.vehicle.displayName}? Historie výpůjček zůstane zachovaná.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteVehicle(deleteItem.vehicle.id)
                    vehicleToDelete = null
                }) { Text("Smazat", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { vehicleToDelete = null }) { Text("Zrušit") }
            }
        )
    }
}

@Composable
private fun ManagedVehicleCard(item: ManagedVehicle, onEdit: () -> Unit, onDelete: () -> Unit) {
    val vehicle = item.vehicle

    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("${vehicle.brand} ${vehicle.model}", style = MaterialTheme.typography.titleMedium)
                Text(
                    "${vehicle.licensePlate} · ${vehicle.category} · ${formatRate(vehicle.hourRate)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!item.canDelete) {
                    Text(
                        "Má aktivní nebo naplánovanou výpůjčku",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = "Upravit")
            }
            // Vozidlo s probíhající/budoucí výpůjčkou smazat nejde, tlačítko je neaktivní
            IconButton(onClick = onDelete, enabled = item.canDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Smazat")
            }
        }
    }
}