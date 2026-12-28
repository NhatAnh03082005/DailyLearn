# Tích hợp Trợ lý học tập

Phạm vi theo [proposal](Proposal-DailyLearn-Tro-ly-hoc-tap.md) mục 2.2. Xem [C1, C2, C3, C7](INTEGRATION_CONTRACTS.md) và [P02–P04, P07–P09, P11–P12](DECISIONS.md) trước khi đổi ranh giới giữa các phân hệ.

## Tra cứu cá nhân F-TL03 · API_VERIFIED

Trình tra cứu dùng riêng tài liệu của tài khoản đã đăng nhập. Backend kiểm Firebase ID token, workspace và phiên bản hiện tại trước khi nạp PDF. Nó kiểm quyền và phiên bản lần nữa trước khi trả đoạn trích. Firebase Storage chỉ được đọc trên đường dẫn khớp metadata tài liệu và đúng generation. Cache trong RAM có giới hạn, phân vùng theo người dùng, workspace và tài liệu, vô hiệu về truy cập ngay khi tài liệu bị xóa hoặc đổi phiên bản. Khi khởi động lại, chỉ mục được xây lại theo yêu cầu.

- API hiện có trên host chạy bằng `python -m backend.serve_documents`. Gọi `POST /v1/documents/search` với `Authorization: Bearer <Firebase ID token>` và `Content-Type: application/json`. OpenAPI ở `/docs`.
- Producer là backend Trợ lý. Consumer dự kiến là tra cứu thư viện Android. API này chưa nối vào APK.
- Request ví dụ: `{"workspaceId":"calculus","documentVersions":{"derivatives":1},"query":"quy tắc lũy thừa"}`. ID và câu hỏi là chuỗi, phiên bản là số nguyên dương, dữ liệu nguồn chỉ nhận PDF đã upload.
- Response có `hits[]` với `documentId: string`, `documentVersion: int`, `pageNumber: int` (bắt đầu từ 1), `chunkId: string`, `excerpt: string`. `coverage[]` có `documentId`, `documentVersion`, `pageCount: int`, `indexedPages: int[]`, `partiallyIndexedPages: int[]`. Trang vắng trong cả hai danh sách chưa có văn bản tra cứu được. Một đoạn trích chỉ thuộc một trang.
- Lỗi có dạng `{"error":{"code":"NOT_FOUND","message":"Source unavailable."}}`. HTTP 400 cho dữ liệu sai, 401 cho phiên sai hoặc thiếu, 403 khi không có quyền, 404 khi nguồn mất hoặc phiên bản cũ, 503 khi thành phần tra cứu tạm thời không chạy được. Giữ nguyên query khi retry 503. Khi nhận 404, tải lại danh sách phiên bản trước khi gửi lại.
- [document_search_http.py](../backend/document_search_http.py) định nghĩa API, [document_search_service.py](../backend/document_search_service.py) chứa `DocumentSearchService.search(uid, request)`, [document_search_firebase.py](../backend/document_search_firebase.py) nối Firebase, [document_index.py](../backend/document_index.py) trích xuất, chia đoạn và xếp hạng.
- Trích xuất bằng pypdf, embedding bằng Multilingual E5 Small định lượng trên ONNX CPU, keyword bằng SQLite FTS5 và vector bằng FAISS inner product. Reciprocal Rank Fusion kết hợp hai thứ hạng. Trọng số được tải từ bản [Xenova ONNX ghim revision](https://huggingface.co/Xenova/multilingual-e5-small/tree/761b726dd34fb83930e26aab4e9ac3899aa1fa78) của [Multilingual E5 Small (MIT)](https://huggingface.co/intfloat/multilingual-e5-small). FAISS CPU dùng gói riêng trong [document-requirements.txt](../backend/document-requirements.txt).

### Nghiệm thu API

Tạo môi trường Python 3.12 riêng, cài `python -m pip install -r backend/document-requirements.txt -r backend/gemini-requirements.txt`. Chạy Firebase Emulator theo hướng dẫn [F20](../backend/solve-integration.md) với Auth, Firestore và Storage. Đặt `FIREBASE_PROJECT_ID=demo-dailylearn`, `FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099`, `FIRESTORE_EMULATOR_HOST=127.0.0.1:8080`, `FIREBASE_STORAGE_EMULATOR_HOST=127.0.0.1:9199` trong cả hai terminal dưới đây.

```powershell
# Terminal 1
python -m backend.serve_documents

# Terminal 2
python -m backend.smoke_document_search
```

Bộ nghiệm thu dùng Firebase Emulator và PDF mẫu 2 trang được bổ sung một trang trắng, kiểm quyền giữa hai tài khoản, body sai, tài liệu đã xóa, phiên bản cũ, coverage và đối chiếu từng đoạn trả về với nội dung trang thực. Ba truy vấn Việt, Anh và ký hiệu toán đều xếp trang quy tắc lũy thừa đúng ở đầu. Trên máy phát triển, lần chạy sau khi ONNX đã khởi tạo đo 83, 29 và 36 ms, với 2 kết quả mỗi truy vấn. Tiến trình phục vụ API dùng khoảng 519 MiB RAM tại một thời điểm sau khi chạy, tổng thời gian CPU tích lũy đến lúc đo là 3,36 giây. Tệp model và tokenizer chiếm 135.390.915 byte. Mẫu nhỏ này chỉ kiểm hành vi cơ bản. Hiệu năng trên thư viện lớn, bản Android và độ chính xác trên PDF scan còn cần nghiệm thu.

## Bàn giao sớm

| Người nhận | Phạm vi và hợp đồng | Trạng thái | Việc cần phối hợp |
| --- | --- | --- | --- |
| Huy | F-TL01–06, C1 · Huy cung cấp phiên và cấu hình Firebase, Trợ lý tiêu thụ | READY_FOR_REVIEW | Nối thông tin phiên, backend HTTPS trong Release, đổi tài khoản/workspace và thông báo thay đổi tài liệu nếu đưa chỉ mục vào đồng bộ |
| Việt | F-TL02/04/05/06, C2 · Trợ lý sinh đề và thẻ nháp, Luyện tập nhận và duyệt | WAITING_FOR_CONTRACT_APPROVAL | Chốt C2/P03/P04, nhất là số lựa chọn và giới hạn, hình dạng API và cổng nhận nháp |
| Nhật Anh | F-TL05, C3 · Trợ lý chuyển nội dung đã chọn, Cộng đồng nhận nháp | WAITING_FOR_CONTRACT_APPROVAL | Chốt C3/P03/P08, cổng nhận nháp và route composer |
| Thịnh | F-TL01, C7 · chat kiểm quyền và chuyển tệp, thư viện nhập bản sao | WAITING_FOR_CONTRACT_APPROVAL | Chốt C7/P03/P07/P11 và giao diện tải tệp được cấp quyền về vùng riêng của app |

### Gửi Huy

> Phần Trợ lý đã có API tra cứu PDF cá nhân. API nhận Firebase ID token và workspace ID của phiên hiện tại. Nhờ Huy đối chiếu cấu hình cùng project Firebase, cách chuyển workspace và cách khai báo địa chỉ HTTPS cho APK. Cần thống nhất C1 nếu muốn bổ sung trạng thái chỉ mục vào đồng bộ.

Android đang có [AuthRepository](../app/src/main/java/com/example/dailylearn/feature/account/auth/AuthModels.kt) với `suspend fun idToken(forceRefresh: Boolean = false): String?`, và [SessionScope](../app/src/main/java/com/example/dailylearn/feature/account/session/SessionScope.kt) với `fun SessionScope(userId: String, workspaceId: String, content: @Composable () -> Unit)`. Backend suy ra UID từ token. Khách học thử chỉ dùng chức năng ngoại tuyến phù hợp. [FirebaseSolveAccess](../backend/solve_firebase.py) đang đọc metadata với các trường `documentId`, `workspaceId`, `documentVersion`, `uploadStatus`, `pageCount` và `deletedAtMillis`. API tra cứu trên kiểm thêm `fileName`, `mimeType` và `storagePath`. Dùng lệnh nghiệm thu ở trên để kiểm phiên hết hạn hoặc tài khoản khác.

### Gửi Việt

> C2a đề xuất `POST /v1/quizzes` với Firebase ID token. Nhờ Việt chốt số lựa chọn, giới hạn và cách dùng ID ổn định cùng mình trước khi nối giao diện. C2b cần inbox để nhận bản nháp và mở màn duyệt.

`POST /v1/quizzes` C2a v1 đã nghiệm thu API. Việt triển khai `QuizGenerationRepository` ở Luyện tập. `FlashcardDraftInbox` còn PENDING theo [C2](INTEGRATION_CONTRACTS.md#c2-đề-ai-và-thẻ-nháp-công--việt). Đối chiếu [request đề mẫu](../contracts/examples/quiz-request.example.json), [response đề mẫu](../contracts/examples/quiz.example.json), [nháp thẻ mẫu](../contracts/examples/flashcard-draft-batch.example.json). Chạy `python contracts/validate.py` để kiểm schema và fixture. Cần giữ cấu hình khi lỗi, dùng ID lựa chọn đã trả về để so đáp án và kiểm phiên bản nguồn khi mở trích dẫn. Các ví dụ hiện là dữ liệu hợp đồng.

### Gửi Nhật Anh

> Phần giải bài chỉ chuyển đoạn người dùng chọn vào bản nháp. Nhờ Nhật Anh chốt inbox và route mở màn soạn. Nháp sẽ không mang đường dẫn Storage, ID tài liệu hay ghi chú riêng.

`CommunityDraftInbox.submit(session, draft): String` thuộc giao diện PENDING trong [C3](INTEGRATION_CONTRACTS.md#c3-bản-nháp-cộng-đồng-công--nhật-anh). Xem [community-draft.example.json](../contracts/examples/community-draft.example.json) và schema để thống nhất `draftId`, `origin`, `postType`, `body`, `title?`, `subject?`. Khi khách chuyển nháp, yêu cầu đăng nhập. Khi nội dung hợp lệ, mở màn sửa nháp và chỉ đăng sau thao tác xác nhận thuộc phân hệ Cộng đồng.

### Gửi Thịnh

> Trước khi chuyển PDF sang Thư viện, phía chat cần kiểm thành viên hội thoại và tải tệp qua Storage Rules vào vùng riêng của app. Nhờ Thịnh cùng chốt `importId` ổn định cho một tệp đính kèm và cách báo lỗi tải tệp.

`AttachmentDocumentImporter.import(session, request, file)` thuộc giao diện PENDING trong [C7](INTEGRATION_CONTRACTS.md#c7-nhập-pdf-từ-chat-thịnh--công). [Request mẫu](../contracts/examples/document-import-request.example.json) có `importId`, `conversationId`, `messageId`, `attachmentId`, `fileName`, `mimeType`, `sizeBytes`; [result mẫu](../contracts/examples/document-import-result.example.json) có ID tài liệu, phiên bản và trạng thái upload/index. Thư viện hiện có [DocumentImporter.importLocal(source: File, fileName: String, ocrPages: List<String>): ImportedFile](../app/src/main/java/com/example/dailylearn/feature/account/library/DocumentImporter.kt) và [LibraryRepository.enqueueUpload(session, file, folderId, replacing, origin): String](../app/src/main/java/com/example/dailylearn/feature/account/library/LibraryModels.kt). Hai hàm là nội bộ, chưa có cổng C7 để gọi từ chat. Sau khi thống nhất cổng, nghiệm thu với quyền hội thoại thật và thử nhập cùng tệp hai lần.

## Theo dõi theo yêu cầu

| Yêu cầu | Trạng thái | Bằng chứng và phần cần làm |
| --- | --- | --- |
| F-TL01 / MH-TL01 | PARTIALLY_IMPLEMENTED | Library/scan có nhập PDF, chụp nhiều trang, phân thư mục, hàng đợi WorkManager và lựa chọn OCR theo trang. Nghiệm thu HTTP đã tra cứu được PDF ảnh từ OCR thật. Cần nghiệm thu toàn màn, trạng thái chỉ mục cá nhân và C7 |
| F-TL02 / MH-TL02 | PARTIALLY_IMPLEMENTED | Reader dùng PdfRenderer, tìm chữ, lưu vị trí và đánh dấu. Ghi chú Room theo trang đã qua kiểm thử trên Android. Có văn bản chọn được khi có text layer trên API 35+ hoặc dữ liệu OCR cục bộ. Cần hành động hỏi trên đoạn đã chọn, C2b và bài kiểm thử chọn text layer trên API 35+ |
| F-TL03 / MH-TL03 | API_VERIFIED | API HTTP thật, màn tra cứu riêng và Room FTS cho các bản lưu đã có. Đã kiểm FTS trên thiết bị. Cần nghiệm thu toàn màn Android với PDF cá nhân thật, kiểm navigation từ kết quả sang đúng trang và đo trên tập lớn |
| F-TL04 / MH-TL04 | PARTIALLY_IMPLEMENTED | Chat và summary hiện hữu cần chuyển sang nguồn cá nhân, hỗ trợ SSE/cancel, coverage, và mười thẻ nháp trước khi gửi C2b |
| F-TL05 / MH-TL05 | PARTIALLY_IMPLEMENTED | `POST /v1/solve` và OCR nhanh hiện hữu. Cần OCR nâng cao, gợi ý trước lời giải, công thức và bàn giao bản nháp C2b/C3 |
| F-TL06 | NOT_IMPLEMENTED | Schema C2a hiện có, còn chờ chốt giới hạn. Cần sinh đề thật bằng Gemini, kiểm nguồn, kiểm kết quả và nghiệm thu HTTP |

Lần chạy đầu sau khi khởi động lại API đo 1.144 ms cho truy vấn đầu và 32, 31 ms cho hai truy vấn kế tiếp. Môi trường này có biến Gemini trong cấu hình cục bộ. Chưa có `GROQ_API_KEY`. Nghiệm thu tra cứu ở trên không gọi LLM. Đây chưa phải nghiệm thu tích hợp APK hay Release.

### Ghi chú trang F-TL02

Vào Thư viện, mở tài liệu và chọn **Ghi chú trang**. Ghi chú rỗng khi lưu tương đương xóa ghi chú trang đó. [ReaderNotes](../app/src/main/java/com/example/dailylearn/feature/account/reader/domain/ReaderNotes.kt) và [ReaderNotesDatabase](../app/src/main/java/com/example/dailylearn/feature/account/reader/data/ReaderNotesDatabase.kt) lưu dữ liệu theo tài khoản, workspace, tài liệu, phiên bản và trang. Database riêng của Reader nằm trong thư mục cục bộ loại trừ sao lưu. Phạm vi đồng bộ cần thống nhất với Huy.

Android build Debug, lint, JVM tests và APK instrumentation thành công. Trên Pixel 8 API 34, ba ca `ReaderScreenTest` và một ca `ReaderNotesDatabaseTest` đã qua. Test Room đóng và mở lại database thật, kiểm tra tách namespace theo đủ năm khóa và kiểm tra ghi chú đã xóa. Để chạy riêng ca ghi chú, dùng `gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.dailylearn.feature.account.reader.data.ReaderNotesDatabaseTest`.

### Tra cứu từ Thư viện F-TL03

Từ Thư viện đã đăng nhập, chọn **Tra cứu thư viện cá nhân**. Ở **Bản lưu ngoại tuyến**, Android tạo chỉ mục Room FTS4 từ các tệp đã tải. Chế độ **Tìm ngữ nghĩa online** gọi API riêng qua Firebase ID token. Một kết quả mở Reader theo ID, phiên bản và trang. PDF text layer trên thiết bị yêu cầu Android API 35 trở lên. Các bản lưu thiếu văn bản hiển thị số trang chưa thể tìm. Chỉ mục cục bộ được làm mới theo danh sách bản lưu khi tra cứu.

`SavedPageSearchDatabaseTest` chạy thành công trên Pixel 8 API 34, xác minh truy vấn tiếng Việt, khóa tài khoản/workspace và thay thế chỉ mục từ phiên bản cũ sang phiên bản mới trong Room thật. Build Debug, lint và JVM regression đạt.

## Tìm nội dung PDF trên Android đời cũ

Reader ưu tiên text layer trên Android hỗ trợ, sau đó dùng OCR đã duyệt của bản tài liệu nếu có. Nếu cả hai nguồn trống, Reader dùng ML Kit đóng gói trong app để nhận dạng từng trang ngay trên thiết bị. Reader đệm kết quả theo trang của bản đang mở. Đổi truy vấn hoặc thoát màn sẽ hủy tác vụ chờ, và vẫn có thể đọc ảnh PDF nếu nhận dạng một trang thất bại.

Trên Pixel 8 API 34 ở chế độ máy bay, bài instrumentation tìm `2x` trong PDF mẫu và mở đúng trang 2, rồi kiểm văn bản OCR ở trang đó. Bộ kiểm mất 20,849 giây trên emulator. Kết quả đo gồm khởi tạo và tương tác UI.

```powershell
adb shell am instrument -w -e class 'com.example.dailylearn.feature.account.ReaderScreenTest#recognizesAndFindsTextInOfflinePdfOnOlderAndroid' com.example.dailylearn.test/androidx.test.runner.AndroidJUnitRunner
```
