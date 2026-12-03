"""
Panel web del operador (dueño de cargadores): /panel

Lo que ve un hotel, centro comercial o parqueadero aliado de Voltio:
- Resumen: reservas, ocupación, no-shows, energía e ingresos estimados, fallas abiertas.
- Estaciones y cargadores: cambiar el estado y descargar/imprimir el QR de cada cargador.
- Reservas de hoy y próximas.
- Fallas reportadas por los conductores (con foto) y botón para marcarlas como resueltas.

Usa la misma base de datos y la misma lógica que la API v2. Sesión con cookie firmada y
protección CSRF en los formularios.
"""
from __future__ import annotations

import secrets
from datetime import timedelta
from functools import wraps

from flask import Blueprint, abort, flash, redirect, render_template, request, session, url_for
from werkzeug.security import check_password_hash

from core import Reservation, db
from v2 import (
    CHARGER_STATUSES, Charger, FaultReport, Station, User, _confirmation_counts, _context_for, naive_now,
    operator_stats, refresh_lifecycle, resolve_report, station_to_dict,
)

bp = Blueprint("panel", __name__, url_prefix="/panel")

STATUS_LABELS = {
    "AVAILABLE": "Disponible", "OCCUPIED": "Ocupado", "RESERVED": "Reservado",
    "MAINTENANCE": "En mantenimiento", "OUT_OF_SERVICE": "Fuera de servicio",
    "ACTIVE": "Activa", "CHECKED_IN": "Cargando", "COMPLETED": "Completada",
    "CANCELLED": "Cancelada", "NO_SHOW": "No llegó", "OPEN": "Abierta", "RESOLVED": "Resuelta",
}
CONNECTOR_LABELS = {"TYPE_2": "Tipo 2", "CCS2": "CCS2", "CHADEMO": "CHAdeMO"}


def current_operator() -> User | None:
    uid = session.get("uid")
    user = db.session.get(User, uid) if uid else None
    return user if user and user.role == "OPERATOR" else None


def login_required(view):
    @wraps(view)
    def wrapper(*args, **kwargs):
        if current_operator() is None:
            return redirect(url_for("panel.login", next=request.path))
        return view(*args, **kwargs)
    return wrapper


def csrf_token() -> str:
    if "csrf" not in session:
        session["csrf"] = secrets.token_urlsafe(24)
    return session["csrf"]


@bp.before_request
def check_csrf():
    if request.method == "POST":
        sent = request.form.get("csrf", "")
        if not sent or not secrets.compare_digest(sent, session.get("csrf", "")):
            abort(400)


def cop(value) -> str:
    return "$" + f"{int(round(value or 0)):,}".replace(",", ".")


def local_dt(value, fmt="%d/%m %I:%M %p") -> str:
    return (value - timedelta(hours=5)).strftime(fmt).replace("AM", "a. m.").replace("PM", "p. m.") if value else ""


@bp.app_context_processor
def inject():
    return {"csrf_token": csrf_token, "label": lambda k: STATUS_LABELS.get(k, k),
            "connector": lambda k: CONNECTOR_LABELS.get(k, k), "cop": cop, "local_dt": local_dt}


@bp.route("/login", methods=["GET", "POST"])
def login():
    if request.method == "POST":
        user = User.query.filter_by(username=request.form.get("username", "").strip().lower()).first()
        if user is None or not check_password_hash(user.password_hash, request.form.get("password", "")):
            flash("Usuario o contraseña incorrectos.", "error")
        elif user.role != "OPERATOR":
            flash("Esta cuenta es de conductor. El panel es para operadores de estaciones.", "error")
        else:
            session.clear()
            session["uid"] = user.id
            target = request.args.get("next", "")
            return redirect(target if target.startswith("/panel") else url_for("panel.dashboard"))
    return render_template("panel/login.html")


@bp.post("/logout")
def logout():
    session.clear()
    return redirect(url_for("panel.login"))


@bp.get("/")
@login_required
def dashboard():
    user = current_operator()
    days = request.args.get("days", 7, type=int)
    stats = operator_stats(user, days)
    station_ids = [s.id for s in Station.query.filter_by(owner_id=user.id).all()]
    now = naive_now()
    upcoming = Reservation.query.filter(
        Reservation.station_id.in_(station_ids), Reservation.status.in_(("ACTIVE", "CHECKED_IN")),
        Reservation.start_time >= now - timedelta(hours=4)).order_by(Reservation.start_time).limit(6).all() \
        if station_ids else []
    open_reports = FaultReport.query.filter(FaultReport.station_id.in_(station_ids), FaultReport.status == "OPEN") \
        .order_by(FaultReport.created_at.desc()).limit(4).all() if station_ids else []
    chargers = {c.id: c for c in Charger.query.filter(Charger.station_id.in_(station_ids)).all()} if station_ids else {}
    return render_template("panel/dashboard.html", user=user, stats=stats, upcoming=upcoming,
                           open_reports=open_reports, chargers=chargers, active="dashboard")


@bp.get("/estaciones")
@login_required
def stations():
    user = current_operator()
    refresh_lifecycle()
    owned = Station.query.filter_by(owner_id=user.id).order_by(Station.id).all()
    reservations, counts = _context_for(owned)
    data = [station_to_dict(s, reservations, counts, include_qr=True) for s in owned]
    return render_template("panel/stations.html", user=user, stations=data, statuses=CHARGER_STATUSES,
                           active="stations")


@bp.post("/cargadores/<int:charger_id>/estado")
@login_required
def set_charger_status(charger_id: int):
    user = current_operator()
    charger = db.session.get(Charger, charger_id)
    if charger is None or charger.station.owner_id != user.id:
        abort(404)
    status = request.form.get("status", "")
    if status in CHARGER_STATUSES:
        charger.status = status
        db.session.commit()
        flash(f"{charger.station.name} · {charger.name}: {STATUS_LABELS[status]}.", "ok")
    return redirect(url_for("panel.stations") + f"#c{charger.id}")


@bp.get("/reservas")
@login_required
def reservations():
    user = current_operator()
    refresh_lifecycle()
    station_ids = [s.id for s in Station.query.filter_by(owner_id=user.id).all()]
    since = naive_now() - timedelta(days=2)
    items = Reservation.query.filter(Reservation.station_id.in_(station_ids), Reservation.start_time >= since) \
        .order_by(Reservation.start_time.desc()).all() if station_ids else []
    return render_template("panel/reservations.html", user=user, items=items, active="reservations")


@bp.get("/fallas")
@login_required
def reports():
    user = current_operator()
    station_ids = [s.id for s in Station.query.filter_by(owner_id=user.id).all()]
    items = FaultReport.query.filter(FaultReport.station_id.in_(station_ids)) \
        .order_by(FaultReport.status.asc(), FaultReport.created_at.desc()).all() if station_ids else []
    counts = _confirmation_counts([r.id for r in items])
    chargers = {c.id: c for c in Charger.query.filter(Charger.station_id.in_(station_ids)).all()} if station_ids else {}
    authors = {u.id: u for u in User.query.filter(User.id.in_({r.user_id for r in items})).all()} if items else {}
    return render_template("panel/reports.html", user=user, items=items, counts=counts, chargers=chargers,
                           authors=authors, active="reports")


@bp.post("/fallas/<int:report_id>/resolver")
@login_required
def resolve(report_id: int):
    user = current_operator()
    rep = db.session.get(FaultReport, report_id)
    if rep is None or db.session.get(Station, rep.station_id).owner_id != user.id:
        abort(404)
    if rep.status == "OPEN":
        resolve_report(rep)
        flash("Falla marcada como resuelta. El cargador vuelve a estar disponible.", "ok")
    return redirect(url_for("panel.reports"))


def init_panel(app) -> None:
    app.config.setdefault("SESSION_COOKIE_HTTPONLY", True)
    app.config.setdefault("SESSION_COOKIE_SAMESITE", "Lax")
    app.register_blueprint(bp)
