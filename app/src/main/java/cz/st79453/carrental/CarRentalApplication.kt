package cz.st79453.carrental

import android.app.Application
import cz.st79453.carrental.data.CarRentalRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

// Vlastní třída Application – vznikne jednou při startu aplikace, ještě před první obrazovkou.
// Drží jediný repository, který sdílí všechny ViewModely (jeden zdroj pravdy).
class CarRentalApplication : Application() {

    // Rozsah korutin žijící po celou dobu běhu aplikace
    private val applicationScope = CoroutineScope(SupervisorJob())

    lateinit var repository: CarRentalRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = CarRentalRepository(this)
        // Načtení JSONu na pozadí; obrazovky mezitím ukazují načítání (data == null)
        applicationScope.launch { repository.load() }
    }
}
