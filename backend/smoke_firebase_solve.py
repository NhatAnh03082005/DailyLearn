"""Exercise local Firebase authorization with an optional bounded live F20 test."""
import argparse
from dataclasses import replace
from http.client import HTTPConnection
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import os
import re
from threading import Thread
from urllib.request import Request, build_opener, ProxyHandler
import uuid

from .gemini_cli import configure_logging
from .gemini_config import backend_environment, parse_settings
from .gemini_gateway import GeminiGateway
from .gemini_solve import GeminiSolveProvider
from .gemini_types import CATALOG
from .solve_firebase import FirebaseSolveAccess, build_firebase_solve_service
from .solve_http import handle_solve_post
from .solve_service import DocumentScope, SolveError, SolveService


def expect_error(code, action):
    try:
        action()
    except SolveError as error:
        if error.code == code:
            return
        raise AssertionError(f"Expected {code}, received {error.code}") from None
    raise AssertionError(f"Expected {code}")


def run(live_model=None, prior_attempts=None, max_live_attempts=2):
    project = os.environ.get("FIREBASE_PROJECT_ID", "demo-dailylearn")
    auth_host = os.environ["FIREBASE_AUTH_EMULATOR_HOST"]
    firestore_host = os.environ["FIRESTORE_EMULATOR_HOST"]
    if project != "demo-dailylearn" or any(
        not re.fullmatch(r"127\.0\.0\.1:[0-9]{1,5}", host)
        for host in (auth_host, firestore_host)
    ):
        raise RuntimeError("Use the demo-dailylearn project and explicit 127.0.0.1 emulator hosts.")

    import firebase_admin
    from firebase_admin import auth
    from google.auth.credentials import AnonymousCredentials
    from google.cloud import firestore

    app = firebase_admin.initialize_app(options={"projectId": project, "httpTimeout": 10})
    firestore_client = firestore.Client(project=project, credentials=AnonymousCredentials())
    access = FirebaseSolveAccess(app, firestore_client)
    http = build_opener(ProxyHandler({}))

    def sign_up():
        test_id = uuid.uuid4().hex
        payload = {
            "email": f"{test_id}@example.invalid",
            "password": uuid.uuid4().hex,
            "returnSecureToken": True,
        }
        request = Request(
            f"http://{auth_host}/identitytoolkit.googleapis.com/v1/accounts:signUp?key=demo-dailylearn",
            json.dumps(payload).encode(),
            headers={"Content-Type": "application/json"},
        )
        with http.open(request, timeout=10) as response:
            user = json.load(response)
        return user["localId"], user["idToken"]

    first_uid, first_token = sign_up()
    other_uid, other_token = sign_up()
    assert access.verify_token(first_token) == first_uid
    assert access.verify_token(other_token) == other_uid
    expect_error("UNAUTHENTICATED", lambda: access.verify_token("malformed-token"))
    print("PASS: Firebase ID tokens verified for two emulator identities.")

    workspace_id, document_id = "math", "power-rule"
    workspace = firestore_client.collection("users").document(first_uid).collection("workspaces").document(workspace_id)
    workspace.set({"name": "Calculus"})
    document = workspace.collection("documents").document(document_id)
    document.set({
        "workspaceId": workspace_id, "documentId": document_id, "documentVersion": 1,
        "pageCount": 2, "indexStatus": "READY", "uploadStatus": "UPLOADED",
    })
    companion = workspace.collection("documents").document("practice")
    companion.set({
        "workspaceId": workspace_id, "documentId": "practice", "documentVersion": 3,
        "pageCount": 1, "indexStatus": "READY", "uploadStatus": "UPLOADED",
    })
    assert access.authorize(first_uid, workspace_id, ("practice", document_id)) == {
        document_id: DocumentScope(1, 2), "practice": DocumentScope(3, 1),
    }
    expect_error("FORBIDDEN", lambda: access.authorize(other_uid, workspace_id, (document_id,)))
    expect_error("FORBIDDEN", lambda: access.authorize(first_uid, workspace_id, ("unowned",)))
    document.update({"documentVersion": 2, "indexStatus": "PENDING"})
    expect_error("NOT_FOUND", lambda: access.authorize(first_uid, workspace_id, (document_id,)))
    document.update({"indexStatus": "READY"})
    assert access.authorize(first_uid, workspace_id, (document_id,)) == {document_id: DocumentScope(2, 2)}
    print("PASS: Firestore owner, missing document and current READY version enforced.")

    def must_not_run(*_):
        raise AssertionError("Retrieval or quota invoked without a model.")

    service = build_firebase_solve_service(
        app, firestore_client, search_scoped=must_not_run, reserve_request=must_not_run,
        gemini_live_authorized=False,
    )
    body = {"workspaceId": workspace_id, "documentIds": [document_id], "question": "Derivative of x²?"}
    expect_error("UNAVAILABLE", lambda: service.solve(f"Bearer {first_token}", body))
    expect_error("FORBIDDEN", lambda: service.solve(f"Bearer {other_token}", body))
    live_status = run_live_f20(access, first_uid, first_token, other_token, workspace_id, document_id,
                               live_model, prior_attempts, max_live_attempts) if live_model else True
    auth.update_user(first_uid, disabled=True, app=app)
    expect_error("UNAUTHENTICATED", lambda: service.solve(f"Bearer {first_token}", body))
    print("PASS: F20 rejects the disabled account and reports missing provider without sending a model request.")
    return 0 if live_status else 1


def run_live_f20(access, uid, token, other_token, workspace_id, document_id, model, prior_attempts, max_live_attempts):
    settings = parse_settings(backend_environment())
    budget = min(max_live_attempts, 10 - prior_attempts, settings.app_limits.rpd - prior_attempts,
                 settings.project_limits.rpd - prior_attempts)
    if model not in settings.models or model not in CATALOG or not CATALOG[model].free or budget < 1:
        print("BLOCKED: no remaining allowance or model is outside the configured Free Tier catalog.")
        return False
    gateway = GeminiGateway(replace(settings, models=(model,), fallback=False, max_attempts=1,
                                    app_limits=replace(settings.app_limits, rpd=budget)), live_authorized=True)
    if not gateway.configured:
        print("BLOCKED: the Free Tier gateway has no enabled credentials.")
        return False
    configure_logging()
    citation = {
        "documentId": document_id, "documentVersion": 2, "pageNumber": 2,
        "chunkId": "synthetic-power-rule",
        "excerpt": "Quy tắc lũy thừa: đạo hàm của x^n theo x là n*x^(n-1). Ví dụ, với n=2 thì kết quả là 2x.",
    }

    def retrieve(active_uid, request, sources):
        assert active_uid == uid and request.workspace_id == workspace_id
        assert sources == {document_id: DocumentScope(2, 2)}
        return [citation]

    reservations = []

    def admit(active_uid, active_workspace):
        assert (active_uid, active_workspace) == (uid, workspace_id)
        reservations.append((active_uid, active_workspace))
        if len(reservations) > budget:
            raise SolveError("QUOTA_EXCEEDED")

    service = SolveService(access.verify_token, access.authorize, retrieve, admit, GeminiSolveProvider(gateway))

    class Handler(BaseHTTPRequestHandler):
        def do_POST(self):
            if not handle_solve_post(self, service):
                self.send_error(404)

        def log_message(self, *_):
            pass

    with ThreadingHTTPServer(("127.0.0.1", 0), Handler) as server:
        thread = Thread(target=server.serve_forever, daemon=True)
        thread.start()

        def solve(question, documents, auth_token):
            connection = HTTPConnection("127.0.0.1", server.server_port, timeout=120)
            headers = {"Content-Type": "application/json"}
            if auth_token is not None:
                headers["Authorization"] = f"Bearer {auth_token}"
            try:
                request = {"workspaceId": workspace_id, "documentIds": documents, "question": question}
                connection.request("POST", "/v1/solve", json.dumps(request).encode("utf-8"), headers)
                response = connection.getresponse()
                return response.status, json.loads(response.read())
            finally:
                connection.close()

        try:
            question = "Tính đạo hàm của x^2 theo x. Hãy trình bày cách dùng nguồn và trích dẫn đoạn quy tắc đã cho."
            assert solve(question, [document_id], None)[0] == 401
            assert solve(question, [document_id], other_token)[0] == 403
            assert gateway.metrics()["attempts"] == 0
            print("PASS: /v1/solve rejects absent or out-of-scope Firebase authorization before dispatch.")
            cases = (
                (question, [document_id], "2x", [citation]),
                ("Tính đạo hàm của 3x^3 theo x và trình bày các bước.", [], "9x^2", []),
            )
            passed = True
            for prompt, documents, expected, expected_citations in cases[:budget]:
                status, payload = solve(prompt, documents, token)
                if status != 200:
                    print(json.dumps({"case": "f20", "status": status, "error": payload["error"]["code"]}))
                    return False
                if set(payload) != {"answer", "steps", "citations"}:
                    print(json.dumps({"case": "f20", "status": status, "contract_valid": False}))
                    return False
                normalized = re.sub(r"[\s${}\\()]", "", payload["answer"]).replace("²", "^2").rstrip(".")
                match = normalized in (expected, "y'=" + expected, "f'(x)=" + expected)
                valid = match and bool(payload["steps"]) and payload["citations"] == expected_citations
                print(json.dumps({"case": "f20", "status": status, "answer": payload["answer"], "correct": match,
                                  "steps": payload["steps"], "citations_match": payload["citations"] == expected_citations}))
                passed = passed and valid
            return passed
        finally:
            server.shutdown()
            thread.join()
            print(json.dumps({"f20_upstream_attempts": gateway.metrics()["attempts"]}))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--confirm-free-project", action="store_true")
    parser.add_argument("--live-model")
    parser.add_argument("--prior-attempts", type=int)
    parser.add_argument("--max-live-attempts", type=int, choices=(1, 2), default=2)
    args = parser.parse_args()
    if args.live_model and (not args.confirm_free_project or args.prior_attempts not in range(1, 10)):
        parser.error("Live F20 requires free-project confirmation and 1–9 prior attempts.")
    raise SystemExit(run(args.live_model, args.prior_attempts, args.max_live_attempts))
