package edu.utp.evchargemanager.data.local

import edu.utp.evchargemanager.data.model.ChargeSession
import edu.utp.evchargemanager.data.model.Charger
import edu.utp.evchargemanager.data.model.ChargerStatus
import edu.utp.evchargemanager.data.model.ConnectorType
import edu.utp.evchargemanager.data.model.FaultReport
import edu.utp.evchargemanager.data.model.Station
import edu.utp.evchargemanager.data.model.ThemeMode
import edu.utp.evchargemanager.data.model.User

/*
 * Conversión entre entidades de Room (capa de datos) y modelos de dominio (los que usa la UI).
 * Los enums se guardan como texto; si un valor no se reconoce se usa uno por defecto.
 */

private fun connectorFrom(name: String): ConnectorType =
    ConnectorType.entries.firstOrNull { it.name == name } ?: ConnectorType.TYPE_2

private fun statusFrom(name: String): ChargerStatus =
    ChargerStatus.entries.firstOrNull { it.name == name } ?: ChargerStatus.OUT_OF_SERVICE

fun ChargerEntity.toModel(): Charger = Charger(
    id = id,
    name = name,
    connector = connectorFrom(connector),
    powerKw = powerKw,
    pricePerKwh = pricePerKwh,
    status = statusFrom(status),
    openReports = openReports
)

/** [favoriteIds] son las favoritas del usuario activo (cada usuario tiene las suyas). */
fun StationWithChargers.toModel(favoriteIds: Set<Int>): Station = Station(
    id = station.id,
    name = station.name,
    city = station.city,
    address = station.address,
    openingHours = station.openingHours,
    chargers = chargers.sortedBy { it.name }.map { it.toModel() },
    isFavorite = station.id in favoriteIds,
    isPartner = station.isPartner,
    latitude = station.latitude,
    longitude = station.longitude
)

fun UserEntity.toModel(): User = User(
    id = id,
    username = username,
    fullName = fullName,
    themeMode = ThemeMode.from(themeMode)
)

fun FaultReportEntity.toModel(): FaultReport = FaultReport(
    id = id,
    stationId = stationId,
    chargerId = chargerId,
    stationName = stationName,
    chargerName = chargerName,
    description = description,
    photoPath = photoPath,
    createdAt = createdAt
)

fun ChargeSessionEntity.toModel(): ChargeSession = ChargeSession(
    id = id,
    stationId = stationId,
    stationName = stationName,
    chargerName = chargerName,
    connector = connectorFrom(connector),
    batteryKwh = batteryKwh,
    startPercent = startPercent,
    targetPercent = targetPercent,
    energyKwh = energyKwh,
    durationMinutes = durationMinutes,
    costCop = costCop,
    createdAt = createdAt
)
