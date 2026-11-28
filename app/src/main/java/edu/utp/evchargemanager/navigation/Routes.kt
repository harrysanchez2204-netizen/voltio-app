package edu.utp.evchargemanager.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.ui.graphics.vector.ImageVector

/** Rutas de Navigation Compose. Centralizarlas evita escribir textos sueltos por la app. */
object Routes {
    const val HOME = "inicio"
    const val STATIONS = "estaciones"
    const val RESERVATIONS = "reservas"
    const val ACCOUNT = "cuenta"
    const val FAVORITES = "favoritas"
    const val HISTORY = "historial"
    const val REPORTS = "reportes"

    const val STATION_ID_ARG = "stationId"
    const val CHARGER_ID_ARG = "chargerId"
    const val RESERVATION_ID_ARG = "reservationId"
    const val REPORT_ID_ARG = "reportId"
    const val NO_ID = -1
    const val NO_STATION = NO_ID

    /** Patrón de la ruta de detalle: "estacion/{stationId}". */
    const val DETAIL = "estacion/{$STATION_ID_ARG}"

    /** Patrón del planificador; el argumento es opcional (-1 = sin estación elegida). */
    const val PLANNER = "planificador?$STATION_ID_ARG={$STATION_ID_ARG}"

    /** Formulario de estación: sin id = registrar, con id = editar. */
    const val STATION_FORM = "formulario-estacion?$STATION_ID_ARG={$STATION_ID_ARG}"

    /** Formulario de cargador: siempre con estación; sin chargerId = registrar. */
    const val CHARGER_FORM =
        "formulario-cargador?$STATION_ID_ARG={$STATION_ID_ARG}&$CHARGER_ID_ARG={$CHARGER_ID_ARG}"

    /** Formulario de reserva: sin reservationId = nueva (puede traer estación y cargador). */
    const val RESERVATION_FORM =
        "formulario-reserva?$RESERVATION_ID_ARG={$RESERVATION_ID_ARG}" +
            "&$STATION_ID_ARG={$STATION_ID_ARG}&$CHARGER_ID_ARG={$CHARGER_ID_ARG}"

    /** Reporte de falla con foto de un cargador. */
    const val REPORT_FORM = "reportar-falla?$STATION_ID_ARG={$STATION_ID_ARG}&$CHARGER_ID_ARG={$CHARGER_ID_ARG}"

    /** Detalle de un reporte (foto ampliada). */
    const val REPORT_DETAIL = "reporte/{$REPORT_ID_ARG}"

    fun detail(stationId: Int) = "estacion/$stationId"

    fun planner(stationId: Int = NO_ID) = "planificador?$STATION_ID_ARG=$stationId"

    fun stationForm(stationId: Int = NO_ID) = "formulario-estacion?$STATION_ID_ARG=$stationId"

    fun chargerForm(stationId: Int, chargerId: Int = NO_ID) =
        "formulario-cargador?$STATION_ID_ARG=$stationId&$CHARGER_ID_ARG=$chargerId"

    fun reservationForm(reservationId: Int = NO_ID, stationId: Int = NO_ID, chargerId: Int = NO_ID) =
        "formulario-reserva?$RESERVATION_ID_ARG=$reservationId&$STATION_ID_ARG=$stationId&$CHARGER_ID_ARG=$chargerId"

    fun reportForm(stationId: Int, chargerId: Int) =
        "reportar-falla?$STATION_ID_ARG=$stationId&$CHARGER_ID_ARG=$chargerId"

    fun reportDetail(reportId: Int) = "reporte/$reportId"

    /** Rutas secundarias: muestran flecha de "Volver" en la barra superior. */
    val secondaryRoutes = setOf(
        DETAIL, STATION_FORM, CHARGER_FORM, RESERVATION_FORM, REPORT_FORM, REPORT_DETAIL,
        FAVORITES, HISTORY, REPORTS
    )

    /** Título de la barra superior para cada ruta secundaria. */
    fun titleFor(route: String?): String? = when (route) {
        DETAIL -> "Detalle de estación"
        STATION_FORM -> "Estación"
        CHARGER_FORM -> "Cargador"
        RESERVATION_FORM -> "Reserva"
        REPORT_FORM -> "Reportar falla"
        REPORT_DETAIL -> "Reporte de falla"
        FAVORITES -> "Mis favoritas"
        HISTORY -> "Historial de cargas"
        REPORTS -> "Mis reportes"
        else -> null
    }
}

/**
 * Elemento de la barra de navegación inferior.
 *
 * @property route patrón de ruta usado para saber si la pestaña está seleccionada.
 * @property destination ruta concreta a la que se navega al tocarla.
 * @property alsoSelectedOn otras rutas que mantienen resaltada esta pestaña.
 */
data class BottomNavItem(
    val label: String,
    val icon: ImageVector,
    val route: String,
    val destination: String = route,
    val alsoSelectedOn: Set<String> = emptySet()
)

val bottomNavItems = listOf(
    BottomNavItem("Inicio", Icons.Filled.Home, Routes.HOME),
    BottomNavItem(
        label = "Estaciones",
        icon = Icons.Filled.Place,
        route = Routes.STATIONS,
        alsoSelectedOn = setOf(Routes.DETAIL, Routes.STATION_FORM, Routes.CHARGER_FORM, Routes.REPORT_FORM)
    ),
    BottomNavItem(
        label = "Reservas",
        icon = Icons.Filled.DateRange,
        route = Routes.RESERVATIONS,
        alsoSelectedOn = setOf(Routes.RESERVATION_FORM)
    ),
    BottomNavItem(
        label = "Planificar",
        icon = Icons.Filled.Build,
        route = Routes.PLANNER,
        destination = Routes.planner()
    ),
    BottomNavItem(
        label = "Cuenta",
        icon = Icons.Filled.Person,
        route = Routes.ACCOUNT,
        alsoSelectedOn = setOf(Routes.FAVORITES, Routes.HISTORY, Routes.REPORTS, Routes.REPORT_DETAIL)
    )
)
