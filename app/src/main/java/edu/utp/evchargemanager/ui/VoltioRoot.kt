package edu.utp.evchargemanager.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.graphics.graphicsLayer
import edu.utp.evchargemanager.ui.components.enterAnimation
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.utp.evchargemanager.data.model.ThemeMode
import edu.utp.evchargemanager.sensor.AmbientLightPolicy
import edu.utp.evchargemanager.sensor.AmbientLightSensor
import edu.utp.evchargemanager.ui.components.VoltioLogo
import edu.utp.evchargemanager.ui.screens.LoginScreen
import edu.utp.evchargemanager.ui.theme.EvChargeManagerTheme
import edu.utp.evchargemanager.viewmodel.AuthViewModel
import edu.utp.evchargemanager.viewmodel.VoltioViewModelFactory
import kotlinx.coroutines.flow.emptyFlow

/** Lectura del sensor de luz compartida con la pantalla Cuenta (lux actual y modo noche decidido). */
data class AmbientLightState(
    val isAvailable: Boolean,
    val isActive: Boolean,
    val lux: Float?,
    val nightModeBySensor: Boolean
)

/**
 * Raíz de la app: decide el tema (sensor de luz) y muestra el login o la app según la sesión.
 *
 * El sensor solo se escucha cuando el usuario tiene el tema en "Automático". La lectura se
 * recolecta con collectAsStateWithLifecycle: al salir de la app el sensor se apaga y al volver
 * se enciende de nuevo (no gasta batería en segundo plano).
 */
@Composable
fun VoltioRoot(factory: VoltioViewModelFactory, lightSensor: AmbientLightSensor) {
    val authViewModel: AuthViewModel = viewModel(factory = factory)
    val user by authViewModel.currentUser.collectAsStateWithLifecycle()
    val isRestoring by authViewModel.isRestoring.collectAsStateWithLifecycle()

    val systemDark = isSystemInDarkTheme()
    val themeMode = user?.themeMode ?: ThemeMode.AUTO
    val useSensor = themeMode == ThemeMode.AUTO && lightSensor.isAvailable

    val luxFlow = remember(useSensor) { if (useSensor) lightSensor.luxUpdates() else emptyFlow() }
    val lux by luxFlow.collectAsStateWithLifecycle(initialValue = null)

    // Histéresis: se recuerda el último modo para no parpadear cerca del umbral.
    var nightBySensor by remember { mutableStateOf(systemDark) }
    LaunchedEffect(lux) {
        lux?.let { nightBySensor = AmbientLightPolicy.shouldUseDark(nightBySensor, it) }
    }

    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.AUTO -> if (useSensor && lux != null) nightBySensor else systemDark
    }
    val lightState = AmbientLightState(
        isAvailable = lightSensor.isAvailable,
        isActive = useSensor,
        lux = lux,
        nightModeBySensor = useSensor && lux != null && nightBySensor
    )

    EvChargeManagerTheme(darkTheme = darkTheme) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val currentUser = user
            when {
                isRestoring -> SplashScreen()
                currentUser == null -> LoginScreen(viewModel = authViewModel)
                // key: al cambiar de usuario se reconstruye la navegación desde cero.
                else -> androidx.compose.runtime.key(currentUser.id) {
                    EvChargeManagerApp(
                        factory = factory,
                        authViewModel = authViewModel,
                        user = currentUser,
                        lightState = lightState,
                        sensorName = lightSensor.sensorName
                    )
                }
            }
        }
    }
}

@Composable
private fun SplashScreen() {
    // El logo entra con un leve "pulso" de energía: escala de 0,85 a 1 y aparece.
    val scale = remember { Animatable(0.85f) }
    LaunchedEffect(Unit) {
        scale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow))
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        VoltioLogo(
            logoSize = 132.dp,
            modifier = Modifier.graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                alpha = ((scale.value - 0.85f) / 0.15f).coerceIn(0f, 1f)
            }
        )
        Text(
            "Voltio",
            style = MaterialTheme.typography.displaySmall,
            modifier = Modifier.padding(top = 20.dp).enterAnimation(2)
        )
        Text(
            "Carga sin sorpresas",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.enterAnimation(3)
        )
        LinearProgressIndicator(
            modifier = Modifier.padding(top = 32.dp).width(120.dp),
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
    }
}
