# Voltio API (Flask + PostgreSQL)

API REST propia que consume la app Android **Voltio**. Administra el recurso principal del negocio: las **reservas de cargadores**.

| Método | Ruta | Qué hace |
|---|---|---|
| GET | `/api/health` | Estado del servicio |
| GET | `/api/reservations?userId=ana` | Reservas de un usuario (filtros opcionales `status`, `stationId`) |
| GET | `/api/reservations/<id>` | Una reserva |
| POST | `/api/reservations` | Crea una reserva (`201`) |
| PUT | `/api/reservations/<id>` | Reemplaza los datos de una reserva |
| PATCH | `/api/reservations/<id>` | Cambio parcial (la app lo usa para cancelar: `{"status":"CANCELLED"}`) |
| DELETE | `/api/reservations/<id>` | Elimina la reserva |

**Reglas de negocio** (validadas en el servidor, no solo en la app):

- Un cargador no puede tener dos reservas **activas** que se crucen en el tiempo → `409 Conflict`.
- Duración de 15 a 240 minutos; placa colombiana (`ABC123` carro, `ABC12D` moto); la reserva debe empezar en el futuro.
- Errores en JSON: `{"error": "Datos inválidos", "fields": {"vehiclePlate": "Placa inválida (ejemplo: ABC123)"}}`.

Ejemplo de cuerpo para POST/PUT:

```json
{
  "userId": "ana", "stationId": 1, "stationName": "Hub Centro Cívico",
  "chargerId": 11, "chargerName": "Cargador A1",
  "startTime": "2026-12-01T15:00:00Z", "durationMinutes": 60,
  "vehiclePlate": "ABC123", "notes": "Llego puntual"
}
```

## Ejecutar en local

```bash
python -m venv .venv
.venv\Scripts\activate          # Windows (en Linux/Mac: source .venv/bin/activate)
pip install -r requirements.txt
python app.py                   # http://localhost:5000 (usa SQLite si no hay DATABASE_URL)
python -m unittest test_app -v  # 5 pruebas: CRUD, validaciones y choque de horarios
```

## Desplegar en Railway

1. En Railway: **New Project → Deploy from GitHub repo** y elegir `voltio-app`.
2. En el servicio creado: **Settings → Root Directory = `backend`** (el código de la API está en esta carpeta).
3. En el proyecto: **+ New → Database → PostgreSQL**. Luego, en el servicio de la API: **Variables → Add Reference → `DATABASE_URL`** del Postgres.
4. **Settings → Networking → Generate Domain**. Abrir `https://<dominio>/api/health` y verificar `"status": "ok"`.
5. Compilar la app apuntando a esa URL (con la barra final):

```bash
gradlew assembleDebug -PvoltioApiUrl=https://<dominio>/
```

Las tablas se crean solas al arrancar (`db.create_all()`).
