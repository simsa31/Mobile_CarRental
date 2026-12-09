package cz.st79453.carrental

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cz.st79453.carrental.ui.navigation.AppNavigation
import cz.st79453.carrental.ui.theme.CarRentalAppTheme
import cz.st79453.carrental.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // ViewModel přežije otočení displeje, data se tedy nenačítají znovu
            val viewModel: MainViewModel = viewModel()
            val appData by viewModel.appData.collectAsStateWithLifecycle()

            // Tmavý režim: ruční volba z JSONu, jinak podle nastavení systému
            val darkTheme = appData?.isDarkTheme ?: isSystemInDarkTheme()

            CarRentalAppTheme(darkTheme = darkTheme) {
                AppNavigation(viewModel)
            }
        }
    }
}
