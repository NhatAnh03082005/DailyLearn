# Dữ liệu, serialization và lỗi

Áp dụng cho dữ liệu đi qua ranh giới hoặc được đồng bộ. Cấu trúc bảng nội bộ do chủ tính năng quyết định. DTO, Entity và serialization thuộc tầng data ([kiến trúc](PROJECT_STRUCTURE.md)).

## 1. Định danh

| Dữ liệu | Quy ước |
| --- | --- |
| ID mới | `UUID.randomUUID().toString()`; tiền tố hiện có (`doc-`, `ws-`, `folder-`) được giữ |
| Ký tự hợp lệ | 1–128, không `/`, không ký tự điều khiển (như `solve_service.valid_id`) |
| Hồ sơ | `userId` là khóa hồ sơ (tài khoản: Firebase UID). ID khách phải ổn định, tách biệt; **định dạng chờ P02**. Không suy loại hồ sơ từ chuỗi ID |
| Workspace | `workspaceId`; workspace của khách chờ P02 |
| Chủ sở hữu | backend lấy UID từ token; **không tin** `userId` trong body |
| Tài liệu | `documentId` cố định, `documentVersion` từ 1, tăng khi đổi nội dung |
| Sự kiện | sinh từ hành động nghiệp vụ, **không đổi khi thử lại**; không tạo mới trong hàm gửi |
| ID cũ | không đổi (`f18-<quizId>`, `f21-<messageId>`, `demo-…`) |

## 2. Thời gian, số, null

- Khoảnh khắc trong JSON sự kiện: ISO 8601 UTC `yyyy-MM-dd'T'HH:mm:ss.SSS'Z'` (như hiện có).
- Trong Room/Firestore hiện dùng `…AtMillis: Long` (epoch ms): giữ; tên MUST nêu đơn vị (`fileSizeBytes`, `durationMinutes`).
- Ngày học: `localDate` dạng `yyyy-MM-dd` cộng `timeZoneId` (IANA), **chốt tại lúc hoàn thành**, không tính lại khi đổi múi giờ.
- Enum lưu bằng tên; khi đọc giá trị lạ dùng mặc định an toàn (như `enumOrDefault`). Không lưu `ordinal`.
- Trường bắt buộc không bao giờ `null`. Trường tùy chọn: bỏ khỏi JSON khi không có. Mảng rỗng là `[]`, không `null`.
- Người đọc bỏ qua trường lạ. **Ngoại lệ:** `/v1/solve` từ chối trường lạ, nên thêm trường request là thay đổi phá vỡ.
- Đổi nghĩa, đổi tên, xóa trường, thêm trường bắt buộc = phá vỡ → tăng `schemaVersion`/`/v2` và phối hợp.

## 3. Lưu trữ và migration

- MUST: mọi truy vấn dữ liệu riêng lọc theo `userId` và `workspaceId` (trừ ngày học: theo `userId`).
- MUST: thay đổi Room có tăng version, migration hoặc `AutoMigration`, JSON trong `app/schemas/`, test đọc lại dữ liệu cũ. **Cấm** `fallbackToDestructiveMigration`.
- MUST: file JSON cục bộ có `schemaVersion` (như `AssessmentStorage`).
- Đường dẫn tệp riêng giữ nguyên: `users/{uid}/workspaces/{workspaceId}/documents/{documentId}/{version}/{fileName}`; tên tệp qua `LibraryValidation.safeFileName`.
- Collection cho bộ thẻ công khai, bài đăng, báo cáo, hội thoại: **chưa chốt** (P12); chốt cùng Rules.
- Tham chiếu tệp trong hợp đồng là ID, không phải URL công khai hay đường dẫn máy.

## 4. Đồng bộ, thử lại, xóa

| Chủ đề | Quy ước (F-TK04) |
| --- | --- |
| Metadata bản ghi đồng bộ | `updatedAtMillis`, `deletedAtMillis?`, `revision`, `syncStatus` = `PENDING/SYNCED/FAILED/CONFLICT` |
| Xóa | đánh dấu `deletedAtMillis`, không xóa hẳn trước khi máy khác nhận |
| Gộp kết quả, ngày học | hợp theo ID/(userId, localDate), không nhân đôi |
| Thẻ sửa trên hai máy | giữ **cả hai** phiên bản cho người dùng chọn |
| Khách | chỉ cục bộ, không đẩy lên. Chuyển dữ liệu khách sang tài khoản không có trong proposal |
| Thử lại | cùng ID; kiểm lại phiên và quyền trước khi gửi, nhất là sau đổi tài khoản |

## 5. Lỗi

Ranh giới dùng 8 mã sẵn có; bên trong tính năng MAY dùng kiểu riêng (`AuthError`, `NameError`).

| Tình huống | Mã / cách thể hiện | HTTP | Tự thử lại |
| --- | --- | --- | --- |
| Dữ liệu sai | `INVALID_INPUT` | 400 | không |
| Chưa đăng nhập, khách dùng chức năng online | `UNAUTHENTICATED` | 401 | không |
| Không có quyền | `FORBIDDEN` | 403 | không |
| Không tồn tại | `NOT_FOUND` | 404 | không |
| Phiên bản đổi, cùng ID khác nội dung | `CONFLICT` | 409 | sau khi tải lại |
| Hết hạn mức | `QUOTA_EXCEEDED` | 429 (+`Retry-After`) | sau thời gian chờ |
| Mất mạng (client phát hiện) | `OFFLINE` | — | khi có mạng |
| Timeout, lỗi backend, lỗi/đầu ra AI không hợp lệ | `UNAVAILABLE` | 503 | có giới hạn |
| Lỗi database cục bộ | state riêng của màn hình (vd. `SAVE_FAILED`) | — | người dùng bấm |

- Body: `{"error":{"code":"…","message":"…"}}` ([schema](../contracts/schemas/error-response.schema.json)). SSE đã chạy thì gửi event `error` rồi đóng.
- Exception được ánh xạ **một lần** ở repository (`toErrorCode()`); UI chỉ nhận mã và dùng chuỗi đã dịch, không hiện `message` hay stack trace của server.
- Retry: repository/WorkManager chịu trách nhiệm tự động (có backoff, tối đa vài lần); UI cung cấp nút thử lại và giữ dữ liệu người dùng đã nhập.
- Trùng báo cáo, trùng import, trùng sự kiện là **thành công** (`already…: true`), không phải lỗi.
- MUST không nuốt exception: hoặc đổi thành state/mã lỗi, hoặc ghi log không nhạy cảm kèm lý do được bỏ qua.
