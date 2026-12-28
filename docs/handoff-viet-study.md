# Bàn giao cho Việt · Sinh đề AI và thẻ nháp

**C2a v1 · F-TL06, F-KT01, F-KT03–04 · READY_FOR_INTEGRATION.** Producer là backend Trợ lý. Consumer là Luyện tập. [PR #10](https://github.com/NhatAnh03082005/DailyLearn/pull/10) đã nghiệm thu HTTP thật, Gemini Flash Lite và Firebase Emulator.

- Gọi `POST /v1/quizzes` với Firebase ID token. Body cần `requestId`, `workspaceId`, `sourceType`, `questionCount` từ 1–10, `language`, và `documentId`+`documentVersion` hoặc `topic`. DTO trả `schemaVersion`, `requestId`, `quizId`, `quizVersion`, `generatedByAi`, `questions`. Đọc 4 phương án theo `optionId`, không chấm theo text. Giữ ID đề/câu hỏi và version cho lần phát lại.
- Giữ cấu hình khi có lỗi. Thử lại cùng requestId/body khi lỗi 503 hoặc 429 theo Retry-After. Với 409, xem workspace/phiên bản hiện tại hoặc tạo requestId mới nếu thay payload. 400 là input, 401 yêu cầu xác thực, 403 thiếu quyền, 404 nguồn đã mất.
- Dùng [lệnh và JSON mẫu](quiz-api-draft.md) và [schema](../contracts/schemas/quiz.schema.json). `python -m backend.smoke_document_quiz --port 8083 --confirm-free-project` kiểm đúng đáp án 2x, bốn phương án, dẫn nguồn theo trang và replay. Việt triển khai adapter và màn xem lại/lưu đề. Không cần gọi Kotlin feature của Công để sinh quiz.

**C2b v1 · F-TL02, F-TL04, F-TL05, F-FC01 · WAITING_FOR_MEMBER_IMPLEMENTATION** cho inbox và màn lưu phía Việt. Backend draft sinh đúng 10 thẻ trong [PR #16](https://github.com/NhatAnh03082005/DailyLearn/pull/16). `POST /v1/documents/flashcard-drafts` nhận `workspaceId`, `documentVersions`, `language`, `allowProviderProcessing=true` và `focus?`. API trả [batch C2b](../contracts/schemas/flashcard-draft-batch.schema.json) theo thứ tự. Groq 20B nghiệm thu 10 thẻ và nguồn đúng trong 1.296 ms HTTP, dùng review trước khi lưu. Ca có focus quy tắc lũy thừa sau khi chỉnh prompt trả 10 thẻ trong 9.434 ms khi index lạnh. Thẻ mở rộng từ công thức vẫn cần rà điều kiện xác định trước khi lưu.

Việt triển khai [FlashcardDraftInbox](../app/src/main/java/com/example/dailylearn/core/domain/repository/StudyDraftInboxes.kt) với `submit(session: StudySession, batch: FlashcardDraftBatch): String` và `get(session: StudySession, batchId: String): FlashcardDraftBatch?`. Đối chiếu trường `batchId`, `origin`, `createdAtMillis`, `drafts`. Mỗi thẻ có `draftId`, `question`, `answer`, `citations: List<Citation>`. Bảo đảm đúng UID+workspace, chống trùng theo batch/draft ID và giữ mảng nguồn khi đọc. Hãy giữ nháp để thử lại nếu lưu lỗi, kiểm dữ liệu đầu vào trước persist và chỉ ghi thành thẻ sau thao tác xác nhận. Các byte DTO dùng `schemaVersion: 1` tại biên serialization.

```kotlin
val batchId = inbox.submit(session, reviewedBatch)
val batchForReview = inbox.get(session, batchId)
```

Sau khi cài backend và Firebase Emulator theo [cấu hình draft](document-flashcard-drafts.md), chạy `python -m backend.smoke_study_rag --port 8085 --confirm-free-project --flashcards-only`. Android Preview có thể dùng [PR #21](https://github.com/NhatAnh03082005/DailyLearn/pull/21). Ca end-to-end cần nối triển khai của Việt, kiểm lỗi lưu, lặp submit, đổi tài khoản và hủy màn duyệt.

> Việt có thể nối màn sinh đề vào [API C2a](https://github.com/NhatAnh03082005/DailyLearn/blob/main/docs/quiz-api-draft.md). Cấu hình từ 1 đến 10 câu, mỗi câu đúng 4 lựa chọn. Phần thẻ đã có API 10 nháp thật và hợp đồng inbox C2b. Nhờ Việt cài inbox, màn duyệt và lưu trên Luyện tập, giữ batchId/draftId để retry không nhân đôi.

Khi Việt cung cấp receiver, cấp `flashcardInbox` và `openFlashcardReview: (String) -> Unit` cho `AuthenticatedAssessmentScreen` và `documentAnswerRoutes`. Trợ lý gọi `submit` qua phiên hiện tại rồi chuyển batchId cho màn duyệt.
