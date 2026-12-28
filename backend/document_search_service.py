"""Permission checks and result validation for authenticated document search."""

from dataclasses import dataclass

from .solve_service import SolveError, SolveService, valid_id, valid_text


@dataclass(frozen=True)
class DocumentSearchRequest:
    workspace_id: str
    versions: dict[str, int]
    query: str


class DocumentSearchService:
    def __init__(self, access, repository):
        self.access = access
        self.repository = repository

    def authenticate(self, authorization):
        scheme, _, token = (authorization or "").partition(" ")
        if scheme.lower() != "bearer" or not token or len(token) > 8192 or any(c.isspace() for c in token):
            raise SolveError("UNAUTHENTICATED")
        uid = self.access.verify_token(token)
        if not valid_id(uid):
            raise SolveError("UNAUTHENTICATED")
        return uid

    def search(self, uid, request):
        if (not valid_id(request.workspace_id) or not valid_text(request.query, 4_000)
                or not 1 <= len(request.versions) <= 20
                or not all(valid_id(key) and type(version) is int and version >= 1
                           for key, version in request.versions.items())):
            raise SolveError("INVALID_INPUT")
        ids = tuple(request.versions)
        current = self.access.authorize(uid, request.workspace_id, ids)
        if set(current) != set(ids):
            raise SolveError("FORBIDDEN")
        if any(current[key].version != expected for key, expected in request.versions.items()):
            raise SolveError("NOT_FOUND")
        results, coverage = self.repository.search(uid, request.workspace_id, current, request.query.strip())
        if self.access.authorize(uid, request.workspace_id, ids) != current:
            raise SolveError("NOT_FOUND")
        for source in results:
            SolveService.validate_source(source, current)
        return {"hits": results, "coverage": coverage}

    def prepare_index(self, uid, workspace, document_id, version):
        if not valid_id(workspace) or not valid_id(document_id) or type(version) is not int or version < 1:
            raise SolveError("INVALID_INPUT")
        scope = self.access.authorize(uid, workspace, (document_id,))
        bounds = scope.get(document_id)
        if bounds is None:
            raise SolveError("FORBIDDEN")
        if bounds.version != version:
            raise SolveError("NOT_FOUND")
        return self.repository.prepare_index(uid, workspace, document_id, bounds)
