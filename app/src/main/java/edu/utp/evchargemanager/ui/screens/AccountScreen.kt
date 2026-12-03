package edu.utp.evchargemanager.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.material.icons.filled.Home
import edu.utp.evchargemanager.data.remote.NetworkModule
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import edu.utp.evchargemanager.data.model.ThemeMode
import edu.utp.evchargemanager.data.model.User
import edu.utp.evchargemanager.sensor.AmbientLightPolicy
import edu.utp.evchargemanager.ui.AmbientLightState
import edu.utp.evchargemanager.ui.components.VoltioLogo
import edu.utp.evchargemanager.ui.components.ConfirmDialog
import edu.utp.evchargemanager.ui.components.QuickActionCard
import edu.utp.evchargemanager.ui.components.SectionTitle
import java.util.Locale
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Cuenta del usuario activo: sus datos personales (favoritas, historial, reportes),
 * la preferencia de tema con la lectura en vivo del sensor de luz y el cierre de sesión.
 */
@Composable
fun AccountScreen(
    user: User,
    lightState: AmbientLightState,
    sensorName: String?,
    favoritesCount: Int,
    historyCount: Int,
    reportsCount: Int,
    onThemeModeChange: (ThemeMode) -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenReports: () -> Unit,
    onLogout: () -> Unit
) {
    var confirmLogout by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            VoltioLogo(logoSize = 56.dp)
            Column {
                Text(user.fullName, style = MaterialTheme.typography.headlineSmall)
                Text(
                    "@${user.username} · ${user.role.label}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (!user.isOnline) {
            OutlinedCard(
                colors = CardDefaults.outlinedCardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                )
            ) {
                Text(
                    "Modo sin conexión: entraste con los datos guardados en el teléfono. Para reservar o " +
                        "compartir reportes, cierra sesión y vuelve a entrar con internet.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }

        if (user.isOperator) {
            val uriHandler = LocalUriHandler.current
            SectionTitle("Mis estaciones")
            QuickActionCard(
                "Panel del operador",
                "Reservas, ocupación, ingresos estimados, fallas y QR de tus cargadores (se abre en el navegador)",
                Icons.Filled.Home,
                onClick = { uriHandler.openUri(NetworkModule.operatorPanelUrl) }
            )
        }

        SectionTitle("Mis datos")
        QuickActionCard("Mis favoritas", "$favoritesCount estaciones guardadas", Icons.Filled.Favorite, onOpenFavorites)
        QuickActionCard("Historial de cargas", "$historyCount cargas guardadas", Icons.Filled.DateRange, onOpenHistory)
        QuickActionCard("Mis reportes de fallas", "$reportsCount reportes con foto", Icons.Filled.Warning, onOpenReports)

        SectionTitle("Modo noche automático")
        SensorCard(lightState, sensorName)
        ThemeMode.entries.forEach { mode ->
            val enabled = mode != ThemeMode.AUTO || lightState.isAvailable
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = user.themeMode == mode,
                        enabled = enabled,
                        role = Role.RadioButton,
                        onClick = { onThemeModeChange(mode) }
                    )
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = user.themeMode == mode, onClick = null, enabled = enabled)
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(mode.label, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        if (mode == ThemeMode.AUTO && !lightState.isAvailable) "No disponible: este dispositivo no tiene sensor de luz"
                        else mode.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Text(
            "La preferencia se guarda para tu usuario.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        SectionTitle("Servidor")
        Text(
            "API de reservas: ${NetworkModule.apiBaseUrl}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedButton(onClick = { confirmLogout = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text("Cerrar sesión", color = MaterialTheme.colorScheme.error)
        }
    }

    if (confirmLogout) {
        ConfirmDialog(
            title = "¿Cerrar sesión?",
            message = "Tus datos quedan guardados en este teléfono y volverán a aparecer cuando inicies sesión de nuevo.",
            confirmLabel = "Cerrar sesión",
            onConfirm = { confirmLogout = false; onLogout() },
            onDismiss = { confirmLogout = false }
        )
    }
}

/** Lectura en vivo del sensor de luz y la decisión que toma la app. */
@Composable
private fun SensorCard(state: AmbientLightState, sensorName: String?) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "En parqueaderos subterráneos o de noche, Voltio cambia sola a modo oscuro para no deslumbrarte mientras conduces.",
                style = MaterialTheme.typography.bodyMedium
            )
            when {
                !state.isAvailable -> Text(
                    "Sensor de luz no disponible en este dispositivo. Se usa el tema del sistema.",
                    style = MaterialTheme.typography.bodyMedium
                )
                !state.isActive -> Text(
                    "Sensor en pausa: elige «Automático» para activarlo.",
                    style = MaterialTheme.typography.bodyMedium
                )
                state.lux == null -> Text("Esperando la primera lectura del sensor…", style = MaterialTheme.typography.bodyMedium)
                else -> {
                    val lux = state.lux
                    Text(
                        "Luz ambiente: ${String.format(Locale.US, "%.0f", lux)} lux · ${AmbientLightPolicy.describe(lux)}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    // Barra logarítmica: de 0 a ~10.000 lux.
                    LinearProgressIndicator(
                        progress = { (ln(1f + lux) / ln(10_001f)).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        if (state.nightModeBySensor) "Modo noche ACTIVO (menos de ${AmbientLightPolicy.DARK_BELOW_LUX.roundToInt()} lux)"
                        else "Modo claro (vuelve al modo noche con menos de ${AmbientLightPolicy.DARK_BELOW_LUX.roundToInt()} lux)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            sensorName?.let {
                Text("Sensor: $it", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
