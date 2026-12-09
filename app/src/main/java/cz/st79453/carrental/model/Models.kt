package cz.st79453.carrental.model

import cz.st79453.carrental.data.LocalDateTimeSerializer
import kotlinx.serialization.Serializable
import java.time.Duration
import java.time.LocalDateTime

// Model vozidla v katalogu
@Serializable
data class Vehicle(
    val id: Int,
    val licensePlate: String,
    val brand: String,
    val model: String,
    val category: String,
    val hourRate: Double
) {
    // Text pro zobrazení v UI a pro uložení do výpůjčky (např. "Škoda Octavia (1AA 4582)")
    val displayName: String get() = "$brand $model ($licensePlate)"
}

// Model zákazníka (v mobilní aplikaci je přihlášený vždy jeden)
@Serializable
data class Customer(
    val id: Int,
    val firstName: String,
    val lastName: String,
    val phone: String,
    val email: String,
    val driverLicenseNumber: String
) {
    val fullName: String get() = "$firstName $lastName"
}

// Model firemního řidiče pro smluvní přepravu
@Serializable
data class Driver(
    val id: Int,
    val firstName: String,
    val lastName: String,
    val phone: String,
    val driverLicenseNumber: String,
    val hourlyRate: Double,
    // Jednotlivá hodnocení od zákazníků (1 až 5 hvězdiček)
    val ratings: List<Int> = emptyList()
) {
    val fullName: String get() = "$firstName $lastName"

    // Průměrné hodnocení; počítá se z ratings, do JSONu se neukládá (nemá backing field)
    val averageRating: Double get() = if (ratings.isEmpty()) 0.0 else ratings.average()
}

// Stav výpůjčky odvozený od aktuálního času
enum class RentalStatus(val label: String) {
    PLANNED("Naplánováno"),
    ACTIVE("Probíhá"),
    FINISHED("Ukončeno")
}

// Model výpůjčky; datum a čas jako LocalDateTime přes vlastní serializer
@Serializable
data class Rental(
    val id: Int,
    val vehicleId: Int,
    val vehicleInfo: String,
    val customerId: Int,
    val customerName: String,
    val driverId: Int? = null,
    val driverName: String = NO_DRIVER,
    @Serializable(with = LocalDateTimeSerializer::class)
    val startDateTime: LocalDateTime,
    @Serializable(with = LocalDateTimeSerializer::class)
    val endDateTime: LocalDateTime,
    val totalPrice: Double,
    // Hodnocení řidiče od zákazníka po skončení jízdy (null = zatím nehodnoceno)
    val driverRating: Int? = null
) {
    val hours: Long get() = Duration.between(startDateTime, endDateTime).toHours()

    val hasDriver: Boolean get() = driverId != null

    fun status(now: LocalDateTime = LocalDateTime.now()): RentalStatus = when {
        endDateTime <= now -> RentalStatus.FINISHED
        startDateTime <= now -> RentalStatus.ACTIVE
        else -> RentalStatus.PLANNED
    }

    companion object {
        const val NO_DRIVER = "Bez řidiče"
    }
}

// Kořenový objekt, který se celý serializuje do jednoho JSON souboru
@Serializable
data class AppData(
    val vehicles: List<Vehicle> = emptyList(),
    val customers: List<Customer> = emptyList(),
    val drivers: List<Driver> = emptyList(),
    val rentals: List<Rental> = emptyList(),
    // ID zákazníka, za kterého je aplikace „přihlášená“
    val loggedInCustomerId: Int = 1,
    // Tmavý režim: null = podle systému, true/false = ruční volba v Profilu
    val isDarkTheme: Boolean? = null
)
