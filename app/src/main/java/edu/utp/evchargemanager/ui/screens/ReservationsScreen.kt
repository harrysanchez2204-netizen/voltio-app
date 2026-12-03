package edu.utp.evchargemanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import edu.utp.evchargemanager.ui.theme.StatusReservedBackground
import edu.utp.evchargemanager.ui.theme.StatusReservedContent
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import edu.utp.evchargemanager.data.model.Reservation
import edu.utp.evchargemanager.data.model.ReservationStatus
import edu.utp.evchargemanager.ui.components.ConfirmDialog
import edu.utp.evchargemanager.ui.components.EmptyState
import edu.utp.evchargemanager.ui.components.LoadingState
import edu.utp.evchargemanager.ui.components.SectionTitle
import edu.utp.evchargemanager.ui.theme.StatusAvailableBackground
import edu.utp.evchargemanager.ui.theme.StatusAvailableContent
import edu.utp.evchargemanager.ui.theme.StatusMaintenanceBackground
import edu.utp.evchargemanager.ui.theme.StatusMaintenanceContent
import edu.utp.evchargemanager.ui.theme.StatusOutOfServiceBackground
import edu.utp.evchargemanager.ui.theme.StatusOutOfServiceContent
import edu.utp.evchargemanager.util.TimeUtils
import edu.utp.evchargemanager.viewmodel.ReservationsUiState

/**
 * Reservas del usuario guardadas en la API propia (GET). Desde aquí se crean (POST),
 * editan (PUT), cancelan (PATCH) y eliminan (DELETE). Sin conexión muestra la copia de Room.
 */
@Composable
fun ReservationsScreen(
    state: ReservationsUiState,
    busyReservationId: Int?,
    onRefresh: () -> Unit,
    onNewReservation: () -> Unit,
    onEdit: (Reservation) -> Unit,
    onCancel: (Reservation) -> Unit,
    onDelete: (Reservation) -> Unit,
    onCheckIn: (Reservation, String) -> Unit,
    onFinish: (Reservation) -> Unit
) {
    var toCancel by remember { mutableStateOf<Reservation?>(null) }
    var toFinish by remember { mutableStateOf<Reservation?>(null) }
    var arriving by remember { mutableStateOf<Reservation?>(null) }
    var typingCodeFor by remember { mutableStateOf<Reservation?>(null) }
    // Lector de QR (ZXing). Pide el permiso de cámara por su cuenta.
    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        val reservation = arriving
        arriving = null
        if (reservation != null && result.contents != null) onCheckIn(reservation, result.contents)
    }
    var toDelete by remember { mutableStateOf<Reservation?>(null) }
    val now = System.currentTimeMillis()
    val upcoming = state.reservations.filter { it.isUpcoming(now) }.sortedBy { it.startTimeMillis }
    val past = state.reservations.filterNot { it.isUpcoming(now) }
    val canModify = !state.showingCache

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            !state.hasLoaded -> LoadingState()

            state.reservations.isEmpty() && state.errorMessage != null -> EmptyState(
                title = "No se pudieron cargar tus reservas",
                message = state.errorMessage,
                actionLabel = "Reintentar",
                onAction = onRefresh
            )

            state.reservations.isEmpty() -> EmptyState(
                title = "Aún no tienes reservas",
                message = "Reserva un cargador para asegurar tu turno de carga. Las reservas se guardan en el servidor de Voltio.",
                actionLabel = "Reservar un cargador",
                onAction = onNewReservation
            )

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            SectionTitle("Mis reservas")
                            Text(
                                "Sincronizadas con el servidor de Voltio",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = onRefresh, enabled = !state.isLoading) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Actualizar reservas")
                        }
                    }
                    if (state.isLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                if (state.showingCache) {
                    item { OfflineBanner(message = state.errorMessage, onRetry = onRefresh) }
                }

                if (upcoming.isNotEmpty()) {
                    item { Text("Próximas (${upcoming.size})", style = MaterialTheme.typography.titleMedium) }
                    items(upcoming, key = { it.id }) { reservation ->
                        ReservationCard(
                            reservation = reservation,
                            isUpcoming = true,
                            isBusy = busyReservationId == reservation.id,
                            canModify = canModify && busyReservationId == null,
                            onEdit = { onEdit(reservation) },
                            onCancel = { toCancel = reservation },
                            onDelete = { toDelete = reservation },
                            onScan = {
                                arriving = reservation
                                scanner.launch(
                                    ScanOptions()
                                        .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                        .setPrompt("Apunta al QR pegado en ${reservation.chargerName}")
                                        .setBeepEnabled(false)
                                        .setOrientationLocked(true)
                                )
                            },
                            onTypeCode = { typingCodeFor = reservation },
                            onFinish = { toFinish = reservation }
                        )
                    }
                }
                if (past.isNotEmpty()) {
                    item { Text("Anteriores y canceladas (${past.size})", style = MaterialTheme.typography.titleMedium) }
                    items(past, key = { it.id }) { reservation ->
                        ReservationCard(
                            reservation = reservation,
                            isUpcoming = false,
                            isBusy = busyReservationId == reservation.id,
                            canModify = canModify && busyReservationId == null,
                            onEdit = {},
                            onCancel = {},
                            onDelete = { toDelete = reservation },
                            onScan = {},
                            onTypeCode = {},
                            onFinish = {}
                        )
                    }
                }
            }
        }

        if (state.hasLoaded) {
            ExtendedFloatingActionButton(
                onClick = onNewReservation,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Nueva reserva") },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            )
        }
    }

    toCancel?.let { reservation ->
        ConfirmDialog(
            title = "¿Cancelar la reserva?",
            message = "Se liberará ${reservation.chargerName} de ${reservation.stationName} para " +
                "${TimeUtils.formatDayTime(reservation.startTimeMillis)}. La reserva quedará en tu historial como cancelada.",
            confirmLabel = "Cancelar reserva",
            onConfirm = { toCancel = null; onCancel(reservation) },
            onDismiss = { toCancel = null }
        )
    }
    toFinish?.let { reservation ->
        ConfirmDialog(
            title = "¿Terminaste de cargar?",
            message = "Se liberará ${reservation.chargerName} para el siguiente conductor.",
            confirmLabel = "Terminar carga",
            onConfirm = { toFinish = null; onFinish(reservation) },
            onDismiss = { toFinish = null }
        )
    }
    typingCodeFor?.let { reservation ->
        var code by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { typingCodeFor = null },
            title = { Text("Código del cargador") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Escribe el código impreso debajo del QR de ${reservation.chargerName}.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(value = code, onValueChange = { code = it.trim() }, singleLine = true,
                        label = { Text("Código") })
                }
            },
            confirmButton = {
                TextButton(onClick = { typingCodeFor = null; onCheckIn(reservation, code) }, enabled = code.length >= 8) {
                    Text("Confirmar llegada")
                }
            },
            dismissButton = { TextButton(onClick = { typingCodeFor = null }) { Text("Cancelar") } }
        )
    }
    toDelete?.let { reservation ->
        ConfirmDialog(
            title = "¿Eliminar la reserva?",
            message = "Se borrará del servidor la reserva #${reservation.id} de ${reservation.stationName}. No se puede deshacer.",
            confirmLabel = "Eliminar",
            onConfirm = { toDelete = null; onDelete(reservation) },
            onDismiss = { toDelete = null }
        )
    }
}

@Composable
private fun OfflineBanner(message: String?, onRetry: () -> Unit) {
    OutlinedCard(
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Sin conexión: mostrando tus reservas guardadas", style = MaterialTheme.typography.titleSmall)
            Text(
                (message ?: "") + " Para crear, editar o cancelar necesitas conexión.",
                style = MaterialTheme.typography.bodySmall
            )
            TextButton(onClick = onRetry, contentPadding = PaddingValues(0.dp)) { Text("Reintentar") }
        }
    }
}

@Composable
private fun ReservationCard(
    reservation: Reservation,
    isUpcoming: Boolean,
    isBusy: Boolean,
    canModify: Boolean,
    onEdit: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onScan: () -> Unit,
    onTypeCode: () -> Unit,
    onFinish: () -> Unit
) {
    val charging = reservation.status == ReservationStatus.CHECKED_IN
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(reservation.stationName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${reservation.chargerName} · Reserva #${reservation.id}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ReservationStatusChip(reservation, isUpcoming)
            }
            Text(
                "${TimeUtils.formatDayTime(reservation.startTimeMillis)} – ${TimeUtils.formatTime(reservation.endTimeMillis)}" +
                    " (${reservation.durationMinutes} min)",
                style = MaterialTheme.typography.bodyLarge
            )
            Text("Vehículo: ${reservation.vehiclePlate}", style = MaterialTheme.typography.bodyMedium)
            if (reservation.notes.isNotBlank()) {
                Text("Nota: ${reservation.notes}", style = MaterialTheme.typography.bodySmall)
            }
            // Llegada con QR: solo en reservas activas; el servidor acepta desde 15 min antes.
            val checkInOpensAt = reservation.startTimeMillis - CHECK_IN_EARLY_MILLIS
            if (isUpcoming && reservation.status == ReservationStatus.ACTIVE && System.currentTimeMillis() < checkInOpensAt) {
                Text(
                    "Al llegar confirma con el QR del cargador (desde las ${TimeUtils.formatTime(checkInOpensAt)}). " +
                        "Si no confirmas en 15 min, el cargador se libera.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (isUpcoming && reservation.status == ReservationStatus.ACTIVE) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    Button(onClick = onScan, enabled = canModify) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null)
                        Spacer(Modifier.size(6.dp))
                        Text("Llegué: escanear QR")
                    }
                    TextButton(onClick = onTypeCode, enabled = canModify) { Text("Escribir código") }
                }
            }
            if (charging) {
                Button(onClick = onFinish, enabled = canModify, modifier = Modifier.padding(top = 4.dp)) {
                    Text("Terminar carga")
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("  Enviando al servidor…", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.weight(1f))
                if (isUpcoming && !charging) {
                    TextButton(onClick = onEdit, enabled = canModify) { Text("Editar") }
                    TextButton(onClick = onCancel, enabled = canModify) { Text("Cancelar") }
                }
                if (!charging) TextButton(onClick = onDelete, enabled = canModify) {
                    Text(
                        "Eliminar",
                        color = if (canModify) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ReservationStatusChip(reservation: Reservation, isUpcoming: Boolean) {
    val (label, background, content) = when {
        reservation.status == ReservationStatus.CANCELLED ->
            Triple("Cancelada", StatusOutOfServiceBackground, StatusOutOfServiceContent)
        reservation.status == ReservationStatus.NO_SHOW ->
            Triple("No llegó", StatusOutOfServiceBackground, StatusOutOfServiceContent)
        reservation.status == ReservationStatus.CHECKED_IN ->
            Triple("Cargando", StatusReservedBackground, StatusReservedContent)
        reservation.status == ReservationStatus.COMPLETED || !isUpcoming ->
            Triple("Finalizada", StatusMaintenanceBackground, StatusMaintenanceContent)
        else -> Triple("Activa", StatusAvailableBackground, StatusAvailableContent)
    }
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = content,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

/** Igual que en el servidor (CHECK_IN_EARLY): la llegada se confirma desde 15 min antes. */
private const val CHECK_IN_EARLY_MILLIS = 15 * 60 * 1000L
