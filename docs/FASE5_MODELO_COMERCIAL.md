# Voltio · Fase 5: modelo comercial

> Este documento es una **propuesta para validar**, no un resultado. Las cifras de mercado son aproximadas y
> hay que verificarlas con su fuente antes de presentarlas como dato. Los precios y las proyecciones son
> **supuestos** que el piloto debe confirmar o descartar.

## 1. Quién paga y por qué

| Segmento | Qué gana | ¿Paga? |
|---|---|---|
| **Dueño pequeño o mediano de cargadores** (hotel, centro comercial, parqueadero, universidad) | Reservas confirmadas, menos cargadores ocupados por carros que no cargan, fallas reportadas con foto, panel con ocupación e ingresos estimados, QR propio por cargador | **Sí: es el cliente** |
| **Conductor de carro eléctrico** | Saber dónde cargar, reservar en estaciones aliadas, llegar y confirmar con QR, recordatorio, planificar tiempo y costo | No (gratis: es quien trae el uso) |
| **Empresa con flota** (domicilios, taxis, empresas con vehículos eléctricos) | Turnos reservados para sus conductores, historial | Más adelante (fase 2 del negocio) |

**Por qué este cliente:** las grandes redes (Terpel Voltex, Enel X Way, Celsia, EPM) ya tienen sus propias apps.
El dueño de 1 a 10 cargadores no tiene software propio y no le conviene desarrollarlo. Voltio le da la
"capa digital" sin cambiar sus cargadores.

## 2. Planes propuestos (supuestos de precio)

| Plan | Precio propuesto | Incluye |
|---|---|---|
| **Comunidad** | Gratis | La estación aparece en el mapa con datos aportados por conductores. No se puede reservar. |
| **Aliado** | **COP 59.000 por cargador al mes** (supuesto) | Reservas, llegada con QR, liberación automática si el conductor no llega (15 min), reportes de fallas con foto, panel web con ocupación, no-shows, energía e ingresos estimados. |
| **Aliado Pro** (futuro) | Por definir | Integración OCPP con el cargador (disponibilidad en tiempo real), cobro dentro de la app, varias sedes. |

Alternativa a validar en el piloto: **tarifa de reserva** pagada por el conductor (p. ej. COP 1.500 por
reserva) en lugar de, o además de, la suscripción. Se probará qué prefieren los dueños.

## 3. ¿Le sale rentable al dueño? (ejemplo con la fórmula de la app)

La app calcula la energía estimada como **kW × 0,85 × horas** (la misma fórmula del panel del operador).

Cargador de 22 kW, 3 reservas de 1 hora al día, precio de COP 1.500/kWh:

- Energía por día: 22 × 0,85 × 3 = **56,1 kWh**
- Ingreso estimado por día: 56,1 × 1.500 = **COP 84.150**
- Ingreso estimado por mes (30 días): **≈ COP 2.524.500**
- Costo de Voltio Aliado: COP 59.000 → **≈ 2,3 % del ingreso estimado**

Si gracias a las reservas el cargador gana **una carga más por semana**, el plan se paga solo.
Esto es un supuesto: el piloto debe medir si de verdad sube el uso.

## 4. Costos de operar Voltio (aproximados)

| Concepto | Costo aproximado | Nota |
|---|---|---|
| Servidor y base de datos (Railway) | US$ 5–20 al mes | Según uso; hoy cabe en el plan básico |
| Cuenta de desarrollador de Google Play | US$ 25 (una vez) | Para publicar la app |
| Dominio propio | ≈ US$ 12 al año | Opcional |
| Mapas | US$ 0 | OpenStreetMap, sin clave de API |
| Notificaciones | US$ 0 | Recordatorio local en el teléfono (sin servidor push) |

Con estos costos, **2 aliados con 2 cargadores cada uno** (≈ COP 236.000/mes) cubren la infraestructura.

## 5. Mercado (aproximado, verificar fuente antes de presentar)

- Colombia registró del orden de **19.700 vehículos eléctricos nuevos en 2025** y del orden de **34.000 entre enero
  y agosto de 2026**.
- Hay del orden de **520 puntos de carga públicos**: aproximadamente **1 punto por cada 148 vehículos eléctricos**.
- La relación vehículos/cargadores empeora cada mes: más conductores compiten por el mismo cargador. Eso hace
  valiosa la **reserva confirmada**.
- **Hipótesis:** ninguna app de las grandes redes ofrece reserva en estaciones de terceros pequeños.
  Hay que confirmarlo revisando PlugShare, Electromaps y las apps de las redes antes de decirlo en público.

## 6. Qué no prometemos (honestidad comercial)

- **No hay disponibilidad en tiempo real.** La app la calcula con reservas, llegadas con QR y reportes de los
  conductores. Así se dice en la app. El tiempo real llega con la integración OCPP (plan Pro).
- **No se cobra dentro de la app todavía.** El pago de la energía sigue siendo el del cargador.
- Las cifras de ingresos del panel son **estimaciones** (kW × 0,85 × horas × precio), no lecturas del medidor.

## 7. Plan de validación (8 semanas)

1. **Semanas 1–2:** 5 entrevistas con dueños de cargadores (hoteles, centros comerciales, parqueaderos de Pereira).
   Preguntas: ¿cuántas veces encuentran el cargador ocupado por un carro que no carga?, ¿cómo se enteran de
   una falla?, ¿pagarían COP 59.000 por cargador?
2. **Semanas 3–6:** piloto gratis con 1 o 2 aliados. Se imprime el QR desde el panel y se pega en cada cargador.
3. **Semanas 7–8:** decisión con datos del panel.

**Métricas del piloto** (todas salen del panel o de la base de datos):

| Métrica | Meta para seguir |
|---|---|
| Reservas por cargador por semana | ≥ 5 |
| Llegadas confirmadas con QR / reservas | ≥ 70 % |
| No-shows | ≤ 20 % |
| Fallas reportadas que el operador resuelve en < 48 h | ≥ 80 % |
| Aliados que aceptan pagar al terminar el piloto | ≥ 1 de 2 |

## 8. Riesgos y cómo responder

| Riesgo | Respuesta |
|---|---|
| Las grandes redes agregan reservas | Enfocarse en dueños pequeños y ser neutrales (varias marcas de cargador, sin hardware propio) |
| Pocos conductores al inicio | Las estaciones de la comunidad dan valor desde el día 1 (mapa, fallas, planificador) aunque no haya aliados |
| El dueño no quiere pagar | Probar tarifa de reserva pagada por el conductor; plan gratis por 3 meses |
| Reservas falsas o abusos | La cuenta está en el servidor; no-show automático a los 15 min; a futuro, límite de reservas por conductor |
| Datos personales | Se guarda lo mínimo (nombre, usuario, placa). Falta publicar política de privacidad antes de lanzar (Ley 1581 de 2012) |

## 9. Hoja de ruta

| Cuándo | Qué |
|---|---|
| Hecho (v4) | Cuentas en servidor con roles, aliadas vs. comunidad, QR de llegada, no-show automático, reportes compartidos, mapa, recordatorio, panel del operador |
| Siguiente | Publicar la API v2 en Railway, piloto con 1–2 aliados, política de privacidad, publicar en Google Play |
| Después | OCPP (tiempo real), pago en la app (pasarela local), plan para flotas |
