# Bàn giao cho Nhật Anh · Soạn nháp từ lời giải

**C3 v1 · F-TL05, F-KT05 và F-CD01.** Inbox và màn soạn đã kiểm thử với nháp mẫu trên nhánh [PR #28](https://github.com/NhatAnh03082005/DailyLearn/pull/28). Luồng chuyển nháp bằng tài khoản thật đang chờ tích hợp. Trợ lý tạo preview từ đoạn lời giải đã chọn. Cộng đồng sở hữu inbox, màn soạn, lưu nháp và đăng sau xác nhận. [PR #21](https://github.com/NhatAnh03082005/DailyLearn/pull/21) có phần preview và ca test lựa chọn. C3 là cổng Kotlin nội bộ.

Nhật Anh đã đưa [CommunityDraftInbox tại PR #28](https://github.com/NhatAnh03082005/DailyLearn/pull/28/files) lên PR. Hai hàm là `suspend fun submit(session: StudySession, draft: CommunityDraft): String` và `suspend fun get(session: StudySession, draftId: String): CommunityDraft?`. Truyền `draftId` thu được vào route composer do Cộng đồng sở hữu. Composer xác minh phiên tài khoản, tải theo ID trong inbox của đúng người dùng, để người dùng sửa và quyết định đăng. Luồng khách yêu cầu đăng nhập. Tạo hoặc cập nhật cùng draftId trong inbox, không nhân đôi và không tự đăng.

Producer lời giải gửi `origin=SOLUTION`, `postType=SOLUTION`, `draftId: String`, `body: String`, `createdAtMillis: Long`; `title/subject: String?` là tùy chọn. Body là đoạn người dùng đã bôi. Dữ liệu của PDF, ghi chú, signed URL, storage path và đoạn trích khác thuộc phiên riêng. Trong #28, inbox trả `INVALID_INPUT` khi ID hoặc nháp không hợp lệ và `UNAUTHENTICATED` khi thiếu tài khoản hoặc UID của phiên truyền vào khác UID đang đăng nhập. Với phiên hợp lệ, `get` trả `null` nếu không có nháp trong phạm vi tài khoản và không gian học đó. Giữ cùng `draftId` khi thử lại. Khi tuần tự hóa dùng `schemaVersion: 1` theo [schema](../contracts/schemas/community-draft.schema.json) và [ví dụ](../contracts/examples/community-draft.example.json).

```kotlin
val draftId = inbox.submit(session, reviewedSolutionDraft)
val privateDraft = inbox.get(session, draftId)
```

Preview hiện dùng `CreateSolutionDraft.community(solution: String, selection: IntRange): SolutionDraft.Community?` trong [mã #21](https://github.com/NhatAnh03082005/DailyLearn/pull/21/files). Nghiệm thu hợp đồng `python contracts/validate.py`. Nghiệm thu preview `adb shell am instrument -w -e class com.example.dailylearn.feature.assessment.presentation.SolutionDraftActionTest com.example.dailylearn.test/androidx.test.runner.AndroidJUnitRunner`. Sau khi nối inbox, cần kiểm thay đổi tài khoản, thoát composer không đăng, gửi lại cùng ID và đăng bằng xác nhận rõ ràng. Huy cần truyền receiver và callback mở composer vào app composition root.

> Nhật Anh triển khai CommunityDraftInbox theo C3 v1 rồi cấp adapter và callback mở composer bằng draftId. Trợ lý chỉ chuyển nội dung đã bôi, giữ bản nháp riêng và không tự đăng. [PR #21](https://github.com/NhatAnh03082005/DailyLearn/pull/21) ghi preview phía Trợ lý và phạm vi dữ liệu.

Công có thể thử nối với kiểu dữ liệu C3 trên nhánh tích hợp. Huy và Nhật Anh vẫn cần cấp phiên thật và route composer trong app. Phần việc sẽ vào `main` qua PR sau khi hoàn thiện và kiểm thử.

## Kiểm tra mốc 29/12

- Nhánh #28 đã ghép `main@b33642a` ở commit `33dfc24`. Build Debug, build APK kiểm thử, lint và 36 ca JVM đạt với `-PfirebaseAuth=false -PseminarSearch=false`. Bộ kiểm kiến trúc đạt 153 tệp Kotlin và bộ kiểm hợp đồng đạt 16 schema. Fixture trong APK Debug khớp mẫu JSON của C3.
- Bốn ca trên máy ảo API 37 đạt. `CommunityDraftDatabaseTest` kiểm cập nhật cùng `draftId`, đọc lại sau khi mở lại DB, cách ly tài khoản và không gian học, từ chối khách. `CommunityComposerAcceptanceTest` kiểm giữ bản gốc khi thoát, hủy xác nhận và chỉ gọi hàm đăng với bản đã sửa sau xác nhận. Hai ca `SolutionDraftActionTest` kiểm preview từ đoạn người dùng đã chọn và hồi quy khi chuyển nội dung đã rà sang Luyện tập.
- Đã thử từ app qua **AI problem solving → Community draft demo → Open sample draft**. Route Debug `community/compose/{draftId}` tải đúng nháp `cdraft-001`. Sửa rồi thoát và hủy xác nhận đều có 0 bài. Xác nhận đăng tạo 1 bài thử chứa bản sửa. Bài thử chỉ tồn tại trong phiên demo.

## Điểm cần chốt để tích hợp thật

| Mục | Cần xác nhận |
| --- | --- |
| **P03 · Công, Việt và Nhật Anh** | Dùng cổng `submit/get` và DTO C3 v1. Công cấp đoạn lời giải đã rà. Việt dùng `origin=WRONG_ANSWER` cho câu sai. Producer giữ ID khi retry và xác định `postType` theo loại bài. |
| **P08 · Huy, Công và Nhật Anh** | Cấp phiên tài khoản và không gian học đang hoạt động từ composition root. Chốt đăng ký route thật và truyền ID đã mã hóa cho route. Hủy hoặc đóng màn nháp khi đổi phiên, rồi tải lại cho hồ sơ mới. Route hiện tại chỉ dùng phiên mẫu của Debug. |
| **Mã lỗi · các bên dùng C3** | Đối chiếu hợp đồng hiện tại với hành vi ở #28 đã ghi trên. Thống nhất có cần dùng `FORBIDDEN` tại ranh giới khác theo D09 trước khi sửa hợp đồng; kết quả tra cứu vẫn giữ kín nháp ngoài phạm vi. |

Các mục này đang chờ xác nhận. Phạm vi kiểm ngày 29/12 là inbox và composer với dữ liệu mẫu; chuyển từ Trợ lý bằng phiên thật và đăng lên bảng tin sẽ được kiểm ở lượt tích hợp.

## Chuẩn bị tích hợp ngày 30/12

- Mở bản Debug rồi đi từ **Trang chủ → Cộng đồng (xem trước)**. Hai hồ sơ `A` và `B` thấy các bài thử đã xác nhận trên cùng thiết bị. Luồng soạn mới hỗ trợ câu hỏi và lời giải, bộ lọc lấy theo môn học. Thử lại cùng mã đăng và cùng nội dung trả về bài hiện có. Bảng tin thử dùng Room riêng. Dữ liệu Firebase dùng chung vẫn chờ P12.
- `submitReviewedCommunityDraft` kiểm tài khoản và không gian học trước và sau khi lưu. Hàm nhận đoạn đã rà qua `CommunityDraft`, trả `draftId` và không gọi đăng. Dùng `CommunityComposerRoute.forDraft(draftId)` để mã hóa ID làm tham số điều hướng. Nếu nháp không có trong phạm vi đang mở, màn soạn hiện trạng thái thiếu nháp. Nếu đổi phiên khi đang soạn, route đóng màn của phiên cũ.
- Huy có thể cấp `activeSession`, `CommunityDraftInbox` và cổng đăng vào bộ đăng ký `communityComposerRoutes`. Wiring hiện tại sử dụng hồ sơ thử Debug. Công và Việt vẫn dùng cổng C3 đã nêu ở trên, với nội dung đã rà và ID giữ nguyên khi thử lại. Thống nhất P03/P08 trước khi ghép producer và phiên thật.
- Build Debug, lint, 39 ca JVM và 5 ca Android liên quan đều đạt với `-PfirebaseAuth=false -PseminarSearch=false`. Trên máy ảo API 37, A đăng sau xác nhận, B đọc được bài, nháp C3 mở đúng nội dung qua ID và bảng tin tiếng Việt vẫn hiện bài sau khi mở lại app. Ca kiểm thử riêng bao phủ tài khoản/không gian học đổi giữa lúc lưu nháp, nháp bị thiếu và ID có ký tự cần mã hóa.
