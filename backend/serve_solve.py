"""Run the signed-in F20 API on loopback for Android development."""
import argparse
from contextlib import nullcontext
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import os
from pathlib import Path
from threading import BoundedSemaphore

from backend.gemini_config import backend_environment, parse_settings
from backend.gemini_gateway import GeminiGateway
from backend.quota_service import QuotaStore
from backend.routed_solve_gateway import RoutedSolveGateway
from backend.solve_firebase import build_firebase_solve_service
from backend.solve_http import handle_solve_post
from backend.solve_pdf import FirebasePdfSearch
from backend.solve_service import SolveError
from backend.study_provider import GroqProvider, GroqSettings, StudyProviderRouter


class SolveServer(ThreadingHTTPServer):
    request_queue_size = 8

    def __init__(self, address, handler):
        super().__init__(address, handler)
        self.slots = BoundedSemaphore(8)

    def process_request(self, request, address):
        if not self.slots.acquire(blocking=False):
            self.shutdown_request(request)
            return
        try:
            super().process_request(request, address)
        except BaseException:
            self.slots.release()
            raise

    def process_request_thread(self, request, address):
        try:
            super().process_request_thread(request, address)
        finally:
            self.slots.release()


def make_handler(service):
    class Handler(BaseHTTPRequestHandler):
        def setup(self):
            super().setup()
            self.connection.settimeout(10)

        def do_POST(self):
            if not handle_solve_post(self, service):
                self.send_error(404)

        def log_message(self, *_):
            pass

    return Handler


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=8082)
    parser.add_argument("--database", type=Path, default=Path(__file__).parent / ".seminar-data" / "uploads.sqlite3")
    parser.add_argument("--storage-bucket", help="Firebase Storage bucket used by Android.")
    args = parser.parse_args()
    if not 1 <= args.port <= 65535:
        parser.error("Specify a valid port.")

    import firebase_admin
    from firebase_admin import firestore

    project_id = os.environ.get("FIREBASE_PROJECT_ID")
    auth_host = os.environ.get("FIREBASE_AUTH_EMULATOR_HOST")
    firestore_host = os.environ.get("FIRESTORE_EMULATOR_HOST")
    if not project_id or bool(auth_host) != bool(firestore_host) or (auth_host and not project_id.startswith("demo-")):
        parser.error("Configure matching Firebase Auth and Firestore projects before starting F20.")
    if auth_host:
        from google.auth.credentials import AnonymousCredentials
        from google.cloud.firestore import Client

        app = firebase_admin.initialize_app(options={"projectId": project_id, "httpTimeout": 10})
        client = Client(project=project_id, credentials=AnonymousCredentials())
    else:
        app = firebase_admin.initialize_app(options={"projectId": project_id, "httpTimeout": 10})
        client = firestore.client(app)

    environment = backend_environment()
    gateway = GeminiGateway(parse_settings(environment), live_authorized=(
        os.environ.get("DAILYLEARN_GEMINI_FREE_PROJECT_CONFIRMED") == "1"
    ))
    groq = GroqSettings.parse(environment)
    groq_configured = groq.confirmed and bool(groq.key)
    if not gateway.configured and not groq_configured:
        parser.error("Configure a confirmed Free Tier provider for F20.")

    search = None
    storage_host = os.environ.get("FIREBASE_STORAGE_EMULATOR_HOST")
    if (auth_host and storage_host) or (not auth_host and args.storage_bucket):
        from backend.embeddings import MultilingualEncoder
        from google.cloud import storage

        bucket = args.storage_bucket or f"{project_id}.appspot.com"
        if auth_host:
            if "://" in storage_host:
                parser.error("Set FIREBASE_STORAGE_EMULATOR_HOST to host:port.")
            os.environ["STORAGE_EMULATOR_HOST"] = f"http://{storage_host}"
            storage_client = storage.Client(project=project_id, credentials=AnonymousCredentials())
        else:
            storage_client = storage.Client(project=project_id, credentials=app.credential.get_credential())
        search = FirebasePdfSearch(client, storage_client.bucket(bucket), MultilingualEncoder)

    def search_scoped(*params):
        if search is None:
            raise SolveError("UNAVAILABLE")
        return search(*params)

    quota = QuotaStore(args.database)
    active_gateway = nullcontext(gateway)
    if groq_configured:
        router = StudyProviderRouter(
            GroqProvider(groq.key, free_confirmed=True, timeout=groq.timeout, retries=groq.retries),
            gateway, fast_model=groq.fast_model, reasoning_model=groq.reasoning_model, fallback=groq.fallback,
        )
        active_gateway = RoutedSolveGateway(router)
    with active_gateway as provider_gateway:
        service = build_firebase_solve_service(
            app, client, search_scoped=search_scoped, reserve_request=quota.reserve_request,
            gemini_gateway=provider_gateway, require_index=False,
        )
        with SolveServer(("127.0.0.1", args.port), make_handler(service)) as server:
            print(f"F20 listening on http://127.0.0.1:{server.server_port}", flush=True)
            server.serve_forever()


if __name__ == "__main__":
    main()
