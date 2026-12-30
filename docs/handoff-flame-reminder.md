# Bàn giao F-TC04 · Nhắc giữ lửa

## Hành vi

- Mỗi hồ sơ có lựa chọn bật/tắt và giờ nhắc cục bộ. Khi bật, WorkManager kiểm tra định kỳ tối thiểu 15 phút; đây là giờ **dự kiến**, Android có thể trì hoãn thêm do tiết kiệm pin hoặc trạng thái thiết bị. Không dùng báo thức chính xác và không bảo đảm thông báo đúng phút.
- Khi tác vụ chạy, tính ngày/giờ theo múi giờ hiện tại; kiểm tra hồ sơ, cấu hình, quyền thông báo và ngày học F-TC01. Nếu đã học hoặc đã gửi nhắc cho ngày địa phương đó thì bỏ qua. Kiểm tra lại ngày và hồ sơ ngay trước khi gửi; bản ghi ngày học được đọc trong giao dịch Room. Một lời nhắc tối đa mỗi ngày theo ngày địa phương đã ghi, kể cả khi chỉnh giờ hoặc đổi múi giờ quay lại ngày cũ.
- Nếu bật sau giờ đã chọn và hôm nay chưa học, tác vụ có thể nhắc ở lượt kiểm tra kế tiếp. Thay đổi múi giờ làm thay đổi ngày/giờ dùng cho các lần kiểm tra tiếp theo; không sửa `localDate` của F-TC01. Chạm thông báo mở Luyện tập; nội dung thông báo không chứa tên hoặc chủ đề riêng tư.
- Android 13+ xin quyền khi người dùng bật. Nếu quyền ứng dụng/kênh bị tắt, màn hình chỉ rõ và có đường dẫn tới cài đặt. Bật lời nhắc vẫn giữ lựa chọn khi quyền bị từ chối; không gửi cho tới khi được phép. Tắt lời nhắc hoặc đăng xuất hủy công việc và xóa thông báo đang hiện.
- Cài đặt và các ngày đã nhắc lưu trong SharedPreferences nội bộ theo hồ sơ. F-TC04 không đổi schema Room, contract hay Firebase Rules, không tự đồng bộ giữa thiết bị và không tạo sự kiện học.
- Để tránh gửi trùng khi tiến trình bị dừng, ngày nhắc được ghi nhận ngay trước khi đăng thông báo; nếu tiến trình bị hệ điều hành dừng đúng giữa hai bước đó, lời nhắc ngày ấy có thể bị bỏ lỡ.

## Huy · phiên, điều hướng, Release

- Màn hình `FlameReminderScreen` và `FlameReminderViewModel` nằm trong `feature/journey/presentation`. Tạo repository qua `FlameReminderModule.settings(context, userId, activeProfileFlow)` theo vòng đời hồ sơ. Gọi `FlameReminderModule.activate(context, userId)` khi phiên đã sẵn sàng, và `activate(context, null)` khi đăng xuất; gọi lại khi chuyển hồ sơ. Gọi các hàm kích hoạt trên `Dispatchers.IO` vì chúng lưu cài đặt và điều phối WorkManager. Không dùng workspace ID làm ID hồ sơ.
- Giữ ID kênh thông báo `daily-flame-reminders`, tên công việc duy nhất `daily-flame-reminder` và SharedPreferences `flame_reminder` khi ghép; đổi các tên này có thể làm mất lựa chọn hoặc tạo lịch trùng, cần phương án tương thích.
- Debug nối màn `journey/reminder` từ Trang chủ. Route chung P08 chưa chốt. Mã nhận action thông báo hiện nằm ở `MainActivity`, chuyển yêu cầu `openPractice` qua `DailyLearnEntry` / `AccountGate` / `AppNavHost`, và chỉ đánh dấu đã xử lý sau khi điều hướng. Cần mang luồng đó sang navigation Release; bản Release hiện vẫn là placeholder. Giữ xử lý `onNewIntent` và state khi Activity được tạo lại.
- Với `FIREBASE_AUTH=true`, `activate` và worker xác nhận UID tài khoản bằng Firebase Auth hiện tại. Cho Học thử, host gọi **`activateGuest(context, guestId)`** với ID khách ổn định do Huy cấp, không trùng UID tài khoản, và phát ID đó qua `activeProfileFlow`; không suy loại hồ sơ từ chuỗi ID. Điểm tích hợp khách hiện yêu cầu Firebase đang đăng xuất, và khi thoát khách host phải gọi `activate(context, null)`; khi chuyển sang tài khoản, gọi `activate` với UID sau khi Firebase đã chuyển phiên. Nếu thiết kế Học thử của Huy cho phép Firebase vẫn đăng nhập, cần thống nhất lại cách xác thực phiên trước khi ghép. P02 vẫn mở. Đã kiểm tra điểm tích hợp bằng hồ sơ khách giả, chưa chứng minh toàn bộ luồng Học thử thực.
- Thay đổi có chạm `MainActivity`, debug navigation, DI và một truy vấn DAO thêm trong cùng bảng F-TC01. Không có migration; cần phối hợp Huy theo D09 trước merge và kiểm tra Release sau khi host được ghép.

## Việt · hoạt động học

Tiếp tục phát sự kiện C5 sau khi lưu kết quả theo [handoff F-TC01](handoff-viet-study-completion.md). Chỉ phiên ôn có thẻ được đánh giá hoặc bài nộp có câu trả lời mới tính; chỉ mở/lật thẻ không tính. Worker đọc `StudyDay` đã ghi nên không tự quyết định hoạt động nào hợp lệ. Sau khi ghép producer thật, kiểm thử cả trường hợp học trước giờ nhắc và chưa học.

## Kiểm tra sau khi ghép

1. Với cùng hồ sơ, đặt giờ tương lai gần và bật; cấp hoặc từ chối quyền, quay lại từ cài đặt, kiểm trạng thái trên màn. Chờ WorkManager thực chạy; không đoán chính xác tới phút.
2. Hoàn thành một hoạt động hợp lệ trước lượt kiểm tra: không có thông báo. Với ngày chưa học, kiểm đúng một thông báo; bấm để mở Luyện tập khi app đang mở, ở nền và đã đóng.
3. Đổi giờ, tắt/bật, đổi múi giờ và thử quanh nửa đêm; thử thay đổi hồ sơ hoặc đăng xuất ngay trước lượt chạy. Không được hiển thị thông báo thuộc phiên cũ. Kiểm Học thử khi Huy nối xong.
4. Kiểm sau khởi động lại thiết bị, quyền/kênh bị tắt, tiết kiệm pin, và app bị hệ thống dừng. WorkManager chịu giới hạn nền của Android; force-stop thủ công có hành vi nền riêng và không thể coi là tương đương app đóng bình thường.
5. Xem tiếng Việt/Anh, 320dp, cỡ chữ lớn, sáng/tối và TalkBack; xác nhận nội dung giờ theo thiết lập 12/24 giờ. Chạy cổng trong `docs/QUALITY_STANDARDS.md` và CI của commit cuối trước merge.

## Phạm vi kiểm thử

Phần lớn test thiết bị dùng build Debug `firebaseAuth=false`, dữ liệu giả và Room cục bộ; có thêm test Firebase Emulator cho chuyển tài khoản và hồ sơ khách giả. Luồng Firebase production, Học thử thực và navigation Release chưa được chứng minh; ca kiểm thử giả không thay thế nghiệm thu với Huy và Việt. Thông tin và kết quả test chi tiết sẽ được cập nhật sau khi hoàn tất các cổng cục bộ.

## Kết quả kiểm tra cục bộ

- Build Debug và Release, 47 unit test và lint thành công với `firebaseAuth=false`, `seminarSearch=false`; lint báo 0 lỗi, 37 cảnh báo và 2 gợi ý toàn dự án. Kiểm tra kiến trúc 174 tệp không vi phạm và 16 schema hợp lệ.
- Trên emulator API 37, lượt kiểm thử Hành trình sau cùng chạy 27 ca: 26 ca đạt; một ca Firebase dừng theo assumption vì bản build đang tắt xác thực. Riêng F-TC04 có 11 ca đạt trên cấu hình này. Các ca bao gồm nhập/lưu giờ, xác thực hồ sơ, WorkManager, ngày đã học, qua nửa đêm, quay lại ngày đã nhắc, tắt lịch, lỗi/thử lại, gửi và chạm thông báo khi app mở/khởi động lại. Báo cáo từ gốc repo: `../F-TC04-review/journey-guest-final.xml`.
- Ca `FlameReminderFirebaseSessionTest` chạy riêng với `firebaseAuth=true`, Firebase Authentication Emulator, hai tài khoản và một hồ sơ khách giả lập: 1/1 đạt. Ca này xác minh worker có thể nhắc khách khi Firebase đăng xuất và không nhắc khách/tài khoản cũ sau khi chuyển sang tài khoản khác; không phải nghiệm thu toàn bộ giao diện đăng nhập, Học thử thực hoặc Firebase production. Báo cáo từ gốc repo: `../F-TC04-review/firebase-guest-final.xml`.
- Lượt test thiết bị toàn ứng dụng chạy 103 ca với `firebaseAuth=false` và Firebase Emulator **trước khi bổ sung điểm kích hoạt khách**: 3 ca thực sự thất bại (hai `KnowledgePreviewsTest` tìm chuỗi tiếng Việt khi app dùng tiếng Anh; một `ReaderScreenTest` timeout), 10 ca dừng theo JUnit assumption. Mười ca F-TC04 thuộc lượt đó đạt. Hai ca preview chạy lại riêng bằng tiếng Việt đạt 2/2, ca Reader chạy lại riêng đạt 1/1; các lần chạy lại không biến lượt toàn bộ thành lượt đạt. Sau thay đổi khách, đã chạy lại riêng nhóm Hành trình và ca Firebase ở trên, chưa chạy lại toàn bộ ứng dụng. Báo cáo từ gốc repo: `../F-TC04-review/full-suite-second.xml`.
- Lượt toàn ứng dụng trước đó có một ca F-TC04 thất bại do assertion kiểm tra thông báo ngay sau khi gửi; nhật ký hệ thống cho thấy việc đưa thông báo vào danh sách có thể bất đồng bộ. Test đã được sửa để đợi trạng thái thực tế và đạt ba lượt riêng cùng lượt toàn bộ tiếp theo. Giữ báo cáo ban đầu tại `../F-TC04-review/full-suite.xml`.
- Đã quan sát màn hình tiếng Việt và tiếng Anh; 320dp, chữ 130%, sáng/tối; định dạng giờ 12/24 và hộp chọn giờ. Trên API 37, đã từ chối quyền, thấy cảnh báo ngay và xác nhận nút mở đúng cài đặt thông báo hệ thống. Ảnh nằm trong `../F-TC04-review/`. Chưa kiểm TalkBack, Android 24–25, tái khởi động thiết bị hoặc chế độ tiết kiệm pin thực.
- CI chưa chạy vì nhánh chưa push. Cần phối hợp D09 và kiểm tra CI trên commit cuối khi tạo PR; việc ghép Release, Học thử và producer thật vẫn theo các đầu việc ở trên.
