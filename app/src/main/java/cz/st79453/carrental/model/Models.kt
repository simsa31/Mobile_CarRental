package cz.st79453.carrental.model

import kotlinx.serialization.Serializable

// Model vozidla v katalogu
@Serializable
data class Vehicle(
    val id: Int,
    val licensePlate: String,
    val brand: String,
    val model: String,
    val category: String,
    val hourRate: Double
)

// Model přihlášeného zákazníka
@Serializable
data class Customer(
    val id: Int,
    val firstName: String,
    val lastName: String,
    val phone: String,
    val email: String,
    val driverLicenseNumber: String
)

// Model firemního řidiče pro smluvní přepravu
@Serializable
data class Driver(
    val id: Int,
    val firstName: String,
    val lastName: String,
    val phone: String,
    val driverLicenseNumber: String,
    val hourlyRate: Double
)

// Model výpůjčky (datum a čas ukládáme jako ISO-8601 text pro snadný JSON)
@Serializable
data class Rental(
    val id: Int,
    val vehicleId: Int,
    val vehicleInfo: String,
    val customerId: Int,
    val customerName: String,
    val driverId: Int? = null,
    val driverName: String = "Bez řidiče",
    val startDateTime: String,
    val endDateTime: String,
    val totalPrice: Double
)

// Kořenový objekt, který se celý serializuje do jednoho JSON souboru
@Serializable
data class AppData(
    val vehicles: List<Vehicle> = emptyList(),
    val customer: Customer,
    val drivers: List<Driver> = emptyList(),
    val rentals: List<Rental> = emptyList(),
    val isDarkTheme: Boolean = false
)