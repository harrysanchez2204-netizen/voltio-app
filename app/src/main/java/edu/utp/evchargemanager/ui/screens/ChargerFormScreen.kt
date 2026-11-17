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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import edu.utp.evchargemanager.data.FormValidators
import edu.utp.evchargemanager.data.model.Charger
import edu.utp.evchargemanager.data.model.ChargerStatus
import edu.utp.evchargemanager.data.model.ConnectorType
import edu.utp.evchargemanager.data.model.Station
import edu.utp.evchargemanager.data.repository.ChargerInput
import edu.utp.evchargemanager.ui.components.ChoiceChipsRow
import edu.utp.evchargemanager.ui.components.FormTextField
import edu.utp.evchargemanager.ui.components.SectionTitle

/**
 * Formulario para agregar un cargador a una estación o editar uno existente
 * (asociación entre las entidades Estación y Cargador).
 *
 * @param charger el cargador a editar, o null para registrar uno nuevo en [station].
 */
@Composable
fun ChargerFormScreen(
    station: Station,
    charger: Charger?,
    onSave: (ChargerInput) -> Unit,
    onCancel: () -> Unit
) {
    val isEditing = charger != null
    var name by rememberSaveable { mutableStateOf("") }
    var connector by rememberSaveable { mutableStateOf(ConnectorType.TYPE_2) }
    var powerText by rememberSaveable { mutableStateOf("") }
    var priceText by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf(ChargerStatus.AVAILABLE) }
    var submitted by rememberSaveable { mutableStateOf(false) }
    var prefilled by rememberSaveable { mutableStateOf(false) }
    // Evita guardar dos veces si el usuario toca el botón repetidamente.
    var saving by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(charger) {
        if (charger != null && !prefilled) {
            name = charger.name
            connector = charger.connector
            powerText = charger.powerKw.toString()
            priceText = charger.pricePerKwh.toString()
            status = charger.status
            prefilled = true
        }
    }

    // El nombre no puede repetirse dentro de la misma estación (sin contar el que se edita).
    val otherNames = station.chargers.filter { it.id != charger?.id }.map { it.name }
    val nameError = FormValidators.validateName(name)
        ?: FormValidators.validateUniqueChargerName(name, otherNames)
    val powerError = FormValidators.validatePower(powerText)
    val priceError = FormValidators.validatePrice(priceText)
    val isValid = nameError == null && powerError == null && priceError == null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SectionTitle(if (isEditing) "Editar cargador" else "Nuevo cargador")
        Text(
            text = "Estación: ${station.name}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        FormTextField(
            value = name,
            onValueChange = { name = it },
            label = "Nombre del cargador",
            error = if (submitted) nameError else null,
            helper = "Ejemplo: Cargador C1"
        )

        Text("Tipo de conector", style = MaterialTheme.typography.titleSmall)
        ChoiceChipsRow(
            options = ConnectorType.entries,
            selected = connector,
            label = { it.label },
            onSelect = { connector = it }
        )

        FormTextField(
            value = powerText,
            onValueChange = { powerText = it.filter(Char::isDigit) },
            label = "Potencia (kW)",
            error = if (submitted) powerError else null,
            helper = "Entre ${FormValidators.MIN_POWER_KW} y ${FormValidators.MAX_POWER_KW} kW. " +
                "Desde 50 kW se considera carga rápida.",
            keyboardType = KeyboardType.Number
        )
        FormTextField(
            value = priceText,
            onValueChange = { priceText = it.filter(Char::isDigit) },
            label = "Tarifa (COP por kWh)",
            error = if (submitted) priceError else null,
            helper = "Ejemplo: 1500",
            keyboardType = KeyboardType.Number
        )

        Text("Estado inicial", style = MaterialTheme.typography.titleSmall)
        ChoiceChipsRow(
            options = ChargerStatus.entries,
            selected = status,
            label = { it.label },
            onSelect = { status = it }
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
                        onSave(
                            ChargerInput(
                                name = name,
                                connector = connector,
                                powerKw = powerText.toInt(),
                                pricePerKwh = priceText.toInt(),
                                status = status
                            )
                        )
                    }
                },
                enabled = !saving,
                modifier = Modifier.weight(1f)
            ) {
                Text(if (isEditing) "Guardar cambios" else "Agregar")
            }
        }
    }
}
