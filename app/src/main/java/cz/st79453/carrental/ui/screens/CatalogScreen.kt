package cz.st79453.carrental.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cz.st79453.carrental.data.DataSeeder
import cz.st79453.carrental.ui.components.EmptyState
import cz.st79453.carrental.ui.theme.CarRentalAppTheme
import cz.st79453.carrental.viewmodel.CatalogUiState
import androidx.lifecycle.viewmodel.compose.viewModel
import cz.st79453.carrental.viewmodel.CatalogViewModel
import cz.st79453.carrental.viewmodel.VehicleItem

// Obrazovka katalogu: vezme stav z ViewModelu a předá ho bezstavové části níže
@Composable
fun CatalogScreen(
    onVehicleClick: (Int) -> Unit,
    // viewModel() vytvoří CatalogViewModel (nebo vrátí už existující) pro tuto obrazovku
    viewModel: CatalogViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    CatalogContent(
        state = state,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onCategorySelected = viewModel::onCategorySelected,
        onClearFilters = viewModel::clearFilters,
        onVehicleClick = onVehicleClick
    )
}

// Bezstavová část (state hoisting) – dostane data a vrací jen události, díky tomu jde i do @Preview
@Composable
fun CatalogContent(
    state: CatalogUiState,
    onSearchQueryChange: (String) -> Unit,
    onCategorySelected: (String?) -> Unit,
    onClearFilters: () -> Unit,
    onVehicleClick: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Text(
            text = "Katalog vozidel",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
        )

        // Vyhledávání podle značky, modelu nebo SPZ
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onSearchQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Hledat značku, model nebo SPZ") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(Icons.Filled.Clear, contentDescription = "Smazat hledání")
                    }
                }
            },
            singleLine = true
        )

        // Filtr podle kategorie (vodorovně posuvný řádek čipů)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            item {
                FilterChip(
                    selected = state.selectedCategory == null,
                    onClick = { onCategorySelected(null) },
                    label = { Text("Vše") }
                )
            }
            items(state.categories) { category ->
                FilterChip(
                    selected = state.selectedCategory == category,
                    onClick = { onCategorySelected(category) },
                    label = { Text(category) }
                )
            }
        }

        when {
            state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }

            // Prázdný výsledek kvůli filtru – nabídneme jeho zrušení
            state.vehicles.isEmpty() && state.hasActiveFilter -> EmptyState(
                icon = Icons.Filled.SearchOff,
                title = "Žádné vozidlo neodpovídá hledání",
                message = "Zkuste jiný text nebo jinou kategorii.",
                actionLabel = "Zrušit filtry",
                onAction = onClearFilters
            )

            // V katalogu není vůbec nic (např. po smazání všech vozidel)
            state.vehicles.isEmpty() -> EmptyState(
                icon = Icons.Filled.DirectionsCar,
                title = "V katalogu zatím nejsou žádná vozidla",
                message = "Vozidla přidáte v Profilu v části Správa vozidel."
            )

            else -> VehicleGrid(state.vehicles, onVehicleClick)
        }
    }
}

// Na výšku 1 sloupec, na šířku 2 sloupce
@Composable
private fun VehicleGrid(vehicles: List<VehicleItem>, onVehicleClick: (Int) -> Unit) {
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    LazyVerticalGrid(
        columns = GridCells.Fixed(if (isLandscape) 2 else 1),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        // key = id vozidla, aby Compose při změně seznamu správně poznal jednotlivé karty
        items(vehicles, key = { it.vehicle.id }) { item ->
            VehicleCard(item = item, onClick = { onVehicleClick(item.vehicle.id) })
        }
    }
}

// Karta jednoho vozidla v katalogu
@Composable
private fun VehicleCard(item: VehicleItem, onClick: () -> Unit) {
    val vehicle = item.vehicle

    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.DirectionsCar,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text("${vehicle.brand} ${vehicle.model}", style = MaterialTheme.typography.titleMedium)
                Text(
                    vehicle.licensePlate,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = vehicle.category,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier
                        .background(
                            MaterialTheme.colorScheme.secondaryContainer,
                            RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "%.0f Kč/h".format(vehicle.hourRate),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (item.isFreeNow) "Dostupné" else "Právě půjčeno",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (item.isFreeNow) Color(0xFF4CAF50) else MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

// Náhled v Android Studiu (bez spuštění aplikace) s ukázkovými daty
@Preview(showBackground = true)
@Composable
private fun CatalogPreview() {
    val vehicles = DataSeeder.createSampleData().vehicles
    CarRentalAppTheme {
        CatalogContent(
            state = CatalogUiState(
                isLoading = false,
                vehicles = vehicles.mapIndexed { index, v -> VehicleItem(v, isFreeNow = index != 1) },
                categories = vehicles.map { it.category }.distinct().sorted()
            ),
            onSearchQueryChange = {},
            onCategorySelected = {},
            onClearFilters = {},
            onVehicleClick = {}
        )
    }
}