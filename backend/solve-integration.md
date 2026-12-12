# F20 backend integration

The existing search HTTP host can call `backend.solve_http.handle_solve_post(self, service)`
first in `do_POST` and return on True. Run the host with the repository root on the
Python import path. This module has no standalone server. The host should enforce
a socket read deadline and avoid logging request bodies or authorization headers.

Construct `build_firebase_solve_service(admin_app, firestore_client,
search_scoped=search, reserve_request=reserve)` once at host startup. The host
supplies an Admin app and Firestore client for the same project. In emulator
mode configure both emulator hosts and a demo project. Service construction
rejects mismatched project IDs before serving requests. Workspace and document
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

F20 now uses the [shared Gemini gateway](gemini-gateway.md), with server-side
`GEMINI_API_KEYS` and an ordered `AI_MODELS` list. Start the combined host through
the Gemini CLI wrapper; the wrapper loads the local environment before Firebase
initialization. Embedded callers can pass `gemini_live_authorized=True` to
`build_firebase_solve_service` after confirming the selected project is unbilled.
If the host already owns a process-wide gateway for other features, pass it as
`gemini_gateway=gateway` and configure authorization on that instance. F20
requires a Free Tier gateway in either mode.
An unconfigured gateway returns `UNAVAILABLE` before retrieval or quota use.
Google quota exhaustion maps to `QUOTA_EXCEEDED` with a `Retry-After` header
when available. The per-user quota reservation remains a separate host concern.

The shared async API supports cancellation with a request deadline. F20
currently bridges it into the synchronous HTTP host, which should bound socket
reads and worker concurrency. A client disconnect may happen after the host
dispatches a model call. F07 and other feature consumers can adopt the shared
interface with their owners; their feature implementations are independent.

Run `python -m unittest backend.test_solve -v` from the repository root.
For the separate Firebase smoke, use `python -m backend.smoke_firebase_solve`
with Auth and Firestore emulators and the host's Python dependencies. See the
[team handoff](../docs/assessment-integration-handoff.md) for setup and the
full signed-in demonstration.
