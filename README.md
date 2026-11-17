# Voltio

*Carga sin sorpresas.* Aplicación móvil Android (Kotlin + Jetpack Compose + Room) para **gestionar y consultar estaciones de carga de vehículos eléctricos**, administrar sus cargadores, **planificar una carga** (tiempo y costo en COP) y llevar un **historial de cargas**.

Proyecto del curso *Aplicativos Móviles* — Universidad Tecnológica de Pereira.
Estudiante: Harrison Quitumbo Sanchez.

- **Primer corte:** introducción a Jetpack Compose (pantallas, navegación, búsqueda, favoritas y planificador con datos de ejemplo en memoria).
- **Segundo corte (esta versión, 2.0):** evolución con **arquitectura MVVM** y **almacenamiento local con Room**. Todos los datos se guardan en el teléfono y se conservan al cerrar y volver a abrir la aplicación.

## Negocio y objetivo

**Negocio:** una red de estaciones de carga para vehículos eléctricos.
**Objetivo:** que el operador mantenga actualizada la información de sus estaciones y cargadores, y que el conductor decida *antes de salir* a qué estación ir, cuánto le costará y cuánto tardará, guardando el registro de sus cargas.

## APK

El APK instalable está en [`entrega/Voltio-v2.0.apk`](entrega/Voltio-v2.0.apk) (compilado desde este mismo código). Para instalarlo: copiarlo al teléfono, abrirlo y permitir «instalar apps de origen desconocido» (Android 7.0 o superior).

## Funcionalidades nuevas del segundo corte y cómo probarlas

> Al abrir la app por primera vez, Room se llena con 8 estaciones de ejemplo. Desde ese momento **todo** lo que se cree, edite o elimine queda guardado en la base de datos.

| # | Funcionalidad | Tipo (según el PDF) | Cómo probarla |
|---|---|---|---|
| 1 | **Registrar estación** | Registro | Ir a **Estaciones** → botón flotante **«Nueva estación»** (o en Inicio: «Registrar una estación»). Llenar nombre, ciudad, dirección y horario (hay horarios sugeridos). Tocar **Registrar** con campos vacíos para ver las validaciones. Al guardar se abre el detalle de la nueva estación. |
| 2 | **Agregar cargadores a una estación** | Registro + asociación entre entidades | En el detalle de cualquier estación → **«Agregar»** (junto a «Puntos de carga»). Elegir conector, potencia (3–400 kW), tarifa (100–10.000 COP/kWh) y estado. No permite dos cargadores con el mismo nombre en la misma estación. |
| 3 | **Consultar estaciones guardadas** | Consulta | **Estaciones** muestra los registros de Room con búsqueda por texto y filtros por conector y disponibilidad. El detalle muestra los cargadores de la estación (consulta con relación Estación–Cargadores). |
| 4 | **Editar estación y cargador** | Edición | En el detalle → **«Editar»** (estación) o el ícono de lápiz de un cargador. Cambiar, por ejemplo, el nombre o la tarifa y tocar **Guardar cambios**. |
| 5 | **Cambiar estado de un cargador** | Cambio de estado | En el detalle → **«Cambiar estado»** de un cargador → elegir Disponible / Ocupado / En mantenimiento / Fuera de servicio. El contador «X de Y disponibles», Inicio y el planificador se actualizan al instante. |
| 6 | **Eliminar estación o cargador** | Eliminación | En el detalle → **«Eliminar»** (pide confirmación y borra también sus cargadores, en cascada) o el ícono de papelera de un cargador. |
| 7 | **Favoritas persistentes** | Mejora (antes se perdían al cerrar) | Tocar el corazón de una estación; aparece en **Favoritas** y la insignia de la barra muestra la cantidad. Cerrar la app y volver a abrirla: las favoritas siguen ahí. |
| 8 | **Historial de cargas con estadísticas y filtro** | Complementaria (historial + estadísticas + filtro) | En **Planificar**: elegir estación, cargador disponible, batería (p. ej. 60) y porcentajes → **«Guardar en historial»**. En **Historial**: resumen (cantidad de cargas, energía total, gasto total y costo promedio por kWh), filtro por estación, eliminar un registro o **«Vaciar historial»** (con confirmación). |

**Prueba de persistencia sugerida (resumen):** registrar una estación «Prueba Voltio» → agregarle un cargador → editar su tarifa → cambiar su estado a «Ocupado» → marcarla como favorita → planificar una carga y guardarla en el historial → **cerrar la app por completo** (quitarla de recientes) y abrirla de nuevo: todo debe conservarse. Luego eliminar la estación y reiniciar para comprobar que ya no aparece.

## Arquitectura (MVVM + Room)

```
UI (Compose)  ──eventos──▶  ViewModel  ──▶  Repository  ──▶  DAO  ──▶  Room (SQLite)
     ▲                         │                                         │
     └──── StateFlow ◀─────────┴───────────── Flow ◀─────────────────────┘
```

- **Entidades Room (3):** `StationEntity` (estaciones), `ChargerEntity` (cargadores, con clave foránea a la estación y borrado en cascada) y `ChargeSessionEntity` (historial). La consulta `StationWithChargers` usa `@Relation` para traer cada estación con sus cargadores.
- **DAO:** `StationDao` (CRUD de estaciones y cargadores, favorito, cambio de estado, inserción en transacción) y `ChargeSessionDao`. Las lecturas devuelven `Flow`, así la UI se actualiza sola con cada cambio.
- **Repositories:** `StationRepository` y `ChargeHistoryRepository` convierten entidades en modelos de dominio y son la única puerta de entrada a los datos.
- **ViewModels:** `StationViewModel` (estaciones, filtros, favoritas, CRUD) y `HistoryViewModel` (historial, filtro por estación, estadísticas). Exponen `StateFlow` y usan `viewModelScope`. Se crean con `VoltioViewModelFactory` (inyección de dependencias manual en `MainActivity`).
- **UI:** pantallas Compose sin lógica de datos; reciben valores y callbacks (*state hoisting*). Las validaciones son funciones puras (`FormValidators`, `ChargeCalculator`) probadas con tests unitarios.

## Estructura

```
app/src/main/java/edu/utp/evchargemanager/
├── MainActivity.kt                 crea Room → Repositories → ViewModelFactory
├── data/
│   ├── local/                      Entities.kt, StationDao.kt, ChargeSessionDao.kt,
│   │                               VoltioDatabase.kt (singleton + datos iniciales), Mappers.kt
│   ├── repository/                 StationRepository.kt, ChargeHistoryRepository.kt
│   ├── model/                      Models.kt (Station, Charger, enums), ChargeSession.kt
│   ├── SampleData.kt               estaciones iniciales (solo se cargan la primera vez)
│   ├── StationFilter.kt            búsqueda y filtros
│   ├── ChargeCalculator.kt         cálculo y validaciones del planificador
│   └── FormValidators.kt           validaciones de los formularios
├── viewmodel/                      StationViewModel, HistoryViewModel, VoltioViewModelFactory
├── navigation/Routes.kt            rutas (con argumentos) y barra inferior
├── ui/
│   ├── EvChargeManagerApp.kt       Scaffold, NavHost y conexión con los ViewModel
│   ├── components/                 StationCard, ChargerRow, StatusChip, FormTextField,
│   │                               ChoiceChipsRow, ConfirmDialog, ...
│   ├── screens/                    Home, Stations, StationDetail, StationForm, ChargerForm,
│   │                               Favorites, Planner, History
│   └── theme/                      Material 3 claro y oscuro
└── util/Formatters.kt              formato de pesos, energía, duración y fecha
```

## Pantallas y navegación

Barra inferior con 5 destinos: **Inicio, Estaciones, Favoritas, Planificar e Historial**. Rutas secundarias con flecha de «Volver»: **Detalle de estación** (`estacion/{stationId}`), **Formulario de estación** (`formulario-estacion?stationId=`; sin id = registrar, con id = editar) y **Formulario de cargador** (`formulario-cargador?stationId=&chargerId=`). Cada acción muestra un mensaje de confirmación (Snackbar).

## Ícono

Ícono de lanzamiento propio: rayo ámbar sobre fondo verde (identidad de Voltio). Es adaptable en Android 8+ (`mipmap-anydpi-v26`) y tiene versión vectorial de respaldo para Android 7.x (`mipmap/`). No se usa el ícono predeterminado de Android Studio.

## Tecnologías

Kotlin 2.2.10 · Jetpack Compose (BOM 2026.02.01) · Material 3 · Navigation Compose 2.10.2 · **Room 2.8.5 (KSP)** · **Lifecycle ViewModel Compose** · AGP 9.3.3 · Gradle 9.5.0 · minSdk 24.

## Cómo ejecutar

1. Abrir la carpeta del proyecto en Android Studio (compatible con AGP 9.3.3) con JDK 21 y esperar la sincronización de Gradle.
2. Elegir un emulador o dispositivo (API 24+) y pulsar **Run ▶**.

Desde la terminal (Windows): `gradlew.bat assembleDebug` (el APK queda en `app/build/outputs/apk/debug/`) y `gradlew.bat testDebugUnitTest`.

## Pruebas unitarias

`ChargeCalculatorTest`, `FormattersTest`, `StationFilterTest` (primer corte) y `FormValidatorsTest` (validaciones de formularios y estadísticas del historial).

## Limitaciones conocidas

- Las 8 estaciones iniciales son ficticias; los estados de los cargadores los actualiza el usuario (no hay datos en tiempo real).
- La estimación de tiempo usa un rendimiento fijo de 90 % y potencia constante; es orientativa.
- Las imágenes de las estaciones son ilustraciones de ejemplo generadas con IA; las estaciones nuevas reciben una de ellas.

## Capturas del primer corte

| Inicio | Estaciones | Detalle | Planificador |
|:---:|:---:|:---:|:---:|
| ![Inicio](docs/screenshots/01-inicio.png) | ![Estaciones](docs/screenshots/02-estaciones.png) | ![Detalle](docs/screenshots/04-detalle-estacion.png) | ![Planificador](docs/screenshots/05-planificador.png) |
