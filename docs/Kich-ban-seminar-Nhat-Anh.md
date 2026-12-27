# DailyLearn · Kịch bản seminar của Nhật Anh

> Tư liệu seminar theo mốc triển khai ghi trong tài liệu. Dùng [proposal](Proposal-DailyLearn-Tro-ly-hoc-tap.md) cho phạm vi hiện tại và [hướng dẫn kỹ thuật hiện hành](ENGINEERING_GUIDE.md) cho tiêu chuẩn.

**Thời lượng dành cho phần này khoảng 2 phút.** Lượt tổng duyệt Ngày 9 mất **1 phút 15,6 giây**, từ lúc bấm **Sửa thẻ** đến khi trình xem PDF của Android hiển thị đáp án vừa sửa. Phép đo trên máy ảo Android API 37 gồm các thao tác và thời gian chờ màn hình phản hồi. APK tích hợp thử `c64d16b` dùng bộ mẫu **Đạo hàm**. Cả luồng chạy khi thiết bị ở chế độ máy bay và Wi-Fi đã tắt. Ghi nhận 0 lỗi chặn demo trong lượt chạy.

## Chuẩn bị trước khi trình bày

- Mở **DailyLearn → Ôn flashcard → Đạo hàm**. Chọn trước thẻ `f(x) = x^4. f'(x) = ?` và ẩn đáp án. Nếu máy demo chưa có thẻ này, tạo trước với đáp án `f'(x) = 4x^3`. Nếu máy đã chạy tổng duyệt, đưa đáp án về giá trị đó để phần sửa thể hiện thay đổi rõ ràng.
- Mở sẵn ứng dụng **Files / Tệp** đến thư mục **Downloads / Tải xuống**, rồi quay lại DailyLearn. Tại seminar, lưu tệp với tên `DailyLearn-Dao-ham-Seminar.pdf` để dễ phân biệt với PDF tổng duyệt.
- Mở sẵn video, ảnh và PDF dự phòng trên máy trình chiếu. Video ghi màn hình, người trình bày dùng lời dẫn bên dưới.

## Lời dẫn và thao tác

| Mốc dự kiến | Thao tác trên màn hình | Lời dẫn |
| --- | --- | --- |
| **0:00–0:15 · Giới thiệu** | Chỉ vào bộ thẻ **Đạo hàm** và câu hỏi đang mở. | “Em sẽ minh họa cách sửa một thẻ, ghi lịch ôn cho chính thẻ đó, rồi xuất bộ thẻ để học ngoại tuyến.” |
| **0:15–0:42 · F12** | Bấm **Sửa thẻ**, bổ sung `x in R` để đáp án thành `f'(x) = 4x^3, x in R`. Bấm **Lưu thẻ → Xem đáp án** và chỉ vào phần vừa thêm. | “Em bổ sung điều kiện áp dụng vào đáp án. Khi lật lại thẻ, ứng dụng hiển thị nội dung vừa lưu.” |
| **0:42–0:57 · F13** | Chọn mức **Tốt**. Chỉ vào **Đã lưu lượt ôn** và **Lần ôn tới**. | “Có bốn mức đánh giá. Với mức Tốt, ứng dụng lưu lượt học và đặt lịch ôn sau ba ngày.” |
| **0:57–1:40 · F15** | Bấm **Xuất PDF**, đặt tên và lưu vào **Downloads**. Chuyển sang **Files → Downloads** rồi mở tệp vừa lưu. Chỉ vào đáp án của thẻ thứ tư. | “Tệp này chứa toàn bộ bộ thẻ. Ở thẻ thứ tư, đáp án đã có phần điều kiện em vừa thêm.” |
| **1:40–1:55 · Chốt phần demo** | Giữ PDF trên màn hình để người xem đọc. | “Phần flashcard đã chạy ba luồng cơ bản trên APK tích hợp thử. Tạo thẻ bằng AI và luyện giọng nói đang ở mức giao diện xem trước.” |

## Số đo tổng duyệt

| Chặng | Thời gian |
| --- | ---: |
| F12 sửa, lưu và hiện đáp án mới | 23,4 giây |
| F13 đánh giá và hiện lịch ôn | 11,3 giây |
| F15 xuất vào Downloads | 25,9 giây |
| Mở Files và kiểm tra đáp án trong PDF | 15,0 giây |
| **Tổng** | **75,6 giây** |

## Chuyển sang phương án dự phòng

Nếu màn hình trình chiếu hoặc trình chọn tệp bị treo, chuyển sang video và tiếp tục lời dẫn cùng bước đang nói. Nếu chỉ cần minh họa kết quả xuất, mở PDF dự phòng và chỉ vào thẻ thứ tư. Bộ ảnh Ngày 8 cho thấy màn hình chỉnh sửa, lịch còn sau khi mở lại app và thông báo xuất thành công.

- Video `DailyLearn-Tong-duyet-Ngay-9.mp4`, PDF `DailyLearn-Dao-ham-Tong-duyet-Ngay-9.pdf` và ảnh `PDF-mo-tren-Android.png` được lưu trong thư mục `Minh-chung-DailyLearn-Ngay-9` trên máy kiểm thử.
- Thông tin APK tích hợp thử và tên các tệp minh chứng nằm trong [bảng nghiệm thu Ngày 8](Ket-qua-kiem-thu-Ngay-8.md).
