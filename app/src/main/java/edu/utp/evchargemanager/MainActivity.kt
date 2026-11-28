package edu.utp.evchargemanager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import edu.utp.evchargemanager.ui.VoltioRoot
import edu.utp.evchargemanager.viewmodel.VoltioViewModelFactory

/**
 * Punto de entrada. Toma el contenedor de dependencias de la Application
 * (Room, Retrofit, repositorios, sesión y sensor) y muestra la raíz de la app.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as VoltioApplication).container
        val factory = VoltioViewModelFactory(container)

        setContent {
            VoltioRoot(factory = factory, lightSensor = container.lightSensor)
        }
    }
}
