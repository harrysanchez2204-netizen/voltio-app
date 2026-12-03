package edu.utp.evchargemanager.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import edu.utp.evchargemanager.MainActivity
import edu.utp.evchargemanager.R
import edu.utp.evchargemanager.data.model.Reservation
import edu.utp.evchargemanager.data.model.ReservationStatus
import java.util.concurrent.TimeUnit

/** Programa recordatorios de reservas. Interfaz para poder probar el repositorio sin Android. */
fun interface ReservationReminders {
    /** Deja programado un aviso por cada reserva activa futura y quita los de las demás. */
    fun sync(reservations: List<Reservation>)
}

/**
 * Recordatorio local 30 minutos antes de cada reserva activa (WorkManager: sobrevive a que se
 * cierre la app y a reinicios del teléfono). No usa servidor de notificaciones push.
 */
class WorkManagerReminders(context: Context) : ReservationReminders {
    private val appContext = context.applicationContext

    override fun sync(reservations: List<Reservation>) {
        val workManager = WorkManager.getInstance(appContext)
        val now = System.currentTimeMillis()
        reservations.forEach { reservation ->
            val name = workName(reservation.id)
            val remindAt = reservation.startTimeMillis - LEAD_MILLIS
            if (reservation.status == ReservationStatus.ACTIVE && reservation.startTimeMillis > now) {
                val request = OneTimeWorkRequestBuilder<ReminderWorker>()
                    .setInitialDelay((remindAt - now).coerceAtLeast(0), TimeUnit.MILLISECONDS)
                    .setInputData(
                        workDataOf(
                            KEY_ID to reservation.id,
                            KEY_STATION to reservation.stationName,
                            KEY_CHARGER to reservation.chargerName,
                            KEY_START to reservation.startTimeMillis
                        )
                    )
                    .build()
                // REPLACE: si se editó la hora, el aviso se reprograma.
                workManager.enqueueUniqueWork(name, ExistingWorkPolicy.REPLACE, request)
            } else {
                workManager.cancelUniqueWork(name)
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "reservation_reminders"
        private const val LEAD_MILLIS = 30 * 60 * 1000L
        internal const val KEY_ID = "id"
        internal const val KEY_STATION = "station"
        internal const val KEY_CHARGER = "charger"
        internal const val KEY_START = "start"

        private fun workName(id: Int) = "reservation-reminder-$id"

        /** Canal de notificaciones (Android 8+). Se crea al iniciar la app. */
        fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val channel = NotificationChannel(CHANNEL_ID, "Recordatorios de reservas", NotificationManager.IMPORTANCE_HIGH)
                .apply { description = "Aviso 30 minutos antes de tu reserva de carga" }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return Result.success()

        val id = inputData.getInt(WorkManagerReminders.KEY_ID, 0)
        val station = inputData.getString(WorkManagerReminders.KEY_STATION).orEmpty()
        val charger = inputData.getString(WorkManagerReminders.KEY_CHARGER).orEmpty()
        val start = inputData.getLong(WorkManagerReminders.KEY_START, 0L)
        val open = PendingIntent.getActivity(
            applicationContext, id,
            Intent(applicationContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(applicationContext, WorkManagerReminders.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_monochrome)
            .setContentTitle("Tu reserva es a las ${TimeUtils.formatTime(start)}")
            .setContentText("$station · $charger. Al llegar, escanea el QR del cargador.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "$station · $charger. Al llegar, escanea el QR del cargador para confirmar. " +
                        "Si no confirmas en los primeros 15 minutos, el cargador se libera."
                )
            )
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        try {
            NotificationManagerCompat.from(applicationContext).notify(id, notification)
        } catch (_: SecurityException) {
            // El usuario retiró el permiso entre la verificación y el aviso.
        }
        return Result.success()
    }
}
