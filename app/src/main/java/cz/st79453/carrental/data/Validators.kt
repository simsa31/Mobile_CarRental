package cz.st79453.carrental.data

// Validace vstupů z formulářů
object Validators {
    private val emailRegex = Regex("^[a-zA-Z0-9_.+-]+@[a-zA-Z0-9-]+\\.[a-zA-Z0-9-.]+$")
    private val phoneRegex = Regex("^(\\+420)?\\s?[0-9]{3}\\s?[0-9]{3}\\s?[0-9]{3}$")
    private val licenseRegex = Regex("^[A-Z]{2}\\d{6}$")
    private val plateRegex = Regex("^[A-Z0-9]{2,4}\\s?[A-Z0-9]{3,5}$")

    fun isValidEmail(email: String) = emailRegex.matches(email.trim())

    fun isValidPhone(phone: String) = phoneRegex.matches(phone.trim())

    // Číslo ŘP: 2 písmena + 6 číslic (např. EA123456)
    fun isValidDriverLicense(number: String) = licenseRegex.matches(normalizeDriverLicense(number))

    // SPZ: např. "1AB 2345", "1AB2345" nebo SPZ na přání
    fun isValidLicensePlate(plate: String) = plateRegex.matches(normalizeLicensePlate(plate))

    // Sjednocení formátu: velká písmena, bez mezer
    fun normalizeDriverLicense(number: String) = number.replace(" ", "").uppercase()

    fun normalizeLicensePlate(plate: String) = plate.trim().uppercase()
}
