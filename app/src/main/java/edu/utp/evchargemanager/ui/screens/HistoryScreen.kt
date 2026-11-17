package edu.utp.evchargemanager.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import edu.utp.evchargemanager.data.model.ChargeSession
import edu.utp.evchargemanager.data.model.HistoryStats
import edu.utp.evchargemanager.ui.components.ConfirmDialog
import edu.utp.evchargemanager.ui.components.EmptyState
import edu.utp.evchargemanager.ui.components.SectionTitle
import edu.utp.evchargemanager.ui.components.SummaryTile
import edu.utp.evchargemanager.util.formatCop
import edu.utp.evchargemanager.util.formatDateTime
import edu.utp.evchargemanager.util.formatDuration
import edu.utp.evchargemanager.util.formatEnergy
import edu.utp.evchargemanager.viewmodel.HistoryStationOption

/**
 * Historial de cargas (funcionalidad complementaria): lista de planificaciones guardadas en
 * Room, filtro por estación, estadísticas (cantidad, energía y gasto) y eliminación.
 */
@Composable
fun HistoryScreen(
    sessions: List<ChargeSession>,
    stats: HistoryStats,
    stationOptions: List<HistoryStationOption>,
    selectedStationId: Int?,
    onStationFilterChange: (Int?) -> Unit,
    onDeleteSession: (Int) -> Unit,
    onClearHistory: () -> Unit,
    onGoToPlanner: () -> Unit
) {
    var confirmClear by rememberSaveable { mutableStateOf(false) }

    if (stationOptions.isEmpty()) {
        EmptyState(
            title = "Tu historial está vacío",
            message = "Planifica una carga y toca «Guardar en historial» para llevar el registro " +
                "de tu energía y tu gasto.",
            actionLabel = "Planificar una carga",
            onAction = onGoToPlanner
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SectionTitle("Resumen") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SummaryTile(
                    value = stats.sessionCount.toString(),
                    label = "Cargas",
                    modifier = Modifier.weight(1f)
                )
                SummaryTile(
                    value = formatEnergy(stats.totalEnergyKwh),
                    label = "Energía total",
                    modifier = Modifier.weight(1f)
                )
                SummaryTile(
                    value = formatCop(stats.totalCostCop),
                    label = "Gasto total",
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Text(
                text = "Costo promedio: ${formatCop(stats.averageCostPerKwh)} por kWh",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedStationId == null,
                        onClick = { onStationFilterChange(null) },
                        label = { Text("Todas") }
                    )
                }
                items(stationOptions, key = { it.id }) { option ->
                    FilterChip(
                        selected = selectedStationId == option.id,
                        onClick = {
                            onStationFilterChange(if (selectedStationId == option.id) null else option.id)
                        },
                        label = { Text(option.name) }
                    )
                }
            }
        }

        items(sessions, key = { it.id }) { session ->
            SessionCard(session = session, onDelete = { onDeleteSession(session.id) })
        }

        item {
            OutlinedButton(
                onClick = { confirmClear = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Vaciar historial", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (confirmClear) {
        ConfirmDialog(
            title = "¿Vaciar historial?",
            message = "Se eliminarán todas las cargas guardadas. Esta acción no se puede deshacer.",
            confirmLabel = "Vaciar",
            onConfirm = {
                confirmClear = false
                onClearHistory()
            },
            onDismiss = { confirmClear = false }
        )
    }
}

/** Tarjeta de una carga guardada. */
@Composable
private fun SessionCard(session: ChargeSession, onDelete: () -> Unit) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = session.stationName, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${session.chargerName} · ${session.connector.label}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatDateTime(session.createdAt),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Batería ${formatEnergy(session.batteryKwh)}: " +
                        "${session.startPercent} % → ${session.targetPercent} %",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 6.dp)
                )
                Text(
                    text = "${formatEnergy(session.energyKwh)} · ${formatDuration(session.durationMinutes)}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = formatCop(session.costCop),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "Eliminar registro de ${session.stationName}",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
