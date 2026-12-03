"""Pruebas de la API v2 y del panel: seguridad, roles, aliadas, QR, ciclo de vida, reportes y estadísticas."""
import base64
import re
import unittest
from datetime import datetime, timedelta, timezone

from app import create_app, db
from core import Reservation
from v2 import Charger


def iso(dt: datetime) -> str:
    return dt.astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


JPEG = b"\xff\xd8\xff\xe0" + b"0" * 200


class V2TestCase(unittest.TestCase):
    def setUp(self):
        self.app = create_app("sqlite:///:memory:")
        self.app.config["TESTING"] = True
        self.client = self.app.test_client()
        self.ctx = self.app.app_context()
        self.ctx.push()
        self.ana = self.login("ana")
        self.carlos = self.login("carlos")
        self.op = self.login("operador")

    def tearDown(self):
        db.session.remove()
        db.drop_all()
        self.ctx.pop()

    def login(self, username, password="1234"):
        res = self.client.post("/api/v2/auth/login", json={"username": username, "password": password})
        self.assertEqual(res.status_code, 200, res.get_json())
        return {"Authorization": "Bearer " + res.get_json()["token"]}

    def reserve(self, headers, charger_id=11, minutes_ahead=60, duration=30):
        start = datetime.now(timezone.utc) + timedelta(minutes=minutes_ahead)
        return self.client.post("/api/v2/reservations", headers=headers, json={
            "chargerId": charger_id, "startTime": iso(start), "durationMinutes": duration, "vehiclePlate": "ABC123"})

    # --- Cuentas y seguridad -------------------------------------------------
    def test_login_register_and_token(self):
        bad = self.client.post("/api/v2/auth/login", json={"username": "ana", "password": "x"})
        self.assertEqual(bad.status_code, 401)
        res = self.client.post("/api/v2/auth/register",
                               json={"username": "laura", "fullName": "Laura Díaz", "password": "secreta"})
        self.assertEqual(res.status_code, 201)
        self.assertEqual(res.get_json()["user"]["role"], "DRIVER")
        dup = self.client.post("/api/v2/auth/register",
                               json={"username": "laura", "fullName": "Laura Díaz", "password": "secreta"})
        self.assertEqual(dup.status_code, 409)
        me = self.client.get("/api/v2/me", headers={"Authorization": "Bearer " + res.get_json()["token"]})
        self.assertEqual(me.get_json()["username"], "laura")
        self.assertEqual(self.client.get("/api/v2/me").status_code, 401)
        self.assertEqual(self.client.get("/api/v2/me", headers={"Authorization": "Bearer falso"}).status_code, 401)

    def test_reservations_are_private(self):
        rid = self.reserve(self.ana).get_json()["id"]
        self.assertEqual(self.client.get("/api/v2/reservations").status_code, 401)
        self.assertEqual(len(self.client.get("/api/v2/reservations", headers=self.carlos).get_json()), 0)
        self.assertEqual(self.client.delete(f"/api/v2/reservations/{rid}", headers=self.carlos).status_code, 404)
        self.assertEqual(self.client.patch(f"/api/v2/reservations/{rid}", headers=self.carlos,
                                           json={"status": "CANCELLED"}).status_code, 404)
        mine = self.client.get("/api/v2/reservations", headers=self.ana).get_json()
        self.assertEqual([r["id"] for r in mine], [rid])
        self.assertEqual(mine[0]["userId"], "ana")  # el dueño lo pone el token, no el cliente

    # --- Estaciones aliadas y de la comunidad ---------------------------------
    def test_stations_have_coordinates_and_partner_flag(self):
        stations = self.client.get("/api/v2/stations").get_json()
        self.assertEqual(len(stations), 8)
        hub = stations[0]
        self.assertTrue(hub["isPartner"])
        self.assertIsNotNone(hub["latitude"])
        self.assertEqual(hub["availabilitySource"], "RESERVATIONS_AND_REPORTS")
        self.assertNotIn("qrToken", hub["chargers"][0])  # el QR solo lo ve el operador
        self.assertFalse(stations[1]["isPartner"])

    def test_community_station_cannot_be_reserved(self):
        res = self.reserve(self.ana, charger_id=21)
        self.assertEqual(res.status_code, 409)
        self.assertIn("comunidad", res.get_json()["error"])

    def test_conflict_and_reserved_availability(self):
        self.assertEqual(self.reserve(self.ana, minutes_ahead=20).status_code, 201)
        self.assertEqual(self.reserve(self.carlos, minutes_ahead=30).status_code, 409)
        hub = self.client.get("/api/v2/stations/1").get_json()
        a1 = next(c for c in hub["chargers"] if c["id"] == 11)
        self.assertEqual(a1["availability"], "RESERVED")

    # --- Llegada con QR y ciclo de vida -------------------------------------------
    def test_check_in_with_qr(self):
        rid = self.reserve(self.ana, minutes_ahead=10).get_json()["id"]
        wrong = self.client.post(f"/api/v2/reservations/{rid}/check-in", headers=self.ana, json={"qrToken": "nope"})
        self.assertEqual(wrong.status_code, 400)
        token = db.session.get(Charger, 11).qr_token
        ok = self.client.post(f"/api/v2/reservations/{rid}/check-in", headers=self.ana, json={"qrToken": token})
        self.assertEqual(ok.status_code, 200)
        self.assertEqual(ok.get_json()["status"], "CHECKED_IN")
        done = self.client.post(f"/api/v2/reservations/{rid}/finish", headers=self.ana)
        self.assertEqual(done.get_json()["status"], "COMPLETED")

    def test_check_in_too_early_is_rejected(self):
        rid = self.reserve(self.ana, minutes_ahead=120).get_json()["id"]
        token = db.session.get(Charger, 11).qr_token
        res = self.client.post(f"/api/v2/reservations/{rid}/check-in", headers=self.ana, json={"qrToken": token})
        self.assertEqual(res.status_code, 409)

    def test_no_show_frees_the_charger(self):
        rid = self.reserve(self.ana, minutes_ahead=60).get_json()["id"]
        reservation = db.session.get(Reservation, rid)
        reservation.start_time = datetime.now(timezone.utc).replace(tzinfo=None) - timedelta(minutes=20)  # llegó tarde y no confirmó
        db.session.commit()
        mine = self.client.get("/api/v2/reservations", headers=self.ana).get_json()
        self.assertEqual(mine[0]["status"], "NO_SHOW")
        self.assertEqual(self.reserve(self.carlos, minutes_ahead=5).status_code, 201)

    # --- Reportes compartidos ---------------------------------------------------
    def test_fault_report_is_shared_and_resolved_by_operator(self):
        res = self.client.post("/api/v2/reports", headers=self.ana, json={
            "chargerId": 13, "description": "La pantalla no enciende y no carga",
            "photoBase64": base64.b64encode(JPEG).decode()})
        self.assertEqual(res.status_code, 201)
        rep = res.get_json()
        self.assertTrue(rep["hasPhoto"])
        # Carlos (otro conductor) ve el cargador en mantenimiento y confirma la falla
        hub = self.client.get("/api/v2/stations/1").get_json()
        b1 = next(c for c in hub["chargers"] if c["id"] == 13)
        self.assertEqual(b1["availability"], "MAINTENANCE")
        self.assertEqual(b1["openReports"], 1)
        self.assertEqual(self.reserve(self.carlos, charger_id=13).status_code, 409)
        confirmed = self.client.post(f"/api/v2/reports/{rep['id']}/confirm", headers=self.carlos).get_json()
        self.assertEqual(confirmed["confirmations"], 1)
        self.assertEqual(self.client.get(f"/api/v2/reports/{rep['id']}/photo").data, JPEG)
        # Un conductor no puede resolver; el operador sí
        self.assertEqual(self.client.post(f"/api/v2/reports/{rep['id']}/resolve", headers=self.carlos).status_code, 403)
        resolved = self.client.post(f"/api/v2/reports/{rep['id']}/resolve", headers=self.op).get_json()
        self.assertEqual(resolved["status"], "RESOLVED")
        self.assertEqual(db.session.get(Charger, 13).status, "AVAILABLE")

    def test_report_validation(self):
        res = self.client.post("/api/v2/reports", headers=self.ana, json={
            "chargerId": 13, "description": "corto", "photoBase64": "no-es-base64!"})
        self.assertEqual(res.status_code, 400)
        self.assertIn("description", res.get_json()["fields"])
        self.assertIn("photoBase64", res.get_json()["fields"])

    # --- Operador -----------------------------------------------------------------
    def test_operator_permissions_and_stats(self):
        self.assertEqual(self.client.get("/api/v2/operator/stats", headers=self.ana).status_code, 403)
        self.assertEqual(self.client.put("/api/v2/chargers/21", headers=self.op,
                                         json={"status": "AVAILABLE"}).status_code, 403)  # estación ajena
        upd = self.client.put("/api/v2/chargers/11", headers=self.op, json={"pricePerKwh": 1800})
        self.assertEqual(upd.status_code, 200)
        rid = self.reserve(self.ana, minutes_ahead=10, duration=60).get_json()["id"]
        token = db.session.get(Charger, 11).qr_token
        self.client.post(f"/api/v2/reservations/{rid}/check-in", headers=self.ana, json={"qrToken": token})
        self.client.post(f"/api/v2/reservations/{rid}/finish", headers=self.ana)
        stats = self.client.get("/api/v2/operator/stats", headers=self.op).get_json()
        self.assertEqual(stats["reservations"], 1)
        self.assertEqual(stats["byStatus"]["COMPLETED"], 1)
        self.assertAlmostEqual(stats["estimatedEnergyKwh"], 102.0)  # 120 kW × 0,85 × 1 h
        self.assertEqual(stats["estimatedRevenueCop"], 183600)       # 102 kWh × $1.800
        stations = self.client.get("/api/v2/operator/stations", headers=self.op).get_json()
        self.assertEqual(len(stations), 4)
        self.assertIn("qrToken", stations[0]["chargers"][0])

    def test_v1_still_works(self):
        start = datetime.now(timezone.utc) + timedelta(hours=1)
        res = self.client.post("/api/reservations", json={
            "userId": "ana", "stationId": 1, "stationName": "Hub", "chargerId": 14, "chargerName": "B2",
            "startTime": iso(start), "durationMinutes": 30, "vehiclePlate": "ABC123"})
        self.assertEqual(res.status_code, 201)

    # --- Panel web ------------------------------------------------------------
    def test_panel_login_and_pages(self):
        self.assertEqual(self.client.get("/panel/").status_code, 302)
        page = self.client.get("/panel/login").get_data(as_text=True)
        csrf = re.search(r'name="csrf" value="([^"]+)"', page).group(1)
        no_csrf = self.client.post("/panel/login", data={"username": "operador", "password": "1234"})
        self.assertEqual(no_csrf.status_code, 400)
        driver = self.client.post("/panel/login", data={"username": "ana", "password": "1234", "csrf": csrf})
        self.assertIn("conductor", driver.get_data(as_text=True))
        ok = self.client.post("/panel/login", data={"username": "operador", "password": "1234", "csrf": csrf})
        self.assertEqual(ok.status_code, 302)
        for path in ("/panel/", "/panel/estaciones", "/panel/reservas", "/panel/fallas"):
            self.assertEqual(self.client.get(path).status_code, 200, path)
        self.assertIn("Hub Centro Cívico", self.client.get("/panel/estaciones").get_data(as_text=True))


if __name__ == "__main__":
    unittest.main()
