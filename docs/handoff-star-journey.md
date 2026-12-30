# Bàn giao F-TC03 · Hành trình thú cưng và bản đồ sao

## Chức năng và quy tắc

Mỗi **ngày học hợp lệ đã ghi ở F-TC01** đóng góp một sao theo `localDate` của hồ sơ. Nhiều hoạt động trong cùng một ngày chỉ góp một sao. Các mốc 1, 3, 7 và 14 sao mở các điểm đến; người dùng có thể chạm để xem lại điểm đã mở. Sao được tính từ tổng ngày học đã lưu, không phải từ chuỗi liên tiếp, nên nghỉ học không xóa mốc. Không tạo bảng, trường, hợp đồng, migration hay dependency mới; dữ liệu và tính năng hoạt động cục bộ theo nguồn F-TC01 hiện tại.

Các cảnh là thiết kế trình bày trong app, không phải phần thưởng giao dịch hoặc dữ liệu đồng bộ. Không xóa các ngày học đã ghi nếu muốn giữ tiến độ: số sao và cảnh được suy ra từ dữ liệu ngày học hiện có, không có bản sao lưu mốc riêng. Đồng bộ giữa thiết bị, chuyển dữ liệu khách và việc xóa hồ sơ vẫn theo chính sách của phần tài khoản/F-TC01; F-TC03 chưa tự giải quyết các việc này.

## Huy · ghép vào phiên và bản Release

- Mã màn hình và ViewModel nằm trong `feature/journey/presentation/StarJourneyScreen.kt` và `StarJourneyViewModel.kt`, ảnh linh vật tại `res/drawable-nodpi/journey_pet.png`; tài nguyên tiếng Anh/Việt nằm trong `strings_star_journey.xml`.
- Tạo `StarJourneyViewModel` với `StudyJourneyModule.journey(context, userId, activeProfileFlow)` theo cùng vòng đời hồ sơ như F-TC02. `activeProfileFlow` phải phát `null` hoặc ID mới khi đổi/đăng xuất, không dùng ID mẫu hoặc ID workspace làm hồ sơ. Hủy ViewModel cũ khi chuyển phiên. Không hiển thị tiến độ hồ sơ trước trong lúc tải phiên mới.
- Gắn `StarJourneyScreen(model, onBack, onPractice)` vào Trang chủ. `onBack` quay về màn trước; `onPractice` mở Luyện tập. Route `journey/stars` trong debug là minh họa nội bộ, **chưa chốt tên route chung P08**. Bản Release hiện vẫn cần host/navigation và phiên thật của Huy; build Release thành công không đồng nghĩa tính năng đã được nối ở đó.
- Không cần mạng để đọc các ngày đã lưu; màn hình có trạng thái tải, lỗi/thử lại và lời mời bắt đầu học khi chưa có sao. Kiểm tra TalkBack, tiếng Việt/Anh, chữ lớn, sáng/tối và thiết bị hẹp sau khi ghép.

## Việt · phát sự kiện hoàn thành

Tiếp tục tích hợp C5 như [handoff F-TC01](handoff-viet-study-completion.md): chỉ gửi sau khi kết quả đã lưu; phiên ôn cần ít nhất một thẻ được đánh giá, bài nộp cần ít nhất một câu trả lời; giữ `eventId` ổn định khi retry. Không phát sự kiện chỉ vì mở/lật thẻ. F-TC03 không cần API, trường, hay sự kiện thú cưng riêng. Khi producer thật hoàn tất, kiểm thử cả lửa, lịch và sao bằng cùng một hồ sơ.

## Kiểm tra khi ghép

1. Với hồ sơ mới: thấy 0 sao và nút học; bấm mở Luyện tập. Hoàn thành một hoạt động hợp lệ, quay lại thấy 1 sao và điểm đầu tiên mở.
2. Hoàn thành nhiều hoạt động trong cùng ngày và gửi lại cùng sự kiện: vẫn chỉ một sao. Thử các ngày không liên tiếp; các điểm 1, 3, 7 và 14 mở ở đúng mốc và không đóng lại khi nghỉ một ngày.
3. Chạm các điểm đã mở để xem lại; điểm chưa mở không thể chọn. Đóng/mở app kiểm tra lại tiến độ. Khi có hơn 14 ngày, vẫn cộng sao và không hứa có điểm thứ năm.
4. Đổi tài khoản/Học thử và workspace; hai hồ sơ không được thấy sao của nhau, cùng hồ sơ qua các workspace không nhân đôi một ngày. Kiểm tra đăng xuất khi đang mở màn hình.
5. Kiểm tra trên bản Release thật, offline và thiết bị hẹp/chữ lớn; chạy cổng chất lượng và xem CI của commit cuối khi mở PR. Xác nhận phối hợp với Huy cho thay đổi điều hướng/session theo D09 trước merge.

## Phạm vi thử nghiệm

Lối vào hiện có trong debug host; các test giao diện dùng dữ liệu giả và test tích hợp dùng Room cục bộ. Chúng không chứng minh producer của Việt, session khách, tài khoản Firebase hay Release host đã ghép. Handoff này không thay thế kiểm thử luồng thật giữa các thành viên.

## Kết quả kiểm tra cục bộ

- `:app:assembleDebug`, `:app:assembleRelease`, `:app:testDebugUnitTest`, `:app:lintDebug` thành công với `-PfirebaseAuth=false -PseminarSearch=false`: 45 unit test đạt. `python tools/check_architecture.py`: 167 tệp, không vi phạm; `python contracts/validate.py`: 16 schema, không lỗi.
- Emulator API 37: cả 5 ca riêng F-TC03 đạt, gồm thay đổi dữ liệu, xem lại cảnh, thử lại lỗi, cách ly hồ sơ, sự kiện ghi qua Room và điều hướng/tạo lại Activity. Một lượt kiểm thử Hành trình trước chỉnh sửa nhỏ cuối đạt 14/14; lượt toàn ứng dụng sau chỉnh sửa đã chạy lại các ca này cùng ca vòng đời mới.
- Lượt `:app:connectedDebugAndroidTest` toàn ứng dụng chạy 93 ca với Firebase Emulator: runner báo **2 lỗi**, cả hai ở `KnowledgePreviewsTest` do test tìm chuỗi tiếng Việt cố định khi app đang ở tiếng Anh; 10 ca khác dừng bởi JUnit assumption do cấu hình/dịch vụ/phiên bản. Ca nhập PDF qua Firebase Emulator đạt trong lượt này. Hai ca preview chạy lại riêng với locale tiếng Việt đạt 2/2. Lượt chạy lại riêng không biến lượt toàn bộ ban đầu thành lượt đạt. Báo cáo XML của lượt toàn bộ lưu ngoài repo tại `../F-TC03-review/device-suite.xml`.
- Đã xem thủ công màn hình tiếng Anh và màn hình tiếng Việt, chế độ tối, bề rộng 320dp và chữ 130%; ảnh nằm ngoài repo trong `../F-TC03-review/`. Chưa kiểm TalkBack hoặc các hồ sơ/tích hợp thật nêu trên.
- CI chưa chạy vì nhánh chưa push. Trước merge cần chạy lại CI trên commit cuối, xem báo cáo lint/test và chốt phối hợp với Huy về điều hướng/phiên theo D09.
