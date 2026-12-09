package cz.st79453.carrental.ui.navigation

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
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
import cz.st79453.carrental.viewmodel.MainViewModel
import cz.st79453.carrental.ui.screens.VehicleDetailScreen

// Definice hlavních tras (obrazovek) pro spodní navigační lištu
enum class AppRoute(val route: String, val label: String, val icon: ImageVector) {
    CATALOG("catalog", "Katalog", Icons.Filled.DirectionsCar),
    RENTALS("rentals", "Výpůjčky", Icons.Filled.DateRange),
    PROFILE("profile", "Profil", Icons.Filled.Person)
}

// Detail vozidla – trasa s argumentem vehicleId (např. "vehicle/3")
private const val VEHICLE_ID_ARG = "vehicleId"
private const val VEHICLE_DETAIL_ROUTE = "vehicle/{$VEHICLE_ID_ARG}"
private fun vehicleDetailRoute(vehicleId: Int) = "vehicle/$vehicleId"

// Výška spodní lišty bez systémové navigace telefonu
private val BOTTOM_BAR_HEIGHT = 64.dp

// Kostra aplikace: navigační lišta + NavHost, který přepíná obrazovky.
// Na výšku je lišta dole (nižší než výchozí), na šířku je to úzký pruh vlevo (NavigationRail),
// aby nezabírala už tak malou výšku displeje.
@Composable
fun AppNavigation(viewModel: MainViewModel) {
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
                        viewModel = viewModel,
                        onVehicleClick = { vehicleId -> navController.navigate(vehicleDetailRoute(vehicleId)) }
                    )
                }
                composable(AppRoute.RENTALS.route) {
                    PlaceholderScreen("Moje výpůjčky – doplníme v dalším kroku")
                }
                composable(AppRoute.PROFILE.route) {
                    PlaceholderScreen("Profil – doplníme v dalším kroku")
                }
                composable(
                    route = VEHICLE_DETAIL_ROUTE,
                    arguments = listOf(navArgument(VEHICLE_ID_ARG) { type = NavType.IntType })
                ) { entry ->
                    val vehicleId = entry.arguments?.getInt(VEHICLE_ID_ARG) ?: 0
                    VehicleDetailScreen(
                        viewModel = viewModel,
                        vehicleId = vehicleId,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}

// Dočasná obrazovka pro části, které ještě nejsou hotové
@Composable
private fun PlaceholderScreen(text: String, onBack: (() -> Unit)? = null) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text)
        if (onBack != null) {
            TextButton(onClick = onBack) { Text("Zpět") }
        }
    }
}