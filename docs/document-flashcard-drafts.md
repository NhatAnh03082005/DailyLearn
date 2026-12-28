# Nháp thẻ từ tài liệu · F-TL04

`POST /v1/documents/flashcard-drafts` dùng máy chủ Trợ lý hiện có. Android gửi Firebase ID token, `workspaceId: string`, `documentVersions: object<documentId, integer>`, `language: "vi" | "en"` và `allowProviderProcessing: true`. Có thể gửi `focus?: string` để định hướng câu hỏi.

Trả đúng 10 thẻ nháp theo hình dạng schema C2b tại [flashcard-draft-batch.schema.json](../contracts/schemas/flashcard-draft-batch.schema.json). Mỗi thẻ có ID, hai mặt và nguồn được đối chiếu với đoạn PDF có quyền. Backend không lưu vào thư viện thẻ. Khi provider lỗi hoặc tạo thẻ thiếu nguồn, API trả mã lỗi để người dùng giữ tài liệu đã chọn và thử lại. Mỗi lượt thử tạo nháp tính theo một yêu cầu AI. Màn duyệt và cổng gửi sang Luyện tập cần đi qua quy trình C2b.

[DocumentFlashcards.generate(uid, request)](../backend/document_flashcards.py) truy xuất nguồn qua `StudyRagService.prepare`, sinh dữ liệu có cấu trúc và kiểm lại quyền trước khi trả. [study_rag_http.py](../backend/study_rag_http.py) chứa điểm đăng ký HTTP. Groq 20B là tuyến ưu tiên. Gemini có thể dùng khi nhóm đã bật fallback Free Tier.

Chạy `python -m backend.smoke_study_rag --port 8083 --confirm-free-project --flashcards-only` sau khi khởi động backend và Firebase Emulator theo [hướng dẫn](study-provider-routing.md). Một lượt Gemini thật trên PDF mẫu trả đủ 10 thẻ, ID và trích dẫn hợp lệ. `gemini-3.5-flash-lite` mất 5.000 ms upstream và 8.049 ms HTTP, 275 token vào và 1.287 token ra. Tập mẫu hẹp làm một số câu gần nghĩa và có lỗi chính tả tiếng Việt. Bắt buộc rà trước khi lưu.

> Việt có thể đọc cấu trúc nháp có nguồn trong API Trợ lý. Trợ lý chịu trách nhiệm cấp nháp và màn sửa. Nhờ Việt thống nhất `FlashcardDraftInbox`, route duyệt và quy tắc dùng draftId với Công trước khi nối lưu thẻ qua C2b.
