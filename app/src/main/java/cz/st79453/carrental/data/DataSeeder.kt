package cz.st79453.carrental.data

import cz.st79453.carrental.model.AppData
import cz.st79453.carrental.model.Customer
import cz.st79453.carrental.model.Driver
import cz.st79453.carrental.model.Rental
import cz.st79453.carrental.model.Vehicle
import java.time.Duration
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

// Ukázková data pro první spuštění
// aby aplikace nikdy nebyla prázdná.
object DataSeeder {

    fun createSampleData(): AppData {
        val vehicles = listOf(
            Vehicle(1, "1AA 4582", "Škoda", "Octavia", "Kombi", 250.0),
            Vehicle(2, "5U2 9104", "Volkswagen", "Transporter", "Dodávka", 380.0),
            Vehicle(3, "3B8 7721", "Mercedes-Benz", "E-Class", "Limuzína", 550.0),
            Vehicle(4, "2P4 1190", "Škoda", "Fabia", "Hatchback", 180.0),
            Vehicle(5, "8A1 6035", "Toyota", "RAV4", "SUV", 340.0)
        )

        val customers = listOf(
            Customer(1, "Jan", "Novák", "+420 777 123 456", "jan.novak@email.cz", "EA123456"),
            Customer(2, "Petra", "Svobodová", "+420 602 987 654", "petra.svobodova@firma.cz", "EC654321"),
            Customer(3, "Tomáš", "Dvořák", "+420 731 445 889", "tomas.dvorak@seznam.cz", "EB998877"),
            Customer(4, "Eva", "Králová", "+420 608 221 334", "eva.kralova@gmail.com", "ED445566")
        )

        // Řidiči mají předvyplněná hodnocení, aby bylo co ukázat v UI
        val drivers = listOf(
            Driver(1, "Karel", "Procházka", "+420 603 111 222", "EF112233", 300.0, listOf(5, 4, 5)),
            Driver(2, "Martin", "Černý", "+420 724 333 444", "EG445566", 350.0, listOf(4, 5, 4, 4)),
            Driver(3, "Lukáš", "Veselý", "+420 775 555 666", "EH778899", 280.0, listOf(5, 5, 3))
        )

        // Aktuální celá hodina (kvůli čistým časům výpůjček)
        val currentHour = LocalDateTime.now().truncatedTo(ChronoUnit.HOURS)

        var nextId = 1
        fun createRental(
            vehicle: Vehicle,
            customer: Customer,
            driver: Driver?,
            start: LocalDateTime,
            end: LocalDateTime
        ): Rental {
            val hours = Duration.between(start, end).toHours()
            val rate = vehicle.hourRate + (driver?.hourlyRate ?: 0.0)
            return Rental(
                id = nextId++,
                vehicleId = vehicle.id,
                vehicleInfo = vehicle.displayName,
                customerId = customer.id,
                customerName = customer.fullName,
                driverId = driver?.id,
                driverName = driver?.fullName ?: Rental.NO_DRIVER,
                startDateTime = start,
                endDateTime = end,
                totalPrice = hours * rate
            )
        }

        val rentals = listOf(
            // Ukončené (Historie)
            createRental(vehicles[0], customers[0], null,
                currentHour.minusDays(6).minusHours(4), currentHour.minusDays(6)),
            createRental(vehicles[2], customers[1], drivers[1],
                currentHour.minusDays(2).minusHours(6), currentHour.minusDays(2)),

            // Právě probíhající (Aktivní)
            createRental(vehicles[1], customers[2], drivers[0],
                currentHour.minusHours(2), currentHour.plusHours(4)),
            createRental(vehicles[3], customers[3], null,
                currentHour.minusHours(1), currentHour.plusHours(5)),

            // Naplánované (Budoucí)
            createRental(vehicles[2], customers[0], drivers[1],
                currentHour.plusDays(1).plusHours(2), currentHour.plusDays(1).plusHours(8)),
            createRental(vehicles[4], customers[1], drivers[2],
                currentHour.plusDays(3), currentHour.plusDays(3).plusHours(10)),

            // Navíc oproti C#: ukončená jízda Jana Nováka s řidičem,
            // aby šlo u zkoušky hned ukázat hodnocení řidiče
            createRental(vehicles[4], customers[0], drivers[0],
                currentHour.minusDays(10).minusHours(5), currentHour.minusDays(10))
        )

        return AppData(
            vehicles = vehicles,
            customers = customers,
            drivers = drivers,
            rentals = rentals,
            loggedInCustomerId = customers[0].id
        )
    }
}
