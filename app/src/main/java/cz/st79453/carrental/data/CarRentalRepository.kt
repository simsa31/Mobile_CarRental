package cz.st79453.carrental.data

import android.content.Context
import cz.st79453.carrental.model.AppData
import cz.st79453.carrental.model.Customer
import cz.st79453.carrental.model.Driver
import cz.st79453.carrental.model.Rental
import cz.st79453.carrental.model.RentalStatus
import cz.st79453.carrental.model.Vehicle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Duration
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

// Výsledek operace, kterou může repozitář odmítnout (validace, kolize termínů)
sealed interface OperationResult {
    data object Success : OperationResult
    data class Error(val message: String) : OperationResult
}

// Repozitář
// Všechna data drží v paměti jako StateFlow a po každé změně je uloží do JSON souboru.
class CarRentalRepository(context: Context) {

    private val file = File(context.filesDir, FILE_NAME)

    private val json = Json {
        prettyPrint = true        // čitelný JSON (hodí se při ukázce souboru)
        ignoreUnknownKeys = true  // starší/novější verze souboru aplikaci neshodí
    }

    // Mutex zajistí, že se dvě změny nepřepíšou navzájem
    private val mutex = Mutex()

    // null = data se ještě načítají
    private val _data = MutableStateFlow<AppData?>(null)
    val data: StateFlow<AppData?> = _data.asStateFlow()

    // ---------- Načtení a uložení ----------

    // Načte data ze souboru; při prvním spuštění (nebo poškozeném souboru) použije DataSeeder
    suspend fun load() {
        mutex.withLock {
            val loaded = withContext(Dispatchers.IO) {
                try {
                    if (file.exists()) json.decodeFromString(AppData.serializer(), file.readText()) else null
                } catch (e: Exception) {
                    // Poškozený nebo nečitelný soubor -> začneme znovu s ukázkovými daty
                    null
                }
            }
            val result = loaded ?: DataSeeder.createSampleData().also { save(it) }
            _data.value = result
        }
    }

    // Zápis přes dočasný soubor, aby se při pádu aplikace nepoškodil původní JSON
    private suspend fun save(appData: AppData) = withContext(Dispatchers.IO) {
        val tmp = File(file.parentFile, "$FILE_NAME.tmp")
        tmp.writeText(json.encodeToString(AppData.serializer(), appData))
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText())
            tmp.delete()
        }
    }

    // Společná funkce pro všechny změny: ověří, změní data v paměti a uloží je
    private suspend fun update(change: (AppData) -> Pair<AppData?, OperationResult>): OperationResult =
        mutex.withLock {
            val current = _data.value ?: return OperationResult.Error("Data ještě nejsou načtená.")
            val (newData, result) = change(current)
            if (newData != null) {
                _data.value = newData
                save(newData)
            }
            result
        }

    private fun ok(newData: AppData) = newData to OperationResult.Success
    private fun error(message: String) = null to OperationResult.Error(message)

    // ---------- Dotazy (bez ukládání) ----------

    fun currentCustomer(data: AppData): Customer? =
        data.customers.find { it.id == data.loggedInCustomerId }

    // Překrývání termínů: nový začátek < konec existující a nový konec > začátek existující
    private fun overlaps(r: Rental, start: LocalDateTime, end: LocalDateTime) =
        start < r.endDateTime && end > r.startDateTime

    // ignoreRentalId = výpůjčka, kterou právě upravujeme; sama se sebou kolidovat nemá
    fun isVehicleAvailable(
        data: AppData,
        vehicleId: Int,
        start: LocalDateTime,
        end: LocalDateTime,
        ignoreRentalId: Int? = null
    ) = data.rentals.none {
        it.id != ignoreRentalId && it.vehicleId == vehicleId && overlaps(it, start, end)
    }

    fun isDriverAvailable(
        data: AppData,
        driverId: Int,
        start: LocalDateTime,
        end: LocalDateTime,
        ignoreRentalId: Int? = null
    ) = data.rentals.none {
        it.id != ignoreRentalId && it.driverId == driverId && overlaps(it, start, end)
    }

    // Řidiči volní ve zvoleném termínu (pro výběr v detailu vozidla)
    fun availableDrivers(
        data: AppData,
        start: LocalDateTime,
        end: LocalDateTime,
        ignoreRentalId: Int? = null
    ): List<Driver> = data.drivers.filter { isDriverAvailable(data, it.id, start, end, ignoreRentalId) }

    // Vozidlo má probíhající nebo budoucí výpůjčku -> nejde smazat
    fun hasUpcomingRentals(data: AppData, vehicleId: Int, now: LocalDateTime = LocalDateTime.now()) =
        data.rentals.any { it.vehicleId == vehicleId && it.endDateTime > now }

    // Je vozidlo volné právě teď? (štítek „Dostupné“ v katalogu)
    fun isVehicleFreeNow(data: AppData, vehicleId: Int, now: LocalDateTime = LocalDateTime.now()) =
        data.rentals.none { it.vehicleId == vehicleId && it.startDateTime <= now && now < it.endDateTime }

    // Cena = počet hodin × (sazba vozidla + sazba řidiče)
    fun calculatePrice(vehicle: Vehicle, driver: Driver?, start: LocalDateTime, end: LocalDateTime): Double {
        val hours = Duration.between(start, end).toHours()
        if (hours <= 0) return 0.0
        return hours * (vehicle.hourRate + (driver?.hourlyRate ?: 0.0))
    }

    // ---------- Výpůjčky ----------

    suspend fun createRental(
        vehicleId: Int,
        driverId: Int?,
        start: LocalDateTime,
        end: LocalDateTime
    ): OperationResult = update { data ->
        val vehicle = data.vehicles.find { it.id == vehicleId }
        val driver = driverId?.let { id -> data.drivers.find { it.id == id } }
        val customer = currentCustomer(data)
        val termError = if (vehicle != null) validateTerm(data, vehicle, driver, start, end) else null

        when {
            vehicle == null -> error("Vozidlo nebylo nalezeno.")
            customer == null -> error("Není přihlášený žádný zákazník.")
            driverId != null && driver == null -> error("Řidič nebyl nalezen.")
            termError != null -> error(termError)
            else -> {
                val rental = Rental(
                    id = (data.rentals.maxOfOrNull { it.id } ?: 0) + 1,
                    vehicleId = vehicle.id,
                    vehicleInfo = vehicle.displayName,
                    customerId = customer.id,
                    customerName = customer.fullName,
                    driverId = driver?.id,
                    driverName = driver?.fullName ?: Rental.NO_DRIVER,
                    startDateTime = start,
                    endDateTime = end,
                    totalPrice = calculatePrice(vehicle, driver, start, end)
                )
                ok(data.copy(rentals = data.rentals + rental))
            }
        }
    }

    // Společná kontrola termínu pro novou i upravovanou výpůjčku (null = v pořádku)
    private fun validateTerm(
        data: AppData,
        vehicle: Vehicle,
        driver: Driver?,
        start: LocalDateTime,
        end: LocalDateTime,
        ignoreRentalId: Int? = null
    ): String? {
        val currentHour = LocalDateTime.now().truncatedTo(ChronoUnit.HOURS)
        return when {
            start < currentHour -> "Začátek výpůjčky nemůže být v minulosti."
            Duration.between(start, end).toHours() < 1 ->
                "Konec výpůjčky musí být alespoň o hodinu později než začátek."
            !isVehicleAvailable(data, vehicle.id, start, end, ignoreRentalId) ->
                "Toto vozidlo je ve zvoleném termínu již rezervované."
            driver != null && !isDriverAvailable(data, driver.id, start, end, ignoreRentalId) ->
                "Vybraný řidič má ve zvoleném termínu již jinou zakázku."
            else -> null
        }
    }

    // Úprava nadcházející výpůjčky: nový termín a/nebo řidič, cena se přepočítá.
    // Kolize se kontrolují stejně jako u nové výpůjčky, jen se ignoruje ona sama.
    suspend fun updateRental(
        rentalId: Int,
        driverId: Int?,
        start: LocalDateTime,
        end: LocalDateTime
    ): OperationResult = update { data ->
        val rental = data.rentals.find { it.id == rentalId }
        val vehicle = rental?.let { r -> data.vehicles.find { it.id == r.vehicleId } }
        val driver = driverId?.let { id -> data.drivers.find { it.id == id } }

        when {
            rental == null -> error("Výpůjčka nebyla nalezena.")
            rental.customerId != data.loggedInCustomerId -> error("Tato výpůjčka nepatří vám.")
            rental.status() != RentalStatus.PLANNED -> error("Upravit lze pouze nadcházející výpůjčku.")
            vehicle == null -> error("Vozidlo této výpůjčky už neexistuje.")
            driverId != null && driver == null -> error("Řidič nebyl nalezen.")
            else -> {
                val termError = validateTerm(data, vehicle, driver, start, end, ignoreRentalId = rentalId)
                if (termError != null) {
                    error(termError)
                } else {
                    val updated = rental.copy(
                        vehicleInfo = vehicle.displayName,
                        driverId = driver?.id,
                        driverName = driver?.fullName ?: Rental.NO_DRIVER,
                        startDateTime = start,
                        endDateTime = end,
                        totalPrice = calculatePrice(vehicle, driver, start, end)
                    )
                    ok(data.copy(rentals = data.rentals.map { if (it.id == rentalId) updated else it }))
                }
            }
        }
    }

    // Zrušit lze jen vlastní výpůjčku, která ještě nezačala
    suspend fun cancelRental(rentalId: Int): OperationResult = update { data ->
        val rental = data.rentals.find { it.id == rentalId }
        when {
            rental == null -> error("Výpůjčka nebyla nalezena.")
            rental.customerId != data.loggedInCustomerId -> error("Tato výpůjčka nepatří vám.")
            rental.status() != RentalStatus.PLANNED -> error("Zrušit lze pouze nadcházející výpůjčku.")
            else -> ok(data.copy(rentals = data.rentals.filter { it.id != rentalId }))
        }
    }

    // ---------- Hodnocení řidiče ----------

    // Hodnotit lze jen ukončenou vlastní jízdu s řidičem, a to jen jednou
    suspend fun rateDriver(rentalId: Int, stars: Int): OperationResult = update { data ->
        val rental = data.rentals.find { it.id == rentalId }
        when {
            stars !in 1..5 -> error("Hodnocení musí být 1 až 5 hvězdiček.")
            rental == null -> error("Výpůjčka nebyla nalezena.")
            rental.customerId != data.loggedInCustomerId -> error("Tato výpůjčka nepatří vám.")
            rental.driverId == null -> error("Tato jízda byla bez řidiče.")
            rental.status() != RentalStatus.FINISHED -> error("Řidiče lze hodnotit až po skončení jízdy.")
            rental.driverRating != null -> error("Tuto jízdu jste už hodnotil(a).")
            else -> ok(
                data.copy(
                    rentals = data.rentals.map {
                        if (it.id == rentalId) it.copy(driverRating = stars) else it
                    },
                    drivers = data.drivers.map {
                        if (it.id == rental.driverId) it.copy(ratings = it.ratings + stars) else it
                    }
                )
            )
        }
    }

    // ---------- Vozidla ----------

    // Společná kontrola pro nové i upravované vozidlo (null = v pořádku).
    // ignoreVehicleId = upravované vozidlo, jeho vlastní SPZ se za duplicitu nepovažuje.
    private fun validateVehicle(
        data: AppData,
        plate: String,
        brand: String,
        model: String,
        category: String,
        hourRate: Double?,
        ignoreVehicleId: Int? = null
    ): String? {
        val plateKey = plate.replace(" ", "")
        return when {
            listOf(plate, brand, model, category).any { it.isBlank() } ->
                "Všechna pole formuláře musí být vyplněna."
            !Validators.isValidLicensePlate(plate) ->
                "SPZ nemá platný formát (očekáváno např. 1AB 2345)."
            hourRate == null || hourRate <= 0 ->
                "Hodinová sazba musí být kladné číslo větší než 0."
            data.vehicles.any { it.id != ignoreVehicleId && it.licensePlate.replace(" ", "") == plateKey } ->
                "Vozidlo s touto SPZ už existuje."
            else -> null
        }
    }

    suspend fun addVehicle(
        licensePlate: String,
        brand: String,
        model: String,
        category: String,
        hourRate: Double?
    ): OperationResult = update { data ->
        val plate = Validators.normalizeLicensePlate(licensePlate)
        val validationError = validateVehicle(data, plate, brand, model, category, hourRate)
        if (validationError != null || hourRate == null) {
            error(validationError ?: "Neplatná sazba.")
        } else {
            // Nové ID nesmí kolidovat ani se smazaným vozidlem, na které odkazuje historie výpůjček
            val maxUsedId = maxOf(data.vehicles.maxOfOrNull { it.id } ?: 0, data.rentals.maxOfOrNull { it.vehicleId } ?: 0)
            val vehicle = Vehicle(
                id = maxUsedId + 1,
                licensePlate = plate,
                brand = brand.trim(),
                model = model.trim(),
                category = category.trim(),
                hourRate = hourRate
            )
            ok(data.copy(vehicles = data.vehicles + vehicle))
        }
    }

    // Úprava vozidla. Ceny už vytvořených výpůjček se nemění (platí sazba z doby rezervace),
    // ale u neukončených výpůjček se aktualizuje popis vozidla (např. nová SPZ).
    suspend fun updateVehicle(
        vehicleId: Int,
        licensePlate: String,
        brand: String,
        model: String,
        category: String,
        hourRate: Double?
    ): OperationResult = update { data ->
        val existing = data.vehicles.find { it.id == vehicleId }
        val plate = Validators.normalizeLicensePlate(licensePlate)
        val validationError = validateVehicle(data, plate, brand, model, category, hourRate, ignoreVehicleId = vehicleId)
        when {
            existing == null -> error("Vozidlo nebylo nalezeno.")
            validationError != null || hourRate == null -> error(validationError ?: "Neplatná sazba.")
            else -> {
                val updated = existing.copy(
                    licensePlate = plate,
                    brand = brand.trim(),
                    model = model.trim(),
                    category = category.trim(),
                    hourRate = hourRate
                )
                val now = LocalDateTime.now()
                ok(
                    data.copy(
                        vehicles = data.vehicles.map { if (it.id == vehicleId) updated else it },
                        rentals = data.rentals.map {
                            if (it.vehicleId == vehicleId && it.endDateTime > now) {
                                it.copy(vehicleInfo = updated.displayName)
                            } else {
                                it
                            }
                        }
                    )
                )
            }
        }
    }

    // Smazat lze jen vozidlo bez probíhajících a budoucích výpůjček.
    // Ukončené výpůjčky v historii zůstanou (mají uložený popis vozidla ve vehicleInfo).
    suspend fun deleteVehicle(vehicleId: Int): OperationResult = update { data ->
        when {
            data.vehicles.none { it.id == vehicleId } -> error("Vozidlo nebylo nalezeno.")
            hasUpcomingRentals(data, vehicleId) ->
                error("Vozidlo má probíhající nebo naplánovanou výpůjčku, nejde ho smazat.")
            else -> ok(data.copy(vehicles = data.vehicles.filter { it.id != vehicleId }))
        }
    }

    // ---------- Profil a nastavení ----------

    suspend fun updateCustomer(customer: Customer): OperationResult = update { data ->
        val license = Validators.normalizeDriverLicense(customer.driverLicenseNumber)
        when {
            listOf(customer.firstName, customer.lastName, customer.phone, customer.email, license)
                .any { it.isBlank() } -> error("Všechna pole formuláře musí být vyplněna.")
            !Validators.isValidEmail(customer.email) ->
                error("Zadaný e-mail nemá správný formát (očekáváno např. jmeno@domena.cz).")
            !Validators.isValidPhone(customer.phone) ->
                error("Telefon musí obsahovat 9 číslic. Předvolba +420 je volitelná.")
            !Validators.isValidDriverLicense(license) ->
                error("Číslo ŘP musí mít 2 písmena a 6 číslic (např. EA123456).")
            else -> {
                val cleaned = customer.copy(
                    id = data.loggedInCustomerId,
                    firstName = customer.firstName.trim(),
                    lastName = customer.lastName.trim(),
                    phone = customer.phone.trim(),
                    email = customer.email.trim(),
                    driverLicenseNumber = license
                )
                ok(data.copy(customers = data.customers.map { if (it.id == cleaned.id) cleaned else it }))
            }
        }
    }

    // null = podle systému, true/false = ruční volba
    suspend fun setDarkTheme(isDark: Boolean?): OperationResult = update { data ->
        ok(data.copy(isDarkTheme = isDark))
    }

    // Obnoví ukázková data (tlačítko v Profilu); zachová volbu tmavého režimu
    suspend fun resetSampleData(): OperationResult = update { data ->
        ok(DataSeeder.createSampleData().copy(isDarkTheme = data.isDarkTheme))
    }

    companion object {
        private const val FILE_NAME = "car_rental_data.json"
    }
}
