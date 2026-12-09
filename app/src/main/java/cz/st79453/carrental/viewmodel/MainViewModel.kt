package cz.st79453.carrental.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cz.st79453.carrental.data.CarRentalRepository
import cz.st79453.carrental.model.AppData
import cz.st79453.carrental.model.Vehicle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// Jedna položka katalogu: vozidlo + informace, jestli je právě teď volné
data class VehicleItem(
    val vehicle: Vehicle,
    val isFreeNow: Boolean
)

// Vše, co potřebuje obrazovka Katalogu, v jednom neměnném objektu
data class CatalogUiState(
    val isLoading: Boolean = true,
    val vehicles: List<VehicleItem> = emptyList(),
    val categories: List<String> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: String? = null   // null = všechny kategorie
)

// Hlavní ViewModel propojující datovou vrstvu (Repository) s obrazovkami v Compose.
// AndroidViewModel dostane Application, kterou potřebuje repository kvůli filesDir.
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = CarRentalRepository(application)

    // Celá data aplikace (null = ještě se načítají)
    val appData: StateFlow<AppData?> = repository.data

    // Stav filtrů katalogu – mění ho jen UI přes funkce níže
    private val searchQuery = MutableStateFlow("")
    private val selectedCategory = MutableStateFlow<String?>(null)

    // Stav Katalogu se přepočítá pokaždé, když se změní data, hledaný text nebo kategorie
    val catalogState: StateFlow<CatalogUiState> =
        combine(repository.data, searchQuery, selectedCategory) { data, query, category ->
            if (data == null) {
                CatalogUiState(isLoading = true, searchQuery = query, selectedCategory = category)
            } else {
                val filtered = data.vehicles.filter { vehicle ->
                    val matchesCategory = category == null || vehicle.category == category
                    val matchesQuery = query.isBlank() ||
                            "${vehicle.brand} ${vehicle.model} ${vehicle.licensePlate}"
                                .contains(query.trim(), ignoreCase = true)
                    matchesCategory && matchesQuery
                }
                CatalogUiState(
                    isLoading = false,
                    vehicles = filtered.map { VehicleItem(it, repository.isVehicleFreeNow(data, it.id)) },
                    categories = data.vehicles.map { it.category }.distinct().sorted(),
                    searchQuery = query,
                    selectedCategory = category
                )
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = CatalogUiState()
        )

    init {
        // Načtení JSONu hned při vytvoření ViewModelu (běží na pozadí v korutině)
        viewModelScope.launch { repository.load() }
    }

    // ---------- Události z UI ----------

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    // Opětovné kliknutí na vybranou kategorii filtr zruší
    fun onCategorySelected(category: String?) {
        selectedCategory.value = if (selectedCategory.value == category) null else category
    }
}
