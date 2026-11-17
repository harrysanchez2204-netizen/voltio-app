package edu.utp.evchargemanager.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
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
import androidx.compose.ui.unit.dp
import edu.utp.evchargemanager.data.model.Charger
import edu.utp.evchargemanager.data.model.ChargerStatus
import edu.utp.evchargemanager.data.model.Station
import edu.utp.evchargemanager.ui.components.AvailabilityBadge
import edu.utp.evchargemanager.ui.components.ChargerRow
import edu.utp.evchargemanager.ui.components.ConfirmDialog
import edu.utp.evchargemanager.ui.components.EmptyState
import edu.utp.evchargemanager.ui.components.FavoriteButton
import edu.utp.evchargemanager.ui.components.SectionTitle
import edu.utp.evchargemanager.ui.components.StationImage
import edu.utp.evchargemanager.ui.components.StatusChip

/**
 * Detalle de una estación: datos generales y gestión de sus cargadores.
 * Desde aquí se edita o elimina la estación y se agregan, editan, eliminan o cambian de
 * estado sus cargadores. Todo se guarda en Room.
 */
@Composable
fun StationDetailScreen(
    station: Station?,
    onToggleFavorite: () -> Unit,
    onPlanCharge: () -> Unit,
    onEditStation: () -> Unit,
    onDeleteStation: () -> Unit,
    onAddCharger: () -> Unit,
    onEditCharger: (Int) -> Unit,
    onDeleteCharger: (Charger) -> Unit,
    onChangeChargerStatus: (Charger, ChargerStatus) -> Unit
) {
    // Si la ruta trae un id que no existe (o la estación se eliminó), se muestra un mensaje.
    if (station == null) {
        EmptyState(
            title = "Estación no encontrada",
            message = "Vuelve al listado y selecciona otra estación."
        )
        return
    }

    var confirmDeleteStation by rememberSaveable { mutableStateOf(false) }
    var chargerToDelete by remember { mutableStateOf<Charger?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                StationImage(station = station, modifier = Modifier.fillMaxWidth())
                Column(modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 8.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = station.name,
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Text(
                                text = station.city,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FavoriteButton(
                            isFavorite = station.isFavorite,
                            stationName = station.name,
                            onToggle = onToggleFavorite
                        )
                    }
                    InfoLine(label = "Dirección", value = station.address)
                    InfoLine(label = "Horario", value = station.openingHours)
                    AvailabilityBadge(
                        availableCount = station.availableCount,
                        totalCount = station.totalChargers,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, end = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = onEditStation, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Edit, contentDescription = null)
                            Spacer(Modifier.padding(start = 4.dp))
                            Text("Editar")
                        }
                        OutlinedButton(
                            onClick = { confirmDeleteStation = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.padding(start = 4.dp))
                            Text("Eliminar", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Puntos de carga (${station.totalChargers})", Modifier.weight(1f))
                TextButton(onClick = onAddCharger) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text("Agregar")
                }
            }
        }

        if (station.chargers.isEmpty()) {
            item {
                Text(
                    text = "Esta estación aún no tiene cargadores. Toca «Agregar» para registrar el primero.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Un ChargerRow por cada cargador guardado en Room, con sus acciones de gestión.
        items(station.chargers, key = { it.id }) { charger ->
            ChargerRow(charger = charger) {
                StatusMenu(
                    current = charger.status,
                    onSelect = { onChangeChargerStatus(charger, it) }
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { onEditCharger(charger.id) }) {
                    Icon(Icons.Filled.Edit, contentDescription = "Editar ${charger.name}")
                }
                IconButton(onClick = { chargerToDelete = charger }) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Eliminar ${charger.name}",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onPlanCharge,
                    enabled = station.availableCount > 0,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Planificar carga aquí")
                }
                if (station.availableCount == 0) {
                    Text(
                        text = "No hay cargadores disponibles en este momento.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    }

    if (confirmDeleteStation) {
        ConfirmDialog(
            title = "¿Eliminar estación?",
            message = "Se eliminará «${station.name}» y sus ${station.totalChargers} cargadores. " +
                "Esta acción no se puede deshacer.",
            confirmLabel = "Eliminar",
            onConfirm = {
                confirmDeleteStation = false
                onDeleteStation()
            },
            onDismiss = { confirmDeleteStation = false }
        )
    }

    chargerToDelete?.let { charger ->
        ConfirmDialog(
            title = "¿Eliminar cargador?",
            message = "Se eliminará «${charger.name}» de ${station.name}.",
            confirmLabel = "Eliminar",
            onConfirm = {
                chargerToDelete = null
                onDeleteCharger(charger)
            },
            onDismiss = { chargerToDelete = null }
        )
    }
}

/** Botón "Cambiar estado" con un menú desplegable de los estados posibles del cargador. */
@Composable
private fun StatusMenu(current: ChargerStatus, onSelect: (ChargerStatus) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }) {
            Icon(Icons.Filled.Refresh, contentDescription = null)
            Text("Cambiar estado", modifier = Modifier.padding(start = 4.dp))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ChargerStatus.entries.forEach { status ->
                DropdownMenuItem(
                    text = { StatusChip(status = status) },
                    enabled = status != current,
                    onClick = {
                        expanded = false
                        onSelect(status)
                    }
                )
            }
        }
    }
}

/** Línea "Etiqueta: valor" de la ficha de la estación. */
@Composable
private fun InfoLine(label: String, value: String) {
    Column(modifier = Modifier.padding(top = 12.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(text = value, style = MaterialTheme.typography.bodyLarge)
    }
}
