# Bàn giao cho Nhật Anh · Soạn nháp từ lời giải

**C3 v1 · F-TL05, F-KT05 và F-CD01 · WAITING_FOR_MEMBER_IMPLEMENTATION.** Trợ lý tạo preview từ đoạn lời giải đã chọn. Cộng đồng sở hữu inbox, màn soạn, lưu nháp và đăng sau xác nhận. [PR #21](https://github.com/NhatAnh03082005/DailyLearn/pull/21) có phần preview và ca test lựa chọn. C3 là cổng Kotlin nội bộ.

Nhật Anh đã đưa [CommunityDraftInbox tại PR #28](https://github.com/NhatAnh03082005/DailyLearn/pull/28/files) lên PR. Hai hàm là `suspend fun submit(session: StudySession, draft: CommunityDraft): String` và `suspend fun get(session: StudySession, draftId: String): CommunityDraft?`. Truyền `draftId` thu được vào route composer do Cộng đồng sở hữu. Composer xác minh phiên tài khoản, tải theo ID trong inbox của đúng người dùng, để người dùng sửa và quyết định đăng. Luồng khách yêu cầu đăng nhập. Tạo hoặc cập nhật cùng draftId trong inbox, không nhân đôi và không tự đăng.

Producer lời giải gửi `origin=SOLUTION`, `postType=SOLUTION`, `draftId: String`, `body: String`, `createdAtMillis: Long`; `title/subject: String?` là tùy chọn. Body là đoạn người dùng đã bôi. Dữ liệu của PDF, ghi chú, signed URL, storage path và đoạn trích khác thuộc phiên riêng. Kiểm body, phiên và phạm vi bản nháp, trả `INVALID_INPUT` khi body sai, `UNAUTHENTICATED` khi thiếu tài khoản, `FORBIDDEN` khi không đúng người dùng. Cho thử lại cùng draftId. Khi tuần tự hóa dùng `schemaVersion: 1` theo [schema](../contracts/schemas/community-draft.schema.json) và [ví dụ](../contracts/examples/community-draft.example.json).

```kotlin
val draftId = inbox.submit(session, reviewedSolutionDraft)
val privateDraft = inbox.get(session, draftId)
```

Preview hiện dùng `CreateSolutionDraft.community(solution: String, selection: IntRange): SolutionDraft.Community?` trong [mã #21](https://github.com/NhatAnh03082005/DailyLearn/pull/21/files). Nghiệm thu hợp đồng `python contracts/validate.py`. Nghiệm thu preview `adb shell am instrument -w -e class com.example.dailylearn.feature.assessment.presentation.SolutionDraftActionTest com.example.dailylearn.test/androidx.test.runner.AndroidJUnitRunner`. Sau khi nối inbox, cần kiểm thay đổi tài khoản, thoát composer không đăng, gửi lại cùng ID và đăng bằng xác nhận rõ ràng. Huy cần truyền receiver và callback mở composer vào app composition root.

> Nhật Anh triển khai CommunityDraftInbox theo C3 v1 rồi cấp adapter và callback mở composer bằng draftId. Trợ lý chỉ chuyển nội dung đã bôi, giữ bản nháp riêng và không tự đăng. [PR #21](https://github.com/NhatAnh03082005/DailyLearn/pull/21) ghi preview phía Trợ lý và phạm vi dữ liệu.

Sau khi #28 vào main, Công nối kiểu dữ liệu C3 từ đó. Huy và Nhật Anh vẫn cần cấp session thật và route composer trong app.
