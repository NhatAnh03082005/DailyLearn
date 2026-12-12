# Gateway Gemini dùng chung

## Khởi động và smoke

Chạy từ thư mục gốc DailyLearn với Python 3.11 trở lên.

```powershell
python -m pip install -r backend/gemini-requirements.txt
python -m backend.gemini_cli check
```

Lệnh kiểm tra tự tạo `backend/.env` nếu chưa có, hoặc bổ sung các biến còn
thiếu. Các giá trị sẵn có được giữ nguyên. File được tìm theo vị trí mã
backend. Biến của tiến trình được ưu tiên hơn file. Git bỏ qua file thật.

Điền các khóa của **dự án Gemini Developer API chưa bật billing** vào
`GEMINI_API_KEYS`, phân tách bằng dấu phẩy. Gateway bỏ khoảng trắng và
mục rỗng, báo lỗi nếu khóa trùng hoặc sai định dạng. Định dạng Gemini Auth
key có tiền tố `AQ.` được chấp nhận với cùng biến này.
[Tài liệu khóa Gemini](https://aistudio.google.com/docs/api-key).

```powershell
python -m backend.gemini_cli smoke --confirm-free-project
```

Tham số trên xác nhận dự án của những khóa đã điền. API key không đủ để
gateway kiểm tra billing. Smoke thử năm câu tổng hợp về số học, đại số,
logic, tiếng Việt và JSON có schema rồi thăm dò các model chưa trả lời.
Ngân sách smoke tối đa tám lượt upstream, giữ hai lượt cho phép thử F20
qua HTTP. Kết quả in đúng/sai, giải thích của fixture, model, độ trễ, token
và ID đối chiếu. Khi cửa sổ RPM/TPM nội bộ chưa mở, CLI chờ một lần. HTTP 429
của provider kết thúc lượt kiểm tra.
Khi thiếu khóa, lệnh thoát mã 2 trước khi gửi mạng. Dùng dữ liệu tổng hợp
cho smoke và tuân thủ chính sách dữ liệu Free Tier cho workload thực tế.
[Billing](https://aistudio.google.com/docs/billing) ·
[Giá Gemini Developer API](https://aistudio.google.com/docs/pricing).

Khi chủ backend đã ghép F20 vào host F06/F08, khởi động qua wrapper:

```powershell
python -m backend.gemini_cli run --confirm-free-project backend/seminar_search.py
```

Wrapper nạp biến Firebase và port trước khi gọi script host. Host liên
nhóm và route lắp ghép là phụ thuộc tích hợp. Nếu chưa cấu hình hoặc chưa
xác nhận dự án, `/v1/solve` từ chối lượt gọi sau khi xác thực và kiểm tra
phạm vi, trước khi truy xuất hoặc trừ quota. [Điểm nối F20](solve-integration.md).

## Danh mục và thứ tự model

```dotenv
AI_MODELS=gemini-4-hydrogen,gemini-3.8-flash,gemini-3.6-flash,gemini-3.5-flash-lite
```

Đối chiếu ngày 12/12/2026. Cả bốn ID có Free Tier cho input/output Standard,
hỗ trợ văn bản và ảnh đầu vào, JSON có schema, và phương thức sinh văn bản
HTTP/SSE. Tại thời điểm rà soát chưa thấy ngày ngừng hỗ trợ cho các ID này.
Tất cả có giới hạn đầu ra đồng bộ 65.536 token. Hydrogen tính input và output
chung trong cửa sổ 1.048.576 token. Ba model còn lại công bố giới hạn input
riêng là 1.048.576 token. Gateway chỉ gửi thinking level đã xác minh cho từng
ID. [Hydrogen](https://aistudio.google.com/docs/models/gemini-4-hydrogen) ·
[3.8 Flash](https://aistudio.google.com/docs/models/gemini-3.8-flash) ·
[3.6 Flash](https://aistudio.google.com/docs/models/gemini-3.6-flash) ·
[3.5 Flash-Lite](https://aistudio.google.com/docs/models/gemini-3.5-flash-lite) ·
[Giá](https://aistudio.google.com/docs/pricing) ·
[Vòng đời](https://aistudio.google.com/docs/deprecations) ·
[Sinh văn bản và SSE](https://aistudio.google.com/docs/text-generation).

`AI_MODELS` hỗ trợ danh sách độ dài và thứ tự tùy ý. Các ID chưa được
xác minh bị bỏ qua. Nếu Google công bố ID mới hoặc thay đổi Free Tier,
rà lại danh mục trước khi cho workload sử dụng. Tài khoản có truy cập
được model hay không cần chứng cứ từ lượt gọi được phép.

## Scheduler và quota

- Lọc theo modality, schema, streaming, giới hạn output và context ước lượng.
  Hỗ trợ JPEG, PNG và WebP nội tuyến có giới hạn dung lượng. Streaming có schema
  chỉ phát payload đã xác thực. Streaming văn bản phát chunk và metadata kết thúc.
- Round robin chọn khóa khỏe trong một nhóm dự án. Retry ưu tiên khóa ban đầu.
  Nếu không khai báo dự án, mọi khóa dùng chung một pool bảo thủ.
  `GEMINI_PROJECT_IDS` có thể ánh xạ từng khóa theo vị trí. Khi khai báo nhiều
  dự án, `AI_PROJECT_ID` chọn một dự án cố định cho gateway. Không suy đoán
  dự án từ API key. `GEMINI_DISABLED_CREDENTIALS` nhận alias như `key-2`.
  Khởi động lại sau khi sửa cấu hình.
- Quota ứng dụng và dự án tính mọi lượt dispatch, gồm cả retry. TPM dùng
  ước lượng input cục bộ, usage thực lấy từ Google. RPD local dùng cửa sổ
  lăn 24 giờ. Lỗi được trả khi hết slot concurrency. Trạng thái hiện nằm
  trong một process. Cần kho admission dùng chung trước khi chạy nhiều
  worker hay replica, vì Google áp quota theo dự án. [Hạn mức](https://aistudio.google.com/docs/rate-limits).
- Lỗi tạm thời áp exponential backoff và jitter, với thời hạn chung. Model
  không khả dụng hoặc circuit mở được bỏ qua nếu bật fallback. Model, khóa
  và kết nối dự án có circuit riêng. Lượt gọi kế tiếp sau cooldown có thể
  làm probe để khôi phục ưu tiên.
- Quota 429 kết thúc yêu cầu và khóa lượt gọi mới theo `Retry-After` hoặc
  `RetryInfo`. Quota ngày hoặc 429 thiếu thời hạn nghỉ dùng cooldown bảo
  thủ 24 giờ. Lỗi quyền khóa nhóm trong process, lỗi đầu vào/schema và
  lọc an toàn kết thúc yêu cầu. Stream đã phát nội dung không tự bắt đầu lại.
- Hủy coroutine đóng HTTP và nhả slot. Lượt đã dispatch vẫn tính vào quota,
  kể cả khi client ngắt. Chủ host cần truyền cancellation cả đường đi với
  endpoint async. F20 hiện dùng bridge đồng bộ trên HTTP host hiện có.

| Nhóm biến | Mặc định |
| --- | --- |
| `AI_MODEL_FALLBACK_ENABLED`, `AI_MODEL_AUTO_RECOVERY`, `AI_FREE_TIER_ONLY` | `true` |
| `AI_MAX_RETRIES_PER_MODEL`, `AI_MAX_TOTAL_ATTEMPTS` | 1 retry, tối đa 6 lượt |
| `AI_REQUEST_TIMEOUT_SECONDS`, `AI_TOTAL_DEADLINE_SECONDS` | 30 giây, 90 giây |
| `AI_CIRCUIT_FAILURE_THRESHOLD`, `AI_CIRCUIT_RECOVERY_SECONDS`, `AI_CIRCUIT_HALF_OPEN_MAX_CALLS` | 3 lỗi, 60 giây, 1 probe |
| `AI_BACKOFF_INITIAL_SECONDS`, `AI_BACKOFF_MAX_SECONDS` | 1 giây, 30 giây |
| `AI_THINKING_LEVEL`, `AI_MAX_OUTPUT_TOKENS`, `AI_TEMPERATURE` | medium, 8192, mặc định của provider |
| `AI_APP_RPM`, `AI_APP_TPM`, `AI_APP_RPD`, `AI_APP_CONCURRENCY` | 5, 100.000, 20, 4 |
| `AI_PROJECT_RPM`, `AI_PROJECT_TPM`, `AI_PROJECT_RPD`, `AI_PROJECT_CONCURRENCY` | 5, 100.000, 20, 2 |

Đây là trần local nhỏ cho demo. Đặt trần thấp hơn nếu hạn mức thật của dự
án thấp hơn. F20 và CLI yêu cầu Free Tier. Nếu đổi deadline, đồng bộ timeout
Android, proxy và host.

## Điểm nối các tính năng

Khởi tạo một `GeminiGateway` khi host khởi động rồi truyền cùng instance vào
các adapter. Circuit, round robin và quota của gateway dùng chung trong process.
Nếu host chạy nhiều process hoặc replica, chủ host cần cơ chế quota dùng chung
của nhóm trước khi bật traffic thật. Chủ từng tính năng giữ prompt, phân quyền,
quy tắc lưu dữ liệu và validation nghiệp vụ.

```python
from contextlib import aclosing
from backend.gemini_config import backend_environment, parse_settings
from backend.gemini_gateway import GeminiGateway
from backend.gemini_types import GenerationRequest

gateway = GeminiGateway(
    parse_settings(backend_environment()), live_authorized=confirmed_free_project,
)

result = await gateway.generate(GenerationRequest("F16", prompt, schema=approved_schema))
structured_output = result.value

async with aclosing(gateway.stream(GenerationRequest("F21", message))) as events:
    async for event in events:
        if event.text:
            await write_chat_delta(event.text)
```

| Tính năng | Cách nối trên backend | Kiểm tra trước khi trả hoặc lưu |
| --- | --- | --- |
| F07 tóm tắt tài liệu | `generate` với schema đã duyệt và đoạn nguồn được cấp quyền. | Tra ID nguồn do model chọn trong chính tập đoạn đã gửi và kiểm tra phiên bản. |
| F11 gợi ý flashcard | `generate` với schema bản nháp thẻ và tài liệu được phép đọc. | Kiểm tra mặt trước/sau và nguồn. Người dùng duyệt trước khi lưu theo luồng hiện có. |
| F16 gợi ý câu hỏi | `generate` với schema câu hỏi và phạm vi tài liệu đã chọn. | Kiểm tra lựa chọn, chỉ số đáp án và nguồn trước khi đưa bản nháp vào F17. |
| F19 ôn lỗi sai | `generate` từ snapshot lượt làm F18 của người dùng. | Giữ điểm và đáp án gốc. Kiểm tra giải thích và mọi nguồn được đề xuất. |
| F20 giải bài | Truyền `gemini_gateway=gateway` vào `build_firebase_solve_service` rồi dùng `handle_solve_post` cho `POST /v1/solve`. | Adapter giữ schema, xác minh Firebase, quyền tài liệu, quota và mapping lỗi HTTP. Chạy handler đồng bộ trong worker của host. |
| F21 chat | `stream` cho text; `generate` khi luồng cần JSON hợp lệ hoàn chỉnh. | Lấy ngữ cảnh theo quyền và nối citation qua hợp đồng chat. Nếu đứt stream sau delta đầu, kết thúc theo hợp đồng của host. |

Chủ host xác nhận dự án chưa bật billing và cấu hình `GEMINI_API_KEYS` trên
backend. Với cùng instance dùng cho F20, giữ `AI_FREE_TIER_ONLY=true`. Chạy
`python -m backend.gemini_cli check` để kiểm tra cấu hình local. Các tính năng
ở bảng trên có điểm nối để chủ tính năng sử dụng; PR bàn giao chỉ nối F20.

Đính kèm ảnh qua `ImageInput(mime_type, image_bytes)`. Adapter dùng
`GatewayError.category` và `retry_after` để map về hợp đồng hiện có. F20 giữ
`answer`, `steps` và `citations`. Firebase Auth, retrieval theo UID, phiên
bản tài liệu, quota DailyLearn và F23 tiếp tục qua điểm nối trước đó.

Telemetry ghi ID yêu cầu, feature, model/version, alias khóa, thời gian,
token, số lần thử, lý do fallback, mã lỗi và chuyển circuit. `gateway.metrics()`
trả bộ đếm thành công/thất bại/retry/quota/active và thống kê latency. Giữ
telemetry ở backend và tắt HTTP debug logging. Test bao gồm lọc khóa bị
trả về nguyên chuỗi hoặc bị tách qua nhiều chunk.

## Kiểm thử

```powershell
python -m unittest backend.test_solve backend.test_gemini_gateway -v
```

Các test lỗi dùng transport giả lập. `backend.smoke_firebase_solve` mặc
định kiểm tra Auth và metadata với Gemini live bị khóa. Có chế độ thử
HTTP với Gemini thật và ngân sách riêng khi có xác nhận dự án. Log, SHA
và kết quả nằm trong `state/evidence/GEMINI-*` của kit Công.

Ở lần rà soát cuối cho PR #2, test transport gửi gói lỗi SSE trên kết nối
HTTP 200 để kiểm tra hai nhánh xử lý. Lỗi tạm thời trước delta đầu tiên được
fallback. Lỗi quota đặt chặn chung theo `RetryInfo` cho cả yêu cầu tiếp theo
và không trả nội dung lỗi của provider. Các ca này chạy bằng transport giả lập.

### Lượt nghiệm thu thực ngày 12/12/2026

Config chỉ dùng `GEMINI_API_KEYS` đã nạp được 7 Gemini Auth key. Sau khi chủ
dự án xác nhận chưa bật billing, tổng số lượt upstream là **10/10**. Năm
bài chính lần lượt đạt 102, 5, 2, 36 và 4. Các giải thích khớp phép tính hoặc
định nghĩa cần thử. Hai probe tam giác trả 3 với giải thích phù hợp.

| Model | Bằng chứng thực | Độ trễ từng lượt thành công |
| --- | --- | --- |
| `gemini-4-hydrogen` | Năm bài đúng schema và một HTTP F20 đúng. Một lượt trước đó gặp lỗi tạm thời. | 3,719–26,750 giây |
| `gemini-3.8-flash` | Probe JSON đúng | 25,890 giây |
| `gemini-3.6-flash` | Probe JSON đúng | 7,313 giây |
| `gemini-3.5-flash-lite` | Lỗi tạm thời trong 1,687 giây, chưa xác minh được trả lời thành công | — |

Fixture F20 gọi `POST /v1/solve` thật trên loopback. Firebase emulator xác
thực danh tính, Firestore cung cấp quyền và phiên bản, index và quota dùng
fixture được cấp quyền. Yêu cầu thiếu token/lệch UID bị chặn trước khi gọi
model. Yêu cầu hợp lệ trả `200`, đạo hàm `2x`, ba bước và citation đúng
phiên bản 2, trang 2. Lượt này mất 5,031 giây upstream với 429 input,
160 output và 523 thinking token.

Lượt đầu dừng ở giới hạn local sau một lỗi tạm thời. Sau khi cửa sổ
thông qua, đã kiểm thử F20 với một lượt rồi dùng hai receipt hoàn chỉnh
để chạy tiếp trong phần ngân sách còn lại:

```powershell
python -m backend.gemini_cli smoke --confirm-free-project --resume-from "$smokeLog" "$f20Log"
```

Chỉ dùng lệnh tiếp tục một lần cho một cặp receipt. Lệnh từ chối receipt
thiếu số lượt hoặc đã gặp quota, auth hay safety từ upstream. Streaming,
ảnh, retry, fallback và breaker có bằng chứng giả lập, không được tính
vào nghiệm thu provider thật của đợt 10 lượt. Host nhóm, retrieval thật,
quota DailyLearn và F23 vẫn là điều kiện nghiệm thu tích hợp.
