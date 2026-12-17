# Hợp đồng tích hợp Ngày 1

Các kiểu Kotlin nằm trong `core/model/StudyModels.kt` và `core/data/StudyPorts.kt`. Giá trị ví dụ và PDF nằm trong [fixtures/seminar](../fixtures/seminar). Endpoint bên dưới là hợp đồng để các nhánh triển khai và ghép ở mốc tích hợp.

## Phiên, tài liệu và nguồn

| Kiểu | Trường hoặc đường dẫn | Quy ước |
| --- | --- | --- |
| Phiên | `userId`, `displayName`, `workspaceId`, `workspaceName` | Với dữ liệu thật, backend lấy UID từ Firebase ID token đã xác thực và kiểm tra quyền workspace. Phiên mẫu ở app debug chỉ dùng để tự kiểm thử. |
| Tài liệu | `documentId`, `workspaceId`, `documentVersion`, `fileName`, `mimeType`, `storagePath`, `pageCount`, `uploadStatus`, `indexStatus` | ID tài liệu ổn định. Phiên bản bắt đầu từ 1 và tăng khi đổi nội dung. Upload và lập chỉ mục có trạng thái riêng. Metadata có thể nằm tại `users/{uid}/workspaces/{workspaceId}/documents/{documentId}`. |
| Tệp | `users/{uid}/workspaces/{workspaceId}/documents/{documentId}/{documentVersion}/{fileName}` | Dùng định danh chủ sở hữu đã xác thực. Mỗi phiên bản dùng đường dẫn riêng. Rules emulator giới hạn quyền theo UID. |
| Trích dẫn | `documentId`, `documentVersion`, `pageNumber`, `chunkId`, `excerpt` | Số trang bắt đầu từ 1. Kiểm tra đủ ID, phiên bản và số trang trước khi mở. Trang mẫu ứng với văn bản thật trong PDF. |
| OCR | `documentId`, `pageNumber`, `text` | Văn bản từ ảnh hoặc kết quả được người dùng sửa trước khi gửi giải bài. Xem mục `ocr` trong JSON để thử riêng camera và backend AI. |

`UploadStatus` gồm `QUEUED`, `UPLOADING`, `UPLOADED`, `FAILED`. `IndexStatus` gồm `PENDING`, `INDEXING`, `READY`, `FAILED`, `STALE`. Dịch vụ truy xuất chỉ trả các đoạn từ phiên bản tài liệu hợp lệ có chỉ mục `READY`.

## Truy xuất, giải bài và chat

Backend dùng `Authorization: Bearer <Firebase ID token>`. Các request gửi `workspaceId` và `documentIds` của nguồn đã chọn. Backend kiểm tra quyền trên từng tài liệu. Yêu cầu ngoài phạm vi bị từ chối.

| Phương thức | Đầu vào bổ sung | Kết quả |
| --- | --- | --- |
| `POST /v1/search` | `query` | Mảng trích dẫn. Mảng rỗng biểu thị truy vấn hợp lệ chưa tìm thấy đoạn. |
| `POST /v1/summary` | `documentId`, `documentVersion`, `length` (`short` hoặc `medium`), `language` (`vi` hoặc `en`). | `documentId`, `documentVersion` và `segments`. Mỗi phần có `text` và mảng `citations` đầy đủ. |
| `POST /v1/solve` | `question` | `steps` là mảng chuỗi có thứ tự, `answer` và `citations`. Dùng mảng rỗng khi lời giải không sử dụng tài liệu. |
| `POST /v1/chat` | `message`, `conversationId` tùy chọn | SSE. Sự kiện `text_delta` gửi `{"text":"…"}`. Sự kiện `completed` gửi `{"conversationId":"…","citations":[…]}`. Client hủy bằng cách đóng stream. |

Ví dụ truy xuất từ [dữ liệu seminar](../fixtures/seminar/day-one.json).

```json
{
  "workspaceId": "demo-math",
  "documentIds": ["calculus-derivatives"],
  "query": "quy tắc lũy thừa"
}
```

Lỗi trả `{"error":{"code":"QUOTA_EXCEEDED","message":"…"}}` với mã HTTP phù hợp. Sau khi stream đã bắt đầu, gửi SSE `error` theo cùng cấu trúc rồi đóng stream. Client ánh xạ lỗi để hiển thị thông báo theo ngôn ngữ.

| Mã | Ý nghĩa |
| --- | --- |
| `INVALID_INPUT` | Thiếu hoặc sai dữ liệu đầu vào |
| `UNAUTHENTICATED` | Thiếu phiên hoặc token mất hiệu lực |
| `FORBIDDEN` | Tài liệu hoặc workspace không thuộc phạm vi được phép |
| `NOT_FOUND` | Tài nguyên được yêu cầu không tồn tại |
| `OFFLINE` | Client xác định mất kết nối |
| `QUOTA_EXCEEDED` | Backend từ chối vì vượt hạn mức |
| `UNAVAILABLE` | Dịch vụ tạm lỗi |
| `CONFLICT` | Phiên bản tài liệu đã thay đổi. Tải lại metadata trước khi thử lại. |

## Các luồng dùng chung khác

### Tải PDF trong bản seminar cục bộ

Các endpoint sau chỉ dùng cho workspace mẫu trên backend loopback. PDF có lớp văn bản, tối đa 10 MiB và 100 trang. Tài liệu mới bắt đầu ở phiên bản `1`. Khi thay PDF, mã tài liệu giữ nguyên và phiên bản tăng. Tải lại cùng nội dung hiện tại trả metadata hiện tại. Backend trả thành công sau khi đã tạo chỉ mục và lưu PDF.

| Phương thức | Đầu vào | Kết quả |
| --- | --- | --- |
| `POST /v1/documents` | Query `workspaceId`, `fileName`. Body là tệp với `Content-Type: application/pdf`. | Metadata tài liệu với `uploadStatus: UPLOADED` và `indexStatus: READY`. |
| `GET /v1/documents` | Query `workspaceId`. | Mảng metadata của các PDF đã tải trong workspace mẫu. |
| `GET /v1/documents/{documentId}/versions/{version}/pdf` | Query `workspaceId`. | Nội dung PDF của đúng mã tài liệu và phiên bản. |
| `GET /v1/documents/{documentId}/versions/{version}` | Query `workspaceId`. | Metadata của đúng phiên bản để mở trang nguồn. Bản cũ có trạng thái chỉ mục `PENDING`. |
| `PUT /v1/documents/{documentId}/versions/{expectedVersion}` | Query `workspaceId`, `fileName`. Body là PDF mới với `Content-Type: application/pdf`. | Lưu phiên bản tiếp theo và lập chỉ mục. Khi phiên bản đã thay đổi trả `CONFLICT`. Thử lại cùng nội dung của lần thay vừa thành công trả metadata hiện tại. |
| `DELETE /v1/documents/{documentId}/versions/{version}/index` | Query `workspaceId`. | Gỡ chỉ mục phiên bản hiện tại, giữ PDF và trả metadata với `indexStatus: PENDING`. |
| `POST /v1/documents/{documentId}/versions/{version}/index` | Query `workspaceId`. | Lập lại chỉ mục từ PDF hiện tại và trả metadata với `indexStatus: READY`. |

`POST /v1/search` nhận mã PDF mới trong `documentIds`. Các PDF đã tải được lưu trong `backend/.seminar-data/`. Có thể dùng `SEMINAR_DATABASE` để đặt vị trí tệp SQLite.

Chỉ phiên bản tài liệu hiện tại được truy xuất và lập lại chỉ mục. Các bản PDF trước vẫn đọc được qua đường dẫn phiên bản để mở nguồn đã lưu. Yêu cầu thay đổi chỉ mục của phiên bản cũ trả `CONFLICT`.

Trong khi lập lại chỉ mục, metadata trả `INDEXING` và tìm kiếm không trả đoạn của tài liệu đó. Nếu xử lý thất bại, trạng thái `FAILED` được lưu và có thể thử lập lại. Nếu một yêu cầu gỡ chỉ mục hoặc thay phiên bản xảy ra trong lúc xử lý, kết quả cũ không được khôi phục đè lên trạng thái mới.

Chỉ mục đã tạo với phiên bản trích xuất hoặc mô hình embedding khác có trạng thái `STALE`. Chỉ mục cũ chưa ghi phiên bản cũng mang trạng thái này. Lập lại chỉ mục dùng cấu hình hiện tại. PDF và số phiên bản tài liệu vẫn dùng được để mở trích dẫn đã lưu.

Trong backend seminar, `POST /v1/summary` dùng một tài liệu đã lập chỉ mục, tối đa 500 đoạn và 48.000 ký tự. Theo mặc định, backend gửi đoạn nguồn tới Gemini qua gateway dùng chung, sau đó kiểm tra mã nguồn do mô hình trả về trước khi tạo trích dẫn. Một nhà cung cấp thử nghiệm tương thích Chat Completions có thể được chọn bằng `AI_BASE_URL`, `AI_MODEL` và `AI_API_KEY` trong môi trường tiến trình. Khi mô hình chưa cấu hình hoặc trả kết quả không hợp lệ, API trả `UNAVAILABLE`. Endpoint seminar dùng workspace mẫu cục bộ. Bản tích hợp cần kiểm tra Firebase ID token và quyền tài liệu theo hợp đồng chung.

F07 xuất một bản nháp học liệu JSON với `schemaVersion: 1`, `kind` là `FLASHCARD` hoặc `SHORT_ANSWER`, `question`, `answer` và mảng `citations` theo hợp đồng trên. Mỗi tệp gồm một câu hỏi và các nguồn của đoạn tóm tắt đã chọn. F11/F16 có thể đọc bản nháp rồi kiểm tra quyền tài liệu và duyệt lại nội dung trước khi lưu vào bộ thẻ hoặc đề.

### Hạn mức, sự kiện học và phiên thiết bị

- Hạn mức mẫu chứa `workspaceId`, `aiRequestsRemaining` và `storageBytesUsed`. Khi nối thật, backend kiểm tra và ghi nhận tiêu thụ. Trạng thái hạn mức do app hiển thị theo kết quả backend.
- Sự kiện học dùng `eventId`, `workspaceId`, `featureId`, `occurredAt` theo ISO 8601 và `topic`. Giữ nguyên `eventId` khi gửi lại để thống kê loại trùng.
- F09 lưu sự kiện hoàn thành trong Room cùng giao dịch cập nhật việc học. Sự kiện có `featureId: F09`, `topic` là tên việc học, và `eventId` giữ nguyên khi đọc lại. Bản ghi gắn thêm `userId` và `taskId` để giới hạn phiên và liên kết việc học. Kết nối đồng bộ sự kiện với F23 sẽ dùng hợp đồng dùng chung khi được triển khai.
- Nhánh F06–F10 cung cấp `PlannerLearningEventRepository(StudyPlannerDatabase.get(context).tasks()).observeEvents(session)`. Luồng này trả `LearningEvent` theo tài khoản và workspace, với cùng các trường mà F13 cung cấp. Khi ghép F23, kết hợp luồng F09 với `LearningEventRepository(database.learningEventDao()).observeEvents(session)` của F13 và loại trùng theo `eventId`. Hai luồng hiện đọc Room cục bộ; đồng bộ với backend cần được tích hợp riêng.
- F13 dùng ID của lượt đánh giá làm `eventId`. Lịch ôn và sự kiện được ghi cùng giao dịch vào Room. Mỗi lần thử lại lượt đó giữ nguyên ID. `occurredAt` là thời điểm UTC và `topic` là tên bộ thẻ.
- F23 có thể đọc luồng sự kiện cục bộ bằng `LearningEventRepository(database.learningEventDao()).observeEvents(session)` từ cùng `DailyLearnDatabase`. Lọc `featureId == "F13"` để đếm lượt ôn theo tài khoản và workspace. Luồng này dùng dữ liệu trên thiết bị trong giai đoạn seminar.
- Checkout tích hợp F06–F13 cung cấp `CombinedLearningEventRepository`, kết hợp hai repository theo phiên, sắp xếp theo thời điểm và loại trùng theo `eventId`. F23 có thể quan sát luồng này để đọc cả F09 và F13 trên thiết bị.
- Phiên thiết bị dùng `deviceId`, `deviceName` và `status`. Phần hạn mức/phiên mẫu dành cho Việt phát triển và kiểm thử độc lập.
- Các adapter debug mô phỏng phản hồi để cả nhóm bắt đầu từ cùng hợp đồng. Chủ từng tính năng triển khai luồng của mình. Leader đối chiếu hợp đồng khi ghép dịch vụ thật.
