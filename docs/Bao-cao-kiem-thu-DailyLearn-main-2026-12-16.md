# Báo cáo kiểm thử DailyLearn · 16/12/2026

> Tư liệu seminar theo mốc triển khai ghi trong tài liệu. Dùng [proposal](Proposal-DailyLearn-Tro-ly-hoc-tap.md) cho phạm vi hiện tại và [hướng dẫn kỹ thuật hiện hành](ENGINEERING_GUIDE.md) cho tiêu chuẩn.

Kiểm thử bản `main` tại commit `b005f7b` trên máy ảo Android API 37. Các ca Android dùng phiên máy ảo chỉ đọc, tài khoản thử và bộ chỉ mục kiểm thử riêng. Bản đang trình diễn dùng Firebase Emulator và backend Gemini cục bộ.

## Kết quả theo chức năng

| Mã | Kết quả | Đã kiểm tra |
| --- | --- | --- |
| F01 · Tài khoản | **Đạt luồng cơ bản** | Tạo tài khoản qua Firebase Emulator, đăng xuất và đăng nhập lại thành công. Kiểm tra biểu mẫu khôi phục mật khẩu bằng bộ thử. |
| F02 · Trình đọc | **Đạt luồng cơ bản** | Mở PDF đã tải qua Firebase Storage và chuyển trang. Bộ thử trình đọc kiểm tra tìm trong PDF, dấu trang, mở lại đúng vị trí và trạng thái ngoại tuyến. |
| F03 · Hồ sơ và không gian học | **Đạt luồng cơ bản** | Tạo và chuyển không gian, giữ lựa chọn sau khi đăng nhập lại. Ca Firebase kiểm tra thư viện theo từng tài khoản và không gian. |
| F04 · Thư viện | **Đạt sau khi khắc phục môi trường** | Firebase Storage từng trả HTTP 500 do thiếu thư mục tạm `firebase/storage/blobs`. Sau khi tạo lại thư mục, tải PDF, mở tài liệu, đưa vào thùng rác và khôi phục đều đạt. |
| F05 · Quét và OCR | **Đạt với ảnh kiểm thử** | Xử lý ảnh, nhận dạng, sửa văn bản và lưu PDF tìm kiếm được. Ca dùng ảnh mẫu trên máy ảo. |
| F06 · Chỉ mục PDF | **Đạt luồng cơ bản** | Tải PDF vào chỉ mục seminar, gỡ và lập lại chỉ mục, cập nhật phiên bản PDF. |
| F07 · Tóm tắt AI | **Đạt với mô hình kiểm thử** | Tạo, sửa, lưu tóm tắt và mở đúng nguồn. Backend demo hiện thiếu cấu hình mô hình tóm tắt và trả HTTP 503 cho yêu cầu hợp lệ. |
| F08 · Tìm nguồn | **Đạt luồng cơ bản** | Truy vấn PDF mới, mở đúng trang, mở lại nguồn của phiên bản cũ từ ghi chú và lưu ghi chú có trích dẫn. |
| F09 · Kế hoạch học | **Đạt luồng cơ bản** | Tạo việc có ngày, đổi lịch, chuyển tuần/tháng, hoàn thành và mở lại. Các ca nhắc lịch chạy qua WorkManager. |
| F10 · Cây kiến thức | **Đạt luồng cơ bản** | Tạo chủ đề, chỉnh và lưu vị trí nút, mở nguồn và kiểm tra cách ly dữ liệu theo không gian học. |
| F11 · AI tạo flashcard | **Xem trước** | Mở form chọn tài liệu và cấu hình, thay đổi lựa chọn, xem bộ thẻ mẫu và kiểm tra nút sinh thẻ đang tắt. |
| F12 · Quản lý flashcard | **Đạt luồng cơ bản** | Thêm, sửa và mở lại đúng nội dung đã lưu. |
| F13 · Ôn flashcard | **Đạt luồng cơ bản** | Chọn mức đánh giá, lưu lịch, đọc lại lịch và xác nhận một lượt ôn cập nhật bộ đếm F23. |
| F14 · Luyện giọng nói | **Xem trước** | Mở câu hỏi và bản chép lời mẫu. Nút nghe và ghi âm đang tắt. |
| F15 · Xuất PDF | **Đạt luồng cơ bản** | Xuất qua trình chọn tệp Android, mở trong trình xem PDF và kiểm tra tiếng Việt. Ca tự động kiểm tra cả PDF nhiều trang sau khi sửa thẻ. |
| F16 · AI sinh đề | **Xem trước** | Mở giao diện sinh đề AI, kiểm tra nhãn và các thao tác đang tắt. |
| F17 · Ngân hàng câu hỏi | **Đạt luồng cơ bản** | Thêm, sửa và tải lại câu hỏi sau khi mở lại màn hình. |
| F18 · Làm bài | **Đạt luồng cơ bản** | Làm đề mẫu, nộp, khóa lượt làm, mở lại điểm và kiểm tra bộ đếm F23. |
| F19 · Luyện câu sai | **Xem trước** | Mở màn hình câu sai và kiểm tra trạng thái xem trước. |
| F20 · AI giải bài | **Đạt luồng mẫu** | Kiểm tra nhập đề, kết quả mẫu, lỗi và thử lại, mở trang nguồn. Router backend đang chạy trả HTTP 404 cho `/v1/solve`. |
| F21 · Chat Gemini | **Chưa ổn định với dịch vụ thật** | Ca HTTP/SSE cục bộ đạt. Hai lượt probe Gemini trong đợt này trả sự kiện lỗi, log có lỗi kết nối và hết thời gian. Lượt kiểm tra cấu hình trước đó đã có phản hồi kèm nguồn. |
| F22 · Hồ sơ trợ lý | **Đạt luồng cơ bản** | Đổi tên và phong cách, lưu, mở lại rồi thấy hồ sơ đang dùng. |
| F23 · Tiến độ | **Đạt luồng cơ bản** | Một lượt ôn và một bài nộp cập nhật bộ đếm. Bộ thử kiểm tra tách dữ liệu theo phiên và chống trùng sự kiện. |
| F24 · Gói và hạn mức | **Xem trước** | Mở giao diện gói và hạn mức. Nút nâng cấp đang tắt. |
| F25 · Phiên thiết bị | **Xem trước** | Mở giao diện phiên thiết bị. Nút thu hồi đang tắt. |

Trạng thái **Đạt luồng cơ bản** áp dụng cho các thao tác được ghi trong bảng. Phạm vi nghiệm thu đầy đủ nằm trong kế hoạch đồ án. [Kế hoạch seminar và đồ án](Ke-hoach-DailyLearn-Seminar-10-ngay.md)

## Minh chứng

- **75 kiểm thử backend và 29 kiểm thử đơn vị Android** đạt.
- **59 ca Android với dữ liệu mẫu** đạt. Bốn ca có điều kiện được chạy ở cấu hình tích hợp tương ứng.
- **3 ca tích hợp chỉ mục, thay phiên bản và tóm tắt** đạt. Hai ca Firebase về tài khoản, không gian học và thư viện đạt sau khi khôi phục thư mục tạm của Storage Emulator.
- Log gốc, ảnh trình xem PDF và tệp `DailyLearn-QA-F15.pdf` được lưu trên máy kiểm thử trong `.gradle/qa-dailylearn`.

## Chạy lại các ca chính

Các lệnh dưới đây chạy trong PowerShell ở thư mục gốc repo. Chuẩn bị thư viện Python, máy ảo và dịch vụ tương ứng theo hướng dẫn setup. [Cấu hình Android Studio và dịch vụ demo](Huong-dan-chay-DailyLearn-Android-Studio.md)

```powershell
# Backend
$env:PYTHONPATH = Join-Path (Get-Location) 'backend'
$backendTests = Get-ChildItem backend -Filter 'test_*.py' | ForEach-Object { "backend.$($_.BaseName)" }
python -B -m unittest @backendTests

# Bản dùng dữ liệu mẫu
.\gradlew.bat -PfirebaseAuth=false -PseminarSearch=false :app:testDebugUnitTest :app:connectedDebugAndroidTest

# Tài khoản, không gian học và thư viện trên Firebase Emulator
.\gradlew.bat -PfirebaseAuth=true -PseminarSearch=true :app:connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=com.example.dailylearn.feature.account.FirebaseAccountFlowTest'
```

Để chạy các ca chỉ mục, thay phiên bản và tóm tắt, khởi động backend thử với cơ sở dữ liệu SQLite riêng và mô hình tóm tắt mẫu. [Cách chạy mô hình kiểm thử F07](../README.md#f07--tóm-tắt-theo-tài-liệu)

```powershell
.\gradlew.bat -PfirebaseAuth=false -PseminarSearch=true :app:connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=com.example.dailylearn.UploadedPdfTest,com.example.dailylearn.PdfVersionFlowTest,com.example.dailylearn.SummaryLiveFlowTest' -Pandroid.testInstrumentationRunnerArguments.f07ModelTest=true
```
