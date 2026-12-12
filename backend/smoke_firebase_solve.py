"""Exercise F20 Auth and metadata with local Firebase emulators only."""
import json
import os
import re
from urllib.request import Request, build_opener, ProxyHandler
import uuid

from .solve_firebase import FirebaseSolveAccess, build_firebase_solve_service
from .solve_service import DocumentScope, SolveError


def expect_error(code, action):
    try:
        action()
    except SolveError as error:
        if error.code == code:
            return
        raise AssertionError(f"Expected {code}, received {error.code}") from None
    raise AssertionError(f"Expected {code}")


def run():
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
    auth.update_user(first_uid, disabled=True, app=app)
    expect_error("UNAUTHENTICATED", lambda: service.solve(f"Bearer {first_token}", body))
    print("PASS: F20 rejects the disabled account and reports missing provider without sending a model request.")


if __name__ == "__main__":
    run()
