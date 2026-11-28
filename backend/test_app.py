"""Pruebas de la API de reservas (python -m unittest test_app -v). Usan SQLite en memoria."""
import unittest
from datetime import datetime, timedelta, timezone

from app import create_app, db


def iso(dt: datetime) -> str:
    return dt.astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


class ReservationApiTest(unittest.TestCase):

    def setUp(self):
        self.app = create_app("sqlite:///:memory:")
        self.client = self.app.test_client()
        self.start = datetime.now(timezone.utc).replace(microsecond=0) + timedelta(hours=2)

    def tearDown(self):
        with self.app.app_context():
            db.drop_all()

    def payload(self, **overrides):
        body = {
            "userId": "ana", "stationId": 1, "stationName": "Hub Centro Cívico",
            "chargerId": 11, "chargerName": "Cargador A1", "startTime": iso(self.start),
            "durationMinutes": 60, "vehiclePlate": "abc-123", "notes": "Llego puntual",
        }
        body.update(overrides)
        return body

    def test_full_crud(self):
        # POST
        created = self.client.post("/api/reservations", json=self.payload())
        self.assertEqual(created.status_code, 201)
        data = created.get_json()
        self.assertEqual(data["vehiclePlate"], "ABC123")
        self.assertEqual(data["status"], "ACTIVE")
        rid = data["id"]

        # GET lista filtrada por usuario
        self.assertEqual(len(self.client.get("/api/reservations?userId=ana").get_json()), 1)
        self.assertEqual(len(self.client.get("/api/reservations?userId=carlos").get_json()), 0)

        # PUT
        updated = self.client.put(f"/api/reservations/{rid}", json=self.payload(durationMinutes=90))
        self.assertEqual(updated.status_code, 200)
        self.assertEqual(updated.get_json()["durationMinutes"], 90)

        # PATCH (cancelar)
        cancelled = self.client.patch(f"/api/reservations/{rid}", json={"status": "CANCELLED"})
        self.assertEqual(cancelled.get_json()["status"], "CANCELLED")

        # DELETE
        self.assertEqual(self.client.delete(f"/api/reservations/{rid}").status_code, 200)
        self.assertEqual(self.client.get(f"/api/reservations/{rid}").status_code, 404)

    def test_validation_errors(self):
        response = self.client.post("/api/reservations", json=self.payload(
            vehiclePlate="12", durationMinutes=500, startTime=iso(self.start - timedelta(days=1))))
        self.assertEqual(response.status_code, 400)
        fields = response.get_json()["fields"]
        self.assertIn("vehiclePlate", fields)
        self.assertIn("durationMinutes", fields)
        self.assertIn("startTime", fields)
        self.assertEqual(self.client.post("/api/reservations", data="x").status_code, 400)

    def test_overlapping_reservation_is_rejected(self):
        self.assertEqual(self.client.post("/api/reservations", json=self.payload()).status_code, 201)
        overlap = self.client.post("/api/reservations", json=self.payload(
            userId="carlos", startTime=iso(self.start + timedelta(minutes=30))))
        self.assertEqual(overlap.status_code, 409)
        # Otro cargador o un horario posterior sí se permite
        other = self.client.post("/api/reservations", json=self.payload(chargerId=12, chargerName="A2"))
        self.assertEqual(other.status_code, 201)
        later = self.client.post("/api/reservations", json=self.payload(
            startTime=iso(self.start + timedelta(minutes=60))))
        self.assertEqual(later.status_code, 201)

    def test_cancelled_reservation_frees_the_slot(self):
        rid = self.client.post("/api/reservations", json=self.payload()).get_json()["id"]
        self.client.patch(f"/api/reservations/{rid}", json={"status": "CANCELLED"})
        again = self.client.post("/api/reservations", json=self.payload(userId="carlos"))
        self.assertEqual(again.status_code, 201)

    def test_unknown_reservation(self):
        self.assertEqual(self.client.put("/api/reservations/999", json=self.payload()).status_code, 404)
        self.assertEqual(self.client.delete("/api/reservations/999").status_code, 404)


if __name__ == "__main__":
    unittest.main()
