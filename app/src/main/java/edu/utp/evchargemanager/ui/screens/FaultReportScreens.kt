package edu.utp.evchargemanager.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import edu.utp.evchargemanager.data.ReservationValidators
import edu.utp.evchargemanager.data.model.Charger
import edu.utp.evchargemanager.data.model.ChargerStatus
import edu.utp.evchargemanager.data.model.FaultReport
import edu.utp.evchargemanager.data.model.Station
import edu.utp.evchargemanager.data.repository.FaultReportInput
import edu.utp.evchargemanager.ui.components.ConfirmDialog
import edu.utp.evchargemanager.ui.components.EmptyState
import edu.utp.evchargemanager.ui.components.FormTextField
import edu.utp.evchargemanager.ui.components.PhotoImage
import edu.utp.evchargemanager.ui.components.SectionTitle
import edu.utp.evchargemanager.util.formatDateTime
import java.io.File

/** Estado del permiso de cámara para mostrar el mensaje adecuado. */
private enum class CameraPermissionState { UNKNOWN, DENIED, PERMANENTLY_DENIED }

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Reporte de falla de un cargador con FOTOGRAFÍA (cámara).
 *
 * Flujo: pedir permiso de cámara → abrir la cámara con un archivo propio (FileProvider) →
 * guardar la ruta en Room junto con el reporte. La foto queda en el almacenamiento interno,
 * así que se puede consultar de nuevo después de reiniciar la app.
 *
 * Robustez: permiso denegado (y denegado para siempre → botón a Ajustes), dispositivo sin
 * cámara, cámara cancelada, foto vacía y salida del formulario sin guardar (se borra la foto).
 */
@Composable
fun FaultReportFormScreen(
    station: Station,
    charger: Charger,
    isSaving: Boolean,
    newPhotoFile: () -> File,
    isValidPhoto: (String?) -> Boolean,
    discardPhoto: (String?) -> Unit,
    onSave: (FaultReportInput) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val hasCamera = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }

    var description by rememberSaveable { mutableStateOf("") }
    var markInMaintenance by rememberSaveable { mutableStateOf(charger.status != ChargerStatus.MAINTENANCE) }
    var photoPath by rememberSaveable { mutableStateOf<String?>(null) }
    /** Archivo entregado a la cámara (se guarda por si Android cierra la app mientras la cámara está abierta). */
    var pendingPath by rememberSaveable { mutableStateOf<String?>(null) }
    var permissionState by rememberSaveable { mutableStateOf(CameraPermissionState.UNKNOWN) }
    var cameraMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var submitted by rememberSaveable { mutableStateOf(false) }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val newPath = pendingPath
        pendingPath = null
        if (success && isValidPhoto(newPath)) {
            discardPhoto(photoPath) // reemplaza la foto anterior ("Repetir foto")
            photoPath = newPath
            cameraMessage = null
        } else {
            discardPhoto(newPath)
            cameraMessage = "No se tomó la foto. Puedes intentarlo de nuevo."
        }
    }

    fun launchCamera() {
        val file = newPhotoFile()
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        pendingPath = file.absolutePath
        try {
            takePicture.launch(uri)
        } catch (e: ActivityNotFoundException) {
            discardPhoto(file.absolutePath)
            pendingPath = null
            cameraMessage = "No se encontró una app de cámara en el dispositivo."
        }
    }

    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            permissionState = CameraPermissionState.UNKNOWN
            launchCamera()
        } else {
            val activity = context.findActivity()
            val canAskAgain = activity?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == true
            permissionState = if (canAskAgain) CameraPermissionState.DENIED else CameraPermissionState.PERMANENTLY_DENIED
        }
    }

    fun onTakePhoto() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) launchCamera() else requestPermission.launch(Manifest.permission.CAMERA)
    }

    fun closeWithoutSaving() {
        discardPhoto(photoPath)
        onClose()
    }
    BackHandler(enabled = !isSaving) { closeWithoutSaving() }

    val descriptionError = ReservationValidators.validateFaultDescription(description)
    val photoError = if (photoPath == null) "Toma una foto de la falla como evidencia" else null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionTitle("Reportar falla")
        Text(
            "${charger.name} · ${station.name}",
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            "Tu reporte con foto ayuda al operador a reparar el cargador y evita que otros conductores lleguen a un punto dañado.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // ---------- Foto ----------
        val currentPhoto = photoPath
        if (currentPhoto != null) {
            PhotoImage(
                path = currentPhoto,
                contentDescription = "Foto de la falla de ${charger.name}",
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(16.dp))
            )
            OutlinedButton(onClick = ::onTakePhoto, enabled = !isSaving, modifier = Modifier.fillMaxWidth()) {
                Text("Repetir foto")
            }
        } else if (hasCamera) {
            Button(onClick = ::onTakePhoto, enabled = !isSaving, modifier = Modifier.fillMaxWidth()) {
                Text("Tomar foto de la falla")
            }
        } else {
            InfoCard("Este dispositivo no tiene cámara, por lo que no es posible adjuntar la foto del reporte.")
        }

        when (permissionState) {
            CameraPermissionState.DENIED -> InfoCard(
                "Voltio necesita la cámara solo para fotografiar la falla. Toca «Tomar foto» para concederla."
            )
            CameraPermissionState.PERMANENTLY_DENIED -> InfoCard(
                text = "El permiso de cámara está bloqueado. Actívalo en Ajustes > Aplicaciones > Voltio > Permisos.",
                actionLabel = "Abrir ajustes",
                onAction = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            )
            CameraPermissionState.UNKNOWN -> Unit
        }
        cameraMessage?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        if (submitted && photoError != null) {
            Text(photoError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        // ---------- Descripción ----------
        FormTextField(
            value = description,
            onValueChange = { description = it.take(300) },
            label = "¿Qué falla tiene el cargador?",
            error = if (submitted) descriptionError else null,
            helper = "Ejemplo: el conector no encaja y la pantalla no enciende (${description.length}/300)",
            singleLine = false
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { markInMaintenance = !markInMaintenance },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = markInMaintenance, onCheckedChange = { markInMaintenance = it })
            Column {
                Text("Marcar como «En mantenimiento»", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Así nadie lo reserva ni lo elige en el planificador hasta que lo reparen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = ::closeWithoutSaving, enabled = !isSaving, modifier = Modifier.weight(1f)) {
                Text("Descartar")
            }
            Button(
                onClick = {
                    submitted = true
                    val path = photoPath
                    if (descriptionError == null && path != null) {
                        onSave(
                            FaultReportInput(
                                stationId = station.id,
                                stationName = station.name,
                                chargerId = charger.id,
                                chargerName = charger.name,
                                description = description,
                                photoPath = path,
                                markInMaintenance = markInMaintenance
                            )
                        )
                    }
                },
                enabled = !isSaving,
                modifier = Modifier.weight(1f)
            ) {
                if (isSaving) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                else Text("Guardar reporte")
            }
        }
    }
}

@Composable
private fun InfoCard(text: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    OutlinedCard(
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction, contentPadding = PaddingValues(0.dp)) { Text(actionLabel) }
            }
        }
    }
}

/** Lista de reportes del usuario activo, con miniatura de la foto. */
@Composable
fun FaultReportsScreen(
    reports: List<FaultReport>,
    onOpen: (Int) -> Unit,
    onExploreStations: () -> Unit
) {
    if (reports.isEmpty()) {
        EmptyState(
            title = "No has reportado fallas",
            message = "Si encuentras un cargador dañado, ábrelo en el detalle de la estación y toca «Reportar falla» para enviar una foto.",
            actionLabel = "Ver estaciones",
            onAction = onExploreStations
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("${reports.size} reportes con foto", style = MaterialTheme.typography.titleMedium) }
        items(reports, key = { it.id }) { report -> FaultReportRow(report = report, onClick = { onOpen(report.id) }) }
    }
}

/** Fila reutilizable de un reporte (se usa en Mis reportes y en el detalle de la estación). */
@Composable
fun FaultReportRow(report: FaultReport, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedCard(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PhotoImage(
                path = report.photoPath,
                contentDescription = "Foto del reporte",
                maxSizePx = 256,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
            Column(modifier = Modifier.weight(1f)) {
                Text("${report.chargerName} · ${report.stationName}", style = MaterialTheme.typography.titleSmall)
                Text(report.description, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                Text(
                    formatDateTime(report.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Detalle de un reporte: foto ampliada recuperada del almacenamiento interno. */
@Composable
fun FaultReportDetailScreen(report: FaultReport?, onDelete: () -> Unit) {
    if (report == null) {
        EmptyState(title = "Reporte no encontrado", message = "Puede que se haya eliminado.")
        return
    }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PhotoImage(
            path = report.photoPath,
            contentDescription = "Foto de la falla de ${report.chargerName}",
            maxSizePx = 2048,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .clip(RoundedCornerShape(16.dp))
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(report.chargerName, style = MaterialTheme.typography.titleLarge)
                Text(report.stationName, style = MaterialTheme.typography.bodyLarge)
            }
            IconButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Filled.Delete, contentDescription = "Eliminar reporte", tint = MaterialTheme.colorScheme.error)
            }
        }
        Text(report.description, style = MaterialTheme.typography.bodyLarge)
        Text(
            "Reportado el ${formatDateTime(report.createdAt)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "¿Eliminar reporte?",
            message = "Se borrarán el reporte y su foto.",
            confirmLabel = "Eliminar",
            onConfirm = { confirmDelete = false; onDelete() },
            onDismiss = { confirmDelete = false }
        )
    }
}
