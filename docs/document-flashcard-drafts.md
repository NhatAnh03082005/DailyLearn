# Nháp thẻ từ tài liệu · F-TL04

`POST /v1/documents/flashcard-drafts` dùng máy chủ Trợ lý hiện có. Android gửi Firebase ID token, `workspaceId: string`, `documentVersions: object<documentId, integer>`, `language: "vi" | "en"` và `allowProviderProcessing: true`. Có thể gửi `focus?: string` để định hướng câu hỏi.

Trả đúng 10 thẻ nháp theo hình dạng schema C2b tại [flashcard-draft-batch.schema.json](../contracts/schemas/flashcard-draft-batch.schema.json). Mỗi thẻ có ID, hai mặt và nguồn được đối chiếu với đoạn PDF có quyền. Backend không lưu vào thư viện thẻ. Khi provider lỗi hoặc tạo thẻ thiếu nguồn, API trả mã lỗi để người dùng giữ tài liệu đã chọn và thử lại. Mỗi lượt thử tạo nháp tính theo một yêu cầu AI. Màn Trợ lý giữ batchId và draftId khi sửa hai mặt. Cổng `FlashcardDraftInbox` theo C2b v1 sẽ nhận batch khi người dùng chọn rà trong Luyện tập. Việt cung cấp triển khai inbox và route duyệt.

[DocumentFlashcards.generate(uid, request)](../backend/document_flashcards.py) truy xuất nguồn qua `StudyRagService.prepare`, sinh dữ liệu có cấu trúc và kiểm lại quyền trước khi trả. [study_rag_http.py](../backend/study_rag_http.py) chứa điểm đăng ký HTTP. Groq 20B là tuyến ưu tiên. Gemini có thể dùng khi nhóm đã bật fallback Free Tier.

Chạy `python -m backend.smoke_study_rag --port 8083 --confirm-free-project --flashcards-only` sau khi khởi động backend và Firebase Emulator theo [hướng dẫn](study-provider-routing.md). Một lượt Gemini thật trên PDF mẫu trả đủ 10 thẻ, ID và trích dẫn hợp lệ. `gemini-3.5-flash-lite` mất 5.000 ms upstream và 8.049 ms HTTP, 275 token vào và 1.287 token ra. Tập mẫu hẹp làm một số câu gần nghĩa và có lỗi chính tả tiếng Việt. Bắt buộc rà trước khi lưu. Ca Groq 20B có focus tiếng Việt trả đủ 10 thẻ với nguồn thật trong 9.434 ms HTTP khi index lạnh. Có thẻ áp dụng công thức sang số mũ khác, người học cần kiểm miền xác định trước khi lưu.

> Việt có thể đọc cấu trúc nháp có nguồn trong API Trợ lý. Trợ lý chịu trách nhiệm cấp nháp và màn sửa. Việt triển khai `FlashcardDraftInbox`, giữ ID khi retry và nối route duyệt theo [hướng dẫn C2b](handoff-viet-study.md).
