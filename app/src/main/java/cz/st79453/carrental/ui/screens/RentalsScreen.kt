package cz.st79453.carrental.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cz.st79453.carrental.model.RentalStatus
import cz.st79453.carrental.ui.components.EmptyState
import cz.st79453.carrental.ui.formatDateTime
import cz.st79453.carrental.ui.formatPrice
import cz.st79453.carrental.viewmodel.RentalFilter
import cz.st79453.carrental.viewmodel.RentalItem
import cz.st79453.carrental.viewmodel.RentalsViewModel

// Obrazovka Moje výpůjčky: filtr, seznam a dialog s detailem výpůjčky
@Composable
fun RentalsScreen(
    onEditRental: (Int) -> Unit,
    onBrowseCatalog: () -> Unit,
    viewModel: RentalsViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Zprávy z ViewModelu („Rezervace byla zrušena.“ apod.) ukážeme ve Snackbaru
    LaunchedEffect(Unit) {
        viewModel.messages.collect { message -> snackbarHostState.showSnackbar(message) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        // Okraje systému už řeší hlavní Scaffold v AppNavigation
        contentWindowInsets = WindowInsets(0)
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = "Moje výpůjčky",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
            )

            // Přepínač Aktivní a nadcházející / Historie
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                RentalFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = state.filter == filter,
                        onClick = { viewModel.onFilterChange(filter) },
                        label = { Text(filter.label) }
                    )
                }
            }

            when {
                state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

                // Žádná aktivní výpůjčka – rovnou nabídneme cestu do katalogu
                state.rentals.isEmpty() && state.filter == RentalFilter.CURRENT -> EmptyState(
                    icon = Icons.Filled.EventAvailable,
                    title = "Nemáte žádné aktivní ani nadcházející výpůjčky",
                    message = "Vyberte si auto v katalogu a zarezervujte termín.",
                    actionLabel = "Přejít do katalogu",
                    onAction = onBrowseCatalog
                )

                state.rentals.isEmpty() -> EmptyState(
                    icon = Icons.Filled.History,
                    title = "Zatím nemáte žádné ukončené výpůjčky",
                    message = "Po skončení výpůjčky ji najdete tady a můžete ohodnotit řidiče."
                )

                else -> RentalGrid(state.rentals, onRentalClick = viewModel::onRentalClick)
            }
        }
    }

    // Dialog s detailem vybrané výpůjčky
    state.selectedRental?.let { item ->
        RentalDetailDialog(
            item = item,
            onDismiss = viewModel::onDismissDetail,
            onCancel = { viewModel.cancelRental(item.rental.id) },
            onEdit = {
                viewModel.onDismissDetail()   // dialog zavřeme, ať tu nezůstane po návratu
                onEditRental(item.rental.id)
            },
            onRate = { stars -> viewModel.rateDriver(item.rental.id, stars) }
        )
    }
}

// Na výšku 1 sloupec, na šířku 2 (stejně jako Katalog)
@Composable
private fun RentalGrid(rentals: List<RentalItem>, onRentalClick: (Int) -> Unit) {
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    LazyVerticalGrid(
        columns = GridCells.Fixed(if (isLandscape) 2 else 1),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        items(rentals, key = { it.rental.id }) { item ->
            RentalCard(item = item, onClick = { onRentalClick(item.rental.id) })
        }
    }
}

@Composable
private fun RentalCard(item: RentalItem, onClick: () -> Unit) {
    val rental = item.rental

    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    rental.vehicleInfo,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                StatusLabel(item.status)
            }
            Text(
                "${formatDateTime(rental.startDateTime)} – ${formatDateTime(rental.endDateTime)}",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                "Řidič: ${rental.driverName}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    formatPrice(rental.totalPrice),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                // V historii ukážeme hodnocení, případně výzvu k hodnocení
                when {
                    rental.driverRating != null -> StarsDisplay(rental.driverRating)
                    item.canRate -> Text(
                        "Ohodnoťte řidiče",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
        }
    }
}

// Barevný popisek stavu (Naplánováno / Probíhá / Ukončeno)
@Composable
private fun StatusLabel(status: RentalStatus) {
    val color = when (status) {
        RentalStatus.PLANNED -> MaterialTheme.colorScheme.primary
        RentalStatus.ACTIVE -> Color(0xFF4CAF50)
        RentalStatus.FINISHED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(status.label, style = MaterialTheme.typography.labelLarge, color = color)
}

// Zobrazení hodnocení (jen pro čtení), např. ★★★★☆
@Composable
private fun StarsDisplay(stars: Int) {
    Row {
        (1..5).forEach { i ->
            Icon(
                imageVector = if (i <= stars) Icons.Filled.Star else Icons.Filled.StarBorder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

// Výběr hodnocení: 5 klikacích hvězdiček
@Composable
private fun StarsInput(stars: Int, onStarsChange: (Int) -> Unit) {
    Row {
        (1..5).forEach { i ->
            IconButton(onClick = { onStarsChange(i) }) {
                Icon(
                    imageVector = if (i <= stars) Icons.Filled.Star else Icons.Filled.StarBorder,
                    contentDescription = "$i z 5",
                    tint = MaterialTheme.colorScheme.tertiary
                )
            }
        }
    }
}

// Detail výpůjčky v dialogu; podle stavu nabídne zrušení nebo hodnocení řidiče
@Composable
private fun RentalDetailDialog(
    item: RentalItem,
    onDismiss: () -> Unit,
    onCancel: () -> Unit,
    onEdit: () -> Unit,
    onRate: (Int) -> Unit
) {
    val rental = item.rental
    // Stav jen pro tento dialog (rememberSaveable = přežije otočení displeje)
    var stars by rememberSaveable(rental.id) { mutableIntStateOf(0) }
    var confirmCancel by rememberSaveable(rental.id) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(rental.vehicleInfo) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Stav: ${item.status.label}")
                Text("Od: ${formatDateTime(rental.startDateTime)}")
                Text("Do: ${formatDateTime(rental.endDateTime)}")
                Text("Počet hodin: ${rental.hours}")
                Text("Řidič: ${rental.driverName}")
                Text("Cena: ${formatPrice(rental.totalPrice)}", style = MaterialTheme.typography.titleMedium)

                if (rental.driverRating != null) {
                    Spacer(Modifier.height(8.dp))
                    Text("Vaše hodnocení řidiče:")
                    StarsDisplay(rental.driverRating)
                }
                if (item.canRate) {
                    Spacer(Modifier.height(8.dp))
                    Text("Ohodnoťte řidiče:")
                    StarsInput(stars = stars, onStarsChange = { stars = it })
                }
            }
        },
        confirmButton = {
            when {
                item.canRate -> TextButton(onClick = { onRate(stars) }, enabled = stars > 0) {
                    Text("Odeslat hodnocení")
                }
                // Nadcházející výpůjčku jde upravit i zrušit – dvě tlačítka vedle sebe
                item.canCancel -> Row {
                    TextButton(onClick = { confirmCancel = true }) {
                        Text("Zrušit", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = onEdit) { Text("Upravit") }
                }
                // Probíhající nebo už vyřízená výpůjčka – jen tlačítko Zavřít (jinak by dialog neměl žádné tlačítko)
                else -> TextButton(onClick = onDismiss) { Text("Zavřít") }
            }
        },
        dismissButton = {
            // Tlačítko Zavřít navíc jen tehdy, když hlavní tlačítko dělá něco jiného
            if (item.canRate || item.canCancel) {
                TextButton(onClick = onDismiss) { Text("Zavřít") }
            }
        }
    )

    // Potvrzení zrušení – ať rezervaci nikdo nezruší omylem
    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text("Zrušit rezervaci?") },
            text = { Text("Opravdu chcete zrušit rezervaci vozidla ${rental.vehicleInfo}?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmCancel = false
                    onCancel()
                }) { Text("Ano, zrušit", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmCancel = false }) { Text("Ne") }
            }
        )
    }
}