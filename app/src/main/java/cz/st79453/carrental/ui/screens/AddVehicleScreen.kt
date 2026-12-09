package cz.st79453.carrental.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cz.st79453.carrental.viewmodel.AddVehicleEvent
import cz.st79453.carrental.viewmodel.AddVehicleViewModel

// Obrazovka pro přidání nového vozidla do katalogu
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddVehicleScreen(
    onBack: () -> Unit,
    viewModel: AddVehicleViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    // Po uložení krátká zpráva (Toast přežije i odchod z obrazovky) a návrat zpět
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                AddVehicleEvent.Saved -> {
                    Toast.makeText(context, "Vozidlo bylo přidáno do katalogu.", Toast.LENGTH_SHORT).show()
                    onBack()
                }
                is AddVehicleEvent.Error -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Nové vozidlo") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zpět")
                    }
                },
                windowInsets = WindowInsets(0)
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0)
    ) { padding ->
        val form = state.form
        val errors = state.errors

        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FormField(
                label = "SPZ",
                value = form.licensePlate,
                error = errors.licensePlate,
                capitalization = KeyboardCapitalization.Characters
            ) { viewModel.onFormChange(form.copy(licensePlate = it)) }

            FormField("Značka", form.brand, errors.brand) { viewModel.onFormChange(form.copy(brand = it)) }
            FormField("Model", form.model, errors.model) { viewModel.onFormChange(form.copy(model = it)) }
            FormField("Kategorie", form.category, errors.category) {
                viewModel.onFormChange(form.copy(category = it))
            }

            // Rychlá volba existující kategorie (stačí kliknout místo psaní)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                items(state.existingCategories) { category ->
                    FilterChip(
                        selected = form.category == category,
                        onClick = { viewModel.onFormChange(form.copy(category = category)) },
                        label = { Text(category) }
                    )
                }
            }

            FormField(
                label = "Hodinová sazba (Kč)",
                value = form.hourRate,
                error = errors.hourRate,
                keyboardType = KeyboardType.Decimal
            ) { viewModel.onFormChange(form.copy(hourRate = it)) }

            Button(onClick = viewModel::save, modifier = Modifier.fillMaxWidth()) {
                Text("Přidat vozidlo")
            }
        }
    }
}
