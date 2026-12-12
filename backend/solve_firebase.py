"""Firebase adapters for composition in the shared backend."""
from .solve_service import DocumentScope, SolveError


class FirebaseSolveAccess:
    def __init__(self, app, firestore_client):
        self.app = app
        self.firestore = firestore_client

    def verify_token(self, token):
        from firebase_admin import auth, exceptions

        try:
            return auth.verify_id_token(token, app=self.app, check_revoked=True)["uid"]
        except (auth.InvalidIdTokenError, auth.RevokedIdTokenError, auth.UserDisabledError, auth.UserNotFoundError):
            raise SolveError("UNAUTHENTICATED") from None
        except exceptions.FirebaseError:
            raise SolveError("UNAVAILABLE") from None

    def authorize(self, uid, workspace_id, document_ids):
        workspace = self.firestore.collection("users").document(uid).collection("workspaces").document(workspace_id)
        try:
            if not workspace.get(timeout=5).exists:
                raise SolveError("FORBIDDEN")
            documents = workspace.collection("documents")
            scope = {}
            for document_id in document_ids:
                snapshot = documents.document(document_id).get(timeout=5)
                if not snapshot.exists:
                    raise SolveError("FORBIDDEN")
                data = snapshot.to_dict()
                version, pages = data.get("documentVersion"), data.get("pageCount")
                if (data.get("documentId") != document_id or data.get("workspaceId") != workspace_id
                        or data.get("indexStatus") != "READY" or type(version) is not int or version < 1
                        or type(pages) is not int or pages < 1):
                    raise SolveError("NOT_FOUND")
                scope[document_id] = DocumentScope(version, pages)
            return scope
        except SolveError:
            raise
        except Exception:
            raise SolveError("UNAVAILABLE") from None
