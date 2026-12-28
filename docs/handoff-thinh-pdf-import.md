# Bàn giao cho Thịnh · Nhập PDF từ chat

**C7 v1 · F-CD08 và F-TL01.** Công cung cấp cổng nhận PDF trong Android, Thịnh triển khai thao tác “Thêm vào thư viện” trong chat. Luồng chat và quyền thành viên hội thoại vẫn cần nghiệm thu với dữ liệu tích hợp. Cổng thuộc Kotlin, chạy trong cùng ứng dụng.

## Cách gọi

Huy có thể cấp `AccountServices.get(context).attachmentDocuments` cho composition root của chat. Nhận interface [AttachmentDocumentImporter](../app/src/main/java/com/example/dailylearn/core/domain/repository/AttachmentDocumentImporter.kt) qua constructor. Hàm là `suspend fun import(session: StudySession, request: DocumentImportRequest, file: LocalFileRef): DocumentImportResult`. Xem [adapter Firebase và thư viện](../app/src/main/java/com/example/dailylearn/feature/account/library/data/ChatAttachmentImportAdapter.kt).

1. Chat kiểm UID đang đăng nhập có quyền đọc đúng hội thoại, tin nhắn và attachment. Tải PDF bằng Firebase Storage SDK dưới phiên đó rồi chốt tệp cục bộ trong `File(context.cacheDir, "chat-attachments")`. Mỗi tệp là một file trực tiếp trong thư mục. Truyền path cục bộ sau khi tải hoàn tất. Xóa bản tải tạm của chat khi luồng hoàn tất.
2. Dùng `StudySession` thực của workspace đích. `DocumentImportRequest` gồm `importId`, `conversationId`, `messageId`, `attachmentId`, `fileName`, `mimeType` dạng String và `sizeBytes` dạng Long. Giữ `importId` ổn định khi thử lại. Chat giữ các ID nguồn, thư viện nhận diện trùng theo bộ ID nguồn và tài khoản/workspace.
3. Cổng kiểm lại tài khoản, workspace, kích thước, định dạng và tên tệp. Kết quả gồm `documentId: String`, `documentVersion: Int`, `uploadStatus: UploadStatus`, `indexStatus: IndexStatus` và `alreadyImported: Boolean`. Tài liệu mới bắt đầu ở `QUEUED/PENDING`. Hiển thị thư viện để theo dõi upload và indexing.

```kotlin
val result = attachmentDocuments.import(
    session,
    DocumentImportRequest(importId, conversationId, messageId, attachmentId, name, "application/pdf", bytes),
    LocalFileRef(downloadedPdf.path),
)
```

Mẫu input và output nằm trong [bộ ví dụ C7](../contracts/examples/). Kích thước file nhập tối đa 10 MiB/100 trang theo giới hạn thư viện. `UNAUTHENTICATED` yêu cầu đăng nhập, `FORBIDDEN` báo phiên hoặc nguồn thiếu quyền, `NOT_FOUND` báo file tạm hoặc đích đã biến mất, `INVALID_INPUT` báo PDF lỗi hoặc vượt giới hạn, `OFFLINE` cho thử lại cùng yêu cầu và file tạm. `QUOTA_EXCEEDED`/ `UNAVAILABLE` dùng thông báo và retry phù hợp, không tạo ID mới khi thử lại cùng attachment. Thư viện tạo bản dưới UID người nhận và lưu `origin=CHAT`. Path tạm và định danh hội thoại không đi vào metadata thư viện.

## Nghiệm thu

[PR #24](https://github.com/NhatAnh03082005/DailyLearn/pull/24) đã merge tại `ffbcdaeb6c97daad208999cd03028601009b1598`. Pixel 8 API 34 và Firebase Emulator thực xác nhận nhập, chống trùng, chặn sai phiên/PDF lỗi và tải lại cùng byte. **READY_FOR_INTEGRATION** cho receiver, **WAITING_FOR_MEMBER_IMPLEMENTATION** cho thao tác từ chat.

Dùng Firebase Emulator `demo-dailylearn` và APK Debug. Chạy `adb shell am instrument -w -e class com.example.dailylearn.feature.account.library.ChatAttachmentImportTest com.example.dailylearn.test/androidx.test.runner.AndroidJUnitRunner`. Test receiver độc lập dùng PDF được tạo thực và Firebase Emulator. Chat cần kiểm thêm hai tài khoản thuộc/ngoài hội thoại, thu hồi quyền, file đã gỡ và xử lý retry. Mục P11 về giới hạn gửi file trong chat vẫn thuộc Thịnh/Huy.

> Thịnh có thể nối nút “Thêm vào thư viện” với `AttachmentDocumentImporter.import`. Bạn kiểm quyền hội thoại và tải file vào app-private cache trước. Bên thư viện kiểm PDF, nhận diện trùng và đưa vào hàng đợi upload của workspace người nhận. Mở [hợp đồng C7](https://github.com/NhatAnh03082005/DailyLearn/blob/main/docs/INTEGRATION_CONTRACTS.md#c7-nh%E1%BA%ADp-pdf-t%E1%BB%AB-chat-th%E1%BB%8Bnh--c%C3%B4ng) để xem DTO và ca lỗi.
