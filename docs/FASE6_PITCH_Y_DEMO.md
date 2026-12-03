# Voltio · Fase 6: pitch comercial y guion de demo

## Parte 1. Pitch (3 minutos)

**1. El problema (30 s)**
"En Colombia hay del orden de un punto de carga público por cada 148 carros eléctricos, y cada mes hay más carros
que cargadores. Si usted maneja un eléctrico, conoce la escena: llega al cargador y está ocupado, dañado o con un
carro que ya terminó de cargar. Y si usted es dueño de un hotel o un parqueadero con cargadores, no sabe cuándo
se usan, cuándo fallan ni cuánto le producen."

**2. La solución (40 s)**
"Voltio es la capa digital para los cargadores que no son de las grandes redes. El conductor encuentra
estaciones en el mapa, reserva su turno en las estaciones aliadas y confirma su llegada escaneando el QR pegado en el
cargador. Si no llega en 15 minutos, el cargador se libera solo. Si encuentra una falla, la reporta con foto y todos
los conductores se enteran. El dueño ve todo en un panel web: reservas, ocupación, no-shows, fallas e ingresos
estimados."

**3. Por qué ahora y por qué nosotros (20 s)**
"Las grandes redes tienen su propia app; el dueño de uno a diez cargadores no tiene nada. Voltio no vende
cargadores ni pide cambiar los que ya hay: basta imprimir un QR."

**4. Modelo de negocio (30 s)**
"El conductor usa Voltio gratis. El dueño paga un plan Aliado, que proponemos en 59.000 pesos por cargador al mes.
Con tres cargas diarias de una hora, un cargador de 22 kW produce del orden de 2,5 millones de pesos al mes;
Voltio cuesta alrededor del 2 % de eso. Basta una carga más por semana para que se pague solo."

**5. Qué tenemos hoy (30 s)**
"No es una maqueta: la app Android y el servidor funcionan. Hay cuentas con roles, reservas en el servidor,
llegada con QR, liberación automática, reportes con foto compartidos, mapa, recordatorio y el panel del operador.
Somos honestos: la disponibilidad se calcula con reservas y reportes; el tiempo real llegará con la integración
OCPP."

**6. Lo que pedimos (10 s)**
"Buscamos uno o dos aliados para un piloto gratis de cuatro semanas en Pereira. Con sus datos decidimos el precio."

---

## Parte 2. Guion de la demo (5–6 minutos)

### Antes de empezar (checklist)

- [ ] Servidor con la API v2 encendido: en Railway, o en local con `-PvoltioApiUrl=http://10.0.2.2:5000/` para el emulador.
- [ ] APK instalada (cerrar sesión antes de la demo).
- [ ] Crear una reserva de `ana` que empiece **en 5 a 10 minutos** (para poder hacer la llegada con QR en vivo).
- [ ] Abrir el panel en el navegador (`/panel/`) e iniciar sesión con `operador` / `1234`.
- [ ] Tener a mano el **código impreso** debajo del QR del cargador (respaldo si la cámara no lee).
- [ ] Teléfono con brillo alto y sin notificaciones personales.

Cuentas de prueba: conductor `ana` / `1234`, conductor `carlos` / `1234`, operador `operador` / `1234`.

### Paso a paso

| # | Qué hacer | Qué decir |
|---|---|---|
| 1 | Abrir la app: aparece el logo animado y el inicio de sesión. Entrar como `ana`. | "La cuenta vive en el servidor: si cambio de teléfono, mis reservas siguen ahí." |
| 2 | Inicio: tarjeta "Tu próxima carga" con la cuenta regresiva. | "Lo primero que ve el conductor es su próxima carga." |
| 3 | Estaciones → botón **Mapa**. Tocar un marcador verde y uno gris. | "Verde: estación aliada, se puede reservar. Gris: estación de la comunidad, solo información." |
| 4 | Abrir una estación de la comunidad. Bajar hasta el final. | "Aquí no se puede reservar, y la app lo dice claramente. Tampoco prometemos tiempo real." |
| 5 | Abrir una estación aliada → **Reservar** un cargador → elegir hora y placa → guardar. | "La reserva queda en el servidor. Si otro conductor intenta el mismo horario, el servidor lo rechaza." |
| 6 | Reservas: mostrar la reserva que empieza en pocos minutos → **Llegué: escanear QR** (o **Escribir código**). | "Al llegar, escaneo el QR pegado en el cargador. Así el dueño sabe que llegué de verdad." |
| 7 | La tarjeta pasa a **Cargando** → **Terminar carga**. | "Al terminar, libero el cargador para el siguiente." |
| 8 | En un cargador, **Reportar falla** → tomar foto → describir → guardar. | "El reporte con foto llega al servidor: los demás conductores ven el cargador en mantenimiento." |
| 9 | Cambiar al navegador: **panel del operador** → Resumen. | "Esto ve el dueño: reservas, ocupación, no-shows, energía e ingresos estimados." |
| 10 | Panel → **Fallas**: aparece el reporte con la foto → **Marcar resuelta**. | "El dueño repara y con un clic el cargador vuelve a estar disponible para todos." |
| 11 | Panel → **Estaciones** → **Ver QR** de un cargador. | "Cada cargador tiene su QR. El dueño lo imprime y lo pega; no necesita hardware nuevo." |
| 12 | Volver a la app → Cuenta: tema automático con el sensor de luz (tapar el sensor). | "En un parqueadero oscuro la app cambia sola a modo noche." |

### Plan B si algo falla

| Si pasa esto | Hacer esto |
|---|---|
| La cámara no lee el QR | **Escribir código**: el código está impreso debajo del QR en el panel |
| Sin internet en la sala | Usar el servidor local en el portátil y el emulador; la app también abre en modo sin conexión con los datos guardados |
| El servidor de Railway está dormido o lento | Abrir `/api/health` un minuto antes de la demo para despertarlo |
| La reserva para el QR ya venció (no-show) | Crear otra que empiece en 5 minutos; la llegada se acepta desde 15 minutos antes |

### Preguntas probables y respuestas cortas

- **"¿La disponibilidad es en tiempo real?"** No. Se calcula con reservas, llegadas con QR y reportes. El tiempo real
  requiere conectarse al cargador por OCPP; el modelo de datos ya está preparado.
- **"¿Por qué pagaría un dueño?"** Porque recupera cargas perdidas por cargadores ocupados o dañados y por fin ve
  datos de su negocio. El piloto medirá si el uso sube.
- **"¿Qué pasa si el conductor reserva y no llega?"** A los 15 minutos la reserva queda como "No llegó" y el
  cargador se libera solo.
- **"¿Y los datos personales?"** Guardamos lo mínimo: nombre, usuario y placa. Las contraseñas se guardan cifradas
  (hash) en el servidor. Antes de lanzar se publicará la política de privacidad.
