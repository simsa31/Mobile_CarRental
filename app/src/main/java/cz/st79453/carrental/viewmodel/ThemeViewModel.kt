package cz.st79453.carrental.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cz.st79453.carrental.CarRentalApplication
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

// ViewModel jen pro MainActivity: jaký režim (světlý/tmavý) má mít celá aplikace
class ThemeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = getApplication<CarRentalApplication>().repository

    // null = podle systému, true/false = ruční volba uložená v JSONu
    val isDarkTheme: StateFlow<Boolean?> = repository.data
        .map { it?.isDarkTheme }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
}
