import unittest

from fastapi import FastAPI
from fastapi.testclient import TestClient

from backend.serve_production import create_production_app, register_solve
from backend.solve_service import SolveError


class Service:
    def solve(self, authorization, body):
        if authorization != "Bearer good":
            raise SolveError("UNAUTHENTICATED")
        if body.get("busy"):
            raise SolveError("QUOTA_EXCEEDED", retry_after=1.2)
        return {"action": "solve"}

    def hint(self, _authorization, _body):
        return {"action": "hint"}


class ProductionSolveTest(unittest.TestCase):
    def setUp(self):
        app = FastAPI()
        register_solve(app, Service())
        self.http = TestClient(app)

    def post(self, path="/v1/solve", token="good", **options):
        return self.http.post(path, headers={"Authorization": f"Bearer {token}"}, **options)

    def test_routes_and_errors(self):
        self.assertEqual({"action": "solve"}, self.post(json={}).json())
        self.assertEqual({"action": "hint"}, self.post("/v1/solve/hint", json={}).json())
        self.assertEqual(401, self.post(token="bad", json={}).status_code)
        busy = self.post(json={"busy": True})
        self.assertEqual((429, "2"), (busy.status_code, busy.headers["retry-after"]))

    def test_rejects_malformed_bodies(self):
        self.assertEqual(400, self.post(content=b"{}", ).status_code)
        self.assertEqual(400, self.post(json={"text": "x" * 40_000}).status_code)
        duplicate = self.http.post("/v1/solve", content=b'{"a":1,"a":2}', headers={"Content-Type": "application/json"})
        self.assertEqual(400, duplicate.status_code)

    def test_refuses_demo_settings(self):
        from unittest.mock import patch

        for settings in ({"FIREBASE_PROJECT_ID": "demo-dailylearn"},
                         {"FIREBASE_PROJECT_ID": "real", "FIRESTORE_EMULATOR_HOST": "127.0.0.1:8080"}):
            with patch.dict("os.environ", settings, clear=True), self.assertRaises(RuntimeError):
                create_production_app()


if __name__ == "__main__":
    unittest.main()
