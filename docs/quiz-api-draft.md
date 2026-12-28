# F-TL06 · Bàn giao API sinh đề AI cho Việt

**API_VERIFIED trên nhánh triển khai. WAITING_FOR_CONTRACT_APPROVAL trước khi merge hoặc đưa vào APK.** DTO theo [C2a](INTEGRATION_CONTRACTS.md#c2-đề-ai-và-thẻ-nháp-công--việt), schema phiên bản 1 và các quyết định đang chờ trong [DECISIONS.md](DECISIONS.md). Producer là backend Trợ lý của Công. Consumer là Luyện tập của Việt. Cần thống nhất P03/P04 về DTO Kotlin, số lựa chọn và giới hạn. Bản triển khai kiểm tối thiểu hai lựa chọn theo schema hiện tại.

## Cách gọi

`POST /v1/quizzes` với `Authorization: Bearer <Firebase ID token>`. [Request](../contracts/schemas/quiz-request.schema.json) và [response](../contracts/schemas/quiz.schema.json) có ví dụ đi kèm ở [contracts/examples](../contracts/examples/). API suy UID từ Firebase và chỉ dùng workspace thuộc phiên thao tác. Nguồn `DOCUMENT` phải là PDF cá nhân đã upload và có phiên bản hiện tại. Nguồn `TOPIC` được giới hạn trong workspace đã xác thực và kèm mảng nguồn rỗng.

```json
{
  "requestId": "b3a1c0de-0000-4000-8000-000000000001",
  "workspaceId": "ws-1",
  "sourceType": "DOCUMENT",
  "documentId": "calculus-derivatives",
  "documentVersion": 1,
  "questionCount": 1,
  "language": "vi"
}
```

- `requestId`, `workspaceId`, `documentId`, `topic`, `language`, `sourceType` là chuỗi. `questionCount` và `documentVersion` là số nguyên dương. Nguồn theo chủ đề thay `documentId` và `documentVersion` bằng `topic`.
- Output có `schemaVersion: 1`, `requestId: string`, `quizId: string`, `quizVersion: int`, `generatedByAi: boolean`, `questions: array`. Mỗi câu trả `questionId`, `prompt`, `options[]`, `correctOptionId`, `explanation`, `sources[]`. `optionId` và `text` của lựa chọn là chuỗi. Mỗi nguồn có ID, phiên bản tài liệu, trang bắt đầu từ 1, ID đoạn và đoạn trích nguyên văn.
- So đáp án qua `optionId` để bảo toàn thứ tự hiển thị. Các ID câu hỏi, phương án và đề ổn định khi phát lại cùng request. Gửi lại đúng body với cùng `requestId` sau lỗi tạm thời. Tạo ID mới khi người dùng đổi cấu hình.
- HTTP 400 (`INVALID_INPUT`), 401 (`UNAUTHENTICATED`), 403 (`FORBIDDEN`), 404 (`NOT_FOUND`), 409 (`CONFLICT`), 429 (`QUOTA_EXCEEDED`, đọc `Retry-After` nếu có), 503 (`UNAVAILABLE`). Khi lỗi, giữ cấu hình để thử lại. Nếu phiên bản cũ, làm mới danh sách tài liệu trước. API trả lỗi nếu Gemini cho đầu ra thiếu câu, lựa chọn trùng, ID nguồn ngoài tập cho phép hoặc lời giải thích rỗng.
- Giao diện Kotlin `QuizGenerationRepository.generate(request)` và việc ánh xạ số lựa chọn vào kho câu hỏi hiện tại vẫn PENDING. Phân hệ Luyện tập chịu trách nhiệm màn xem lại và lưu đề.

```powershell
# Dùng Firebase Auth ID token của môi trường thử nghiệm.
curl.exe -X POST http://127.0.0.1:8083/v1/quizzes -H "Authorization: Bearer $env:DAILYLEARN_TEST_ID_TOKEN" -H "Content-Type: application/json" --data-binary "@contracts/examples/quiz-request.example.json"
```

Ví dụ gọi trực tiếp cần thay workspace và ID PDF trong request bằng dữ liệu synthetic của tài khoản đã xác thực. Bộ nghiệm thu tự khởi tạo những dữ liệu ấy trên Firebase Emulator.

## Cấu hình và nghiệm thu

- Cài `backend/document-requirements.txt` và `backend/gemini-requirements.txt` trong cùng venv Python 3.12. Chạy ba Firebase emulators theo [tài liệu truy xuất](study-assistant-integration.md).
- Đặt `DAILYLEARN_ENABLE_QUIZ_DRAFT=1`. Chỉ khi dự án đã được xác nhận miễn phí, đặt `DAILYLEARN_GEMINI_FREE_PROJECT_CONFIRMED=1`. Giữ `AI_FREE_TIER_ONLY=true`. Tùy chọn `DAILYLEARN_DOCUMENT_DATA_DIR` phải trỏ vào thư mục chứa cùng cơ sở quota `uploads.sqlite3` khi nối với F20. Store idempotency `quiz-requests.sqlite3` nằm cùng thư mục, ngoài Git.
- `python -m backend.serve_documents` khởi động ở cổng 8083. Chạy `python -m backend.smoke_document_quiz --port 8083 --confirm-free-project` chỉ với dữ liệu mẫu và khóa Free Tier. Chạy `python -m unittest backend.test_quiz -v` cho logic độc lập.
- Một lần gọi thật trên Firebase Emulator với PDF quy tắc lũy thừa trả về câu tiếng Việt, đáp án đúng `2x`, lời giải áp dụng đúng công thức và trích đoạn khớp PDF. Mô hình thực tế **gemini-4-hydrogen**, upstream 6.047 ms, HTTP 10.350 ms, 815 token đầu vào, 189 đầu ra và 918 thinking. Request lặp trả đúng đề cũ. Khác phiên, sai phiên bản, đổi body nhưng giữ ID và tài liệu đã xóa đều bị từ chối. Ca nghiệm thu gọi upstream một lần. Nhánh này còn chờ xác nhận C2 trước khi integrate Luyện tập.

## Điểm tích hợp trong mã

- [quiz_http.py](../backend/quiz_http.py), `register_quiz(app, authenticate, service)` đăng ký HTTP.
- [quiz_service.py](../backend/quiz_service.py), `async QuizService.generate(uid, body)` kiểm quyền, lấy PDF passages, dự trữ quota, sinh và kiểm đề. `build_quiz(body, candidate, citations)` ánh xạ câu hỏi và nguồn đã xác thực sang DTO. Không trừ quota lại khi request đã được dự trữ.
- [quiz_ledger.py](../backend/quiz_ledger.py), `QuizLedger.claim(key, digest)` lưu định danh và khóa request trong SQLite. Nếu tiến trình chết giữa lúc ghi trạng thái dự trữ và ghi nhận kết quả quota, request đó tạm thời trả 503 để tránh trừ lặp. Cần phối hợp dùng giao dịch quota chung để tự phục hồi ca này.

> Việt có thể kiểm hợp đồng qua `POST /v1/quizzes`. Mình đã gọi Gemini thật trên PDF mẫu và kiểm quyền nguồn, schema, trích dẫn, chống trùng. Nhờ Việt đọc hai JSON Schema C2a và thống nhất số lựa chọn/giới hạn trước khi nối màn tạo đề.
