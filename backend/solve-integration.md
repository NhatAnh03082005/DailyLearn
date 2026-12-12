# F20 backend integration

The existing search HTTP host can call `backend.solve_http.handle_solve_post(self, service)`
first in `do_POST` and return on True. Run the host with the repository root on the
Python import path. This module has no standalone server. The host should enforce
a socket read deadline and avoid logging request bodies or authorization headers.

Construct `SolveService(access.verify_token, access.authorize, retrieve, admit, provider)`
with `FirebaseSolveAccess` using the host's Firebase Admin app and Firestore client.
Use the team's demo Firebase project for integration. The authorization adapter
expects a persisted workspace and student-owned documents with READY index status.
The retrieval adapter must query the current index for the verified UID and scope,
return ranked citation dictionaries, and avoid using the seminar SQLite index as
a multi-user authorization layer. The quota adapter must atomically reserve a
request for the verified UID and workspace and raise `SolveError("QUOTA_EXCEEDED")`
on denial. Provision no no-op quota adapter in a service claiming real operation.

`JsonModelProvider.from_environment()` uses the existing F07 convention
`AI_BASE_URL` (API base before /chat/completions), `AI_MODEL` and `AI_API_KEY`.
Keep values on the server. With no provider configured, authenticated requests
return UNAVAILABLE. Integration with F07 and other consumers requires owner review.
The synchronous provider has a socket timeout and does not offer cancellation after
dispatch. The host should provision bounded worker concurrency.

Run `python -m unittest backend.test_solve -v` from the repository root. These tests
use injected doubles and a local HTTP socket. A real smoke requires the shared
Firebase and retrieval host, atomic quota adapter and an approved provider, then
two novel questions plus source/no-source and permission checks.
