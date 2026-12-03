package edu.utp.evchargemanager.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.utp.evchargemanager.data.model.Reservation
import edu.utp.evchargemanager.data.model.Station
import edu.utp.evchargemanager.ui.components.QuickActionTile
import edu.utp.evchargemanager.ui.components.StationCard
import edu.utp.evchargemanager.ui.components.VoltioLogo
import edu.utp.evchargemanager.ui.components.enterAnimation
import edu.utp.evchargemanager.ui.theme.BrandRingGradient
import edu.utp.evchargemanager.util.TimeUtils

/**
 * Pantalla de inicio. Jerarquía de una app comercial: primero lo único que importa ahora
 * (tu próxima carga o reservar una), después el estado de la red, los accesos rápidos y
 * las estaciones con más cargadores disponibles.
 */
@Composable
fun HomeScreen(
    stations: List<Station>,
    favoriteIds: List<Int>,
    onStationClick: (Int) -> Unit,
    onToggleFavorite: (Int) -> Unit,
    onGoToStations: () -> Unit,
    onGoToPlanner: () -> Unit,
    onGoToFavorites: () -> Unit,
    onAddStation: () -> Unit,
    onGoToHistory: () -> Unit,
    historyCount: Int,
    userFirstName: String,
    nextReservation: Reservation?,
    onGoToReservations: () -> Unit,
    onNewReservation: () -> Unit
) {
    // Cifras del resumen, calculadas a partir de los datos (no escritas a mano).
    val totalChargers = stations.sumOf { it.totalChargers }
    val availableChargers = stations.sumOf { it.availableCount }
    val fastStations = stations.count { station -> station.chargers.any { it.isFastCharger } }
    val mostAvailable = stations.filter { it.availableCount > 0 }.sortedByDescending { it.availableCount }.take(3)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Saludo
        Column(modifier = Modifier.enterAnimation(0)) {
            Text(
                text = "Hola, $userFirstName",
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                text = "Carga sin sorpresas.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        HeroCard(
            nextReservation = nextReservation,
            onGoToReservations = onGoToReservations,
            onNewReservation = onNewReservation,
            modifier = Modifier.enterAnimation(1)
        )

        NetworkSummary(
            stations = stations.size,
            available = availableChargers,
            total = totalChargers,
            fast = fastStations,
            modifier = Modifier.enterAnimation(2)
        )

        // Accesos rápidos en cuadrícula 2 × 2 (antes: seis tarjetas apiladas)
        Column(
            modifier = Modifier.enterAnimation(3),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuickActionTile(
                    title = "Estaciones",
                    subtitle = "Buscar y filtrar",
                    icon = Icons.Filled.Search,
                    onClick = onGoToStations,
                    modifier = Modifier.weight(1f)
                )
                QuickActionTile(
                    title = "Planificar",
                    subtitle = "Tiempo y costo",
                    icon = Icons.Filled.Build,
                    onClick = onGoToPlanner,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuickActionTile(
                    title = "Favoritas",
                    subtitle = if (favoriteIds.size == 1) "1 guardada" else "${favoriteIds.size} guardadas",
                    icon = Icons.Filled.Favorite,
                    onClick = onGoToFavorites,
                    modifier = Modifier.weight(1f)
                )
                QuickActionTile(
                    title = "Historial",
                    subtitle = if (historyCount == 1) "1 carga" else "$historyCount cargas",
                    icon = Icons.Filled.DateRange,
                    onClick = onGoToHistory,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (mostAvailable.isNotEmpty()) {
            Column(
                modifier = Modifier.enterAnimation(4),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Con cargadores disponibles",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onGoToStations) { Text("Ver todas") }
                }
                mostAvailable.forEach { station ->
                    StationCard(
                        station = station,
                        isFavorite = station.id in favoriteIds,
                        onClick = { onStationClick(station.id) },
                        onToggleFavorite = { onToggleFavorite(station.id) }
                    )
                }
            }
        }

        // Puerta de entrada para dueños de cargadores (función que antes era una tarjeta más).
        Card(
            onClick = onAddStation,
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    "¿Tienes cargadores?",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Text(
                    "Registra tu estación para que los conductores la encuentren.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

/** Tarjeta principal con el degradado del logo: tu próxima carga, o la invitación a reservar. */
@Composable
private fun HeroCard(
    nextReservation: Reservation?,
    onGoToReservations: () -> Unit,
    onNewReservation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(BrandRingGradient)
    ) {
        // Marca de agua del logo: refuerza la identidad sin competir con el contenido.
        VoltioLogo(
            logoSize = 170.dp,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .offset(x = 50.dp)
                .alpha(0.16f)
        )
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (nextReservation != null) {
                Text("TU PRÓXIMA CARGA", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
                Text(
                    nextReservation.stationName,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 56.dp)
                )
                Text(
                    "${nextReservation.chargerName} · ${TimeUtils.formatDayTime(nextReservation.startTimeMillis)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.92f)
                )
                Row(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        TimeUtils.formatCountdown(nextReservation.startTimeMillis - System.currentTimeMillis()),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.2f))
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                    HeroButton("Ver reserva", onGoToReservations)
                }
            } else {
                Text("RESERVA TU TURNO", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
                Text(
                    "¿Dónde cargas hoy?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White
                )
                Text(
                    "Asegura tu cargador antes de salir y llega sin filas.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.padding(end = 56.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                HeroButton("Reservar un cargador", onNewReservation)
            }
        }
    }
}

@Composable
private fun HeroButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.White,
            contentColor = Color(0xFF00513F)
        )
    ) { Text(text) }
}

/** Estado de la red en una sola tarjeta con tres cifras separadas por líneas finas. */
@Composable
private fun NetworkSummary(stations: Int, available: Int, total: Int, fast: Int, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SummaryValue("$stations", "Estaciones", Modifier.weight(1f))
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SummaryValue("$available/$total", "Disponibles", Modifier.weight(1f), highlight = true)
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SummaryValue("$fast", "Carga rápida", Modifier.weight(1f))
        }
    }
}

@Composable
private fun SummaryValue(value: String, label: String, modifier: Modifier = Modifier, highlight: Boolean = false) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
