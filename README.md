# Voltio ⚡

*Carga sin sorpresas.* App Android (Kotlin · Jetpack Compose · Room · Retrofit · Sensores · Cámara) para conductores de vehículos eléctricos y operadores de estaciones de carga: **reserva un cargador**, planifica cuánto tardarás y cuánto pagarás según el **clima real**, y **reporta fallas con foto**.

Proyecto del curso *Aplicativos Móviles* — Universidad Tecnológica de Pereira.
Estudiante: Harrison Quitumbo Sanchez.

| Versión | Corte | Qué se agregó |
|---|---|---|
| 1.0 | Primero | Compose, navegación, búsqueda, favoritas y planificador (datos en memoria) |
| 2.0 | Segundo | MVVM + Room: CRUD de estaciones y cargadores, historial con estadísticas |
| 3.0 | Final | API propia (Flask + PostgreSQL) con reservas, API de clima, inicio de sesión multiusuario, sensor de luz y cámara |
| **4.0** | **Producto** | **Identidad con el logo oficial y rediseño; cuentas en el servidor con roles; estaciones aliadas (reservables) y de la comunidad; llegada con QR y liberación automática a los 15 min; reportes con foto compartidos; mapa; recordatorio 30 min antes; panel web del operador** |

### Versión 4.0: de app de curso a producto

- **API v2** (`/api/v2`, en [`backend/v2.py`](backend/v2.py)): las cuentas viven en el servidor (token firmado, contraseñas con hash) y cada usuario solo ve sus reservas. La API v1 sigue funcionando igual.
- **Panel del operador** (`/panel/`, cuenta `operador` / `1234`): reservas, ocupación, no-shows, energía e ingresos **estimados**, fallas con foto y QR imprimible por cargador.
- **Disponibilidad honesta:** se calcula con reservas, llegadas con QR y reportes de los conductores. **No es una lectura en tiempo real** del cargador (eso requiere OCPP; queda para después).
- Probar con el servidor local: `cd backend && python app.py` y compilar con `gradlew assembleDebug -PvoltioApiUrl=http://10.0.2.2:5000/`.

## El problema y la propuesta de valor

En Colombia la red de carga crece, pero el conductor **llega a la estación sin saber si habrá un cargador libre o si funciona**: hace fila, encuentra un punto dañado o tarda más de lo previsto. El operador, por su parte, se entera tarde de las fallas.

**Voltio** resuelve eso con tres ideas:

1. **Reserva tu turno**: la reserva vive en un servidor propio que **impide que dos conductores reserven el mismo cargador en el mismo horario**.
2. **Planifica con datos reales**: el tiempo de carga se ajusta con la **temperatura actual** de la ciudad de la estación (la batería carga más lento con frío o calor).
3. **Red confiable**: cualquier conductor puede **reportar una falla con foto**, y el cargador pasa a «En mantenimiento» para que nadie más llegue a un punto dañado.

## Servidor en producción

API propia desplegada en Railway (Flask + PostgreSQL): **https://voltio-app-production.up.railway.app/** — estado: [`/api/health`](https://voltio-app-production.up.railway.app/api/health).

## APK

[`entrega/Voltio-v4.0.apk`](entrega/Voltio-v4.0.apk) (versión 4.0; la 3.0 sigue en `entrega/Voltio-v3.0.apk`) — Android 7.0 o superior. Copiarlo al teléfono, abrirlo y permitir «instalar apps de origen desconocido».

## Usuarios de prueba

| Usuario | Contraseña | Nombre |
|---|---|---|
| `ana` | `1234` | Ana Gómez |
| `carlos` | `1234` | Carlos Ruiz |
| `operador` | `1234` | Red Voltio Pereira (operador de estaciones, v4) |

En la pantalla de inicio de sesión se pueden tocar los chips de estos usuarios para llenar los datos. También se puede **crear una cuenta nueva**.

## Requisitos del proyecto final y dónde están

| Requisito | Implementación | Código |
|---|---|---|
| **2.1 API propia — CRUD remoto** | API REST **Flask + PostgreSQL desplegada en Railway** ([`backend/`](backend/README.md)). Recurso: **reservas**. GET (lista del usuario), POST (crear), PUT (editar), PATCH (cancelar), DELETE (eliminar). El servidor valida los datos y rechaza con **409** las reservas que se cruzan en el mismo cargador. | `data/remote/VoltioApiService.kt`, `data/repository/ReservationRepository.kt`, `viewmodel/ReservationViewModel.kt`, `ui/screens/Reservation*.kt` |
| **2.2 Segunda API externa** | **Open-Meteo** (gratuita, sin clave): Geocoding (ciudad → coordenadas) + Forecast (clima actual). Muestra el clima en el detalle de la estación y **ajusta el tiempo estimado del planificador** según la temperatura; avisa si llueve. Maneja carga, ciudad sin datos y errores con reintento. | `data/remote/WeatherApiService.kt`, `data/repository/WeatherRepository.kt`, `viewmodel/WeatherViewModel.kt`, `ui/components/WeatherCard.kt` |
| **2.3 Room** | Base de datos **v3** con 7 tablas: estaciones, cargadores, usuarios, favoritas, historial, reportes de fallas y **copia local de las reservas** (se muestran sin internet). Migraciones **1→2** y **2→3** que conservan los datos de las versiones anteriores (sin borrar la base). | `data/local/` |
| **2.4 Login multiusuario** | Cuentas en el servidor (API v2, token firmado) con copia local en Room (contraseña con hash SHA-256) para entrar sin conexión; registro, sesión que se recuerda al reabrir y cierre de sesión. **Favoritas, historial, reservas, reportes y tema dependen del usuario**: al cambiar de usuario cada ViewModel vuelve a consultar solo los datos del nuevo usuario. | `data/repository/SessionRepository.kt`, `viewmodel/AuthViewModel.kt`, `ui/screens/LoginScreen.kt` |
| **2.5 Sensor físico con propósito** | **Sensor de luz ambiental** (`TYPE_LIGHT`): con poca luz (de noche o en un parqueadero subterráneo) la app pasa sola a **modo noche** para no deslumbrar al conductor, y vuelve al claro con luz. Usa **histéresis** (oscuro < 15 lux, claro > 40 lux) para no parpadear. Comprueba disponibilidad (si no hay sensor, se desactiva la opción y se usa el tema del sistema) y el listener se registra/libera con el ciclo de vida. | `sensor/AmbientLightSensor.kt`, `ui/VoltioRoot.kt`, `ui/screens/AccountScreen.kt` |
| **2.6 Cámara** | **Reportar falla** de un cargador con **foto**: permiso de cámara en tiempo de ejecución (con mensaje si se niega y botón a Ajustes si se bloquea), foto guardada en el almacenamiento interno mediante `FileProvider`, ruta guardada en Room. La foto se consulta en el detalle de la estación y en Cuenta → Mis reportes, **también después de reiniciar**. | `ui/screens/FaultReportScreens.kt`, `data/repository/FaultReportRepository.kt`, `ui/components/PhotoImage.kt` |
| **2.7 Robustez** | Carga y listas vacías en todas las pantallas; errores de red con mensaje y **Reintentar**; reservas **sin internet** desde Room; validación de formularios igual a la del servidor; **botones bloqueados mientras se envía** (sin reservas duplicadas); limpieza de datos al cambiar de usuario; permisos denegados; dispositivo sin cámara o sin sensor; foto descartada si se cancela; sensor apagado al salir de la app. | Todo el proyecto |

## Cómo probar cada requisito

1. **Inicio de sesión y multiusuario.** Entrar como `ana`. Marcar 2 estaciones como favoritas (corazón) y guardar una carga en el historial (Planificar → Guardar en historial). Cuenta → **Cerrar sesión** → entrar como `carlos`: no aparece nada de Ana (favoritas, historial, reservas ni reportes). Volver a `ana`: todo sigue ahí.
2. **CRUD remoto (API propia).** Estaciones → abrir una estación → **Reservar** en un cargador → elegir fecha, hora, duración y placa (`ABC123`) → **Reservar** (POST). En **Reservas** aparece la reserva (GET). **Editar** cambia la hora o la duración (PUT). **Cancelar** la marca como cancelada (PATCH). **Eliminar** la borra del servidor (DELETE).
   - *Choque de horario:* entrar como `carlos` e intentar reservar el **mismo cargador a la misma hora**: el servidor responde que ya está reservado (409).
3. **Segunda API (clima).** Abrir cualquier estación: la tarjeta «Clima ahora en …» muestra la temperatura y el consejo de carga. En **Planificar**, el resumen indica el ajuste de tiempo por temperatura (por ejemplo, Manizales suele estar más fría que Pereira).
4. **Room y persistencia.** Cerrar la app por completo y abrirla: la sesión, las estaciones, las favoritas, el historial, los reportes y la última copia de las reservas se conservan.
5. **Sin internet.** Activar modo avión → Reservas → se muestran las reservas guardadas con el aviso «Sin conexión», y crear/editar queda bloqueado con un mensaje claro. El clima muestra el error con «Reintentar».
6. **Sensor de luz.** Cuenta → «Modo noche automático» muestra los lux en vivo. **Tapar el sensor** del teléfono (junto a la cámara frontal) → la app pasa a modo oscuro; destaparlo → vuelve al claro. En el emulador: *Extended controls → Virtual sensors → Additional sensors → Light*.
7. **Cámara.** Detalle de estación → **Reportar falla** en un cargador → permitir la cámara → tomar la foto → describir la falla → Guardar. El cargador queda «En mantenimiento». Reiniciar la app → Cuenta → **Mis reportes** → la foto sigue ahí. (Para probar el rechazo: negar el permiso y ver el mensaje.)

## Arquitectura

```
UI (Compose) ──eventos──▶ ViewModel ──▶ Repository ──┬─▶ Room (SQLite)
     ▲                       │                       ├─▶ Retrofit ─▶ API propia (Flask + PostgreSQL, Railway)
     └───── StateFlow ◀──────┘                       └─▶ Retrofit ─▶ Open-Meteo (clima)
                    SessionRepository (usuario activo) ─▶ todos los ViewModel
                    AmbientLightSensor (Flow de lux) ─▶ tema de la app
```

- **Inyección de dependencias manual:** `VoltioApplication` crea un `AppContainer` (Room, Retrofit, repositorios, sesión, sensor) y `VoltioViewModelFactory` lo entrega a los ViewModel.
- **Datos por usuario:** los ViewModel usan `flatMapLatest` sobre `session.currentUser`; al cambiar de usuario se cancela la consulta anterior.
- **Errores de red:** `ApiErrors` convierte excepciones en mensajes claros y lee el cuerpo `{"error": ...}` de la API propia.

```
app/src/main/java/edu/utp/evchargemanager/
├── VoltioApplication.kt / MainActivity.kt
├── data/
│   ├── local/        Entities, DAOs, VoltioDatabase (v2 + migración), Mappers
│   ├── remote/       VoltioApiService, WeatherApiService, NetworkModule (Retrofit + errores)
│   ├── repository/   Session, Station, ChargeHistory, Reservation, Weather, FaultReport
│   ├── model/        modelos de dominio
│   └── ChargeCalculator, ReservationValidators, FormValidators, StationFilter (lógica pura)
├── sensor/           AmbientLightSensor + AmbientLightPolicy (histéresis)
├── viewmodel/        Auth, Station, History, Reservation, Weather, FaultReport + Factory
├── navigation/       rutas y barra inferior
└── ui/               VoltioRoot (tema + sesión), EvChargeManagerApp (NavHost), screens/, components/
backend/              API Flask + PostgreSQL (app.py, test_app.py, requirements, Procfile, railway.json)
```

## Tecnologías

Kotlin 2.2.10 · Jetpack Compose (BOM 2026.02.01) · Material 3 · Navigation Compose 2.10.2 · Room 2.8.5 (KSP) · Retrofit 3.0 + Gson · Lifecycle ViewModel · ExifInterface · AGP 9.3.3 · minSdk 24.
Backend: Python 3.12 · Flask 3.1 · Flask-SQLAlchemy · PostgreSQL (psycopg 3) · Gunicorn · Railway.

## Compilar y ejecutar

```bash
gradlew.bat assembleDebug
gradlew.bat testDebugUnitTest
```

Por defecto la app usa el servidor de Railway. Para probar con el backend corriendo en el PC: `gradlew.bat assembleDebug -PvoltioApiUrl=http://10.0.2.2:5000/` (10.0.2.2 es el PC visto desde el emulador). Instrucciones del servidor en [`backend/README.md`](backend/README.md).

## Pruebas automatizadas

- **App (JUnit):** cálculo de carga y ajuste por clima, histéresis del sensor, validaciones de reservas y reportes, fechas ISO de la API, filtros, formatos y formularios.
- **Backend (unittest):** CRUD completo, validaciones, choque de horarios (409) y liberación del cargador al cancelar.

## Limitaciones conocidas

- Las 8 estaciones iniciales son de ejemplo; el estado de los cargadores lo actualizan los usuarios (no hay integración con cargadores reales).
- El ajuste por temperatura es orientativo (tabla simple basada en el comportamiento típico de baterías de litio).
- v3: los usuarios y las fotos viven en el teléfono; las reservas, en el servidor. **Desde v4** las cuentas, estaciones, reservas y reportes viven en el servidor; el teléfono guarda una copia para usar sin conexión.
- v4: la disponibilidad no es en tiempo real (ver arriba). Los ingresos del panel son estimaciones (kW × 0,85 × horas × precio).

## Créditos de las imágenes

Las fotos de portada de las estaciones son fotos reales de cada ciudad, tomadas de Wikimedia Commons. Se recortaron a 16:9 y se redujeron a 1280×720. Las estaciones son de ejemplo: la foto muestra la ciudad, no un cargador real.

| Estación | Foto | Autor | Licencia |
|---|---|---|---|
| 1. Hub Centro Cívico (Pereira) | [Plaza Bolívar Pereira](https://commons.wikimedia.org/wiki/File:Plaza_Bolivar_Pereira.JPG) | Petruss | CC BY-SA 4.0 |
| 2. Parque Industrial Norte (Dosquebradas) | [Alto del Nudo - Pereira](https://commons.wikimedia.org/wiki/File:Alto_del_Nudo_-_Pereira.jpg) | KeilaA | CC BY-SA 3.0 |
| 3. C. C. Los Álamos (Pereira) | [Hotel de Pereira - Ciudad Victoria](https://commons.wikimedia.org/wiki/File:Hotel_de_Pereira_-_Ciudad_Victoria_-_panoramio.jpg) | Julio Cesar Velasque… (usuario de Panoramio) | CC BY-SA 3.0 |
| 4. Terminal de Transportes (Pereira) | [El Viaducto, Pereira](https://commons.wikimedia.org/wiki/File:El_Viaducto,_Pereira,_Colombia.jpg) | ledpup | CC BY-SA 2.0 |
| 5. Eje Cafetero Express (Santa Rosa de Cabal) | [Parque las Araucarias](https://commons.wikimedia.org/wiki/File:Parque_las_araucarias_(Santa_Rosa_de_Cabal).jpg) | Chilangoco | CC BY-SA 2.5 |
| 6. Universidad Campus Verde (Pereira) | [Pereira desde La Alquería](https://commons.wikimedia.org/wiki/File:Pereira_desde_La_Alquer%C3%ADa_(norte_de_la_ciudad)_(15007050598).jpg) | Alejandro Bayer Tamayo | CC BY-SA 2.0 |
| 7. Hotel Mirador del Café (Manizales) | [Manizales at dusk](https://commons.wikimedia.org/wiki/File:Manizales_at_dusk.jpg) | Sebastián Jiménez | CC BY 2.0 |
| 8. Plaza del Valle (Armenia) | [Armenia, Quindío, Colombia](https://commons.wikimedia.org/wiki/File:Armenia,_Quindio,_Colombia.jpg) | Darina | CC BY-SA 3.0 |
