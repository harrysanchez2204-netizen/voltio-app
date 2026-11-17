package edu.utp.evchargemanager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import edu.utp.evchargemanager.data.local.VoltioDatabase
import edu.utp.evchargemanager.data.repository.ChargeHistoryRepository
import edu.utp.evchargemanager.data.repository.StationRepository
import edu.utp.evchargemanager.ui.EvChargeManagerApp
import edu.utp.evchargemanager.ui.theme.EvChargeManagerTheme
import edu.utp.evchargemanager.viewmodel.VoltioViewModelFactory

/**
 * Punto de entrada. Construye las dependencias (Room → Repository → ViewModelFactory)
 * y muestra la raíz de la aplicación con el tema de Voltio.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Configuración de Room
        val database = VoltioDatabase.getDatabase(applicationContext)
        val stationRepository = StationRepository(database.stationDao())
        val historyRepository = ChargeHistoryRepository(database.chargeSessionDao())
        val factory = VoltioViewModelFactory(stationRepository, historyRepository)

        setContent {
            EvChargeManagerTheme {
                EvChargeManagerApp(factory = factory)
            }
        }
    }
}
