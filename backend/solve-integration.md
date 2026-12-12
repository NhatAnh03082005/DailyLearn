# F20 backend integration

The existing search HTTP host can call `backend.solve_http.handle_solve_post(self, service)`
first in `do_POST` and return on True. Run the host with the repository root on the
Python import path. This module has no standalone server. The host should enforce
a socket read deadline and avoid logging request bodies or authorization headers.

Construct `build_firebase_solve_service(admin_app, firestore_client,
search_scoped=search, reserve_request=reserve)` once at host startup. The host
supplies an Admin app and Firestore client for the same project. In emulator
mode configure both emulator hosts and a demo project. Workspace and document
metadata are loaded together with a bounded Firestore RPC on each scope check.
The adapter expects a persisted workspace and student-owned documents with
`UPLOADED` and `READY` status. The public request still uses the contract in
[`docs/contracts.md`](../docs/contracts.md).

- `search(uid, workspace_id, question, versions_by_document_id)` queries the
  authenticated index and returns a ranked list of citation dictionaries.
  Use the supplied UID and current version constraints as index filters. The
  existing seminar SQLite index uses a shared workspace and needs a UID-aware
  index integration for this adapter.
- `reserve(uid, workspace_id)` returns exactly `True` after an atomic
  reservation or `False` when exhausted. The service maps denial to
  `QUOTA_EXCEEDED` and unexpected failures to `UNAVAILABLE`. The quota owner
  decides retry and accounting semantics on the shared service.

`JsonModelProvider.from_environment()` uses the existing F07 convention
`AI_BASE_URL` (API base before /chat/completions), `AI_MODEL` and `AI_API_KEY`.
Keep values on the server. With the three variables empty, authenticated
requests return `UNAVAILABLE`. Partial configuration fails at startup with the
missing variable names. Use an approved Chat Completions-compatible endpoint
and model that support `response_format: {"type":"json_object"}`. Integration
with F07 and other consumers requires owner review.
The synchronous provider has a socket timeout and does not offer cancellation after
dispatch. The host should provision bounded worker concurrency.

Run `python -m unittest backend.test_solve -v` from the repository root.
For the separate Firebase smoke, use `python -m backend.smoke_firebase_solve`
with Auth and Firestore emulators and the host's Python dependencies. See the
[team handoff](../docs/assessment-integration-handoff.md) for setup and the
full signed-in demonstration.
