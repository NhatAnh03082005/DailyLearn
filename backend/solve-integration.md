# F20 backend integration

## Run the signed-in Android flow

Start Firebase Auth, Firestore and Storage emulators from the repo root.
The standalone F20 host listens on port `8082` alongside the team's search/chat host.

```powershell
npx.cmd --yes firebase-tools@15.39.0 emulators:start --project demo-dailylearn --only auth,firestore,storage
```

Open a second terminal in the same directory. The keys in `backend/.env`
must belong to the approved Free Tier project before using `--confirm-free-project`.

```powershell
python -m pip install -r backend/requirements.txt -r backend/gemini-requirements.txt firebase-admin==7.8.0
python -m backend.gemini_cli run --confirm-free-project backend/serve_solve.py
```

With an Android emulator attached, run in a third terminal:

```powershell
adb reverse tcp:9099 tcp:9099
adb reverse tcp:8080 tcp:8080
adb reverse tcp:9199 tcp:9199
adb reverse tcp:8082 tcp:8082
.\gradlew.bat -PfirebaseAuth=true :app:installDebug
```

Open DailyLearn, sign in, then open **AI Problem Solving**. Signed-in debug builds
use this host. Pass `-Pf20BaseUrl=https://...` to a debug build pointing at a team
host with HTTPS and the same Firebase project. The standalone development server
binds loopback. Production hosting and TLS termination are deployment concerns.

- Text. Enter a new question such as `Tính đạo hàm của x^4 và giải thích từng bước`.
  Select **Solve problem**. Expect `4x^3`, steps and no citations without a PDF.
- PDF. Upload a text PDF in the signed-in Firebase Library and select it in F20.
  Ask about content specific to that document and open the cited page. The F20
  host extracts passages on request from the authorized current version. It
  supports one selected PDF of up to 10 MiB and 100 pages. For a real Firebase
  project, pass `--storage-bucket` with the bucket configured in Android.
- Image. Open **Solve from image**, pick a clear PNG or JPEG with a printed
  exercise, review the text that appears in the editable field and select
  **Solve reviewed text**. ML Kit extracts the text on the device. Gemini receives the reviewed text.

The host logs F20 attempt metadata without recording the question, headers or keys.

## Compose F20 in another host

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

### F-TL05 · Gợi ý trước lời giải

`POST /v1/solve/hint` nhận cùng body và Firebase ID token với `POST /v1/solve`. Response trả `{"hint":"..."}`. Backend kiểm workspace, nguồn và quota như luồng giải bài, dùng JSON Schema riêng cho gợi ý. Trên Android, **Xin gợi ý** hiển thị hướng đi trước. **Xem lời giải đầy đủ** gọi endpoint giải bài hiện có và giữ nguyên đề. Nếu gợi ý lỗi, có thể thử lại hoặc chủ động mở lời giải. Một gợi ý và một lời giải là hai yêu cầu AI.

Chạy `python -m backend.smoke_solver_hint --port 8082 --confirm-free-project` với Firebase Emulator và backend Free Tier. Ca thật cho `x^4` qua `gemini-3.5-flash-lite` trả gợi ý quy tắc lũy thừa rồi đáp án đúng `4x^3`. Gợi ý mất 2.857 ms HTTP, 2.828 ms upstream và 80/33 token vào/ra. Lời giải mất 1.552 ms HTTP, 1.516 ms upstream và 68/133 token vào/ra. Kiểm thêm 400, 401 và 403 với gợi ý. UI dùng định dạng bản địa cho số mũ và phân số LaTeX đơn giản, còn biểu thức phức tạp cần kiểm thử riêng.

Khi backend có `GROQ_API_KEY` và `GROQ_FREE_PROJECT_CONFIRMED=true`, gợi ý và giải bài chọn model reasoning `GROQ_REASONING_MODEL`, mặc định `openai/gpt-oss-120b`. Đặt `STUDY_GEMINI_FALLBACK=true` để cho phép Gemini xử lý lỗi tạm thời với dự án đã xác nhận Free Tier. Khi chưa có Groq đã xác nhận, host vẫn dùng cấu hình Gemini hiện có. Không tự chuyển nhà cung cấp sau lỗi quota, quyền hoặc safety. Nhánh Groq đang chờ khóa Free Tier để nghiệm thu thật.

For the separate Firebase smoke, use `python -m backend.smoke_firebase_solve`
with Auth and Firestore emulators and the host's Python dependencies. See the
[team handoff](../docs/assessment-integration-handoff.md) for setup and the
full signed-in demonstration.
