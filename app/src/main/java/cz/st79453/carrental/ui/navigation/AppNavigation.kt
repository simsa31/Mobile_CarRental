package cz.st79453.carrental.ui.navigation

// Definice hlavních tras (obrazovek) pro spodní navigační lištu
enum class AppRoute(val route: String, val label: String) {
    CATALOG("catalog", "Katalog"),
    RENTALS("rentals", "Výpůjčky"),
    PROFILE("profile", "Profil")
}