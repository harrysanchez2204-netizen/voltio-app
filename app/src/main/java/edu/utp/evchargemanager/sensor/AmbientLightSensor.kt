package edu.utp.evchargemanager.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

/**
 * Sensor físico de luz ambiental (Sensor.TYPE_LIGHT), medido en lux.
 *
 * Propósito en Voltio: muchas estaciones están en parqueaderos subterráneos o se usan de
 * noche. Cuando hay poca luz, la app pasa sola a modo noche para no deslumbrar al conductor
 * y ahorrar batería; cuando vuelve la luz, regresa al tema claro.
 *
 * Ciclo de vida: [luxUpdates] registra el listener solo mientras alguien recolecta el Flow
 * y lo libera en awaitClose. La interfaz lo recolecta con collectAsStateWithLifecycle, así
 * que el sensor se apaga al salir de la app (ON_STOP) y se vuelve a encender al regresar.
 */
class AmbientLightSensor(context: Context) {

    private val sensorManager =
        context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager?
    private val lightSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)

    /** false en dispositivos sin sensor de luz: la app usa entonces el tema del sistema. */
    val isAvailable: Boolean = lightSensor != null

    val sensorName: String? = lightSensor?.name

    fun luxUpdates(): Flow<Float> = callbackFlow {
        val manager = sensorManager
        val sensor = lightSensor
        if (manager == null || sensor == null) {
            close()
            return@callbackFlow
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                trySend(event.values.firstOrNull() ?: return)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        awaitClose { manager.unregisterListener(listener) }
    }.conflate()
}

/**
 * Regla para decidir el modo noche a partir de la luz (lógica pura, probada con tests).
 *
 * Usa histéresis: entra a modo noche por debajo de [DARK_BELOW_LUX] y solo vuelve al claro por
 * encima de [LIGHT_ABOVE_LUX]. Así, valores cercanos al umbral (por ejemplo, una sombra) no
 * hacen parpadear la pantalla entre los dos temas.
 */
object AmbientLightPolicy {
    const val DARK_BELOW_LUX = 15f
    const val LIGHT_ABOVE_LUX = 40f

    fun shouldUseDark(currentlyDark: Boolean, lux: Float): Boolean = when {
        lux < DARK_BELOW_LUX -> true
        lux > LIGHT_ABOVE_LUX -> false
        else -> currentlyDark
    }

    fun describe(lux: Float): String = when {
        lux < 1 -> "Oscuridad"
        lux < DARK_BELOW_LUX -> "Muy poca luz (noche o parqueadero)"
        lux < 100 -> "Luz tenue de interior"
        lux < 1000 -> "Interior iluminado"
        lux < 10_000 -> "Exterior nublado"
        else -> "Luz solar directa"
    }
}
