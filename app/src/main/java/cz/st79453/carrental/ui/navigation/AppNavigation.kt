package cz.st79453.carrental.ui.navigation

import android.content.res.Configuration
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import cz.st79453.carrental.ui.screens.CatalogScreen
import cz.st79453.carrental.ui.screens.ManageVehiclesScreen
import cz.st79453.carrental.ui.screens.ProfileScreen
import cz.st79453.carrental.ui.screens.RentalsScreen
import cz.st79453.carrental.ui.screens.VehicleDetailScreen
import cz.st79453.carrental.ui.screens.VehicleFormScreen
import cz.st79453.carrental.viewmodel.VehicleDetailViewModel.Companion.RENTAL_ID_ARG
import cz.st79453.carrental.viewmodel.VehicleDetailViewModel.Companion.VEHICLE_ID_ARG
import cz.st79453.carrental.viewmodel.VehicleFormViewModel.Companion.VEHICLE_FORM_ID_ARG

// Definice hlavních tras (obrazovek) pro spodní navigační lištu
enum class AppRoute(val route: String, val label: String, val icon: ImageVector) {
    CATALOG("catalog", "Katalog", Icons.Filled.DirectionsCar),
    RENTALS("rentals", "Výpůjčky", Icons.Filled.DateRange),
    PROFILE("profile", "Profil", Icons.Filled.Person)
}

// Detail vozidla – trasa s argumentem vehicleId (např. "vehicle/3")
private const val VEHICLE_DETAIL_ROUTE = "vehicle/{$VEHICLE_ID_ARG}"
private fun vehicleDetailRoute(vehicleId: Int) = "vehicle/$vehicleId"

// Správa vozidel (otevírá se z Profilu)
private const val MANAGE_VEHICLES_ROUTE = "manage_vehicles"

// Formulář vozidla s nepovinným argumentem: "vehicle_form" = nové, "vehicle_form?vehicleId=3" = úprava
private const val VEHICLE_FORM_ROUTE = "vehicle_form?$VEHICLE_FORM_ID_ARG={$VEHICLE_FORM_ID_ARG}"
private fun vehicleFormRoute(vehicleId: Int? = null) =
    if (vehicleId == null) "vehicle_form" else "vehicle_form?$VEHICLE_FORM_ID_ARG=$vehicleId"

// Úprava nadcházející výpůjčky – stejná obrazovka jako Detail vozidla, jen s argumentem rentalId
private const val RENTAL_EDIT_ROUTE = "rental_edit/{$RENTAL_ID_ARG}"
private fun rentalEditRoute(rentalId: Int) = "rental_edit/$rentalId"

// Výška spodní lišty bez systémové navigace telefonu
private val BOTTOM_BAR_HEIGHT = 64.dp

// Kostra aplikace: navigační lišta + NavHost, který přepíná obrazovky.
// Na výšku je lišta dole (nižší než výchozí), na šířku je to úzký pruh vlevo (NavigationRail),
// aby nezabírala už tak malou výšku displeje.
@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    // Lištu ukazujeme jen na hlavních záložkách, v detailu ne
    val showNavigation = AppRoute.entries.any { it.route == currentRoute }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    // Přepnutí záložky (stejné pro spodní lištu i boční pruh)
    val navigateTo: (AppRoute) -> Unit = { route ->
        navController.navigate(route.route) {
            // Při přepínání záložek se nehromadí back stack
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        bottomBar = {
            if (showNavigation && !isLandscape) {
                // Výchozí výška je 80 dp, zmenšujeme na 64 dp (+ místo pro systémovou lištu telefonu)
                val systemBarHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                NavigationBar(modifier = Modifier.height(BOTTOM_BAR_HEIGHT + systemBarHeight)) {
                    AppRoute.entries.forEach { route ->
                        NavigationBarItem(
                            selected = currentRoute == route.route,
                            onClick = { navigateTo(route) },
                            icon = { Icon(route.icon, contentDescription = route.label) },
                            label = { Text(route.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(modifier = Modifier.padding(innerPadding)) {
            if (showNavigation && isLandscape) {
                // Okraje systému už řeší Scaffold (innerPadding), proto WindowInsets(0)
                NavigationRail(windowInsets = WindowInsets(0)) {
                    AppRoute.entries.forEach { route ->
                        NavigationRailItem(
                            selected = currentRoute == route.route,
                            onClick = { navigateTo(route) },
                            icon = { Icon(route.icon, contentDescription = route.label) },
                            label = { Text(route.label) }
                        )
                    }
                }
            }
            NavHost(
                navController = navController,
                startDestination = AppRoute.CATALOG.route,
                modifier = Modifier.weight(1f)
            ) {
                composable(AppRoute.CATALOG.route) {
                    CatalogScreen(
                        onVehicleClick = { vehicleId -> navController.navigate(vehicleDetailRoute(vehicleId)) }
                    )
                }
                composable(AppRoute.RENTALS.route) {
                    RentalsScreen(
                        onEditRental = { rentalId -> navController.navigate(rentalEditRoute(rentalId)) },
                        // Prázdný stav „Přejít do katalogu“ – stejné přepnutí jako klepnutí na záložku
                        onBrowseCatalog = { navigateTo(AppRoute.CATALOG) }
                    )
                }
                composable(AppRoute.PROFILE.route) {
                    ProfileScreen(onManageVehicles = { navController.navigate(MANAGE_VEHICLES_ROUTE) })
                }
                composable(MANAGE_VEHICLES_ROUTE) {
                    ManageVehiclesScreen(
                        onBack = { navController.popBackStack() },
                        onAddVehicle = { navController.navigate(vehicleFormRoute()) },
                        onEditVehicle = { vehicleId -> navController.navigate(vehicleFormRoute(vehicleId)) }
                    )
                }
                composable(
                    route = VEHICLE_FORM_ROUTE,
                    // Nepovinný argument: když chybí, použije se -1 = nové vozidlo
                    arguments = listOf(navArgument(VEHICLE_FORM_ID_ARG) {
                        type = NavType.IntType
                        defaultValue = -1
                    })
                ) {
                    VehicleFormScreen(onBack = { navController.popBackStack() })
                }
                composable(
                    route = RENTAL_EDIT_ROUTE,
                    arguments = listOf(navArgument(RENTAL_ID_ARG) { type = NavType.IntType })
                ) {
                    // Stejná obrazovka jako rezervace; ViewModel podle rentalId pozná, že jde o úpravu
                    VehicleDetailScreen(onBack = { navController.popBackStack() })
                }
                composable(
                    route = VEHICLE_DETAIL_ROUTE,
                    arguments = listOf(navArgument(VEHICLE_ID_ARG) { type = NavType.IntType })
                ) {
                    // vehicleId si přečte VehicleDetailViewModel sám ze SavedStateHandle
                    VehicleDetailScreen(
                        onBack = { navController.popBackStack() },
                        onShowRentals = {
                            // Nejdřív zavřeme detail, ať se po návratu do Katalogu znovu neotevře,
                            // a pak přepneme záložku na Výpůjčky
                            navController.popBackStack()
                            navigateTo(AppRoute.RENTALS)
                        }
                    )
                }
            }
        }
    }
}