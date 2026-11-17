package edu.utp.evchargemanager.data.repository

import edu.utp.evchargemanager.data.local.ChargerEntity
import edu.utp.evchargemanager.data.local.StationDao
import edu.utp.evchargemanager.data.local.StationEntity
import edu.utp.evchargemanager.data.local.toModel
import edu.utp.evchargemanager.data.model.ChargerStatus
import edu.utp.evchargemanager.data.model.ConnectorType
import edu.utp.evchargemanager.data.model.Station
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Datos que el formulario envía para crear o editar una estación. */
data class StationInput(
    val name: String,
    val city: String,
    val address: String,
    val openingHours: String
)

/** Datos que el formulario envía para crear o editar un cargador. */
data class ChargerInput(
    val name: String,
    val connector: ConnectorType,
    val powerKw: Int,
    val pricePerKwh: Int,
    val status: ChargerStatus
)

/**
 * Repositorio de estaciones: única puerta de entrada a los datos para los ViewModel.
 * Oculta Room y entrega modelos de dominio ([Station]) a través de un Flow.
 */
class StationRepository(private val dao: StationDao) {

    /** Lista observable: cualquier cambio en las tablas vuelve a emitir la lista actualizada. */
    val stations: Flow<List<Station>> =
        dao.observeStationsWithChargers().map { rows -> rows.map { it.toModel() } }

    /** Crea una estación (si [stationId] es null) o la actualiza. Devuelve su id. */
    suspend fun saveStation(stationId: Int?, input: StationInput): Int {
        val clean = StationInput(
            name = input.name.trim(),
            city = input.city.trim(),
            address = input.address.trim(),
            openingHours = input.openingHours.trim()
        )
        if (stationId == null) {
            return dao.insertStation(
                StationEntity(
                    name = clean.name,
                    city = clean.city,
                    address = clean.address,
                    openingHours = clean.openingHours
                )
            ).toInt()
        }
        val current = dao.findStation(stationId) ?: return stationId
        dao.updateStation(
            current.copy(
                name = clean.name,
                city = clean.city,
                address = clean.address,
                openingHours = clean.openingHours
            )
        )
        return stationId
    }

    suspend fun deleteStation(stationId: Int) = dao.deleteStation(stationId)

    suspend fun toggleFavorite(stationId: Int) = dao.toggleFavorite(stationId)

    /** Crea un cargador en la estación (si [chargerId] es null) o lo actualiza. */
    suspend fun saveCharger(stationId: Int, chargerId: Int?, input: ChargerInput) {
        val entity = ChargerEntity(
            id = chargerId ?: 0,
            stationId = stationId,
            name = input.name.trim(),
            connector = input.connector.name,
            powerKw = input.powerKw,
            pricePerKwh = input.pricePerKwh,
            status = input.status.name
        )
        if (chargerId == null) dao.insertCharger(entity) else dao.updateCharger(entity)
    }

    suspend fun deleteCharger(chargerId: Int) = dao.deleteCharger(chargerId)

    suspend fun changeChargerStatus(chargerId: Int, status: ChargerStatus) =
        dao.updateChargerStatus(chargerId, status.name)
}
