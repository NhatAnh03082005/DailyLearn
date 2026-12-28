# Lập chỉ mục PDF cá nhân

**F-TL01 / F-TL03.** Trong thư viện, đợi PDF tải lên hoàn tất rồi chọn **Lập chỉ mục**. App theo dõi trạng thái trên metadata của bản hiện hành. Với trạng thái lỗi, cũ hoặc tác vụ bị ngắt, người dùng có thể thử lại. Tệp không có text layer hay OCR đã lưu trả chỉ mục không có trang, yêu cầu người dùng bổ sung nguồn có chữ.

`POST /v1/documents/index` nhận JSON `{"workspaceId":"calculus","documentId":"derivatives","documentVersion":1}` và Firebase ID token. Backend xác minh quyền sở hữu PDF trước khi tải file và kiểm lại phiên bản ở giao dịch ghi trạng thái. Trả `{"indexStatus":"READY","coverage":{"documentId":"derivatives","documentVersion":1,"pageCount":3,"indexedPages":[1,2],"partiallyIndexedPages":[]}}` khi có nguồn dùng được. `READY` có thể chứa một phần tài liệu. Đọc `coverage` để biết số trang, ví dụ trên có một trang trắng. `FAILED` và coverage rỗng khi PDF không có đoạn trích. Lỗi 400 cho input, 401 thiếu phiên, 403 thiếu quyền, 404 bản cũ/đã gỡ, 503 xử lý tạm thời thất bại. Firestore lưu trạng thái cùng tài liệu; E5, FAISS và FTS5 vẫn được tái tạo theo generation trong cache tiến trình khi cần.

Huy truyền `providePrivateLibraryIndex(session, baseUrl, allowEmulatorHttp, token, checkSession)` vào `LibraryViewModel` khi nối Release. Chỉ bật HTTP cho loopback Emulator. Firebase Rules và DTO metadata hiện có giữ nguyên. App Debug đã cấp factory trong AccountRoutes.

## Kiểm thử

Chạy `python -m backend.serve_documents` với Firebase Emulator theo [cấu hình truy xuất](study-assistant-integration.md), sau đó `python -m backend.smoke_document_search --port 8083 --check-index`. Không cần AI provider. Nghiệm thu PDF thật + Firebase Emulator + E5/FAISS/FTS5 thấy `PENDING → READY`, đọc lại được từ Firestore, bài PDF trắng chuyển `FAILED`, replay cùng phiên bản ổn định. HTTP từ chối token thiếu/sai tài khoản/version. Trang 2 đứng đầu cả ba truy vấn mẫu. Lần tạo lạnh 8.460 ms, ba lượt truy xuất ấm 248/229/100 ms. Số đo gồm HTTP và Firebase Emulator.

Thiết bị chạy `adb shell am instrument -w -e privateIndexAcceptance true -e class com.example.dailylearn.feature.account.library.ChatAttachmentImportTest com.example.dailylearn.test/androidx.test.runner.AndroidJUnitRunner`. Chuyển tiếp cổng backend 8083 và ba Firebase Emulator. Ca này kiểm upload thật từ PDF tạo trên Android, gọi cổng index bằng adapter, rồi chờ metadata READY.
