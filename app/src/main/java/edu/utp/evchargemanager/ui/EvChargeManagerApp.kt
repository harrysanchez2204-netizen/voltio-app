package edu.utp.evchargemanager.ui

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
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import edu.utp.evchargemanager.navigation.Routes
import edu.utp.evchargemanager.navigation.bottomNavItems
import edu.utp.evchargemanager.ui.components.BoltLogo
import edu.utp.evchargemanager.ui.components.EmptyState
import edu.utp.evchargemanager.ui.components.LoadingState
import edu.utp.evchargemanager.ui.screens.ChargerFormScreen
import edu.utp.evchargemanager.ui.screens.FavoritesScreen
import edu.utp.evchargemanager.ui.screens.HistoryScreen
import edu.utp.evchargemanager.ui.screens.HomeScreen
import edu.utp.evchargemanager.ui.screens.PlannerScreen
import edu.utp.evchargemanager.ui.screens.StationDetailScreen
import edu.utp.evchargemanager.ui.screens.StationFormScreen
import edu.utp.evchargemanager.ui.screens.StationsScreen
import edu.utp.evchargemanager.viewmodel.HistoryViewModel
import edu.utp.evchargemanager.viewmodel.StationViewModel
import edu.utp.evchargemanager.viewmodel.VoltioViewModelFactory
import kotlinx.coroutines.flow.merge

/**
 * Raíz de la aplicación: obtiene los ViewModel, observa sus StateFlow, dibuja las barras
 * superior e inferior y define el NavHost con todas las rutas.
 *
 * Las pantallas no conocen a los ViewModel ni a Room: reciben datos y callbacks
 * (state hoisting), lo que las mantiene simples y reutilizables.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EvChargeManagerApp(factory: VoltioViewModelFactory) {
    val stationViewModel: StationViewModel = viewModel(factory = factory)
    val historyViewModel: HistoryViewModel = viewModel(factory = factory)

    // Datos observados desde Room a través de los ViewModel.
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

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isSecondary = currentRoute in Routes.secondaryRoutes

    // Mensajes de confirmación de los ViewModel → Snackbar.
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        merge(stationViewModel.messages, historyViewModel.messages).collect { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val title = when (currentRoute) {
                        Routes.DETAIL -> "Detalle de estación"
                        Routes.STATION_FORM -> "Estación"
                        Routes.CHARGER_FORM -> "Cargador"
                        else -> null
                    }
                    if (title != null) {
                        Text(title)
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            BoltLogo(logoSize = 32.dp)
                            Text("Voltio")
                        }
                    }
                },
                navigationIcon = {
                    if (isSecondary) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Volver"
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                bottomNavItems.forEach { item ->
                    NavigationBarItem(
                        selected = currentRoute == item.route || currentRoute in item.alsoSelectedOn,
                        onClick = { navigateToTab(navController, item.route, item.destination) },
                        icon = {
                            if (item.route == Routes.FAVORITES && favoriteIds.isNotEmpty()) {
                                // Insignia con la cantidad de favoritas guardadas.
                                BadgedBox(badge = { Badge { Text(favoriteIds.size.toString()) } }) {
                                    Icon(item.icon, contentDescription = null)
                                }
                            } else {
                                Icon(item.icon, contentDescription = null)
                            }
                        },
                        label = { Text(item.label) }
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    stations = stations,
                    favoriteIds = favoriteIds,
                    onStationClick = { navController.navigate(Routes.detail(it)) },
                    onToggleFavorite = stationViewModel::toggleFavorite,
                    onGoToStations = { navigateToTab(navController, Routes.STATIONS, Routes.STATIONS) },
                    onGoToPlanner = { navigateToTab(navController, Routes.PLANNER, Routes.planner()) },
                    onGoToFavorites = { navigateToTab(navController, Routes.FAVORITES, Routes.FAVORITES) },
                    onAddStation = { navController.navigate(Routes.stationForm()) },
                    onGoToHistory = { navigateToTab(navController, Routes.HISTORY, Routes.HISTORY) },
                    historyCount = historyCount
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

            composable(Routes.FAVORITES) {
                FavoritesScreen(
                    favoriteStations = favoriteStations,
                    onStationClick = { navController.navigate(Routes.detail(it)) },
                    onToggleFavorite = stationViewModel::toggleFavorite,
                    onExploreStations = { navigateToTab(navController, Routes.STATIONS, Routes.STATIONS) }
                )
            }

            composable(
                route = Routes.DETAIL,
                arguments = listOf(navArgument(Routes.STATION_ID_ARG) { type = NavType.IntType })
            ) { entry ->
                val stationId = entry.arguments?.getInt(Routes.STATION_ID_ARG) ?: Routes.NO_ID
                if (isLoading) {
                    LoadingState()
                } else {
                    StationDetailScreen(
                        station = stations.firstOrNull { it.id == stationId },
                        onToggleFavorite = { stationViewModel.toggleFavorite(stationId) },
                        onPlanCharge = { navController.navigate(Routes.planner(stationId)) },
                        onEditStation = { navController.navigate(Routes.stationForm(stationId)) },
                        onDeleteStation = {
                            stationViewModel.deleteStation(stationId)
                            navController.popBackStack()
                        },
                        onAddCharger = { navController.navigate(Routes.chargerForm(stationId)) },
                        onEditCharger = { chargerId ->
                            navController.navigate(Routes.chargerForm(stationId, chargerId))
                        },
                        onDeleteCharger = { charger ->
                            stationViewModel.deleteCharger(charger.id, charger.name)
                        },
                        onChangeChargerStatus = { charger, status ->
                            stationViewModel.changeChargerStatus(charger.id, charger.name, status)
                        }
                    )
                }
            }

            // Registro (sin id) o edición (con id) de una estación.
            composable(
                route = Routes.STATION_FORM,
                arguments = listOf(
                    navArgument(Routes.STATION_ID_ARG) {
                        type = NavType.IntType
                        defaultValue = Routes.NO_ID
                    }
                )
            ) { entry ->
                val stationId = entry.arguments?.getInt(Routes.STATION_ID_ARG) ?: Routes.NO_ID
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
                    navArgument(Routes.CHARGER_ID_ARG) {
                        type = NavType.IntType
                        defaultValue = Routes.NO_ID
                    }
                )
            ) { entry ->
                val stationId = entry.arguments?.getInt(Routes.STATION_ID_ARG) ?: Routes.NO_ID
                val chargerId = entry.arguments?.getInt(Routes.CHARGER_ID_ARG) ?: Routes.NO_ID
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
                    navArgument(Routes.STATION_ID_ARG) {
                        type = NavType.IntType
                        defaultValue = Routes.NO_ID
                    }
                )
            ) { entry ->
                PlannerScreen(
                    stations = stations,
                    initialStationId = entry.arguments?.getInt(Routes.STATION_ID_ARG) ?: Routes.NO_ID,
                    onSaveToHistory = historyViewModel::saveSession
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
                    onGoToPlanner = { navigateToTab(navController, Routes.PLANNER, Routes.planner()) }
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
