package edu.utp.evchargemanager.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import edu.utp.evchargemanager.data.ReservationValidators
import edu.utp.evchargemanager.data.model.ChargerStatus
import edu.utp.evchargemanager.data.model.Reservation
import edu.utp.evchargemanager.data.model.Station
import edu.utp.evchargemanager.data.repository.ReservationInput
import edu.utp.evchargemanager.navigation.Routes
import edu.utp.evchargemanager.ui.components.FormTextField
import edu.utp.evchargemanager.ui.components.SectionTitle
import edu.utp.evchargemanager.ui.components.StatusChip
import edu.utp.evchargemanager.ui.components.specsText
import edu.utp.evchargemanager.util.TimeUtils
import edu.utp.evchargemanager.viewmodel.ReservationFormState

private val DURATION_OPTIONS = listOf(30, 45, 60, 90, 120, 180)

/**
 * Formulario para crear (POST) o editar (PUT) una reserva en la API propia.
 * Valida localmente las mismas reglas del servidor y muestra los errores que devuelva
 * la API (por ejemplo, 409 cuando el cargador ya está reservado en ese horario).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReservationFormScreen(
    stations: List<Station>,
    reservation: Reservation?,
    initialStationId: Int,
    initialChargerId: Int,
    formState: ReservationFormState,
    onSave: (ReservationInput) -> Unit,
    onCancel: () -> Unit
) {
    val isEditing = reservation != null
    var stationId by rememberSaveable { mutableIntStateOf(reservation?.stationId ?: initialStationId) }
    var chargerId by rememberSaveable { mutableIntStateOf(reservation?.chargerId ?: initialChargerId) }
    var startMillis by rememberSaveable { mutableLongStateOf(reservation?.startTimeMillis ?: TimeUtils.nextSlot()) }
    var duration by rememberSaveable { mutableIntStateOf(reservation?.durationMinutes ?: 60) }
    var plate by rememberSaveable { mutableStateOf(reservation?.vehiclePlate ?: "") }
    var notes by rememberSaveable { mutableStateOf(reservation?.notes ?: "") }
    var submitted by rememberSaveable { mutableStateOf(false) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showTimePicker by rememberSaveable { mutableStateOf(false) }

    val station = stations.firstOrNull { it.id == stationId }
    val charger = station?.chargers?.firstOrNull { it.id == chargerId }
    val stationName = station?.name ?: reservation?.stationName?.takeIf { reservation.stationId == stationId }
    val chargerName = charger?.name ?: reservation?.chargerName?.takeIf { reservation.chargerId == chargerId }

    val chargerError = if (stationName == null || chargerName == null) "Elige una estación y un cargador" else null
    val startError = ReservationValidators.validateStart(startMillis, isNew = !isEditing || startMillis != reservation?.startTimeMillis)
        ?: formState.fieldErrors["startTime"]
    val plateError = ReservationValidators.validatePlate(plate) ?: formState.fieldErrors["vehiclePlate"]
    val notesError = ReservationValidators.validateNotes(notes)
    val durationError = ReservationValidators.validateDuration(duration) ?: formState.fieldErrors["durationMinutes"]
    val isValid = listOf(chargerError, startError, plateError, notesError, durationError).all { it == null }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionTitle(if (isEditing) "Editar reserva #${reservation?.id}" else "Nueva reserva")
        Text(
            "La reserva se guarda en el servidor de Voltio y bloquea el cargador en ese horario para otros conductores.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text("1. Estación", style = MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Solo las estaciones aliadas aceptan reservas.
            items(stations.filter { it.isPartner || it.id == reservation?.stationId }, key = { it.id }) { item ->
                FilterChip(
                    selected = item.id == stationId,
                    onClick = {
                        if (item.id != stationId) {
                            stationId = item.id
                            chargerId = Routes.NO_ID
                        }
                    },
                    label = { Text(item.name) }
                )
            }
        }

        Text("2. Cargador", style = MaterialTheme.typography.titleMedium)
        when {
            station == null && stationName != null -> Text("$stationName · ${chargerName.orEmpty()}")
            station == null -> Text("Primero elige una estación.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            station.chargers.isEmpty() -> Text("Esta estación no tiene cargadores registrados.")
            else -> station.chargers.forEach { option ->
                // Se puede reservar un cargador ocupado AHORA (la reserva es futura), pero no uno averiado.
                val reservable = option.status.isOperational
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = option.id == chargerId,
                            enabled = reservable,
                            role = Role.RadioButton,
                            onClick = { chargerId = option.id }
                        )
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = option.id == chargerId, onClick = null, enabled = reservable)
                    Column(modifier = Modifier.weight(1f).padding(start = 8.dp)) {
                        Text(option.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            option.specsText(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusChip(status = option.status)
                }
            }
        }
        if (submitted && chargerError != null) {
            Text(chargerError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Text("3. Fecha y hora", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.weight(1f)) {
                Text(TimeUtils.formatLongDate(startMillis).replaceFirstChar { it.uppercase() })
            }
            OutlinedButton(onClick = { showTimePicker = true }) {
                Text(TimeUtils.formatTime(startMillis))
            }
        }
        if ((submitted || formState.fieldErrors.containsKey("startTime")) && startError != null) {
            Text(startError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Text("Duración", style = MaterialTheme.typography.titleSmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(DURATION_OPTIONS) { minutes ->
                FilterChip(
                    selected = duration == minutes,
                    onClick = { duration = minutes },
                    label = { Text(if (minutes < 60) "$minutes min" else "${minutes / 60} h${if (minutes % 60 > 0) " ${minutes % 60}" else ""}") }
                )
            }
        }
        Text(
            "Termina a las ${TimeUtils.formatTime(startMillis + duration * 60_000L)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (durationError != null) {
            Text(durationError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Text("4. Vehículo", style = MaterialTheme.typography.titleMedium)
        FormTextField(
            value = plate,
            // No se transforma mientras se escribe (el teclado perdería letras); se normaliza al validar y enviar.
            onValueChange = { plate = it.take(8) },
            label = "Placa del vehículo",
            error = if (submitted || formState.fieldErrors.containsKey("vehiclePlate")) plateError else null,
            helper = "Ejemplo: ABC123",
            capitalization = KeyboardCapitalization.Characters
        )
        FormTextField(
            value = notes,
            onValueChange = { notes = it.take(200) },
            label = "Nota para la estación (opcional)",
            error = notesError,
            helper = "${notes.length}/200"
        )

        formState.errorMessage?.let {
            OutlinedCard(
                colors = CardDefaults.outlinedCardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                )
            ) {
                Text(it, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(onClick = onCancel, enabled = !formState.isSaving, modifier = Modifier.weight(1f)) {
                Text("Volver")
            }
            Button(
                onClick = {
                    submitted = true
                    if (isValid && stationName != null && chargerName != null) {
                        onSave(
                            ReservationInput(
                                stationId = stationId,
                                stationName = stationName,
                                chargerId = chargerId,
                                chargerName = chargerName,
                                startTimeMillis = startMillis,
                                durationMinutes = duration,
                                vehiclePlate = ReservationValidators.normalizePlate(plate),
                                notes = notes
                            )
                        )
                    }
                },
                // Mientras el servidor responde el botón queda bloqueado: no hay reservas duplicadas.
                enabled = !formState.isSaving,
                modifier = Modifier.weight(1f)
            ) {
                if (formState.isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Text(if (isEditing) "Guardar cambios" else "Reservar")
                }
            }
        }
    }

    if (showDatePicker) {
        val today = TimeUtils.toDatePickerMillis(System.currentTimeMillis())
        val dateState = rememberDatePickerState(
            initialSelectedDateMillis = TimeUtils.toDatePickerMillis(startMillis),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= today
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dateState.selectedDateMillis?.let {
                        startMillis = TimeUtils.combine(it, TimeUtils.hourOf(startMillis), TimeUtils.minuteOf(startMillis))
                    }
                    showDatePicker = false
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancelar") } }
        ) {
            DatePicker(state = dateState)
        }
    }

    if (showTimePicker) {
        val timeState = rememberTimePickerState(
            initialHour = TimeUtils.hourOf(startMillis),
            initialMinute = TimeUtils.minuteOf(startMillis),
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Hora de inicio") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    startMillis = TimeUtils.combine(
                        TimeUtils.toDatePickerMillis(startMillis), timeState.hour, timeState.minute
                    )
                    showTimePicker = false
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancelar") } }
        )
    }
}
