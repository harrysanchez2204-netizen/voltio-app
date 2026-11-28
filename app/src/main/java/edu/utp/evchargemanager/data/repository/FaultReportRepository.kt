package edu.utp.evchargemanager.data.repository

import android.content.Context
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

    fun isValidPhoto(path: String): Boolean = File(path).let { it.exists() && it.length() > 0 }

    suspend fun delete(path: String?) = withContext(Dispatchers.IO) {
        if (!path.isNullOrBlank()) File(path).takeIf { it.parentFile == dir }?.delete()
    }

    companion object {
        const val DIRECTORY = "fault_photos"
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

/** Repositorio de reportes de fallas con foto. Cada usuario ve solo sus reportes. */
class FaultReportRepository(
    private val dao: FaultReportDao,
    private val stationDao: StationDao,
    private val photos: PhotoStorage
) {
    fun reportsFor(userId: Int): Flow<List<FaultReport>> =
        dao.observeByUser(userId).map { rows -> rows.map { it.toModel() } }

    suspend fun create(userId: Int, input: FaultReportInput) {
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
    }

    /** Elimina el reporte y su archivo de foto. */
    suspend fun delete(userId: Int, reportId: Int) {
        val report = dao.findById(userId, reportId) ?: return
        dao.delete(userId, reportId)
        photos.delete(report.photoPath)
    }
}
