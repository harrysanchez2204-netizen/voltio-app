package edu.utp.evchargemanager.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import edu.utp.evchargemanager.data.remote.NetworkModule
import edu.utp.evchargemanager.data.remote.ReportRequestDto
import edu.utp.evchargemanager.data.remote.VoltioApiService
import kotlinx.coroutines.CancellationException
import java.io.ByteArrayOutputStream
import edu.utp.evchargemanager.data.local.FaultReportDao
import edu.utp.evchargemanager.data.local.FaultReportEntity
import edu.utp.evchargemanager.data.local.StationDao
import edu.utp.evchargemanager.data.local.toModel
import edu.utp.evchargemanager.data.model.ChargerStatus
import edu.utp.evchargemanager.data.model.FaultReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Archivos de las fotos de reportes. Se guardan en el almacenamiento INTERNO de la app
 * (filesDir/fault_photos): persisten al reiniciar, no requieren permisos de almacenamiento
 * y se comparten con la app de cámara mediante un FileProvider.
 */
class PhotoStorage(context: Context) {
    private val dir = File(context.applicationContext.filesDir, DIRECTORY)

    /** Crea un archivo vacío donde la cámara escribirá la foto. */
    fun newPhotoFile(): File {
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "falla_${UUID.randomUUID()}.jpg")
    }

    /**
     * Foto reducida (lado mayor de 1280 px, JPEG) en Base64 para enviarla al servidor.
     * Baja la calidad hasta quedar por debajo de 1,5 MB. null si no se pudo leer.
     */
    suspend fun compressedBase64(path: String): String? = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0) return@withContext null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1280) sample *= 2
        val bitmap = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return@withContext null
        var quality = 85
        var bytes: ByteArray
        do {
            bytes = ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                out.toByteArray()
            }
            quality -= 15
        } while (bytes.size > MAX_UPLOAD_BYTES && quality >= 25)
        bitmap.recycle()
        Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun isValidPhoto(path: String): Boolean = File(path).let { it.exists() && it.length() > 0 }

    suspend fun delete(path: String?) = withContext(Dispatchers.IO) {
        if (!path.isNullOrBlank()) File(path).takeIf { it.parentFile == dir }?.delete()
    }

    companion object {
        const val DIRECTORY = "fault_photos"
        private const val MAX_UPLOAD_BYTES = 1_500_000
    }
}

/** Datos que el formulario envía para crear un reporte. */
data class FaultReportInput(
    val stationId: Int,
    val stationName: String,
    val chargerId: Int,
    val chargerName: String,
    val description: String,
    val photoPath: String,
    val markInMaintenance: Boolean
)

/**
 * Repositorio de reportes de fallas con foto. Cada usuario ve sus reportes en el teléfono y,
 * si hay sesión en el servidor, el reporte también se envía para que lo vean los demás
 * conductores y el operador de la estación.
 */
class FaultReportRepository(
    private val dao: FaultReportDao,
    private val stationDao: StationDao,
    private val photos: PhotoStorage,
    private val api: VoltioApiService
) {
    fun reportsFor(userId: Int): Flow<List<FaultReport>> =
        dao.observeByUser(userId).map { rows -> rows.map { it.toModel() } }

    /** Guarda el reporte. Devuelve true si además quedó compartido en el servidor. */
    suspend fun create(userId: Int, input: FaultReportInput): Boolean {
        dao.insert(
            FaultReportEntity(
                userId = userId,
                stationId = input.stationId,
                chargerId = input.chargerId,
                stationName = input.stationName,
                chargerName = input.chargerName,
                description = input.description.trim(),
                photoPath = input.photoPath,
                createdAt = System.currentTimeMillis()
            )
        )
        // El reporte puede poner el cargador "En mantenimiento" para que nadie lo reserve.
        if (input.markInMaintenance) {
            stationDao.updateChargerStatus(input.chargerId, ChargerStatus.MAINTENANCE.name)
        }
        // Las estaciones creadas solo en el teléfono no existen en el servidor.
        if (NetworkModule.authToken == null || input.stationId >= StationRepository.LOCAL_ID_START) return false
        return try {
            val photo = photos.compressedBase64(input.photoPath)
            api.createReport(ReportRequestDto(input.chargerId, input.description.trim(), photo))
            stationDao.incrementOpenReports(input.chargerId)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    /** Elimina el reporte y su archivo de foto. */
    suspend fun delete(userId: Int, reportId: Int) {
        val report = dao.findById(userId, reportId) ?: return
        dao.delete(userId, reportId)
        photos.delete(report.photoPath)
    }
}
