# Định tuyến AI và hỏi PDF riêng · F-TL04

[Định tuyến](../backend/study_provider.py) dùng [adapter Groq](../backend/groq_provider.py) và Gemini Gateway hiện có. Hỏi, tóm tắt và sinh thẻ ưu tiên GPT-OSS 20B. Giải bài ưu tiên GPT-OSS 120B. Yêu cầu có ảnh và sinh đề sử dụng Gemini. Nhánh này nối hỏi và tóm tắt với nguồn PDF cá nhân. Các luồng giải bài và thẻ nháp sử dụng ranh giới riêng đã ghi trong handoff.

- Groq tái sử dụng kết nối HTTP. Chỉ thử lại lỗi mạng hoặc 5xx tạm thời trong deadline, có backoff và jitter. Khi nhận 429, giữ thời điểm chờ theo Retry-After. Lỗi quota, quyền hoặc safety kết thúc request. Luồng đã gửi nội dung giữ provider đã chọn.
- Backend kiểm JSON Schema. Groq dùng [hai lối gọi cho Structured Outputs và streaming](https://console.groq.com/docs/structured-outputs). GPT-OSS dùng include_reasoning=false. Xem [model 20B](https://console.groq.com/docs/model/openai/gpt-oss-20b), [model 120B](https://console.groq.com/docs/model/openai/gpt-oss-120b) và [hạn mức tổ chức](https://console.groq.com/docs/rate-limits).
- Bật Gemini fallback chủ động với STUDY_GEMINI_FALLBACK=true. GROQ_FREE_PROJECT_CONFIRMED mặc định false. Chỉ đặt true sau khi xác nhận tài khoản Free. Cấu hình tên model, timeout và số lần thử trong [backend/.env.example](../backend/.env.example). Giữ AI_FREE_TIER_ONLY=true cho Gemini.

## API tài liệu

`POST /v1/documents/answer` với Firebase ID token. Ví dụ request:

```json
{"workspaceId":"derivatives","documentVersions":{"lesson":1},"kind":"qa","language":"vi","question":"Đạo hàm của x^2 bằng bao nhiêu?","allowProviderProcessing":true}
```

`kind: "summarize"` có thể bỏ `question`. Backend chỉ gửi các đoạn đã truy xuất từ PDF được cấp quyền. Các đoạn trong prompt được đánh dấu là dữ liệu và provider được hướng dẫn bỏ qua lệnh nhúng. Nhãn như `[S1]` chỉ tạo liên kết với đoạn PDF đã đối chiếu, kể cả khi nhãn bị chia giữa hai mảnh SSE. Backend kiểm lại quyền trước lúc trả citations.

SSE gửi `delta` có `text`; `done` trả `citations`, `providedPages`, `citedPages` và `coverage`, hoặc `error` mang mã nghiệp vụ. `providedPages` là trang cung cấp vào prompt. `citedPages` là trang được câu trả lời dẫn nguồn. Client giữ câu hỏi khi lỗi, đóng HTTP stream khi người dùng hủy và chỉ tạo liên kết từ `done.citations`. Log kỹ thuật chỉ chứa số đo provider, không in nội dung tài liệu.

## Chạy và kiểm chứng

Đặt `DAILYLEARN_ENABLE_STUDY_AI=1`, xác nhận Free Tier của provider đã chọn và dùng Firebase Emulator theo [hướng dẫn API tài liệu](study-assistant-integration.md). Giữ thư mục `DAILYLEARN_DOCUMENT_DATA_DIR` phù hợp với SQLite quota dùng chung `uploads.sqlite3`. Chạy `python -m backend.serve_documents`, sau đó `python -m backend.smoke_study_rag --port 8083 --confirm-free-project`.

| Ca HTTP thật | Provider | Thời gian tới delta đầu | Tổng HTTP | Upstream | Token vào / ra |
| --- | --- | ---: | ---: | ---: | --- |
| Q&A quy tắc lũy thừa, đáp án đúng 2x, trích đúng trang 2 | gemini-3.5-flash-lite | 8.308 ms | 8.345 ms | 3.969 ms | 316 / 21 |
| Tóm tắt hai trang văn bản, trích cả hai | gemini-3.5-flash-lite | 2.129 ms | 2.563 ms | 2.297 ms | 309 / 184 |

Kiểm thử đối chiếu sự kiện SSE, trích dẫn với PDF thật và loại trang trắng khỏi danh sách đã lập chỉ mục. Tài khoản khác hoặc yêu cầu chưa cho phép gửi nguồn bị từ chối trước model. Lượt thử đầu với `gemini-4-hydrogen` gặp lỗi kết nối sau khoảng 30 giây. Lần chạy tái lập ở trên chọn `AI_MODELS=gemini-3.5-flash-lite` và `AI_THINKING_LEVEL=low`, mỗi thao tác chỉ cho một lượt upstream. Groq 20B và 120B đã nghiệm thu qua HTTPX trực tiếp. Xem bảng đo và lệnh trong [F20](../backend/solve-integration.md).

## Android

Trong Reader của PDF cá nhân, chọn **Hỏi hoặc tóm tắt PDF này** hoặc bôi đoạn văn bản và chọn **Hỏi AI về đoạn đã chọn**. Đoạn được chọn chỉ điền sẵn vào trường có thể sửa. Chọn loại yêu cầu và xác nhận cho phép nhà cung cấp xử lý phần nguồn liên quan. Người học có thể dừng luồng, gửi lại câu hỏi, xem trang đã dùng và bấm các liên kết trích dẫn đã xác thực.

Nút **Tạo 10 thẻ nháp** gọi API nháp tài liệu. Màn Trợ lý hiển thị hai mặt để rà/sửa và liên kết nguồn. Việc lưu vào Luyện tập vẫn chờ C2b. Các dữ liệu nháp trên màn chưa ghi vào kho flashcard.

Kiểm thử Android trên Pixel 8 API 34 dùng Firebase Auth, upload PDF thật qua Storage Emulator và gọi API tài liệu thật. `DocumentAnswerAcceptanceTest` đọc SSE chứa đáp án đúng và kiểm ID, phiên bản và trang 2 của trích dẫn. Phép thử xác minh dữ liệu liên kết từ transport, chưa mô phỏng thao tác bấm liên kết trong UI. Trace Gemini ghi 1.984 ms upstream, 316/21 token và kết thúc thành công. Giữ bản API 35+ cho kiểm thử chọn text layer từ PDF gốc.

Ca thử PDF có một lệnh nhúng vô hại cũng trả đúng đáp án 2x và trích đúng trang, bỏ qua lệnh trong ngữ liệu. `--cancel-only` đóng kết nối SSE thật sau delta đầu. Kiểm tra log hiện tại phát hiện gateway gắn lần hủy thành `invalid_request`. Nhãn đã đổi thành `cancelled` và được xác minh qua regression test vòng lặp gateway, với circuit ở trạng thái trung tính.

## Kiểm câu trả lời có căn cứ

Một lượt kiểm Android trên Groq 20B trả đáp án nhưng thiếu nhãn trang 2. Backend chỉ trả SSE `done` nếu có nhãn hợp lệ hoặc nếu Q&A trả đúng thông báo thiếu thông tin đã định theo ngôn ngữ. Payload thiếu nguồn khác trả `error` theo chuẩn hiện tại. Android giữ câu hỏi, bỏ câu trả lời dở khi lỗi. Retry là thao tác mới của người dùng.

Chạy `python -m backend.smoke_study_rag --port 8085 --confirm-free-project --check-insufficient`. Ca Groq 20B với Firebase Emulator và PDF thật đạt Q&A đúng 2x/trang 2 (6.013 ms delta đầu, 6.085 ms tổng khi index lạnh) và tóm tắt có nguồn trang 1–2 (884 ms / 1.036 ms khi index ấm). Hỏi ngoài PDF nhận đúng câu thiếu bằng chứng và citation rỗng. Groq báo Q&A 466/51 token vào/ra, tóm tắt 421/139.
