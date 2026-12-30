# Bàn giao F-TC02 · Lịch và chi tiết ngày học

Nhánh `feat/study-day-calendar` bổ sung lịch tháng và chi tiết ngày đọc từ dữ liệu F-TC01, không tự tạo sự kiện hoặc sửa lịch sử học. Lối vào hiện được nối tại Trang chủ của **debug host**; bản Release trên main vẫn là placeholder và cần Huy tích hợp vào navigation/phiên thật.

## Dành cho Huy

- Hai màn hình dùng `StudyCalendarViewModel`, `StudyCalendarScreen` và `StudyDayDetailScreen` trong `feature/journey/presentation`; khởi tạo `StudyJourney` qua `StudyJourneyModule.journey(context, userId, activeProfileFlow)`.
- `activeProfileFlow` phải phát ID hồ sơ thực tế và phát `null` hoặc hồ sơ mới khi đăng xuất/chuyển người dùng. Hủy collector và xóa trạng thái UI cũ theo vòng đời phiên. Với Học thử, dùng ID do phần tài khoản cấp; không lấy UID mẫu hoặc dùng workspace thay cho hồ sơ.
- Lịch nhận `onDay(date)` với ngày `yyyy-MM-dd`; route chi tiết lưu lại ngày để phục hồi sau thay đổi cấu hình/quy trình. Màn chi tiết nhận ngày đó và đồng bộ lựa chọn với view model. Nút từ ngày trống dẫn về Luyện tập.
- UI dùng tài nguyên Anh/Việt và theme chung. Lịch đổi tháng theo thứ đầu tuần của locale; chọn hôm nay để quay về tháng/ngày hiện tại. Trạng thái được cập nhật khi màn lịch quay lại foreground.

## Dành cho Việt

Lịch chỉ hiển thị các hoạt động F-TC01 đã nhận và lưu qua C5. Phần của Việt phát sự kiện sau khi kết quả đã lưu, dùng ID ổn định và retry như trong [handoff F-TC01](handoff-viet-study-completion.md). Một phiên ôn hoặc bài nộp hợp lệ có thể hiển thị ở chi tiết theo loại và chủ đề; nhiều hoạt động trong một ngày chỉ tạo một dấu học trên lịch. Chưa hiển thị điểm, tên bộ thẻ hoặc liên kết mở lại lượt làm vì C5 hiện không cung cấp dữ liệu đó.

## Kiểm tra sau tích hợp

1. Dùng cùng hồ sơ thật, hoàn tất phiên ôn và nộp bài; kiểm tra lửa, chuỗi, dấu trên lịch và hai loại hoạt động của ngày. Gửi lại sự kiện và kiểm không nhân đôi.
2. Đổi tháng/năm, về hôm nay, chọn ngày không có hoạt động và kiểm đường dẫn sang Luyện tập; kiểm ngày địa phương quanh nửa đêm.
3. Đổi hồ sơ khi đang mở lịch và chi tiết: không được thấy dữ liệu của hồ sơ trước; Học thử và tài khoản tách biệt. Đóng/mở app và kiểm lịch còn dữ liệu.
4. Kiểm màn hình tiếng Việt/Anh, chữ lớn, sáng/tối, trình đọc màn hình và thiết bị hẹp. Chụp ảnh hai ngôn ngữ cho PR.
5. Chạy các cổng trong `docs/QUALITY_STANDARDS.md` trên commit cuối, kiểm tra kết quả CI và quyết định phối hợp nếu sửa navigation hoặc session dùng chung.

Phần này không khẳng định producer của Việt, hồ sơ Học thử hoặc Release host đã được tích hợp. Đối chiếu commit và báo cáo test cụ thể tại PR.

## Kết quả kiểm tra cục bộ

- Build Debug, Release, `lintDebug` và 43 unit test thành công; lint báo 0 lỗi, 37 cảnh báo và 2 gợi ý trên toàn dự án.
- Android Emulator API 37: 9 test Hành trình thành công, không bỏ qua; gồm test Room, chuyển hồ sơ, mở lại Activity, giao diện và sự kiện ghi vào Room hiện trên màn chi tiết. Test thiết bị dùng `firebaseAuth=false` và `seminarSearch=false` với dữ liệu thử, không chứng minh tích hợp tài khoản Firebase hay producer thật.
- Đã quan sát thủ công giao diện lịch tiếng Anh, tiếng Việt, chế độ tối với chữ 130% trên một máy ảo; đã kiểm tra thêm bề rộng 320dp với chữ 130% và rút gọn tên thứ tiếng Việt để không bị cắt. Cần tiếp tục kiểm tra TalkBack, các thiết bị khác và luồng tài khoản/Học thử thực khi ghép. Ảnh cục bộ cần được đính kèm PR, không được đóng gói vào ứng dụng.
- `python tools/check_architecture.py`: 164 tệp, không vi phạm; `python contracts/validate.py`: 16 schema, không lỗi. Chưa có kết quả CI cho nhánh chưa push.
- Bộ test thiết bị toàn dự án (`firebaseAuth=false`, `seminarSearch=false`) chạy 86 ca: runner báo 3 lỗi, trong đó hai test preview tìm chuỗi tiếng Việt cố định khi app đang dùng tiếng Anh và một test nhập PDF thiếu Firebase Emulator; chín ca khác dừng bởi assumption do cấu hình/thiết bị. Hai test preview chạy lại với locale tiếng Việt đạt 2/2; test nhập PDF chạy lại với Firebase Emulator đạt 1/1. Các lần chạy lại riêng không biến lượt chạy toàn bộ ban đầu thành một lượt đạt. Cần chạy các ca có điều kiện trong môi trường tích hợp tương ứng khi ghép.
- Test riêng `StudyHomeJourneyTest` đạt 1/1 trên emulator: Trang chủ hiển thị trạng thái đã/chưa học và bấm thẻ mở lịch. Test này sử dụng dữ liệu thử, chưa thay cho kiểm tra sự kiện thực của Việt.
