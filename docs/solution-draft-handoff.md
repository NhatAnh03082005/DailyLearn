# Nháp từ lời giải · F-TL05

**READY_FOR_REVIEW** cho preview thuộc Trợ lý. **WAITING_FOR_CONTRACT_APPROVAL** cho C2b và C3.

Sau khi mở lời giải thật, chọn **Tạo bản nháp từ lời giải** rồi bôi đoạn cần dùng. [CreateSolutionDraft](../app/src/main/java/com/example/dailylearn/feature/assessment/domain/SolutionDraft.kt) có hai phương thức:

- `flashcard(question: String, solution: String, selection: IntRange): SolutionDraft.Flashcard?` tạo hai mặt `question` và `answer` để xem lại. Dữ liệu vẫn cục bộ trong màn Trợ lý.
- `community(solution: String, selection: IntRange): SolutionDraft.Community?` chỉ lấy đoạn người dùng chọn. Nếu đoạn có URL/đường dẫn tệp riêng, preview báo nội dung không hợp lệ. Danh sách trích dẫn, metadata nguồn và các đoạn ngoài vùng chọn không được truyền vào nháp. Preview không đăng bài.

[SolutionDraftAction](../app/src/main/java/com/example/dailylearn/feature/assessment/presentation/SolutionDraftDialog.kt) gọi trực tiếp các chức năng này. Không có endpoint hay Firebase write. `SolutionDraftTest` kiểm tra biên vùng chọn, dữ liệu trùng với đoạn chọn và từ chối đường dẫn riêng.

- **Việt** xác nhận cổng `FlashcardDraftInbox` và DTO `origin=SOLUTION` trong [C2b](INTEGRATION_CONTRACTS.md#c2-đề-ai-và-thẻ-nháp-công--việt). Sau khi thống nhất, nhận nội dung chỉ khi người học đã rà.
- **Nhật Anh** xác nhận `CommunityDraftInbox.submit(session, draft): String`, route composer và xác thực của Cộng đồng trong [C3](INTEGRATION_CONTRACTS.md#c3-bản-nháp-cộng-đồng-công--nhật-anh). Candidate chỉ chứa `body` đã chọn. Ánh xạ `draftId`, `origin`, `postType` và kiểm khách chờ giao diện đã chốt.

> Phần giải bài đã tạo preview thẻ hoặc nháp cộng đồng từ đoạn người dùng tự chọn. Nhờ Việt/Nhật Anh chốt inbox và route duyệt để nối lưu hoặc soạn. Phía Trợ lý chưa gọi chức năng đăng.
