package cz.st79453.carrental.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cz.st79453.carrental.viewmodel.VehicleFormEvent
import cz.st79453.carrental.viewmodel.VehicleFormViewModel

// Formulář vozidla – přidání nového i úprava existujícího
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleFormScreen(
    onBack: () -> Unit,
    viewModel: VehicleFormViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }

    // Zpět: když jsou ve formuláři neuložené změny, nejdřív se zeptáme
    val onBackRequest: () -> Unit = {
        if (state.hasChanges && !state.isSaving) {
            showDiscardDialog = true
        } else {
            onBack()
        }
    }

    // Systémové tlačítko/gesto Zpět zachytíme jen tehdy, když je co ztratit
    BackHandler(enabled = state.hasChanges && !state.isSaving) {
        showDiscardDialog = true
    }

    // Po uložení krátká zpráva (Toast přežije i odchod z obrazovky) a návrat zpět
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                VehicleFormEvent.Saved -> {
                    val text = if (state.isEditing) "Změny vozidla byly uloženy." else "Vozidlo bylo přidáno do katalogu."
                    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
                    onBack()
                }
                is VehicleFormEvent.Error -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.isEditing) "Úprava vozidla" else "Nové vozidlo") },
                navigationIcon = {
                    IconButton(onClick = onBackRequest) {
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

        if (state.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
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

                Button(
                    onClick = viewModel::save,
                    enabled = !state.isSaving,   // dvojí klepnutí by jinak zavolalo onBack() dvakrát
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (state.isSaving) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Text(if (state.isEditing) "Uložit změny" else "Přidat vozidlo")
                    }
                }
            }
        }
    }

    // Potvrzení odchodu bez uložení
    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Zahodit změny?") },
            text = { Text("Ve formuláři máte neuložené změny. Pokud odejdete, ztratí se.") },
            confirmButton = {
                TextButton(onClick = {
                    showDiscardDialog = false
                    onBack()
                }) { Text("Zahodit", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) { Text("Pokračovat v úpravách") }
            }
        )
    }
}