# Bàn giao chat chữ F-CD07

Tài liệu này đi cùng nhánh `feat/group-study-chat`. Đọc trạng thái và kết quả kiểm thử trong PR trước khi tích hợp. Đây là bản chat chữ; gửi tệp, thông báo đẩy và quy trình báo cáo chưa được tích hợp.

## Người dùng có thể làm gì

Trong bản Debug có Firebase Auth, đăng nhập rồi vào **Trang chủ → Chat học nhóm**. Ở màn danh sách, người dùng có thể sao chép mã thành viên của mình. Người tạo đặt tên và nhập mã của một hoặc nhiều bạn học, phân cách bằng dấu phẩy hoặc xuống dòng. Sau khi tạo, các thành viên có thể gửi/nhận chữ; danh sách hiển thị số tin từ người khác chưa đọc. Phòng chỉ đánh dấu tới tin mới nhất khi tin đó thực sự hiển thị và ứng dụng đang hoạt động ở tiền cảnh.

Khi tin chưa được server xác nhận, tin nằm trong outbox cục bộ theo UID, giữ nguyên mã khi thử lại. Mất kết nối có thể xem dữ liệu đã lưu; tin chưa gửi được có nút **Thử lại**. Mở danh sách chat sẽ thử lại các tin đang chờ của tài khoản đang đăng nhập. Không tự nhận là đã gửi khi mới lưu vào máy.

## Huy: session, điều hướng và Firebase Rules

- Điểm ghép Debug: `AppNavHost.kt`, `StudyHome.kt`, `GroupChatModule.create(context, userId, workspaceId)`. Màn danh sách nhận `ConversationListViewModel`; phòng nhận `ChatRoomViewModel` và `conversationId`. Route thử nghiệm `group-chat/{id}` truyền ID, không truyền object.
- `StudyError` có thêm tham số resource tùy chọn để chat hiển thị lỗi xung đột/không tìm thấy theo đúng ngữ cảnh. Mặc định giữ nguyên thông báo của các màn hiện có; thay đổi `core/ui` cần Huy phối hợp trước merge.
- Ghép các màn này vào host Release/Cộng đồng khi Huy hoàn thiện điều hướng và session C1/P08. `main` hiện mở luồng Học thử Luyện tập trong Release; host này chưa có phiên đăng nhập hoặc lối vào chat. Build Release thành công không có nghĩa người dùng đã mở được chat từ bản Release.
- Chỉ cấp repository cho Firebase user đang đăng nhập, không phải anonymous; UID trong session phải trùng UID Firebase. Hủy màn/ViewModel và listener khi đổi tài khoản hoặc workspace; không phát lại outbox của phiên trước.
- Hội thoại và tin là dữ liệu **chia sẻ giữa các thành viên**, nên hiện có thể mở từ các workspace cá nhân khác nhau. Dữ liệu riêng gồm outbox và dấu đã đọc được cách ly theo `(userId, workspaceId)`: đổi workspace có hàng đợi và số chưa đọc riêng. Đây là quy ước đề xuất cho P12; Huy và các bên liên quan cần xác nhận trải nghiệm này theo D09 trước merge.
- `firestore.rules` có bản đề xuất thêm collection `studyConversations`; không thay đổi nhánh `users` hiện tại. P12 và D09 vẫn cần Huy và các bên liên quan xác nhận trước khi merge/triển khai Rules. Không triển khai Rules production chỉ dựa vào handoff này.
- Bản đầu cho tạo hội thoại và ghi bộ đếm thứ tự tin, **không cho sửa/xóa danh sách thành viên** qua client. Người tạo phải nằm trong danh sách, người ngoài không được đọc hoặc ghi tin; UID người gửi phải trùng token; nội dung tin sau khi tạo không được sửa/xóa. Rules yêu cầu việc tăng bộ đếm và tạo tin mới được ghi trong cùng một giao dịch. Cần thống nhất quy trình mời, rời/xóa thành viên, thu hồi quyền, chống mời không mong muốn và chính sách quản trị trước khi bổ sung các thao tác đó.
- Hiện người dùng phải trao đổi UID thủ công; xin Huy thống nhất cơ chế tìm/chọn người dùng và hiển thị tên an toàn. Không cho phép tra cứu hoặc công khai dữ liệu hồ sơ riêng chỉ để thay thế ô nhập UID.
- Firestore Rules cần được kiểm bằng Emulator với các tài khoản thành viên, không phải thành viên và anonymous; kiểm cả hành vi sau khi thay đổi quyền do thành phần quản trị. Cache ngoại tuyến có thể hiển thị nội dung từng được phép tải; khi online bị từ chối thì màn hình đóng dữ liệu và báo lỗi.

## Cấu trúc dữ liệu đề xuất cho P12

```text
studyConversations/{conversationId}
  title, memberIds[], createdBy, createdAt, lastSequence, lastMessageId
  messages/{messageId}: senderId, text, sentAt, sequence
  readMarkers/{userId}/workspaces/{workspaceId}: sequence, messageId
```

Mã tin và phòng tạo bằng UUID. Khi gửi, transaction đọc document theo mã tin: chưa có thì tăng `lastSequence` của phòng và tạo tin với số thứ tự đó trong cùng giao dịch; đã có cùng người gửi/nội dung thì coi là thành công; trùng mã nhưng khác nội dung là lỗi. Rules kiểm sender bằng token, kiểm hai thay đổi đi cùng nhau và cấm sửa tin. Outbox Room riêng `group-chat-outbox.db` lưu trong `noBackupFilesDir` theo `(userId, workspaceId, messageId)`; đây là database mới, không migration database chung. Phải giữ ID và nội dung khi thử lại, kể cả sau timeout có khả năng server đã nhận tin.

Khi Rules trả `PERMISSION_DENIED` do bộ đếm đã thay đổi trong lúc hai lượt gửi tranh chấp, adapter chỉ thử lại sau khi đọc lại server, xác nhận UID vẫn là thành viên và bộ đếm thực sự đã tăng. Số lần thử có giới hạn; hết lượt vẫn giữ tin trong outbox. Không coi mọi lỗi quyền là lỗi tranh chấp.

Trong hộp thoại tạo phòng, ID yêu cầu cũng được giữ khi bấm thử lại; server đã tạo cùng ID và cùng nội dung được xem là thành công, nội dung khác trả xung đột. ID tạo phòng chưa có hàng đợi bền vững sau khi người dùng hủy hộp thoại; cần cân nhắc trường hợp kết quả tạo phòng chưa xác định nếu cải tiến luồng này.

Vị trí đã đọc dùng `sequence` và ID tin, không phụ thuộc thời gian thiết bị hoặc thứ tự ID. Mỗi người chỉ được đọc/ghi marker của chính mình, theo workspace; Rules xác minh marker trỏ đến tin thật và không được giảm. Đếm tin từ người khác sau marker. Giao dịch ghi tin cùng một document phòng để tuần tự hóa lượt gửi; cách này phù hợp nhóm nhỏ nhưng có thể gây tranh chấp khi có nhiều lượt gửi đồng thời. Hiện danh sách theo dõi toàn bộ tin của từng phòng để tính số chưa đọc, nên cần thiết kế phân trang/đếm tin phía tin cậy trước khi mở rộng quy mô.

## Nhật Anh: điều khoản, báo cáo và chặn

Chat chữ hiện **chưa** có kiểm tra điều khoản, nút báo cáo, chặn người dùng hay phản ánh nội dung đã gỡ. Cần cùng Nhật Anh ghép quy trình C6, dùng `conversationId` và `messageId` ổn định, kiểm quyền ở phía tin cậy và không hiển thị nội dung có trạng thái kiểm duyệt chưa biết. Chốt tương tác giữa người bị chặn và phòng có nhiều thành viên trước khi triển khai.

## Công và Việt: bước gửi tệp sau chat chữ

- **Công:** giữ C7 hiện có. Khi làm PDF, chat kiểm thành viên, tải tệp qua Storage Rules vào cache riêng, rồi gọi `AttachmentDocumentImporter.import` với `importId`, `conversationId`, `messageId`, `attachmentId` ổn định. Kiểm nhập lại, tài khoản ngoài hội thoại và tệp bị gỡ.
- **Việt:** `main` đã có `DeckStore.import` với `DeckImportSource.CHAT`, hiện thuộc `feature/flashcard/domain` và còn chờ P03 về ranh giới dùng chung. Thống nhất cổng C4/C5 và ID nhập ổn định trước khi nối lưu bộ thẻ; nhánh chat chữ chưa gọi cổng này.
- **Huy + Công + Thịnh:** chốt P11 và Storage Rules trước khi gửi tệp. Giới hạn nhận PDF của thư viện (10 MiB/100 trang) không tự động là giới hạn gửi chat.

## Kiểm thử và các giới hạn cần biết

Để thử cục bộ trên Windows, chuẩn bị Android SDK, Java và Firebase CLI theo hướng dẫn repository, rồi mở terminal tại thư mục gốc:

```powershell
firebase emulators:start --only auth,firestore,storage --project demo-dailylearn
```

Giữ terminal này mở. Trong terminal khác, kết nối từng Android Emulator với các cổng trên máy và cài bản Debug có đăng nhập:

```powershell
adb reverse tcp:9099 tcp:9099
adb reverse tcp:8080 tcp:8080
adb reverse tcp:9199 tcp:9199
.\gradlew.bat -PfirebaseAuth=true -PseminarSearch=false :app:installDebug
```

Nếu có nhiều thiết bị, dùng `adb -s <serial> reverse ...` cho từng thiết bị. Rules được Firebase Emulator đọc từ `firebase.json` trong checkout; đây là môi trường thử cục bộ, không phải triển khai production. Tạo hai tài khoản thử trong ứng dụng, lấy UID ở màn **Chat học nhóm** của từng tài khoản, tạo phòng và gửi chữ hai chiều. Có thể đăng xuất/đăng nhập lần lượt trên một emulator, hoặc dùng hai emulator cùng kết nối tới bộ Firebase Emulator trên. Quan sát số chưa đọc, thử lại cùng tin, đổi tài khoản và thử tài khoản ngoài phòng. Dữ liệu trong emulator có thể mất khi dừng nếu không cấu hình xuất dữ liệu. Cần kiểm thêm trạng thái nền, phục hồi mạng, nhiều thiết bị cùng đọc và dữ liệu lớn trước khi dùng thật.

Sau khi cài APK Debug và APK test, chạy `python tools/test_chat_network.py` để ngắt Firestore thật qua proxy cục bộ rồi khôi phục và kiểm tra retry. Script yêu cầu `ANDROID_HOME`, Firebase Auth/Firestore Emulator và một Android Emulator; đặt `ANDROID_SERIAL` khi có nhiều thiết bị. Script xóa logcat của thiết bị được chọn và tạm đổi `adb reverse` cổng 8080; cuối lượt sẽ khôi phục ánh xạ cũ.

Kết quả trên nền `main@2fb7857`, Android Emulator API 37 và Firebase Emulator: test chat kiểm phòng hai/ba người, tin chưa đọc, hai lượt gửi đồng thời được xếp thứ tự riêng, retry sau ghi thành công nhưng chưa xóa outbox, xung đột ID, tài khoản ngoài phòng/ẩn danh, giả mạo người gửi, sửa tin hoặc bộ đếm, outbox sau khi mở lại database và cách ly tài khoản/workspace. Test giao diện đã đi từ Trang chủ qua tạo phòng và gửi tin; ca riêng kiểm thông báo xung đột của chat. Test proxy ngắt kết nối thật, sau đó kiểm retry tạo phòng và tin với cùng ID. Đã xem màn chat tiếng Anh, tiếng Việt và tiếng Việt chế độ tối với bề rộng khoảng 320 dp, cỡ chữ 130%. `:app:testDebugUnitTest` đạt 65/65 ca.

Sau các chỉnh sửa cuối, `:app:assembleDebug`, `:app:assembleRelease`, `:app:lintDebug` và `:app:testDebugUnitTest` đều chạy thành công với `firebaseAuth=true`, `seminarSearch=false`. Lint báo 0 lỗi, 44 cảnh báo và 4 gợi ý; ba ca giao diện chat cũng được chạy lại và đều qua. Kiểm tra kiến trúc đạt 203 tệp, kiểm tra hợp đồng đạt 16 schema. Kotlin còn cảnh báo `LocalClipboardManager` đã deprecated; chưa có test thiết bị thật hoặc CI cho nhánh chưa push.

Bộ `connectedDebugAndroidTest` toàn dự án chạy trên nền `main@2fb7857` với `firebaseAuth=false`, `seminarSearch=false`: 110/125 ca qua, 13 ca báo `AssumptionViolatedException` do điều kiện cấu hình hoặc dịch vụ, và hai test `KnowledgePreviewsTest` hết thời gian vì tìm chuỗi tiếng Việt cố định khi máy dùng tiếng Anh. Gradle báo thất bại cho lượt toàn bộ; hai ca preview chạy lại thành công khi đặt locale tiếng Việt. Sau lượt này, trạng thái UI chat được đóng gói chỉ đọc, Rules thêm kiểm tra kiểu bộ đếm và một state số được tối ưu; các ca chat và unit test được chạy lại theo từng phần liên quan, nhưng chưa chạy lại toàn bộ 125 ca sau những thay đổi đó.

Không hỗ trợ sửa/xóa tin, thay đổi thành viên, phân trang, tệp, thông báo đẩy hay đồng bộ gửi nền bằng WorkManager. Tạm thời dùng UID, không phải tên bạn học. Các phần này không nên được mô tả là đã hoàn thành trong demo hoặc PR.

## Tin nhắn gợi ý để gửi nhóm sau khi có PR

> Mọi người ơi, mình đã làm bản chat chữ F-CD07 và để hướng dẫn tích hợp ở `docs/handoff-group-chat-text.md` (PR: [thêm link sau khi tạo]). Huy giúp mình xem phần session, điều hướng vào Cộng đồng/Release và đề xuất Firestore Rules/P12; bản hiện tại tạo phòng bằng mã UID, chưa hỗ trợ thay đổi thành viên. Nhật Anh giúp mình chốt điểm nối điều khoản, báo cáo và chặn theo C6. Công và Việt xem trước phần ghép PDF C7 và bộ thẻ C4/C5 cho đợt gửi tệp tiếp theo. Bản này chưa có gửi tệp, thông báo đẩy hoặc các thao tác báo cáo/chặn. Mình sẽ phối hợp chốt phần ảnh hưởng chung theo D09 trước khi merge.
