# Bàn giao cho Nhật Anh · Soạn nháp từ lời giải

**C3 v1 · F-TL05, F-KT05 và F-CD01.** Inbox và màn soạn từ [PR #28](https://github.com/NhatAnh03082005/DailyLearn/pull/28) đã vào main. F20 Debug với Firebase Auth mở màn soạn bằng phiên đang đăng nhập và dùng lại inbox này. Trợ lý tạo preview từ đoạn lời giải đã chọn. Cộng đồng sở hữu inbox, màn soạn, lưu nháp và đăng sau xác nhận. [PR #21](https://github.com/NhatAnh03082005/DailyLearn/pull/21) có phần preview và ca test lựa chọn. C3 là cổng Kotlin nội bộ.

[CommunityDraftInbox](../app/src/main/java/com/example/dailylearn/core/domain/repository/CommunityDraftInbox.kt) là cổng từ PR #28. Hai hàm là `suspend fun submit(session: StudySession, draft: CommunityDraft): String` và `suspend fun get(session: StudySession, draftId: String): CommunityDraft?`. Truyền `draftId` thu được vào route composer do Cộng đồng sở hữu. Composer xác minh phiên tài khoản, tải theo ID trong inbox của đúng người dùng, để người dùng sửa và quyết định đăng. Luồng khách yêu cầu đăng nhập. Tạo hoặc cập nhật cùng draftId trong inbox, không nhân đôi và không tự đăng.

Producer lời giải gửi `origin=SOLUTION`, `postType=SOLUTION`, `draftId: String`, `body: String`, `createdAtMillis: Long`; `title/subject: String?` là tùy chọn. Body là đoạn người dùng đã bôi. Dữ liệu của PDF, ghi chú, signed URL, storage path và đoạn trích khác thuộc phiên riêng. Trong #28, inbox trả `INVALID_INPUT` khi ID hoặc nháp không hợp lệ và `UNAUTHENTICATED` khi thiếu tài khoản hoặc UID của phiên truyền vào khác UID đang đăng nhập. Với phiên hợp lệ, `get` trả `null` nếu không có nháp trong phạm vi tài khoản và không gian học đó. Giữ cùng `draftId` khi thử lại. Khi tuần tự hóa dùng `schemaVersion: 1` theo [schema](../contracts/schemas/community-draft.schema.json) và [ví dụ](../contracts/examples/community-draft.example.json).

```kotlin
val draftId = inbox.submit(session, reviewedSolutionDraft)
val privateDraft = inbox.get(session, draftId)
```

Preview hiện dùng `CreateSolutionDraft.community(solution: String, selection: IntRange): SolutionDraft.Community?` trong [mã #21](https://github.com/NhatAnh03082005/DailyLearn/pull/21/files). Nghiệm thu hợp đồng `python contracts/validate.py`. Nghiệm thu preview `adb shell am instrument -w -e class com.example.dailylearn.feature.assessment.presentation.SolutionDraftActionTest com.example.dailylearn.test/androidx.test.runner.AndroidJUnitRunner`. Sau khi nối inbox, cần kiểm thay đổi tài khoản, thoát composer không đăng, gửi lại cùng ID và đăng bằng xác nhận rõ ràng. Huy cần truyền receiver và callback mở composer vào app composition root.

> Bản Debug có tài khoản đã nối adapter và route soạn riêng của F20. Huy nối composition root Release. Nhật Anh cung cấp dịch vụ bảng tin khi sẵn sàng. [PR #21](https://github.com/NhatAnh03082005/DailyLearn/pull/21) ghi preview phía Trợ lý và phạm vi dữ liệu.

Route Debug [`assessment/community-draft/{draftId}`](../app/src/debug/java/com/example/dailylearn/debug/SolverCommunityDraftRoutes.kt) nhận ID đã mã hóa. [AppNavHost](../app/src/debug/java/com/example/dailylearn/debug/AppNavHost.kt) dùng UID Firebase và workspace từ phiên hiện hành. Màn soạn có thể sửa và lưu vào cùng bản nháp Room. Đây là nháp riêng, chưa có chức năng đăng công khai trên route này. Cách nối không đổi DTO, Rules hay schema database.

## Kiểm tra mốc 29/12

- Nhánh #28 đã ghép `main@b33642a` ở commit `33dfc24`. Build Debug, build APK kiểm thử, lint và 36 ca JVM đạt với `-PfirebaseAuth=false -PseminarSearch=false`. Bộ kiểm kiến trúc đạt 153 tệp Kotlin và bộ kiểm hợp đồng đạt 16 schema. Fixture trong APK Debug khớp mẫu JSON của C3.
- Bốn ca trên máy ảo API 37 đạt. `CommunityDraftDatabaseTest` kiểm cập nhật cùng `draftId`, đọc lại sau khi mở lại DB, cách ly tài khoản và không gian học, từ chối khách. `CommunityComposerAcceptanceTest` kiểm giữ bản gốc khi thoát, hủy xác nhận và chỉ gọi hàm đăng với bản đã sửa sau xác nhận. Hai ca `SolutionDraftActionTest` kiểm preview từ đoạn người dùng đã chọn và hồi quy khi chuyển nội dung đã rà sang Luyện tập.
- Đã thử từ app qua **AI problem solving → Community draft demo → Open sample draft**. Route Debug `community/compose/{draftId}` tải đúng nháp `cdraft-001`. Sửa rồi thoát và hủy xác nhận đều có 0 bài. Xác nhận đăng tạo 1 bài thử chứa bản sửa. Bài thử chỉ tồn tại trong phiên demo.

## Các điểm cần chốt cho điều hướng chung và xuất bản

| Mục | Cần xác nhận |
| --- | --- |
| **P03 · Công, Việt và Nhật Anh** | Dùng cổng `submit/get` và DTO C3 v1. Công cấp đoạn lời giải đã rà. Việt dùng `origin=WRONG_ANSWER` cho câu sai. Producer giữ ID khi retry và xác định `postType` theo loại bài. |
| **P08 · Huy, Công và Nhật Anh** | Cấp phiên tài khoản và không gian học đang hoạt động từ composition root. Route F20 Debug đã hoạt động trong SessionScope. Huy cần đăng ký route chung cho Release khi ghép luồng tài khoản; quyết định P08 về điều hướng chung vẫn mở. |
| **Mã lỗi · các bên dùng C3** | Đối chiếu hợp đồng hiện tại với hành vi ở #28 đã ghi trên. Thống nhất có cần dùng `FORBIDDEN` tại ranh giới khác theo D09 trước khi sửa hợp đồng; kết quả tra cứu vẫn giữ kín nháp ngoài phạm vi. |

Các mục này đang chờ xác nhận. Phạm vi kiểm ngày 29/12 là inbox và composer với dữ liệu mẫu; chuyển từ Trợ lý bằng phiên thật và đăng lên bảng tin sẽ được kiểm ở lượt tích hợp.

## Chuẩn bị tích hợp ngày 30/12

- Mở bản Debug rồi đi từ **Trang chủ → Cộng đồng (xem trước)**. Hai hồ sơ `A` và `B` thấy các bài thử đã xác nhận trên cùng thiết bị. Luồng soạn mới hỗ trợ câu hỏi và lời giải, bộ lọc lấy theo môn học. Thử lại cùng mã đăng và cùng nội dung trả về bài hiện có. Bảng tin thử dùng Room riêng. Dữ liệu Firebase dùng chung vẫn chờ P12.
- `submitReviewedCommunityDraft` kiểm tài khoản và không gian học trước và sau khi lưu. Hàm nhận đoạn đã rà qua `CommunityDraft`, trả `draftId` và không gọi đăng. Dùng `CommunityComposerRoute.forDraft(draftId)` để mã hóa ID làm tham số điều hướng. Nếu nháp không có trong phạm vi đang mở, màn soạn hiện trạng thái thiếu nháp. Nếu đổi phiên khi đang soạn, route đóng màn của phiên cũ.
- Huy có thể cấp `activeSession`, `CommunityDraftInbox` và cổng đăng vào bộ đăng ký `communityComposerRoutes`. Wiring hiện tại sử dụng hồ sơ thử Debug. Công và Việt vẫn dùng cổng C3 đã nêu ở trên, với nội dung đã rà và ID giữ nguyên khi thử lại. Thống nhất P03/P08 trước khi ghép producer và phiên thật.
- Build Debug, lint, 39 ca JVM và 5 ca Android liên quan đều đạt với `-PfirebaseAuth=false -PseminarSearch=false`. Trên máy ảo API 37, A đăng sau xác nhận, B đọc được bài, nháp C3 mở đúng nội dung qua ID và bảng tin tiếng Việt vẫn hiện bài sau khi mở lại app. Ca kiểm thử riêng bao phủ tài khoản/không gian học đổi giữa lúc lưu nháp, nháp bị thiếu và ID có ký tự cần mã hóa.
Kiểm tích hợp C3 bằng `adb shell am instrument -w -e communityHandoffAcceptance true -e class com.example.dailylearn.feature.assessment.presentation.CommunitySolutionHandoffTest com.example.dailylearn.test/androidx.test.runner.AndroidJUnitRunner`. Test tạo tài khoản trên Firebase Auth Emulator, chọn một đoạn lời giải, mở route soạn, sửa rồi lưu đúng bản nháp Room và kiểm cách ly workspace. Dùng nội dung tổng hợp để kiểm cổng, không cần gọi dịch vụ AI. Xuất bản và APK Release đã ký cần nghiệm thu chung.
