"""
Voltio API — reservas de cargadores para vehículos eléctricos.

API REST propia (Flask + PostgreSQL) que consume la app Android Voltio.
- v1 (/api/reservations): CRUD de reservas del proyecto final. Se conserva sin cambios
  para que las versiones anteriores de la app sigan funcionando.
- v2 (/api/v2/...): cuentas con token y roles, estaciones y cargadores en el servidor,
  reportes de fallas compartidos, llegada con QR y estadísticas del operador (ver v2.py).
- Panel web del operador en /panel (ver panel.py).

Base de datos: usa la variable de entorno DATABASE_URL (la crea Railway al agregar
PostgreSQL). Sin esa variable usa SQLite local, útil para desarrollo y pruebas.
"""
from __future__ import annotations

import os

from flask import Flask, jsonify, request

from core import (  # noqa: F401  (db se re-exporta para las pruebas)
    Reservation, ValidationError, _database_url, clean_payload, db, find_conflict, to_iso, utcnow,
)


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

    # v2 (cuentas, estaciones, reportes, QR, estadísticas) y panel web del operador.
    from panel import init_panel
    from v2 import init_v2
    init_v2(app)
    init_panel(app)

    return app


app = create_app()

if __name__ == "__main__":
    app.run(host="0.0.0.0", port=int(os.environ.get("PORT", 5000)), debug=False)
