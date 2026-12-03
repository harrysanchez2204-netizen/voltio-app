package edu.utp.evchargemanager.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import edu.utp.evchargemanager.data.model.User
import edu.utp.evchargemanager.navigation.Routes
import edu.utp.evchargemanager.navigation.bottomNavItems
import edu.utp.evchargemanager.ui.components.VoltioLogo
import edu.utp.evchargemanager.ui.components.EmptyState
import edu.utp.evchargemanager.ui.components.LoadingState
import edu.utp.evchargemanager.ui.screens.AccountScreen
import edu.utp.evchargemanager.ui.screens.ChargerFormScreen
import edu.utp.evchargemanager.ui.screens.FaultReportDetailScreen
import edu.utp.evchargemanager.ui.screens.FaultReportFormScreen
import edu.utp.evchargemanager.ui.screens.FaultReportsScreen
import edu.utp.evchargemanager.ui.screens.FavoritesScreen
import edu.utp.evchargemanager.ui.screens.HistoryScreen
import edu.utp.evchargemanager.ui.screens.HomeScreen
import edu.utp.evchargemanager.ui.screens.PlannerScreen
import edu.utp.evchargemanager.ui.screens.ReservationFormScreen
import edu.utp.evchargemanager.ui.screens.ReservationsScreen
import edu.utp.evchargemanager.ui.screens.StationDetailScreen
import edu.utp.evchargemanager.ui.screens.StationFormScreen
import edu.utp.evchargemanager.ui.screens.StationsScreen
import edu.utp.evchargemanager.viewmodel.AuthViewModel
import edu.utp.evchargemanager.viewmodel.FaultReportViewModel
import edu.utp.evchargemanager.viewmodel.HistoryViewModel
import edu.utp.evchargemanager.viewmodel.ReservationViewModel
import edu.utp.evchargemanager.viewmodel.StationViewModel
import edu.utp.evchargemanager.viewmodel.VoltioViewModelFactory
import edu.utp.evchargemanager.viewmodel.WeatherViewModel
import kotlinx.coroutines.flow.merge

private fun NavBackStackEntry.intArg(name: String): Int = arguments?.getInt(name) ?: Routes.NO_ID

/**
 * App del usuario con sesión activa: obtiene los ViewModel, observa sus StateFlow, dibuja
 * las barras superior e inferior y define el NavHost con todas las rutas.
 *
 * Las pantallas no conocen a los ViewModel, Room ni Retrofit: reciben datos y callbacks
 * (state hoisting), lo que las mantiene simples y reutilizables.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EvChargeManagerApp(
    factory: VoltioViewModelFactory,
    authViewModel: AuthViewModel,
    user: User,
    lightState: AmbientLightState,
    sensorName: String?
) {
    val stationViewModel: StationViewModel = viewModel(factory = factory)
    val historyViewModel: HistoryViewModel = viewModel(factory = factory)
    val reservationViewModel: ReservationViewModel = viewModel(factory = factory)
    val weatherViewModel: WeatherViewModel = viewModel(factory = factory)
    val reportViewModel: FaultReportViewModel = viewModel(factory = factory)

    // Datos observados desde Room y las APIs a través de los ViewModel.
    val stationsOrNull by stationViewModel.stations.collectAsStateWithLifecycle()
    val stations = stationsOrNull.orEmpty()
    val isLoading = stationsOrNull == null
    val filter by stationViewModel.filter.collectAsStateWithLifecycle()
    val favoriteStations by stationViewModel.favoriteStations.collectAsStateWithLifecycle()
    val favoriteIds = favoriteStations.map { it.id }

    val sessions by historyViewModel.sessions.collectAsStateWithLifecycle()
    val stats by historyViewModel.stats.collectAsStateWithLifecycle()
    val stationOptions by historyViewModel.stationOptions.collectAsStateWithLifecycle()
    val historyFilter by historyViewModel.stationFilter.collectAsStateWithLifecycle()
    val historyCount by historyViewModel.totalCount.collectAsStateWithLifecycle()

    val reservationsState by reservationViewModel.uiState.collectAsStateWithLifecycle()
    val reservationForm by reservationViewModel.formState.collectAsStateWithLifecycle()
    val busyReservationId by reservationViewModel.busyReservationId.collectAsStateWithLifecycle()
    val now = System.currentTimeMillis()
    val upcomingCount = reservationsState.reservations.count { it.isUpcoming(now) }
    val nextReservation = reservationsState.reservations.filter { it.isUpcoming(now) }.minByOrNull { it.startTimeMillis }

    val weatherStates by weatherViewModel.states.collectAsStateWithLifecycle()
    val reports by reportViewModel.reports.collectAsStateWithLifecycle()
    val isSavingReport by reportViewModel.isSaving.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isSecondary = currentRoute in Routes.secondaryRoutes

    // Mensajes de confirmación y error de los ViewModel → Snackbar.
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        merge(
            stationViewModel.messages,
            historyViewModel.messages,
            reservationViewModel.messages,
            reportViewModel.messages
        ).collect { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    fun goToTab(route: String, destination: String = route) = navigateToTab(navController, route, destination)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val title = Routes.titleFor(currentRoute)
                    if (title != null) {
                        Text(title)
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            VoltioLogo(logoSize = 30.dp)
                            Text("Voltio", style = MaterialTheme.typography.titleLarge)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    if (isSecondary) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
                bottomNavItems.forEach { item ->
                    NavigationBarItem(
                        selected = currentRoute == item.route || currentRoute in item.alsoSelectedOn,
                        onClick = { goToTab(item.route, item.destination) },
                        icon = {
                            val badge = if (item.route == Routes.RESERVATIONS) upcomingCount else 0
                            if (badge > 0) {
                                // Insignia con las reservas próximas del usuario.
                                BadgedBox(badge = { Badge { Text(badge.toString()) } }) {
                                    Icon(item.icon, contentDescription = null)
                                }
                            } else {
                                Icon(item.icon, contentDescription = null)
                            }
                        },
                        label = { Text(item.label, style = MaterialTheme.typography.labelMedium) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(innerPadding),
            // Transiciones suaves entre pantallas: aparece desplazándose 24 dp, sin saltos bruscos.
            enterTransition = { fadeIn(tween(240)) + slideInHorizontally(tween(240)) { it / 16 } },
            exitTransition = { fadeOut(tween(160)) },
            popEnterTransition = { fadeIn(tween(240)) + slideInHorizontally(tween(240)) { -it / 16 } },
            popExitTransition = { fadeOut(tween(160)) }
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    stations = stations,
                    favoriteIds = favoriteIds,
                    onStationClick = { navController.navigate(Routes.detail(it)) },
                    onToggleFavorite = stationViewModel::toggleFavorite,
                    onGoToStations = { goToTab(Routes.STATIONS) },
                    onGoToPlanner = { goToTab(Routes.PLANNER, Routes.planner()) },
                    onGoToFavorites = { navController.navigate(Routes.FAVORITES) },
                    onAddStation = { navController.navigate(Routes.stationForm()) },
                    onGoToHistory = { navController.navigate(Routes.HISTORY) },
                    historyCount = historyCount,
                    userFirstName = user.firstName,
                    nextReservation = nextReservation,
                    onGoToReservations = { goToTab(Routes.RESERVATIONS) },
                    onNewReservation = { navController.navigate(Routes.reservationForm()) }
                )
            }

            composable(Routes.STATIONS) {
                StationsScreen(
                    stations = stations,
                    query = filter.query,
                    onQueryChange = stationViewModel::onQueryChange,
                    connectorFilter = filter.connector,
                    onConnectorFilterChange = stationViewModel::onConnectorChange,
                    onlyAvailable = filter.onlyAvailable,
                    onOnlyAvailableChange = stationViewModel::onOnlyAvailableChange,
                    favoriteIds = favoriteIds,
                    onStationClick = { navController.navigate(Routes.detail(it)) },
                    onToggleFavorite = stationViewModel::toggleFavorite,
                    onAddStation = { navController.navigate(Routes.stationForm()) }
                )
            }

            composable(Routes.RESERVATIONS) {
                // Android 13+: permiso para el recordatorio 30 min antes (se pide una vez, aquí).
                val notificationPermission = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { }
                val appContext = LocalContext.current
                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                ReservationsScreen(
                    state = reservationsState,
                    busyReservationId = busyReservationId,
                    onRefresh = reservationViewModel::refresh,
                    onNewReservation = { navController.navigate(Routes.reservationForm()) },
                    onEdit = { navController.navigate(Routes.reservationForm(reservationId = it.id)) },
                    onCancel = reservationViewModel::cancel,
                    onDelete = reservationViewModel::delete,
                    onCheckIn = reservationViewModel::checkIn,
                    onFinish = reservationViewModel::finish
                )
            }

            // Crear (POST) o editar (PUT) una reserva.
            composable(
                route = Routes.RESERVATION_FORM,
                arguments = listOf(
                    navArgument(Routes.RESERVATION_ID_ARG) { type = NavType.IntType; defaultValue = Routes.NO_ID },
                    navArgument(Routes.STATION_ID_ARG) { type = NavType.IntType; defaultValue = Routes.NO_ID },
                    navArgument(Routes.CHARGER_ID_ARG) { type = NavType.IntType; defaultValue = Routes.NO_ID }
                )
            ) { entry ->
                val reservationId = entry.intArg(Routes.RESERVATION_ID_ARG)
                val reservation = reservationId.takeIf { it != Routes.NO_ID }?.let(reservationViewModel::findReservation)
                LaunchedEffect(Unit) { reservationViewModel.clearFormError() }
                when {
                    isLoading -> LoadingState()
                    reservationId != Routes.NO_ID && reservation == null -> EmptyState(
                        title = "Reserva no encontrada",
                        message = "Actualiza la lista de reservas e inténtalo de nuevo."
                    )
                    else -> ReservationFormScreen(
                        stations = stations,
                        reservation = reservation,
                        initialStationId = entry.intArg(Routes.STATION_ID_ARG),
                        initialChargerId = entry.intArg(Routes.CHARGER_ID_ARG),
                        formState = reservationForm,
                        onSave = { input ->
                            reservationViewModel.save(reservation?.id, input) {
                                // Tras guardar se muestra la lista de reservas (sin volver al formulario).
                                navController.navigate(Routes.RESERVATIONS) {
                                    popUpTo(Routes.RESERVATION_FORM) { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                        },
                        onCancel = { navController.popBackStack() }
                    )
                }
            }

            composable(Routes.ACCOUNT) {
                AccountScreen(
                    user = user,
                    lightState = lightState,
                    sensorName = sensorName,
                    favoritesCount = favoriteIds.size,
                    historyCount = historyCount,
                    reportsCount = reports.size,
                    onThemeModeChange = authViewModel::changeThemeMode,
                    onOpenFavorites = { navController.navigate(Routes.FAVORITES) },
                    onOpenHistory = { navController.navigate(Routes.HISTORY) },
                    onOpenReports = { navController.navigate(Routes.REPORTS) },
                    onLogout = authViewModel::logout
                )
            }

            composable(Routes.FAVORITES) {
                FavoritesScreen(
                    favoriteStations = favoriteStations,
                    onStationClick = { navController.navigate(Routes.detail(it)) },
                    onToggleFavorite = stationViewModel::toggleFavorite,
                    onExploreStations = { goToTab(Routes.STATIONS) }
                )
            }

            composable(Routes.HISTORY) {
                HistoryScreen(
                    sessions = sessions,
                    stats = stats,
                    stationOptions = stationOptions,
                    selectedStationId = historyFilter,
                    onStationFilterChange = historyViewModel::changeStationFilter,
                    onDeleteSession = historyViewModel::deleteSession,
                    onClearHistory = historyViewModel::clearHistory,
                    onGoToPlanner = { goToTab(Routes.PLANNER, Routes.planner()) }
                )
            }

            composable(Routes.REPORTS) {
                FaultReportsScreen(
                    reports = reports,
                    onOpen = { navController.navigate(Routes.reportDetail(it)) },
                    onExploreStations = { goToTab(Routes.STATIONS) }
                )
            }

            composable(
                route = Routes.REPORT_DETAIL,
                arguments = listOf(navArgument(Routes.REPORT_ID_ARG) { type = NavType.IntType })
            ) { entry ->
                val reportId = entry.intArg(Routes.REPORT_ID_ARG)
                FaultReportDetailScreen(
                    report = reports.firstOrNull { it.id == reportId },
                    onDelete = {
                        reportViewModel.delete(reportId)
                        navController.popBackStack()
                    }
                )
            }

            composable(
                route = Routes.DETAIL,
                arguments = listOf(navArgument(Routes.STATION_ID_ARG) { type = NavType.IntType })
            ) { entry ->
                val stationId = entry.intArg(Routes.STATION_ID_ARG)
                val station = stations.firstOrNull { it.id == stationId }
                // Segunda API: se consulta el clima al abrir la estación.
                LaunchedEffect(station?.city) { station?.city?.let { weatherViewModel.load(it) } }
                if (isLoading) {
                    LoadingState()
                } else {
                    StationDetailScreen(
                        station = station,
                        onToggleFavorite = { stationViewModel.toggleFavorite(stationId) },
                        onPlanCharge = { navController.navigate(Routes.planner(stationId)) },
                        onEditStation = { navController.navigate(Routes.stationForm(stationId)) },
                        onDeleteStation = {
                            stationViewModel.deleteStation(stationId)
                            navController.popBackStack()
                        },
                        onAddCharger = { navController.navigate(Routes.chargerForm(stationId)) },
                        onEditCharger = { navController.navigate(Routes.chargerForm(stationId, it)) },
                        onDeleteCharger = { stationViewModel.deleteCharger(it.id, it.name) },
                        onChangeChargerStatus = { charger, status ->
                            stationViewModel.changeChargerStatus(charger.id, charger.name, status)
                        },
                        weatherState = station?.city?.let { weatherStates[weatherViewModel.key(it)] },
                        onRetryWeather = { station?.city?.let { weatherViewModel.load(it, force = true) } },
                        onReserve = { chargerId ->
                            navController.navigate(Routes.reservationForm(stationId = stationId, chargerId = chargerId))
                        },
                        onReportFault = { chargerId -> navController.navigate(Routes.reportForm(stationId, chargerId)) },
                        myReports = reports.filter { it.stationId == stationId },
                        onOpenReport = { navController.navigate(Routes.reportDetail(it)) }
                    )
                }
            }

            // Reporte de falla con foto (cámara).
            composable(
                route = Routes.REPORT_FORM,
                arguments = listOf(
                    navArgument(Routes.STATION_ID_ARG) { type = NavType.IntType },
                    navArgument(Routes.CHARGER_ID_ARG) { type = NavType.IntType }
                )
            ) { entry ->
                val station = stations.firstOrNull { it.id == entry.intArg(Routes.STATION_ID_ARG) }
                val charger = station?.chargers?.firstOrNull { it.id == entry.intArg(Routes.CHARGER_ID_ARG) }
                when {
                    isLoading -> LoadingState()
                    station == null || charger == null -> EmptyState(
                        title = "Cargador no encontrado",
                        message = "Puede que se haya eliminado."
                    )
                    else -> FaultReportFormScreen(
                        station = station,
                        charger = charger,
                        isSaving = isSavingReport,
                        newPhotoFile = reportViewModel::newPhotoFile,
                        isValidPhoto = reportViewModel::isValidPhoto,
                        discardPhoto = reportViewModel::discardPhoto,
                        onSave = { input -> reportViewModel.save(input) { navController.popBackStack() } },
                        onClose = { navController.popBackStack() }
                    )
                }
            }

            // Registro (sin id) o edición (con id) de una estación.
            composable(
                route = Routes.STATION_FORM,
                arguments = listOf(
                    navArgument(Routes.STATION_ID_ARG) { type = NavType.IntType; defaultValue = Routes.NO_ID }
                )
            ) { entry ->
                val stationId = entry.intArg(Routes.STATION_ID_ARG)
                val isNew = stationId == Routes.NO_ID
                val station = stations.firstOrNull { it.id == stationId }
                when {
                    !isNew && isLoading -> LoadingState()
                    !isNew && station == null -> EmptyState(
                        title = "Estación no encontrada",
                        message = "Puede que se haya eliminado."
                    )
                    else -> StationFormScreen(
                        station = station,
                        onSave = { input ->
                            stationViewModel.saveStation(if (isNew) null else stationId, input) { savedId ->
                                if (isNew) {
                                    // Tras registrar, se abre el detalle para agregar cargadores.
                                    navController.navigate(Routes.detail(savedId)) {
                                        popUpTo(Routes.STATION_FORM) { inclusive = true }
                                    }
                                } else {
                                    navController.popBackStack()
                                }
                            }
                        },
                        onCancel = { navController.popBackStack() }
                    )
                }
            }

            // Registro o edición de un cargador dentro de una estación.
            composable(
                route = Routes.CHARGER_FORM,
                arguments = listOf(
                    navArgument(Routes.STATION_ID_ARG) { type = NavType.IntType },
                    navArgument(Routes.CHARGER_ID_ARG) { type = NavType.IntType; defaultValue = Routes.NO_ID }
                )
            ) { entry ->
                val stationId = entry.intArg(Routes.STATION_ID_ARG)
                val chargerId = entry.intArg(Routes.CHARGER_ID_ARG)
                val station = stations.firstOrNull { it.id == stationId }
                val charger = station?.chargers?.firstOrNull { it.id == chargerId }
                when {
                    isLoading -> LoadingState()
                    station == null || (chargerId != Routes.NO_ID && charger == null) -> EmptyState(
                        title = "Cargador no encontrado",
                        message = "Puede que se haya eliminado."
                    )
                    else -> ChargerFormScreen(
                        station = station,
                        charger = charger,
                        onSave = { input ->
                            stationViewModel.saveCharger(stationId, charger?.id, input) {
                                navController.popBackStack()
                            }
                        },
                        onCancel = { navController.popBackStack() }
                    )
                }
            }

            composable(
                route = Routes.PLANNER,
                arguments = listOf(
                    navArgument(Routes.STATION_ID_ARG) { type = NavType.IntType; defaultValue = Routes.NO_ID }
                )
            ) { entry ->
                PlannerScreen(
                    stations = stations,
                    initialStationId = entry.intArg(Routes.STATION_ID_ARG),
                    onSaveToHistory = historyViewModel::saveSession,
                    weatherStates = weatherStates,
                    onLoadWeather = weatherViewModel::load,
                    onReserve = { stationId, chargerId ->
                        navController.navigate(Routes.reservationForm(stationId = stationId, chargerId = chargerId))
                    }
                )
            }
        }
    }
}

/**
 * Navega a una pestaña de la barra inferior.
 * Si la pestaña ya está en la pila (por ejemplo, al volver desde un detalle) se regresa a ella;
 * si no, se navega con lanzamiento único para no apilar copias de la misma pantalla.
 */
private fun navigateToTab(navController: NavHostController, route: String, destination: String) {
    if (navController.popBackStack(route, inclusive = false)) return
    navController.navigate(destination) {
        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
