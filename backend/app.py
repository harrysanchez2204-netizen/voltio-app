"""
Voltio API — reservas de cargadores para vehículos eléctricos.

API REST propia (Flask + PostgreSQL) que consume la app Android Voltio.
Recurso principal: /api/reservations (CRUD completo: GET, POST, PUT, PATCH, DELETE).

Reglas de negocio:
- Un cargador no puede tener dos reservas ACTIVAS que se crucen en el tiempo (409).
- La duración va de 15 a 240 minutos y la placa debe tener formato colombiano (ABC123 / ABC12D).
- Una reserva nueva debe empezar en el futuro (con 5 minutos de tolerancia).

Base de datos: usa la variable de entorno DATABASE_URL (la crea Railway al agregar
PostgreSQL). Sin esa variable usa SQLite local, útil para desarrollo y pruebas.
"""
from __future__ import annotations

import os
import re
from datetime import datetime, timedelta, timezone

from flask import Flask, jsonify, request
from flask_sqlalchemy import SQLAlchemy
from sqlalchemy import and_

# ---------------------------------------------------------------------------
# Configuración
# ---------------------------------------------------------------------------

STATUSES = ("ACTIVE", "CANCELLED", "COMPLETED")
MIN_DURATION, MAX_DURATION = 15, 240
PLATE_RE = re.compile(r"^[A-Z]{3}[0-9]{2}[0-9A-Z]$")
START_TOLERANCE = timedelta(minutes=5)


def _database_url() -> str:
    url = os.environ.get("DATABASE_URL", "sqlite:///voltio.db")
    # Railway entrega "postgres://" o "postgresql://"; SQLAlchemy + psycopg 3 necesita el driver explícito.
    if url.startswith("postgres://"):
        url = "postgresql+psycopg://" + url[len("postgres://"):]
    elif url.startswith("postgresql://"):
        url = "postgresql+psycopg://" + url[len("postgresql://"):]
    return url


db = SQLAlchemy()


def utcnow() -> datetime:
    return datetime.now(timezone.utc)


def to_iso(value: datetime) -> str:
    if value.tzinfo is None:
        value = value.replace(tzinfo=timezone.utc)
    return value.astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def parse_iso(value: str) -> datetime:
    """Acepta '2026-11-30T15:00:00Z' o con desfase '+00:00'. Devuelve UTC sin tzinfo (formato guardado)."""
    parsed = datetime.fromisoformat(value.replace("Z", "+00:00"))
    if parsed.tzinfo is None:
        parsed = parsed.replace(tzinfo=timezone.utc)
    return parsed.astimezone(timezone.utc).replace(tzinfo=None)


# ---------------------------------------------------------------------------
# Modelo
# ---------------------------------------------------------------------------

class Reservation(db.Model):
    __tablename__ = "reservations"

    id = db.Column(db.Integer, primary_key=True)
    user_id = db.Column(db.String(40), nullable=False, index=True)
    station_id = db.Column(db.Integer, nullable=False)
    station_name = db.Column(db.String(80), nullable=False)
    charger_id = db.Column(db.Integer, nullable=False, index=True)
    charger_name = db.Column(db.String(60), nullable=False)
    start_time = db.Column(db.DateTime, nullable=False)  # UTC
    duration_minutes = db.Column(db.Integer, nullable=False)
    vehicle_plate = db.Column(db.String(6), nullable=False)
    notes = db.Column(db.String(200), nullable=False, default="")
    status = db.Column(db.String(12), nullable=False, default="ACTIVE")
    created_at = db.Column(db.DateTime, nullable=False, default=lambda: utcnow().replace(tzinfo=None))
    updated_at = db.Column(db.DateTime, nullable=False, default=lambda: utcnow().replace(tzinfo=None))

    @property
    def end_time(self) -> datetime:
        return self.start_time + timedelta(minutes=self.duration_minutes)

    def to_dict(self) -> dict:
        return {
            "id": self.id,
            "userId": self.user_id,
            "stationId": self.station_id,
            "stationName": self.station_name,
            "chargerId": self.charger_id,
            "chargerName": self.charger_name,
            "startTime": to_iso(self.start_time),
            "durationMinutes": self.duration_minutes,
            "vehiclePlate": self.vehicle_plate,
            "notes": self.notes,
            "status": self.status,
            "createdAt": to_iso(self.created_at),
            "updatedAt": to_iso(self.updated_at),
        }


# ---------------------------------------------------------------------------
# Validación
# ---------------------------------------------------------------------------

class ValidationError(Exception):
    def __init__(self, fields: dict[str, str]):
        super().__init__("Datos inválidos")
        self.fields = fields


EDITABLE_FIELDS = {
    "userId": "user_id",
    "stationId": "station_id",
    "stationName": "station_name",
    "chargerId": "charger_id",
    "chargerName": "charger_name",
    "startTime": "start_time",
    "durationMinutes": "duration_minutes",
    "vehiclePlate": "vehicle_plate",
    "notes": "notes",
    "status": "status",
}
REQUIRED_ON_CREATE = ("userId", "stationId", "stationName", "chargerId", "chargerName",
                      "startTime", "durationMinutes", "vehiclePlate")


def clean_payload(payload: dict, *, partial: bool, is_new: bool) -> dict:
    """Valida el JSON recibido y lo convierte a atributos del modelo."""
    if not isinstance(payload, dict):
        raise ValidationError({"body": "Se esperaba un objeto JSON"})

    errors: dict[str, str] = {}
    data: dict = {}

    required = () if partial else REQUIRED_ON_CREATE
    for key in required:
        if payload.get(key) in (None, ""):
            errors[key] = "Campo obligatorio"

    for key, attr in EDITABLE_FIELDS.items():
        if key not in payload or key in errors:
            continue
        value = payload[key]
        try:
            if key in ("userId", "stationName", "chargerName"):
                value = str(value).strip()
                if not value:
                    raise ValueError("No puede estar vacío")
                if len(value) > 80:
                    raise ValueError("Máximo 80 caracteres")
            elif key in ("stationId", "chargerId"):
                value = int(value)
                if value <= 0:
                    raise ValueError("Debe ser un id positivo")
            elif key == "startTime":
                value = parse_iso(str(value))
                if is_new and value < (utcnow() - START_TOLERANCE).replace(tzinfo=None):
                    raise ValueError("La reserva debe empezar en el futuro")
            elif key == "durationMinutes":
                value = int(value)
                if not MIN_DURATION <= value <= MAX_DURATION:
                    raise ValueError(f"Debe estar entre {MIN_DURATION} y {MAX_DURATION} minutos")
            elif key == "vehiclePlate":
                value = str(value).replace(" ", "").replace("-", "").upper()
                if not PLATE_RE.match(value):
                    raise ValueError("Placa inválida (ejemplo: ABC123)")
            elif key == "notes":
                value = str(value or "").strip()
                if len(value) > 200:
                    raise ValueError("Máximo 200 caracteres")
            elif key == "status":
                value = str(value).upper()
                if value not in STATUSES:
                    raise ValueError("Estado inválido: " + ", ".join(STATUSES))
        except (TypeError, ValueError) as exc:
            errors[key] = str(exc) if str(exc) else "Valor inválido"
            continue
        data[attr] = value

    if errors:
        raise ValidationError(errors)
    return data


def find_conflict(charger_id: int, start: datetime, duration: int, exclude_id: int | None) -> Reservation | None:
    """Busca una reserva ACTIVA del mismo cargador que se cruce con el intervalo dado."""
    end = start + timedelta(minutes=duration)
    candidates = Reservation.query.filter(
        and_(Reservation.charger_id == charger_id, Reservation.status == "ACTIVE")
    )
    if exclude_id is not None:
        candidates = candidates.filter(Reservation.id != exclude_id)
    for other in candidates:
        if other.start_time < end and start < other.end_time:
            return other
    return None


# ---------------------------------------------------------------------------
# Aplicación
# ---------------------------------------------------------------------------

def create_app(database_url: str | None = None) -> Flask:
    app = Flask(__name__)
    app.config["SQLALCHEMY_DATABASE_URI"] = database_url or _database_url()
    app.config["SQLALCHEMY_ENGINE_OPTIONS"] = {"pool_pre_ping": True}
    app.json.ensure_ascii = False
    app.json.sort_keys = False
    db.init_app(app)

    with app.app_context():
        db.create_all()

    def error(message: str, status: int, fields: dict | None = None):
        body = {"error": message}
        if fields:
            body["fields"] = fields
        return jsonify(body), status

    @app.errorhandler(ValidationError)
    def _validation(exc: ValidationError):
        return error("Datos inválidos", 400, exc.fields)

    @app.errorhandler(404)
    def _not_found(_):
        return error("Recurso no encontrado", 404)

    @app.errorhandler(405)
    def _not_allowed(_):
        return error("Método no permitido", 405)

    @app.errorhandler(500)
    def _server_error(_):
        return error("Error interno del servidor", 500)

    @app.get("/")
    @app.get("/api/health")
    def health():
        return jsonify({"service": "voltio-api", "status": "ok", "time": to_iso(utcnow())})

    # ---------- GET: consultar ----------
    @app.get("/api/reservations")
    def list_reservations():
        query = Reservation.query
        user_id = request.args.get("userId")
        if user_id:
            query = query.filter(Reservation.user_id == user_id.strip())
        status = request.args.get("status")
        if status:
            query = query.filter(Reservation.status == status.upper())
        station_id = request.args.get("stationId", type=int)
        if station_id:
            query = query.filter(Reservation.station_id == station_id)
        items = query.order_by(Reservation.start_time.desc()).all()
        return jsonify([r.to_dict() for r in items])

    @app.get("/api/reservations/<int:reservation_id>")
    def get_reservation(reservation_id: int):
        reservation = db.session.get(Reservation, reservation_id)
        if reservation is None:
            return error("La reserva no existe", 404)
        return jsonify(reservation.to_dict())

    # ---------- POST: crear ----------
    @app.post("/api/reservations")
    def create_reservation():
        data = clean_payload(request.get_json(silent=True), partial=False, is_new=True)
        data.setdefault("notes", "")
        data["status"] = "ACTIVE"
        conflict = find_conflict(data["charger_id"], data["start_time"], data["duration_minutes"], None)
        if conflict:
            return error(
                f"{data['charger_name']} ya está reservado en ese horario "
                f"(reserva #{conflict.id}). Elige otra hora u otro cargador.", 409)
        reservation = Reservation(**data)
        db.session.add(reservation)
        db.session.commit()
        return jsonify(reservation.to_dict()), 201

    # ---------- PUT / PATCH: actualizar ----------
    def _update(reservation_id: int, partial: bool):
        reservation = db.session.get(Reservation, reservation_id)
        if reservation is None:
            return error("La reserva no existe", 404)
        data = clean_payload(request.get_json(silent=True), partial=partial, is_new=False)
        # Si cambia el horario, el cargador o se reactiva, se revisa de nuevo el cruce.
        new_start = data.get("start_time", reservation.start_time)
        new_duration = data.get("duration_minutes", reservation.duration_minutes)
        new_charger = data.get("charger_id", reservation.charger_id)
        new_status = data.get("status", reservation.status)
        if new_status == "ACTIVE":
            conflict = find_conflict(new_charger, new_start, new_duration, reservation.id)
            if conflict:
                return error(f"El cargador ya está reservado en ese horario (reserva #{conflict.id}).", 409)
        for attr, value in data.items():
            setattr(reservation, attr, value)
        reservation.updated_at = utcnow().replace(tzinfo=None)
        db.session.commit()
        return jsonify(reservation.to_dict())

    @app.put("/api/reservations/<int:reservation_id>")
    def replace_reservation(reservation_id: int):
        return _update(reservation_id, partial=False)

    @app.patch("/api/reservations/<int:reservation_id>")
    def patch_reservation(reservation_id: int):
        return _update(reservation_id, partial=True)

    # ---------- DELETE: eliminar ----------
    @app.delete("/api/reservations/<int:reservation_id>")
    def delete_reservation(reservation_id: int):
        reservation = db.session.get(Reservation, reservation_id)
        if reservation is None:
            return error("La reserva no existe", 404)
        db.session.delete(reservation)
        db.session.commit()
        return jsonify({"deleted": reservation_id})

    return app


app = create_app()

if __name__ == "__main__":
    app.run(host="0.0.0.0", port=int(os.environ.get("PORT", 5000)), debug=False)
