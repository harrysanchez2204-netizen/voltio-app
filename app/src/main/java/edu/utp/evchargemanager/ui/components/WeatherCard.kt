package edu.utp.evchargemanager.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import edu.utp.evchargemanager.data.ChargeCalculator
import edu.utp.evchargemanager.data.model.StationWeather
import edu.utp.evchargemanager.viewmodel.WeatherUiState
import java.util.Locale
import kotlin.math.roundToInt

/** Consejo de negocio según el clima: impacto en la carga y si conviene un cargador techado. */
fun StationWeather.chargingAdvice(): String {
    val extra = ChargeCalculator.temperatureAdjustmentPercent(temperatureC)
    val tempAdvice = if (extra == 0) {
        "Temperatura ideal para cargar: el tiempo estimado no cambia."
    } else if (temperatureC < 15) {
        "Hace frío: la batería carga más lento (≈ +$extra % de tiempo)."
    } else {
        "Hace calor: la batería limita la potencia (≈ +$extra % de tiempo)."
    }
    return if (isRaining) "$tempAdvice Está lloviendo: prefiere un punto techado y seca el conector." else tempAdvice
}

/**
 * Tarjeta de clima actual en la ciudad de la estación (segunda API: Open-Meteo).
 * Maneja los cuatro estados: carga, datos, ausencia de datos y error con reintento.
 */
@Composable
fun WeatherCard(
    city: String,
    state: WeatherUiState?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("Clima ahora en $city", style = MaterialTheme.typography.titleMedium)
            when (state) {
                null, WeatherUiState.Loading -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("Consultando el clima…", style = MaterialTheme.typography.bodyMedium)
                }

                is WeatherUiState.Success -> WeatherDetails(state.weather)

                is WeatherUiState.NoData -> Text(state.message, style = MaterialTheme.typography.bodyMedium)

                is WeatherUiState.Error -> {
                    Text(state.message, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = onRetry, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                        Text("Reintentar")
                    }
                }
            }
            Text(
                text = "Fuente: Open-Meteo (API externa)",
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@Composable
private fun WeatherDetails(weather: StationWeather) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "${weather.temperatureC.roundToInt()} °C",
            style = MaterialTheme.typography.headlineMedium
        )
        Column {
            Text(weather.description, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = "Sensación ${weather.apparentTemperatureC.roundToInt()} °C · Humedad ${weather.humidityPercent} % · " +
                    "Viento ${String.format(Locale.US, "%.0f", weather.windKmh)} km/h",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
    Text(weather.chargingAdvice(), style = MaterialTheme.typography.bodyMedium)
}
