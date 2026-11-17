package edu.utp.evchargemanager.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import edu.utp.evchargemanager.data.FormValidators
import edu.utp.evchargemanager.data.model.Station
import edu.utp.evchargemanager.data.repository.StationInput
import edu.utp.evchargemanager.ui.components.ChoiceChipsRow
import edu.utp.evchargemanager.ui.components.FormTextField
import edu.utp.evchargemanager.ui.components.SectionTitle

/** Horarios frecuentes que el usuario puede tocar para no escribirlos. */
private val commonOpeningHours = listOf(
    "Todos los días, 24 horas",
    "Todos los días, 6:00 a. m. - 10:00 p. m.",
    "Lunes a viernes, 7:00 a. m. - 6:00 p. m."
)

/**
 * Formulario para REGISTRAR una estación nueva o EDITAR una existente (funcionalidades
 * nuevas: registro y edición). Valida los campos antes de enviarlos al ViewModel.
 *
 * @param station la estación a editar, o null para registrar una nueva.
 */
@Composable
fun StationFormScreen(
    station: Station?,
    onSave: (StationInput) -> Unit,
    onCancel: () -> Unit
) {
    val isEditing = station != null
    var name by rememberSaveable { mutableStateOf("") }
    var city by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var hours by rememberSaveable { mutableStateOf("") }
    // Los errores se muestran después del primer intento de guardar.
    var submitted by rememberSaveable { mutableStateOf(false) }
    var prefilled by rememberSaveable { mutableStateOf(false) }
    // Evita guardar dos veces si el usuario toca el botón repetidamente.
    var saving by rememberSaveable { mutableStateOf(false) }

    // Al editar, se cargan una sola vez los datos actuales de la estación (leídos de Room).
    LaunchedEffect(station) {
        if (station != null && !prefilled) {
            name = station.name
            city = station.city
            address = station.address
            hours = station.openingHours
            prefilled = true
        }
    }

    val nameError = FormValidators.validateName(name)
    val cityError = FormValidators.validateRequired(city, "La ciudad")
    val addressError = FormValidators.validateRequired(address, "La dirección")
    val hoursError = FormValidators.validateRequired(hours, "El horario")
    val isValid = listOf(nameError, cityError, addressError, hoursError).all { it == null }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SectionTitle(if (isEditing) "Editar estación" else "Registrar estación")
        Text(
            text = if (isEditing) {
                "Modifica los datos y toca Guardar. Los cambios se guardan en el teléfono."
            } else {
                "Después de registrarla podrás agregarle cargadores desde su detalle."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        FormTextField(
            value = name,
            onValueChange = { name = it },
            label = "Nombre de la estación",
            error = if (submitted) nameError else null,
            helper = "Ejemplo: Hub Avenida 30 de Agosto"
        )
        FormTextField(
            value = city,
            onValueChange = { city = it },
            label = "Ciudad",
            error = if (submitted) cityError else null
        )
        FormTextField(
            value = address,
            onValueChange = { address = it },
            label = "Dirección",
            error = if (submitted) addressError else null
        )
        FormTextField(
            value = hours,
            onValueChange = { hours = it },
            label = "Horario de atención",
            error = if (submitted) hoursError else null,
            helper = "Escríbelo o elige uno de los sugeridos"
        )
        ChoiceChipsRow(
            options = commonOpeningHours,
            selected = hours,
            label = { it },
            onSelect = { hours = it }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                Text("Cancelar")
            }
            Button(
                onClick = {
                    submitted = true
                    if (isValid) {
                        saving = true
                        onSave(StationInput(name, city, address, hours))
                    }
                },
                enabled = !saving,
                modifier = Modifier.weight(1f)
            ) {
                Text(if (isEditing) "Guardar cambios" else "Registrar")
            }
        }
    }
}
