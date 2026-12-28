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

## Kiểm Groq Free Tier qua mạng thật

Chạy `python -m backend.smoke_groq --confirm-free-project`. Khi dùng worktree riêng, truyền thêm `--env-file` trỏ tới backend dotenv đã có. Script chạy Router và HTTPX trực tiếp, in câu trả lời tổng hợp và chỉ số. Đặt `GROQ_API_KEY` trong dotenv, `GROQ_FREE_PROJECT_CONFIRMED=true` sau khi xác minh Free Tier, và giữ hai ID chính thức `openai/gpt-oss-20b` và `openai/gpt-oss-120b`. Kiểm kê model bằng HTTPS trực tiếp xác nhận cả hai ID hoạt động.

| Ca synthetic | Model | Đầu ra | TTFT | Tổng | Token vào / ra (suy luận) | Token ra / giây |
| --- | --- | --- | --- | --- | --- | --- |
| Cộng 17 + 25, JSON | 20B | 42, phép tách hàng chục và đơn vị đúng | — | 1.633 ms | 154 / 103 (10) | 63,06 |
| Giải 7x − 5 = 51, JSON | 120B | x = 8, hai bước đúng | — | 798 ms | 207 / 266 (220) | 333,16 |
| Giải thích màu lá, stream | 20B | Có diệp lục và phản xạ ánh sáng xanh. Có cụm từ giải thích hấp thụ chưa chính xác | 428 ms | 501 ms | 99 / 71 (7) | 141,61 |
| Đạo hàm 3x² + 2x, stream | 120B | 6x + 2, giải thích đúng quy tắc lũy thừa | 942 ms | 1.241 ms | 114 / 340 (119) | 274,02 |

Token/giây là số token hoàn thành Groq báo cáo chia cho toàn bộ thời gian yêu cầu, gồm token suy luận. Đây là các phép đo một lượt. Hai lần JSON đạt kiểm tra schema. Hủy sau delta đầu ở 572 ms, kết thúc mà không nhận terminal result, sau đó stream mới vẫn hoạt động. Deadline mô phỏng bằng ngân sách client 20 ms trên kết nối thật trả lỗi `deadline` trước nội dung. Upstream từ chối body thiếu message bằng HTTP 400. Kiểm ánh xạ HTTP 429 và `Retry-After` cục bộ, chưa tạo tình huống cạn quota thật. Fallback chỉ bật theo cấu hình. Ca Groq không cấu hình chủ động dùng Gemini thật `gemini-3.5-flash-lite`, đáp án 15, 1.243 ms, 14 token vào, 2 ra và 64 suy luận. Các prompt khác nhau nên số đo chưa dùng để xếp hạng Groq và Gemini.

Chạy backend F20 thật với Auth/Firestore Emulator theo hướng dẫn ở trên, sau đó chạy `python -m backend.smoke_routed_solve --port 8088 --confirm-free-project` với các emulator mặc định 19099/18080 hoặc truyền hai tùy chọn cổng. Bằng chứng PR #18 dùng GPT-OSS 120B cho cả hai route. `POST /v1/solve/hint` trả HTTP 200 trong 1.580 ms và `POST /v1/solve` trả HTTP 200 trong 747 ms với kết quả `4x^3`, bước giải và danh sách nguồn rỗng cho đề không đính kèm tài liệu. HTTP 401, 403 khác tài khoản và 400 input rỗng đều đạt.

### Hiển thị công thức Android

F-TL05 hiện định dạng cục bộ phân số lồng, căn, chỉ số và ký hiệu toán thường gặp. Lệnh TeX chưa hỗ trợ được giữ dưới dạng văn bản. Không cần cấu hình phía máy chủ để hiển thị công thức.

Ca Pixel 8 API 34 dùng Auth/Firestore Emulator và backend F20 thật. Người học nhận gợi ý cho căn bậc hai số học của 81 trước, sau đó bấm hiện lời giải. Groq GPT-OSS 120B trả đáp án 9 và Android hiển thị thành công. Ba ca JVM kiểm căn và phân số lồng, chỉ số/ký hiệu, cùng văn bản chưa hỗ trợ. Chạy lại trên APK Debug và AndroidTest đã cài với `adb shell am instrument -w -e liveSolveAcceptance true -e class com.example.dailylearn.feature.assessment.LiveSolveScreenTest com.example.dailylearn.test/androidx.test.runner.AndroidJUnitRunner`. Ánh xạ cổng backend của thiết bị đến host F20 thật theo hướng dẫn trên.
