"""
Voltio API v2 — base comercial de la plataforma.

Se agrega SIN modificar la v1 (/api/reservations), que sigue funcionando igual:
- Cuentas en el servidor con token firmado y roles: DRIVER (conductor) y OPERATOR (dueño de cargadores).
- Estaciones y cargadores en el servidor (los mismos ids que la app ya usaba), con coordenadas.
  Estación ALIADA (isPartner): se puede reservar y la administra su operador.
  Estación de la COMUNIDAD: solo informativa.
- Reservas v2: solo el dueño las ve o modifica; llegada confirmada con el QR del cargador;
  ciclo de vida automático (no llegó → NO_SHOW, terminó → COMPLETED).
- Reportes de fallas compartidos (con foto): el cargador pasa a mantenimiento para TODOS y el
  operador lo marca como resuelto. Otros conductores pueden confirmar que la falla sigue.
- Estadísticas del operador para el panel web.

Disponibilidad: Voltio no está conectado a los cargadores (todavía no hay OCPP), así que la
disponibilidad se calcula con las reservas y los reportes. La API lo indica en "availabilitySource".

Tablas nuevas (db.create_all las crea; no se altera ninguna tabla existente):
app_settings, users, stations, chargers, fault_reports, report_confirmations.
"""
from __future__ import annotations

import base64
import binascii
import re
import secrets
from datetime import timedelta
from functools import wraps

from flask import Blueprint, Response, current_app, g, jsonify, request
from itsdangerous import BadSignature, SignatureExpired, URLSafeTimedSerializer
from sqlalchemy.exc import IntegrityError
from werkzeug.security import check_password_hash, generate_password_hash

from core import (
    ALL_STATUSES, BLOCKING_STATUSES, Reservation, ValidationError, clean_payload, db, find_conflict,
    to_iso, utcnow,
)

bp = Blueprint("v2", __name__, url_prefix="/api/v2")

ROLES = ("DRIVER", "OPERATOR")
CONNECTORS = ("TYPE_2", "CCS2", "CHADEMO")
CHARGER_STATUSES = ("AVAILABLE", "OCCUPIED", "MAINTENANCE", "OUT_OF_SERVICE")
TOKEN_MAX_AGE = 60 * 60 * 24 * 30          # 30 días
CHECK_IN_EARLY = timedelta(minutes=15)      # se puede confirmar la llegada 15 min antes…
NO_SHOW_GRACE = timedelta(minutes=15)       # …y hasta 15 min después; luego la reserva se libera
RESERVED_SOON = timedelta(minutes=30)       # un cargador con reserva en los próximos 30 min se ve "Reservado"
MAX_PHOTO_BYTES = 1_500_000
USERNAME_RE = re.compile(r"^[a-z0-9._-]{3,30}$")
AVAILABILITY_SOURCE = "RESERVATIONS_AND_REPORTS"


def naive_now():
    return utcnow().replace(tzinfo=None)


# ---------------------------------------------------------------------------
# Modelos
# ---------------------------------------------------------------------------

class AppSetting(db.Model):
    __tablename__ = "app_settings"
    key = db.Column(db.String(40), primary_key=True)
    value = db.Column(db.String(200), nullable=False)


class User(db.Model):
    __tablename__ = "users"
    id = db.Column(db.Integer, primary_key=True)
    username = db.Column(db.String(30), nullable=False, unique=True, index=True)
    full_name = db.Column(db.String(60), nullable=False)
    password_hash = db.Column(db.String(255), nullable=False)
    role = db.Column(db.String(10), nullable=False, default="DRIVER")
    created_at = db.Column(db.DateTime, nullable=False, default=naive_now)

    def to_dict(self):
        return {"id": self.id, "username": self.username, "fullName": self.full_name, "role": self.role}


class Station(db.Model):
    __tablename__ = "stations"
    id = db.Column(db.Integer, primary_key=True)
    name = db.Column(db.String(80), nullable=False)
    city = db.Column(db.String(60), nullable=False)
    address = db.Column(db.String(120), nullable=False)
    latitude = db.Column(db.Float, nullable=True)
    longitude = db.Column(db.Float, nullable=True)
    opening_hours = db.Column(db.String(80), nullable=False, default="")
    is_partner = db.Column(db.Boolean, nullable=False, default=False)
    owner_id = db.Column(db.Integer, db.ForeignKey("users.id"), nullable=True, index=True)
    created_at = db.Column(db.DateTime, nullable=False, default=naive_now)
    updated_at = db.Column(db.DateTime, nullable=False, default=naive_now)
    chargers = db.relationship("Charger", backref="station", lazy=True, cascade="all, delete-orphan",
                               order_by="Charger.id")


class Charger(db.Model):
    __tablename__ = "chargers"
    id = db.Column(db.Integer, primary_key=True)
    station_id = db.Column(db.Integer, db.ForeignKey("stations.id"), nullable=False, index=True)
    name = db.Column(db.String(40), nullable=False)
    connector = db.Column(db.String(10), nullable=False)
    power_kw = db.Column(db.Integer, nullable=False)
    price_per_kwh = db.Column(db.Integer, nullable=False)
    status = db.Column(db.String(16), nullable=False, default="AVAILABLE")  # estado fijado por el operador o por un reporte
    qr_token = db.Column(db.String(40), nullable=False, unique=True, default=lambda: secrets.token_urlsafe(12))


class FaultReport(db.Model):
    __tablename__ = "fault_reports"
    id = db.Column(db.Integer, primary_key=True)
    station_id = db.Column(db.Integer, db.ForeignKey("stations.id"), nullable=False, index=True)
    charger_id = db.Column(db.Integer, db.ForeignKey("chargers.id"), nullable=False, index=True)
    user_id = db.Column(db.Integer, db.ForeignKey("users.id"), nullable=False, index=True)
    description = db.Column(db.String(300), nullable=False)
    photo = db.Column(db.LargeBinary, nullable=True)
    photo_mime = db.Column(db.String(20), nullable=True)
    status = db.Column(db.String(10), nullable=False, default="OPEN")  # OPEN | RESOLVED
    created_at = db.Column(db.DateTime, nullable=False, default=naive_now)
    resolved_at = db.Column(db.DateTime, nullable=True)


class ReportConfirmation(db.Model):
    """Otro conductor confirma que la falla sigue: da credibilidad al reporte."""
    __tablename__ = "report_confirmations"
    report_id = db.Column(db.Integer, db.ForeignKey("fault_reports.id"), primary_key=True)
    user_id = db.Column(db.Integer, db.ForeignKey("users.id"), primary_key=True)
    created_at = db.Column(db.DateTime, nullable=False, default=naive_now)


# ---------------------------------------------------------------------------
# Datos iniciales (mismos ids que la app usaba en Room, para no romper reservas existentes)
# ---------------------------------------------------------------------------

DEMO_PASSWORD = "1234"
SEED_USERS = (
    ("ana", "Ana Gómez", "DRIVER"),
    ("carlos", "Carlos Ruiz", "DRIVER"),
    ("operador", "Red Voltio Pereira", "OPERATOR"),
)
# (id, nombre, ciudad, dirección, lat, lng, horario, aliada, [(id, nombre, conector, kW, $/kWh, estado)])
SEED_STATIONS = (
    (1, "Hub Centro Cívico", "Pereira", "Carrera 7 con calle 19 (ejemplo)", 4.8133, -75.6961,
     "Todos los días, 24 horas", True,
     [(11, "Cargador A1", "CCS2", 120, 2100, "AVAILABLE"), (12, "Cargador A2", "CCS2", 120, 2100, "AVAILABLE"),
      (13, "Cargador B1", "TYPE_2", 22, 1300, "AVAILABLE"), (14, "Cargador B2", "TYPE_2", 22, 1300, "AVAILABLE")]),
    (2, "Parque Industrial Norte", "Dosquebradas", "Avenida Simón Bolívar, km 2 (ejemplo)", 4.8340, -75.6720,
     "Lunes a sábado, 6:00 a. m. - 10:00 p. m.", False,
     [(21, "Cargador A1", "CCS2", 60, 1900, "OCCUPIED"), (22, "Cargador A2", "CHADEMO", 50, 1900, "OCCUPIED"),
      (23, "Cargador B1", "TYPE_2", 11, 1200, "MAINTENANCE")]),
    (3, "Centro Comercial Los Álamos", "Pereira", "Calle 14 #12-30, parqueadero nivel 2 (ejemplo)", 4.8087, -75.6906,
     "Todos los días, 8:00 a. m. - 9:00 p. m.", True,
     [(31, "Cargador A1", "TYPE_2", 22, 1400, "AVAILABLE"), (32, "Cargador A2", "TYPE_2", 22, 1400, "AVAILABLE"),
      (33, "Cargador A3", "TYPE_2", 7, 1100, "AVAILABLE"), (34, "Cargador A4", "TYPE_2", 7, 1100, "AVAILABLE"),
      (35, "Cargador A5", "TYPE_2", 7, 1100, "OUT_OF_SERVICE")]),
    (4, "Terminal de Transportes", "Pereira", "Avenida del Ferrocarril (ejemplo)", 4.8051, -75.6830,
     "Todos los días, 24 horas", True,
     [(41, "Cargador A1", "CCS2", 90, 2000, "AVAILABLE"), (42, "Cargador A2", "CHADEMO", 50, 1900, "OUT_OF_SERVICE")]),
    (5, "Eje Cafetero Express", "Santa Rosa de Cabal", "Vía a Chinchiná, km 1 (ejemplo)", 4.8700, -75.6230,
     "Todos los días, 6:00 a. m. - 8:00 p. m.", False,
     [(51, "Cargador A1", "CCS2", 150, 2200, "AVAILABLE"), (52, "Cargador A2", "CCS2", 150, 2200, "AVAILABLE"),
      (53, "Cargador A3", "CCS2", 150, 2200, "OCCUPIED")]),
    (6, "Universidad Campus Verde", "Pereira", "Vereda La Julita, portería 2 (ejemplo)", 4.7930, -75.6900,
     "Lunes a viernes, 7:00 a. m. - 6:00 p. m.", False,
     [(61, "Cargador A1", "TYPE_2", 11, 900, "AVAILABLE"), (62, "Cargador A2", "TYPE_2", 11, 900, "OCCUPIED"),
      (63, "Cargador A3", "TYPE_2", 11, 900, "OCCUPIED")]),
    (7, "Hotel Mirador del Café", "Manizales", "Carrera 23 #64-10 (ejemplo)", 5.0580, -75.4860,
     "Atención para huéspedes y visitantes, 24 horas", True,
     [(71, "Cargador A1", "TYPE_2", 22, 1500, "AVAILABLE"), (72, "Cargador A2", "TYPE_2", 22, 1500, "MAINTENANCE")]),
    (8, "Plaza del Valle", "Armenia", "Avenida Bolívar #20-45 (ejemplo)", 4.5390, -75.6720,
     "Todos los días, 9:00 a. m. - 8:00 p. m.", False,
     [(81, "Cargador A1", "CCS2", 60, 1950, "AVAILABLE"), (82, "Cargador A2", "CHADEMO", 50, 1950, "AVAILABLE"),
      (83, "Cargador B1", "TYPE_2", 22, 1350, "OCCUPIED"), (84, "Cargador B2", "TYPE_2", 22, 1350, "AVAILABLE")]),
)


def seed_if_empty() -> None:
    """Crea usuarios y estaciones de demostración solo si la base está vacía (no borra nada)."""
    try:
        if User.query.first() is None:
            for username, name, role in SEED_USERS:
                db.session.add(User(username=username, full_name=name, role=role,
                                    password_hash=generate_password_hash(DEMO_PASSWORD)))
            db.session.commit()
        if Station.query.first() is None:
            operator = User.query.filter_by(username="operador").first()
            for sid, name, city, address, lat, lng, hours, partner, chargers in SEED_STATIONS:
                station = Station(id=sid, name=name, city=city, address=address, latitude=lat, longitude=lng,
                                  opening_hours=hours, is_partner=partner,
                                  owner_id=operator.id if (partner and operator) else None)
                for cid, cname, connector, kw, price, status in chargers:
                    station.chargers.append(Charger(id=cid, name=cname, connector=connector, power_kw=kw,
                                                    price_per_kwh=price, status=status))
                db.session.add(station)
            db.session.commit()
            _sync_sequences()
    except IntegrityError:
        # Con varios procesos de gunicorn, otro proceso pudo sembrar al mismo tiempo.
        db.session.rollback()


def _sync_sequences() -> None:
    """En PostgreSQL, tras insertar ids explícitos, la secuencia debe continuar después del máximo."""
    if db.engine.dialect.name != "postgresql":
        return
    for table in ("stations", "chargers"):
        db.session.execute(db.text(
            f"SELECT setval(pg_get_serial_sequence('{table}', 'id'), (SELECT COALESCE(MAX(id), 1) FROM {table}))"))
    db.session.commit()


def secret_key() -> str:
    """Clave para firmar tokens. Se guarda en la base de datos para no depender de variables de Railway."""
    setting = db.session.get(AppSetting, "secret_key")
    if setting is None:
        try:
            setting = AppSetting(key="secret_key", value=secrets.token_hex(32))
            db.session.add(setting)
            db.session.commit()
        except IntegrityError:
            db.session.rollback()
            setting = db.session.get(AppSetting, "secret_key")
    return setting.value


# ---------------------------------------------------------------------------
# Autenticación
# ---------------------------------------------------------------------------

def _serializer() -> URLSafeTimedSerializer:
    return URLSafeTimedSerializer(current_app.config["VOLTIO_SECRET"], salt="voltio-auth")


def issue_token(user: User) -> str:
    return _serializer().dumps({"uid": user.id})


def user_from_token(token: str) -> User | None:
    try:
        data = _serializer().loads(token, max_age=TOKEN_MAX_AGE)
    except (BadSignature, SignatureExpired):
        return None
    return db.session.get(User, data.get("uid"))


def err(message: str, status: int, fields: dict | None = None):
    body = {"error": message}
    if fields:
        body["fields"] = fields
    return jsonify(body), status


def auth_required(role: str | None = None):
    def decorator(view):
        @wraps(view)
        def wrapper(*args, **kwargs):
            header = request.headers.get("Authorization", "")
            token = header[7:].strip() if header.startswith("Bearer ") else ""
            user = user_from_token(token) if token else None
            if user is None:
                return err("Inicia sesión para continuar", 401)
            if role and user.role != role:
                return err("Tu cuenta no tiene permiso para esta acción", 403)
            g.user = user
            return view(*args, **kwargs)
        return wrapper
    return decorator


def as_int(value) -> int:
    try:
        return int(value)
    except (TypeError, ValueError):
        return 0


def body() -> dict:
    data = request.get_json(silent=True)
    if not isinstance(data, dict):
        raise ValidationError({"body": "Se esperaba un objeto JSON"})
    return data


@bp.post("/auth/register")
def register():
    data = body()
    fields = {}
    username = str(data.get("username", "")).strip().lower()
    full_name = str(data.get("fullName", "")).strip()
    password = str(data.get("password", ""))
    role = str(data.get("role", "DRIVER")).upper()
    if not USERNAME_RE.match(username):
        fields["username"] = "De 3 a 30 caracteres: letras minúsculas, números, punto, guion o guion bajo"
    if not 3 <= len(full_name) <= 60:
        fields["fullName"] = "Escribe tu nombre (3 a 60 caracteres)"
    if len(password) < 4:
        fields["password"] = "Mínimo 4 caracteres"
    if role not in ROLES:
        fields["role"] = "Rol inválido"
    if fields:
        raise ValidationError(fields)
    if User.query.filter_by(username=username).first():
        return err("Ese usuario ya existe", 409, {"username": "Ese usuario ya existe"})
    user = User(username=username, full_name=full_name, role=role, password_hash=generate_password_hash(password))
    db.session.add(user)
    db.session.commit()
    return jsonify({"token": issue_token(user), "user": user.to_dict()}), 201


@bp.post("/auth/login")
def login():
    data = body()
    username = str(data.get("username", "")).strip().lower()
    password = str(data.get("password", ""))
    user = User.query.filter_by(username=username).first()
    if user is None or not check_password_hash(user.password_hash, password):
        return err("Usuario o contraseña incorrectos", 401)
    return jsonify({"token": issue_token(user), "user": user.to_dict()})


@bp.get("/me")
@auth_required()
def me():
    return jsonify(g.user.to_dict())


# ---------------------------------------------------------------------------
# Ciclo de vida de las reservas y disponibilidad
# ---------------------------------------------------------------------------

def refresh_lifecycle() -> None:
    """Cierra reservas vencidas: sin llegada a tiempo → NO_SHOW (en aliadas); cargando y terminó → COMPLETED."""
    now = naive_now()
    partner_ids = {s.id for s in Station.query.filter_by(is_partner=True).all()}
    changed = False
    for r in Reservation.query.filter(Reservation.status.in_(BLOCKING_STATUSES)).all():
        new_status = None
        if r.status == "ACTIVE":
            if r.station_id in partner_ids and now > r.start_time + NO_SHOW_GRACE:
                new_status = "NO_SHOW"
            elif r.station_id not in partner_ids and now > r.end_time:
                new_status = "COMPLETED"
        elif r.status == "CHECKED_IN" and now > r.end_time:
            new_status = "COMPLETED"
        if new_status:
            r.status, r.updated_at, changed = new_status, now, True
    if changed:
        db.session.commit()


def charger_availability(charger: Charger, reservations: list[Reservation], now) -> str:
    """Estado que ve el conductor: el del operador/reportes, o el que se deduce de las reservas."""
    if charger.status in ("MAINTENANCE", "OUT_OF_SERVICE"):
        return charger.status
    for r in reservations:
        if r.charger_id != charger.id:
            continue
        if r.status == "CHECKED_IN" and r.start_time <= now < r.end_time + timedelta(minutes=1):
            return "OCCUPIED"
    for r in reservations:
        if r.charger_id == charger.id and r.status == "ACTIVE" and r.start_time - RESERVED_SOON <= now < r.end_time:
            return "RESERVED"
    return charger.status


def station_to_dict(station: Station, reservations: list[Reservation], open_reports: dict[int, int],
                    include_qr: bool = False) -> dict:
    now = naive_now()
    chargers = []
    for c in station.chargers:
        item = {
            "id": c.id, "stationId": station.id, "name": c.name, "connector": c.connector,
            "powerKw": c.power_kw, "pricePerKwh": c.price_per_kwh, "status": c.status,
            "availability": charger_availability(c, reservations, now),
            "openReports": open_reports.get(c.id, 0),
        }
        if include_qr:
            item["qrToken"] = c.qr_token
        chargers.append(item)
    operational = sum(1 for c in chargers if c["availability"] not in ("MAINTENANCE", "OUT_OF_SERVICE"))
    return {
        "id": station.id, "name": station.name, "city": station.city, "address": station.address,
        "latitude": station.latitude, "longitude": station.longitude, "openingHours": station.opening_hours,
        "isPartner": station.is_partner, "ownerId": station.owner_id,
        # Porcentaje de cargadores en servicio: indicador simple y explicable de confiabilidad.
        "reliabilityPercent": round(100 * operational / len(chargers)) if chargers else None,
        "availabilitySource": AVAILABILITY_SOURCE,
        "chargers": chargers,
    }


def _context_for(stations: list[Station]):
    ids = [s.id for s in stations]
    reservations = Reservation.query.filter(Reservation.station_id.in_(ids),
                                            Reservation.status.in_(BLOCKING_STATUSES)).all() if ids else []
    counts: dict[int, int] = {}
    if ids:
        for rep in FaultReport.query.filter(FaultReport.station_id.in_(ids), FaultReport.status == "OPEN").all():
            counts[rep.charger_id] = counts.get(rep.charger_id, 0) + 1
    return reservations, counts


# ---------------------------------------------------------------------------
# Estaciones y cargadores
# ---------------------------------------------------------------------------

@bp.get("/stations")
def list_stations():
    refresh_lifecycle()
    stations = Station.query.order_by(Station.id).all()
    reservations, counts = _context_for(stations)
    return jsonify([station_to_dict(s, reservations, counts) for s in stations])


@bp.get("/stations/<int:station_id>")
def get_station(station_id: int):
    refresh_lifecycle()
    station = db.session.get(Station, station_id)
    if station is None:
        return err("La estación no existe", 404)
    reservations, counts = _context_for([station])
    return jsonify(station_to_dict(station, reservations, counts))


def _clean_station(data: dict, partial: bool) -> dict:
    out, fields = {}, {}
    for key, attr, limit in (("name", "name", 80), ("city", "city", 60), ("address", "address", 120),
                             ("openingHours", "opening_hours", 80)):
        if key in data:
            value = str(data[key] or "").strip()
            if not value and key != "openingHours":
                fields[key] = "Campo obligatorio"
            elif len(value) > limit:
                fields[key] = f"Máximo {limit} caracteres"
            else:
                out[attr] = value
        elif not partial and key != "openingHours":
            fields[key] = "Campo obligatorio"
    for key, lo, hi in (("latitude", -90, 90), ("longitude", -180, 180)):
        if data.get(key) is not None:
            try:
                value = float(data[key])
                if not lo <= value <= hi:
                    raise ValueError
                out[key] = value
            except (TypeError, ValueError):
                fields[key] = "Coordenada inválida"
    if fields:
        raise ValidationError(fields)
    return out


def _owned_station(station_id: int):
    station = db.session.get(Station, station_id)
    if station is None:
        return None, err("La estación no existe", 404)
    if station.owner_id != g.user.id:
        return None, err("Solo el operador de esta estación puede modificarla", 403)
    return station, None


@bp.post("/stations")
@auth_required("OPERATOR")
def create_station():
    station = Station(**_clean_station(body(), partial=False), is_partner=True, owner_id=g.user.id)
    db.session.add(station)
    db.session.commit()
    return jsonify(station_to_dict(station, [], {}, include_qr=True)), 201


@bp.put("/stations/<int:station_id>")
@auth_required("OPERATOR")
def update_station(station_id: int):
    station, problem = _owned_station(station_id)
    if problem:
        return problem
    for attr, value in _clean_station(body(), partial=True).items():
        setattr(station, attr, value)
    station.updated_at = naive_now()
    db.session.commit()
    reservations, counts = _context_for([station])
    return jsonify(station_to_dict(station, reservations, counts, include_qr=True))


@bp.delete("/stations/<int:station_id>")
@auth_required("OPERATOR")
def delete_station(station_id: int):
    station, problem = _owned_station(station_id)
    if problem:
        return problem
    pending = Reservation.query.filter(Reservation.station_id == station.id,
                                       Reservation.status.in_(BLOCKING_STATUSES)).count()
    if pending:
        return err(f"La estación tiene {pending} reservas activas. Cancélalas antes de eliminarla.", 409)
    if FaultReport.query.filter_by(station_id=station.id).first():
        return err("La estación tiene historial de reportes; ponla fuera de servicio en lugar de eliminarla.", 409)
    db.session.delete(station)
    db.session.commit()
    return jsonify({"deleted": station_id})


def _clean_charger(data: dict, partial: bool) -> dict:
    out, fields = {}, {}
    specs = {
        "name": ("name", lambda v: str(v).strip()[:40] or None),
        "connector": ("connector", lambda v: str(v).upper() if str(v).upper() in CONNECTORS else None),
        "powerKw": ("power_kw", lambda v: int(v) if 1 <= int(v) <= 400 else None),
        "pricePerKwh": ("price_per_kwh", lambda v: int(v) if 100 <= int(v) <= 10000 else None),
        "status": ("status", lambda v: str(v).upper() if str(v).upper() in CHARGER_STATUSES else None),
    }
    for key, (attr, parse) in specs.items():
        if key not in data:
            if not partial and key != "status":
                fields[key] = "Campo obligatorio"
            continue
        try:
            value = parse(data[key])
        except (TypeError, ValueError):
            value = None
        if value is None:
            fields[key] = "Valor inválido"
        else:
            out[attr] = value
    if fields:
        raise ValidationError(fields)
    return out


@bp.post("/stations/<int:station_id>/chargers")
@auth_required("OPERATOR")
def create_charger(station_id: int):
    station, problem = _owned_station(station_id)
    if problem:
        return problem
    charger = Charger(station_id=station.id, **_clean_charger(body(), partial=False))
    db.session.add(charger)
    db.session.commit()
    return jsonify(station_to_dict(station, [], {}, include_qr=True)), 201


def _owned_charger(charger_id: int):
    charger = db.session.get(Charger, charger_id)
    if charger is None:
        return None, err("El cargador no existe", 404)
    if charger.station.owner_id != g.user.id:
        return None, err("Solo el operador de esta estación puede modificar el cargador", 403)
    return charger, None


@bp.put("/chargers/<int:charger_id>")
@auth_required("OPERATOR")
def update_charger(charger_id: int):
    charger, problem = _owned_charger(charger_id)
    if problem:
        return problem
    for attr, value in _clean_charger(body(), partial=True).items():
        setattr(charger, attr, value)
    db.session.commit()
    reservations, counts = _context_for([charger.station])
    return jsonify(station_to_dict(charger.station, reservations, counts, include_qr=True))


@bp.get("/operator/stations")
@auth_required("OPERATOR")
def operator_stations():
    refresh_lifecycle()
    stations = Station.query.filter_by(owner_id=g.user.id).order_by(Station.id).all()
    reservations, counts = _context_for(stations)
    return jsonify([station_to_dict(s, reservations, counts, include_qr=True) for s in stations])


# ---------------------------------------------------------------------------
# Reservas v2 (con dueño, aliadas y llegada con QR)
# ---------------------------------------------------------------------------

def _own_reservation(reservation_id: int):
    reservation = db.session.get(Reservation, reservation_id)
    if reservation is None or reservation.user_id != g.user.username:
        # Mismo mensaje si no existe o es ajena: no se revela que existe.
        return None, err("La reserva no existe", 404)
    return reservation, None


def _validate_partner_charger(charger_id: int):
    charger = db.session.get(Charger, charger_id)
    if charger is None:
        return None, err("El cargador no existe", 404)
    if not charger.station.is_partner:
        return None, err("Esta estación es de la comunidad: no recibe reservas. "
                         "Reserva en una estación aliada de Voltio.", 409)
    if charger.status in ("MAINTENANCE", "OUT_OF_SERVICE"):
        return None, err(f"{charger.name} está fuera de servicio por ahora. Elige otro cargador.", 409)
    return charger, None


@bp.get("/reservations")
@auth_required()
def my_reservations():
    refresh_lifecycle()
    items = Reservation.query.filter_by(user_id=g.user.username).order_by(Reservation.start_time.desc()).all()
    return jsonify([r.to_dict() for r in items])


@bp.post("/reservations")
@auth_required()
def create_reservation_v2():
    refresh_lifecycle()
    payload = body()
    payload["userId"] = g.user.username   # el dueño lo define el token, no el cliente
    if not as_int(payload.get("chargerId")):
        raise ValidationError({"chargerId": "Campo obligatorio"})
    charger, problem = _validate_partner_charger(as_int(payload.get("chargerId")))
    if problem:
        return problem
    payload["stationId"], payload["stationName"] = charger.station.id, charger.station.name
    payload["chargerName"] = charger.name
    data = clean_payload(payload, partial=False, is_new=True)
    data.setdefault("notes", "")
    data["status"] = "ACTIVE"
    conflict = find_conflict(data["charger_id"], data["start_time"], data["duration_minutes"], None)
    if conflict:
        return err(f"{charger.name} ya está reservado en ese horario. Elige otra hora u otro cargador.", 409)
    reservation = Reservation(**data)
    db.session.add(reservation)
    db.session.commit()
    return jsonify(reservation.to_dict()), 201


@bp.route("/reservations/<int:reservation_id>", methods=["PUT", "PATCH"])
@auth_required()
def update_reservation_v2(reservation_id: int):
    refresh_lifecycle()
    reservation, problem = _own_reservation(reservation_id)
    if problem:
        return problem
    if reservation.status not in BLOCKING_STATUSES:
        return err("Esta reserva ya terminó y no se puede modificar", 409)
    payload = body()
    payload["userId"] = g.user.username
    status = str(payload.get("status", "")).upper()
    if status and status not in ("ACTIVE", "CANCELLED"):
        return err("Solo puedes cancelar la reserva; la llegada se confirma con el QR", 400)
    if "chargerId" in payload and as_int(payload["chargerId"]) != reservation.charger_id:
        charger, problem = _validate_partner_charger(as_int(payload["chargerId"]))
        if problem:
            return problem
        payload["stationId"], payload["stationName"], payload["chargerName"] = (
            charger.station.id, charger.station.name, charger.name)
    data = clean_payload(payload, partial=request.method == "PATCH", is_new=False)
    new_status = data.get("status", reservation.status)
    if new_status == "ACTIVE":
        conflict = find_conflict(data.get("charger_id", reservation.charger_id),
                                 data.get("start_time", reservation.start_time),
                                 data.get("duration_minutes", reservation.duration_minutes), reservation.id)
        if conflict:
            return err("El cargador ya está reservado en ese horario", 409)
    for attr, value in data.items():
        setattr(reservation, attr, value)
    reservation.updated_at = naive_now()
    db.session.commit()
    return jsonify(reservation.to_dict())


@bp.delete("/reservations/<int:reservation_id>")
@auth_required()
def delete_reservation_v2(reservation_id: int):
    reservation, problem = _own_reservation(reservation_id)
    if problem:
        return problem
    db.session.delete(reservation)
    db.session.commit()
    return jsonify({"deleted": reservation_id})


@bp.post("/reservations/<int:reservation_id>/check-in")
@auth_required()
def check_in(reservation_id: int):
    """Llegada confirmada: el conductor escanea el QR pegado en el cargador reservado."""
    refresh_lifecycle()
    reservation, problem = _own_reservation(reservation_id)
    if problem:
        return problem
    if reservation.status == "CHECKED_IN":
        return jsonify(reservation.to_dict())
    if reservation.status != "ACTIVE":
        return err("Esta reserva ya no está activa", 409)
    charger = db.session.get(Charger, reservation.charger_id)
    token = str((request.get_json(silent=True) or {}).get("qrToken", "")).strip()
    if charger is None or not token or not secrets.compare_digest(token, charger.qr_token):
        return err("Este QR no corresponde al cargador de tu reserva", 400)
    now = naive_now()
    if now < reservation.start_time - CHECK_IN_EARLY:
        return err("Aún es temprano: puedes confirmar tu llegada 15 minutos antes de la hora reservada", 409)
    reservation.status = "CHECKED_IN"
    reservation.updated_at = now
    db.session.commit()
    return jsonify(reservation.to_dict())


@bp.post("/reservations/<int:reservation_id>/finish")
@auth_required()
def finish(reservation_id: int):
    reservation, problem = _own_reservation(reservation_id)
    if problem:
        return problem
    if reservation.status != "CHECKED_IN":
        return err("Solo se puede terminar una carga en curso", 409)
    reservation.status = "COMPLETED"
    reservation.updated_at = naive_now()
    db.session.commit()
    return jsonify(reservation.to_dict())


# ---------------------------------------------------------------------------
# Reportes de fallas compartidos
# ---------------------------------------------------------------------------

def report_to_dict(rep: FaultReport, confirmations: int = 0) -> dict:
    charger = db.session.get(Charger, rep.charger_id)
    station = db.session.get(Station, rep.station_id)
    return {
        "id": rep.id, "stationId": rep.station_id, "stationName": station.name if station else "",
        "chargerId": rep.charger_id, "chargerName": charger.name if charger else "",
        "description": rep.description, "status": rep.status, "hasPhoto": rep.photo is not None,
        "confirmations": confirmations, "createdAt": to_iso(rep.created_at),
        "resolvedAt": to_iso(rep.resolved_at) if rep.resolved_at else None,
    }


def _confirmation_counts(report_ids: list[int]) -> dict[int, int]:
    counts: dict[int, int] = {}
    if report_ids:
        for c in ReportConfirmation.query.filter(ReportConfirmation.report_id.in_(report_ids)).all():
            counts[c.report_id] = counts.get(c.report_id, 0) + 1
    return counts


@bp.post("/reports")
@auth_required()
def create_report():
    data = body()
    fields = {}
    charger = db.session.get(Charger, as_int(data.get("chargerId")))
    if charger is None:
        fields["chargerId"] = "El cargador no existe"
    description = str(data.get("description", "")).strip()
    if not 10 <= len(description) <= 300:
        fields["description"] = "Describe la falla (10 a 300 caracteres)"
    photo = None
    if data.get("photoBase64"):
        try:
            photo = base64.b64decode(str(data["photoBase64"]), validate=True)
        except (binascii.Error, ValueError):
            fields["photoBase64"] = "Foto inválida"
        else:
            if len(photo) > MAX_PHOTO_BYTES:
                fields["photoBase64"] = "La foto es muy grande (máximo 1,5 MB)"
            elif not photo.startswith(b"\xff\xd8"):
                fields["photoBase64"] = "La foto debe ser JPEG"
    if fields:
        raise ValidationError(fields)
    rep = FaultReport(station_id=charger.station_id, charger_id=charger.id, user_id=g.user.id,
                      description=description, photo=photo, photo_mime="image/jpeg" if photo else None)
    charger.status = "MAINTENANCE"   # visible para todos los conductores al instante
    db.session.add(rep)
    db.session.commit()
    return jsonify(report_to_dict(rep)), 201


@bp.get("/reports/mine")
@auth_required()
def my_reports():
    reps = FaultReport.query.filter_by(user_id=g.user.id).order_by(FaultReport.created_at.desc()).all()
    counts = _confirmation_counts([r.id for r in reps])
    return jsonify([report_to_dict(r, counts.get(r.id, 0)) for r in reps])


@bp.get("/stations/<int:station_id>/reports")
def station_reports(station_id: int):
    status = request.args.get("status", "OPEN").upper()
    query = FaultReport.query.filter_by(station_id=station_id)
    if status in ("OPEN", "RESOLVED"):
        query = query.filter_by(status=status)
    reps = query.order_by(FaultReport.created_at.desc()).all()
    counts = _confirmation_counts([r.id for r in reps])
    return jsonify([report_to_dict(r, counts.get(r.id, 0)) for r in reps])


@bp.get("/reports/<int:report_id>/photo")
def report_photo(report_id: int):
    rep = db.session.get(FaultReport, report_id)
    if rep is None or rep.photo is None:
        return err("Foto no disponible", 404)
    return Response(rep.photo, mimetype=rep.photo_mime or "image/jpeg",
                    headers={"Cache-Control": "public, max-age=86400"})


@bp.post("/reports/<int:report_id>/confirm")
@auth_required()
def confirm_report(report_id: int):
    rep = db.session.get(FaultReport, report_id)
    if rep is None or rep.status != "OPEN":
        return err("El reporte no existe o ya fue resuelto", 404)
    if rep.user_id != g.user.id and db.session.get(ReportConfirmation, (rep.id, g.user.id)) is None:
        db.session.add(ReportConfirmation(report_id=rep.id, user_id=g.user.id))
        db.session.commit()
    return jsonify(report_to_dict(rep, _confirmation_counts([rep.id]).get(rep.id, 0)))


def resolve_report(rep: FaultReport) -> None:
    rep.status = "RESOLVED"
    rep.resolved_at = naive_now()
    still_open = FaultReport.query.filter(FaultReport.charger_id == rep.charger_id, FaultReport.status == "OPEN",
                                          FaultReport.id != rep.id).count()
    charger = db.session.get(Charger, rep.charger_id)
    if charger and not still_open and charger.status == "MAINTENANCE":
        charger.status = "AVAILABLE"
    db.session.commit()


@bp.post("/reports/<int:report_id>/resolve")
@auth_required("OPERATOR")
def resolve(report_id: int):
    rep = db.session.get(FaultReport, report_id)
    if rep is None:
        return err("El reporte no existe", 404)
    station = db.session.get(Station, rep.station_id)
    if station is None or station.owner_id != g.user.id:
        return err("Solo el operador de esta estación puede resolver el reporte", 403)
    if rep.status == "OPEN":
        resolve_report(rep)
    return jsonify(report_to_dict(rep))


# ---------------------------------------------------------------------------
# Estadísticas del operador (también las usa el panel web)
# ---------------------------------------------------------------------------

CHARGE_EFFICIENCY = 0.85  # fracción de la potencia nominal que se entrega en promedio (estimación)


def operator_stats(owner: User, days: int = 7) -> dict:
    refresh_lifecycle()
    days = max(1, min(days, 90))
    now = naive_now()
    since = now - timedelta(days=days)
    stations = Station.query.filter_by(owner_id=owner.id).all()
    station_ids = [s.id for s in stations]
    chargers = {c.id: c for s in stations for c in s.chargers}
    reservations = Reservation.query.filter(Reservation.station_id.in_(station_ids),
                                            Reservation.start_time >= since).all() if station_ids else []
    by_status = {s: 0 for s in ALL_STATUSES}
    hourly = [0] * 24            # minutos reservados por hora del día (hora de Colombia, UTC-5)
    daily: dict[str, int] = {}
    energy = revenue = 0.0
    for r in reservations:
        by_status[r.status] = by_status.get(r.status, 0) + 1
        local_start = r.start_time - timedelta(hours=5)
        day = local_start.strftime("%Y-%m-%d")
        daily[day] = daily.get(day, 0) + 1
        if r.status in ("COMPLETED", "CHECKED_IN"):
            minute = local_start
            remaining = r.duration_minutes
            while remaining > 0:
                chunk = min(remaining, 60 - minute.minute)
                hourly[minute.hour] += chunk
                minute += timedelta(minutes=chunk)
                remaining -= chunk
            charger = chargers.get(r.charger_id)
            if charger and r.status == "COMPLETED":
                kwh = charger.power_kw * CHARGE_EFFICIENCY * r.duration_minutes / 60
                energy += kwh
                revenue += kwh * charger.price_per_kwh
    finished = by_status["COMPLETED"] + by_status["NO_SHOW"]
    open_reports = FaultReport.query.filter(FaultReport.station_id.in_(station_ids),
                                            FaultReport.status == "OPEN").count() if station_ids else 0
    resolved = FaultReport.query.filter(FaultReport.station_id.in_(station_ids), FaultReport.status == "RESOLVED",
                                        FaultReport.resolved_at >= since).all() if station_ids else []
    repair_hours = [(r.resolved_at - r.created_at).total_seconds() / 3600 for r in resolved if r.resolved_at]
    capacity_minutes = max(1, len(chargers)) * days * 24 * 60
    used_minutes = sum(hourly)
    labels = [(now - timedelta(hours=5) - timedelta(days=i)).strftime("%Y-%m-%d") for i in range(days - 1, -1, -1)]
    return {
        "days": days,
        "stations": len(stations),
        "chargers": len(chargers),
        "reservations": len(reservations),
        "byStatus": by_status,
        "noShowRatePercent": round(100 * by_status["NO_SHOW"] / finished) if finished else 0,
        "occupancyPercent": round(100 * used_minutes / capacity_minutes, 1),
        "estimatedEnergyKwh": round(energy, 1),
        "estimatedRevenueCop": round(revenue),
        "openReports": open_reports,
        "avgRepairHours": round(sum(repair_hours) / len(repair_hours), 1) if repair_hours else None,
        "hourlyMinutes": hourly,
        "daily": [{"date": d, "label": d[8:10] + "/" + d[5:7], "reservations": daily.get(d, 0)} for d in labels],
        "isEstimate": True,
    }


@bp.get("/operator/stats")
@auth_required("OPERATOR")
def stats():
    return jsonify(operator_stats(g.user, request.args.get("days", 7, type=int)))


@bp.get("/operator/reservations")
@auth_required("OPERATOR")
def operator_reservations():
    refresh_lifecycle()
    station_ids = [s.id for s in Station.query.filter_by(owner_id=g.user.id).all()]
    since = naive_now() - timedelta(days=1)
    items = Reservation.query.filter(Reservation.station_id.in_(station_ids),
                                     Reservation.start_time >= since).order_by(Reservation.start_time).all() \
        if station_ids else []
    return jsonify([r.to_dict() for r in items])


@bp.get("/operator/reports")
@auth_required("OPERATOR")
def operator_reports():
    station_ids = [s.id for s in Station.query.filter_by(owner_id=g.user.id).all()]
    reps = FaultReport.query.filter(FaultReport.station_id.in_(station_ids)).order_by(
        FaultReport.status.desc(), FaultReport.created_at.desc()).all() if station_ids else []
    counts = _confirmation_counts([r.id for r in reps])
    return jsonify([report_to_dict(r, counts.get(r.id, 0)) for r in reps])


def init_v2(app) -> None:
    """Crea las tablas nuevas, siembra datos de demostración y registra las rutas."""
    with app.app_context():
        db.create_all()
        seed_if_empty()
        app.config["VOLTIO_SECRET"] = secret_key()
    app.secret_key = app.config["VOLTIO_SECRET"]
    app.register_blueprint(bp)
