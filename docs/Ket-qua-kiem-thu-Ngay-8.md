# DailyLearn · Kết quả kiểm thử Ngày 8

> Tư liệu seminar theo mốc triển khai ghi trong tài liệu. Dùng [proposal](Proposal-DailyLearn-Tro-ly-hoc-tap.md) cho phạm vi hiện tại và [hướng dẫn kỹ thuật hiện hành](ENGINEERING_GUIDE.md) cho tiêu chuẩn.

**Phần của Nhật Anh đạt 3/3 ca cơ bản trên APK tích hợp thử.** Kiểm tra ngày 12/12/2026 trên máy ảo Android API 37, giao diện tiếng Việt và bộ mẫu **Đạo hàm**.

## APK đã kiểm tra

- Bản debug dựng cục bộ từ `feat/f12-f13-review` (`a7e4f55`) và `origin/feat/f06-f10-integration` (`968731f`). Commit tích hợp `c64d16b` xử lý trùng khai báo Room/KSP, giữ WorkManager và hợp đồng sự kiện F09/F13.
- GitHub chưa có APK chung đã phát hành tại thời điểm kiểm tra. Ba kết quả dưới đây áp dụng cho APK trong thư mục này.
- Mã SHA-256 của APK là `81cc3708980d58be9e4288ce06cb79de03dac75d70deb7f51ca62da94558cef8`.

APK được lưu trên máy kiểm thử với tên `DailyLearn-Seminar-Ngay-8-debug.apk`.

## Kết quả nghiệm thu

| Mã | Trạng thái | Quan sát trên APK | Minh chứng |
| --- | --- | --- | --- |
| F12 | **Đạt cơ bản** | Thêm thẻ `f(x) = x^4. f'(x) = ?`, app tự mở thẻ mới. Sửa đáp án thành `f'(x) = 4x^3`, lưu, đóng hẳn rồi mở lại app và thấy đúng đáp án. | `01-F12-sua-the.png` |
| F13 | **Đạt cơ bản** | Lật thẻ, chọn **Tốt** và lưu lịch ôn sau đúng 3 ngày. Mở lại app vẫn thấy mức đánh giá và lịch ôn. Room lưu một sự kiện `F13` cho lượt này. | `02-F13-lich-on-sau-khi-mo-lai.png` |
| F15 | **Đạt cơ bản** | Chọn Downloads để lưu PDF. Mở được tệp một trang, có bộ thẻ Đạo hàm, nội dung tiếng Việt và đáp án đã sửa. | `03-F15-xuat-pdf-thanh-cong.png`, `DailyLearn-Bo-the-Dao-ham.pdf`, `04-F15-noi-dung-pdf.png` |

Gradle build thành công. 4 kiểm thử đơn vị và 24 kiểm thử Android đạt. Ca tải PDF mới lên backend được bỏ qua ở chế độ dữ liệu mẫu của bản debug. Ca xuất PDF F15 đã chạy qua trình chọn tệp của Android.

## Thứ tự trình bày dự phòng

Mở ảnh chỉnh sửa thẻ, chuyển sang ảnh lịch ôn còn sau khi mở lại app, rồi mở PDF đã xuất. Dùng ảnh nội dung PDF nếu cần đưa kết quả lên slide.

Ảnh và PDF trong bảng được lưu cùng APK trên máy kiểm thử, trong thư mục `Minh-chung-DailyLearn-Ngay-8`.
