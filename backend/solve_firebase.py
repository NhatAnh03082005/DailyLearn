"""Firebase adapters for composition in the shared backend."""
import os

from .gemini_config import ConfigurationError
from .gemini_solve import GeminiSolveProvider, build_gemini_provider
from .solve_service import DocumentScope, SolveError, SolveService


def build_firebase_solve_service(app, firestore_client, *, search_scoped, reserve_request,
                                 gemini_live_authorized=None, gemini_gateway=None, require_index=True):
    """Compose with the shared host's scoped index and atomic quota reservation."""
    auth_emulated = bool(os.environ.get("FIREBASE_AUTH_EMULATOR_HOST"))
    firestore_emulated = bool(os.environ.get("FIRESTORE_EMULATOR_HOST"))
    if auth_emulated != firestore_emulated or (auth_emulated and not app.project_id.startswith("demo-")):
        raise ValueError("Use Auth and Firestore emulators together with a demo Firebase project.")
    if not app.project_id or firestore_client.project != app.project_id:
        raise ValueError("Firebase Auth and Firestore must use the same project.")
    access = FirebaseSolveAccess(app, firestore_client, require_index=require_index)

    def retrieve(uid, request, scope):
        versions = {document_id: document.version for document_id, document in scope.items()}
        return search_scoped(uid, request.workspace_id, request.question, versions)

    def admit(uid, workspace_id):
        result = reserve_request(uid, workspace_id)
        if result is False:
            raise SolveError("QUOTA_EXCEEDED")
        if result is not True:
            raise SolveError("UNAVAILABLE")

    if gemini_gateway is not None:
        if gemini_live_authorized is not None:
            raise ValueError("Configure provider authorization when constructing the shared gateway.")
        if not gemini_gateway.settings.free_only:
            raise ConfigurationError("F20 requires AI_FREE_TIER_ONLY=true.")
        provider = GeminiSolveProvider(gemini_gateway)
    else:
        if gemini_live_authorized is None:
            gemini_live_authorized = os.environ.get("DAILYLEARN_GEMINI_FREE_PROJECT_CONFIRMED") == "1"
        provider = build_gemini_provider(live_authorized=gemini_live_authorized)
    return SolveService(access.verify_token, access.authorize, retrieve, admit, provider)


class FirebaseSolveAccess:
    def __init__(self, app, firestore_client, *, require_index=True):
        self.app = app
        self.firestore = firestore_client
        self.require_index = require_index

    def verify_token(self, token):
        return self.verified_claims(token)["uid"]

    def verified_claims(self, token):
        from firebase_admin import auth, exceptions

        try:
            return auth.verify_id_token(token, app=self.app, check_revoked=True)
        except auth.CertificateFetchError:
            raise SolveError("UNAVAILABLE") from None
        except (auth.InvalidIdTokenError, auth.ExpiredIdTokenError, auth.RevokedIdTokenError,
                auth.UserDisabledError, auth.UserNotFoundError):
            raise SolveError("UNAUTHENTICATED") from None
        except exceptions.FirebaseError:
            raise SolveError("UNAVAILABLE") from None

    def authorize(self, uid, workspace_id, document_ids):
        workspace = self.firestore.collection("users").document(uid).collection("workspaces").document(workspace_id)
        try:
            collection = workspace.collection("documents")
            documents = {doc_id: collection.document(doc_id) for doc_id in document_ids}
            refs = [workspace, *documents.values()]
            snapshots = {
                snapshot.reference.path: snapshot for snapshot in self.firestore.get_all(refs, retry=None, timeout=5)
                if snapshot is not None and snapshot.exists
            }
            if workspace.path not in snapshots:
                raise SolveError("FORBIDDEN")
            scope = {}
            for document_id, reference in documents.items():
                snapshot = snapshots.get(reference.path)
                if snapshot is None:
                    raise SolveError("FORBIDDEN")
                data = snapshot.to_dict()
                version, pages = data.get("documentVersion"), data.get("pageCount")
                if (data.get("documentId") != document_id or data.get("workspaceId") != workspace_id
                        or data.get("uploadStatus") != "UPLOADED" or data.get("deletedAtMillis") is not None
                        or (self.require_index and data.get("indexStatus") != "READY")
                        or type(version) is not int or version < 1
                        or type(pages) is not int or pages < 1):
                    raise SolveError("NOT_FOUND")
                scope[document_id] = DocumentScope(version, pages)
            return scope
        except SolveError:
            raise
        except Exception:
            raise SolveError("UNAVAILABLE") from None
