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
## Đăng bài, Kho bộ ôn và an toàn cộng đồng

### Bàn giao theo phần

| Phần | Cách nối |
| --- | --- |
| **Huy · bảng tin và đăng bài** | Đăng ký `authenticatedCommunityRoutes` ở composition root với phiên Firebase và workspace hiện hành, `CommunityDraftInbox`, `HttpCommunityBoard` và adapter `CommunityDecks`. Khi đổi tài khoản hoặc workspace, hủy navigation và ViewModels của phiên cũ. Bản Debug đã nối vào Trang chủ. Host Release hiện mở Luyện tập cho khách, chờ nối xác thực và điều hướng chung. |
| **Công · F20 và C3** | Dùng `CommunityDraftInbox.submit` với nội dung đã chọn và nhận `draftId`. Mở `assessment/community-draft/{draftId}`. Soạn có thể lưu nháp riêng. Bảng tin chỉ ghi sau **Xác nhận đăng**. Bài công khai có định danh riêng và không trả ID nháp hay dữ liệu nguồn. |
| **Việt · C4** | `PracticeHost.onShareDeck` chuyển ID bộ thẻ sang màn xem trước. C4 gọi `DeckStore.read`, công bố bản chụp sau xác nhận, rồi cho người nhận gọi `DeckStore.import`. Kho hiển thị và thêm bộ thẻ. Ôn và quiz mở từ Luyện tập. |
| **Thịnh · C6** | Cổng Kotlin `CommunitySafety` có đọc/chấp nhận điều khoản, báo cáo và đọc trạng thái, chặn/bỏ chặn. Cổng server `CommunityStore(chat_owner=...)` cần adapter chat đã xác minh thành viên, hội thoại và đúng tin/tệp, rồi trả UID tác giả. Chat cần kiểm Điều khoản trước khi gửi, kiểm `blocked(actor, recipientUid)` khi tương tác và kiểm trạng thái trước khi hiển thị nội dung. Khi chưa có adapter, báo cáo chat trả `FORBIDDEN`. |

### Chạy tích hợp trên Windows

1. Dùng cấu hình Firebase Emulator Suite của repo, project `demo-dailylearn`. Auth, Firestore và Storage chạy lần lượt ở 9099, 8080 và 9199.
2. Cài các gói backend từ `backend/document-requirements.txt` và các yêu cầu kèm theo của dịch vụ tài liệu. Chạy backend trong repo với `FIREBASE_PROJECT_ID=demo-dailylearn`, `FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099`, `FIRESTORE_EMULATOR_HOST=127.0.0.1:8080`, `FIREBASE_STORAGE_EMULATOR_HOST=127.0.0.1:9199` và `DAILYLEARN_ENABLE_COMMUNITY=1`. Lệnh chạy là `python -B -m backend.serve_documents`, cổng 8083. `DAILYLEARN_DOCUMENT_DATA_DIR` chỉ thư mục dữ liệu phía server. Đặt thư mục tạm riêng khi test.
3. Build với `-PfirebaseAuth=true -PseminarSearch=false`. Nếu máy ảo dùng địa chỉ mặc định `127.0.0.1`, chuyển cổng bằng `adb reverse tcp:9099 tcp:9099` và thực hiện tương tự với 8080, 9199, 8083. Đăng nhập rồi mở **Trang chủ → Cộng đồng**.
4. Để chạy test tích hợp Android, truyền `-e communityBoardAcceptance true` cho lớp `AuthenticatedCommunityTest` và `-e communityHandoffAcceptance true` cho lớp `CommunitySolutionHandoffTest`. Chạy riêng backend với `python -B -m unittest backend.test_community`.

### Hợp đồng phía server

- Các API đặt dưới `/v1/community` và nhận Firebase ID token. Bài đăng và bình luận thuộc UID đã xác thực. Đăng, bình luận và công bố bộ thẻ yêu cầu chấp nhận phiên bản điều khoản hiện hành. Bản thử dùng điều khoản v1.
- Bảng tin, bình luận, kho bộ ôn phân trang bằng `before` lấy từ `nextCursor`. Màn hình đọc bộ thẻ dùng snapshot C4 v1, chỉ có tiêu đề, chủ đề và câu hỏi/đáp án. Tên tác giả và thời gian công khai vẫn chờ P05. Khóa nhập đề xuất `community:{sharedDeckId}:{snapshotVersion}` gắn với bản chụp. Xử lý bộ thẻ cũ và việc thêm lại sau khi đã xóa bản sao theo P06/P07 và cách `DeckStore` đang lưu.
- Báo cáo dùng schema C6. Gửi lại trả cùng ID và chỉ tính một lần. Chế độ thử dùng 3 tài khoản khác nhau. Bản triển khai có Firebase thật yêu cầu nhóm đặt `DAILYLEARN_COMMUNITY_REPORT_THRESHOLD` theo P10. Chỉ cấp quyền duyệt qua Firebase custom claim `communityModerator=true` do quản trị viên đặt. Người duyệt có thể gỡ hoặc khôi phục, API từ chối tài khoản thường.
- Dữ liệu bảng tin, bộ ôn, điều khoản, chặn và kiểm duyệt nằm trong một SQLite do server sở hữu. Bản tích hợp dùng một tiến trình phục vụ với thư mục dữ liệu bền vững, quy trình sao lưu và HTTPS khi triển khai. Chốt hosting/lưu trữ với nhóm ở P10/P12 trước khi đưa lên môi trường chung. Tính năng này không thay đổi Firebase Security Rules.

### Kết quả xác minh trên nhánh tính năng

- Backend chạy trên máy phát triển với Firebase Emulator Suite. Bộ Python đạt 96 ca, gồm 9 ca cho Cộng đồng. Kiểm 16 schema và ranh giới kiến trúc đạt.
- APK Debug bật xác thực chạy 10/10 ca liên quan đến C3, Kho bộ ôn, Luyện tập và đăng sau xác nhận. Dùng hai tài khoản để kiểm dữ liệu công khai và bản sao của người nhận. Kiểm riêng quyền duyệt với năm tài khoản Firebase Emulator, bao gồm gửi trùng, chuyển chờ duyệt và khôi phục.
- Build Debug và Release đạt. Lint Debug báo 0 lỗi. 66 ca JVM đạt.
- Hai ca `FirebaseAccountFlowTest` chờ nhãn `home_signed_in` và hết thời gian. Màn hình Trang chủ trên `main` dùng nhãn khác. Cần nghiệm thu riêng chat học nhóm sau khi Thịnh nối quyền hội thoại và kiểm bản Release có tài khoản sau khi Huy nối điều hướng.
- Luồng giao diện trên APK có tài khoản đạt từ Trang chủ → Cộng đồng → xem bộ ôn → thêm vào Luyện tập → công bố sau khi xác nhận. Kiểm backend ngay trước và ngay sau xác nhận cho thấy chỉ lần xác nhận tăng số bản chụp.
- Bộ Android chế độ khách chạy 122 ca. Hai ca `KnowledgePreviewsTest` phụ thuộc nhãn tiếng Việt nên lỗi ở lượt máy ảo để tiếng Anh. Chạy lại ở locale `vi` thì cả hai đạt.
