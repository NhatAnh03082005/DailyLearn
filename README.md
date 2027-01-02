# DailyLearn

DailyLearn là ứng dụng học tập Android viết bằng Kotlin. Ứng dụng giúp người học đưa PDF, tệp văn bản hoặc ảnh chụp bài học vào một không gian riêng, tìm lại nội dung theo câu hỏi, rồi ôn bằng flashcard và bài trắc nghiệm.

Một buổi học điển hình có thể bắt đầu bằng việc mở một PDF trong **Tài liệu**, tìm “quy tắc lũy thừa” để đọc đúng trang nguồn, hỏi AI về một ví dụ, rồi ghi lại ý chính hoặc ôn bằng thẻ. Trang chủ có bốn lối chính **Hôm nay**, **Tài liệu**, **Luyện tập** và **Hỏi AI**. Giao diện có tiếng Việt và tiếng Anh.

## Build và chạy

- **Trên máy demo đã cấu hình** mở thư mục `DailyLearn`, chọn cấu hình **app** và thiết bị **Medium Phone API 37.0**, rồi bấm **Run**. Cấu hình cục bộ khởi động Firebase Emulator, backend tìm kiếm/tóm tắt/chat và backend giải bài, đồng thời nối các cổng vào máy ảo. Nếu phiên hết hạn, đăng nhập lại bằng tài khoản demo.
- **Clone trên máy mới** dùng Android Studio, Android SDK 37 và Gradle JDK 25. Bản Debug mặc định dùng dữ liệu mẫu. Để chạy đăng nhập Firebase và Gemini thật, thiết lập thêm dịch vụ và `backend/.env` theo [hướng dẫn chạy Android Studio](docs/Huong-dan-chay-DailyLearn-Android-Studio.md).
- **Phạm vi hiện tại** là bản Android Debug tích hợp phục vụ demo. Bản Release có Học thử, đăng nhập và điều hướng chung; cách cấu hình nằm trong [bàn giao Release](docs/handoff-release-app.md).

## Tính năng và tiến độ

**Có luồng dùng được** nghĩa là các thao tác mô tả trong bảng đã có trong bản tích hợp. Phạm vi nghiệm thu cuối kỳ được theo dõi riêng trong [kế hoạch seminar và nộp đồ án](docs/Ke-hoach-DailyLearn-Seminar-10-ngay.md).

| Mã | Tính năng | Hiện trạng trên bản Debug tích hợp |
| --- | --- | --- |
| F01 | Tài khoản | Đăng ký, đăng nhập, đăng xuất và kiểm tra phiên qua Firebase Auth Emulator. Có luồng xác minh email và khôi phục mật khẩu. |
| F02 | Đọc tài liệu | Đọc PDF/văn bản, chuyển trang, tìm trong tài liệu, đánh dấu trang và tải để đọc ngoại tuyến. |
| F03 | Hồ sơ và không gian học | Sửa hồ sơ, đặt mục tiêu, tạo hoặc chuyển không gian học. |
| F04 | Thư viện | Tải tệp, tạo thư mục, di chuyển, thay phiên bản, xem lịch sử và khôi phục từ thùng rác. |
| F05 | Quét tài liệu và OCR | Chụp hoặc chọn ảnh, chỉnh trang, rà lại chữ nhận dạng và lưu PDF vào thư viện. Đã thử với ảnh mẫu. |
| F06 | Lập chỉ mục PDF | Trích đoạn từ PDF có lớp chữ, tạo chỉ mục theo phiên bản, gỡ hoặc lập lại chỉ mục trong môi trường demo. |
| F07 | Tóm tắt AI | Gemini tạo đoạn tóm tắt có trích dẫn. Có thể sửa, lưu phiên bản, lưu ghi chú và xuất bản nháp học liệu JSON. |
| F08 | Tìm kiếm và lưu nguồn | Tìm theo nội dung tài liệu, lọc, mở đúng trang, lưu lịch sử và đưa đoạn trích vào bộ sưu tập. |
| F09 | Kế hoạch học | Tạo, dời lịch, đánh dấu hoàn thành và đặt nhắc việc học. |
| F10 | Cây kiến thức | Tạo chủ đề cha/con, gắn tài liệu, đánh dấu đã học và sắp xếp trên sơ đồ. |
| **F11** | **AI tạo flashcard** | **Xem trước.** Có cấu hình và thẻ mẫu. Phần sinh và duyệt thẻ thật đang chờ triển khai. |
| F12 | Quản lý flashcard | Thêm, sửa và mở lại thẻ đã lưu bằng Room. |
| F13 | Ôn flashcard | Lật thẻ, chọn một trong bốn mức đánh giá, lưu lịch ôn và ghi sự kiện tiến độ. |
| **F14** | **Luyện giọng nói** | **Xem trước.** Có câu hỏi và văn bản mẫu. Phần nghe, ghi âm và phản hồi đang chờ triển khai. |
| F15 | Xuất flashcard | Xuất bộ thẻ hiện tại thành PDF, chọn nơi lưu và hiển thị tiếng Việt. |
| **F16** | **AI sinh câu hỏi và đề** | **Xem trước.** Có cấu hình đề và ví dụ mẫu. Phần sinh, kiểm tra và duyệt câu hỏi đang chờ triển khai. |
| F17 | Ngân hàng câu hỏi | Có luồng thêm, sửa, lưu và tái sử dụng câu hỏi. |
| F18 | Làm bài và chấm điểm | Làm đề trắc nghiệm ngắn, nộp bài, xem điểm và lưu lượt làm. |
| **F19** | **Ôn lại câu sai** | **Xem trước.** Có màn hình minh họa câu sai và chủ đề yếu. Phân tích từ lượt làm thật và tạo bài luyện lại đang chờ triển khai. |
| F20 | AI giải bài từ chữ hoặc ảnh | Gemini giải từng bước. ML Kit nhận dạng đề từ ảnh trên máy, người học sửa chữ trước khi gửi. Khi chọn PDF, có thể mở trang nguồn từ kết quả. |
| F21 | Trợ lý học tập | Có chat Gemini theo tài liệu demo, trả lời theo luồng, mở nguồn, lưu lịch sử, dừng hoặc thử lại. Kết quả phụ thuộc kết nối và hạn mức mô hình. |
| F22 | Hồ sơ trợ lý | Lưu cấu hình vai trò, nguồn và phong cách trả lời, có màn hình thử phiên bản. |
| F23 | Tiến độ học tập | Tổng hợp sự kiện từ lịch học, ôn thẻ, nộp bài và hoạt động trợ lý để xem tiến độ. |
| **F24** | **Gói và hạn mức** | **Xem trước trên app.** Backend demo đã có cơ chế hạn mức. Màn hình quyền lợi và nâng cấp mô phỏng còn chờ tích hợp. |
| **F25** | **Phiên thiết bị** | **Xem trước.** Có màn hình thiết bị minh họa. Giới hạn phiên và thu hồi từ xa còn chờ tích hợp. |

### Việc còn lại

- Nối **F11** và **F16** với Gemini để tạo bản nháp thật. Người học sẽ duyệt nội dung và nguồn trước khi lưu thẻ hoặc đưa câu hỏi vào ngân hàng.
- Hoàn thiện **F14** nghe và ghi âm, **F19** đọc kết quả bài làm và tạo lượt luyện lại, **F24** hiển thị mức dùng thực tế, **F25** quản lý và thu hồi phiên.
- Hoàn thiện F20 lưu và xuất lời giải, chuyển bài đã giải vào ngân hàng F17. Kiểm tra quyền tài liệu theo từng tài khoản cho các luồng tìm kiếm và hỏi đáp trước khi triển khai.
- Hoàn thiện nghiệm thu các luồng nâng cao, bản Release và môi trường triển khai. Phạm vi từng người, deadline và ca nghiệm thu nằm trong [kế hoạch đồ án](docs/Ke-hoach-DailyLearn-Seminar-10-ngay.md).

## AI xử lý dữ liệu như thế nào?

- **F06/F08 tìm trong tài liệu.** Backend tách PDF thành đoạn và dùng embedding đa ngôn ngữ để tìm các đoạn liên quan. Bước này chạy trên CPU của máy backend và có thể dùng riêng. Mỗi trích dẫn giữ mã tài liệu, phiên bản, đoạn và số trang.
- **F07, F20 và F21 gọi Gemini qua backend Python.** Cách đưa các đoạn liên quan từ tài liệu vào yêu cầu AI được gọi là RAG. Android gọi API cục bộ, còn khóa Gemini nằm trong `backend/.env` của máy chạy backend. Hai dịch vụ dùng chung mã Gemini gateway để chuẩn hóa yêu cầu, giới hạn lượt thử và xử lý lỗi mô hình.
- **F07 tóm tắt theo tài liệu.** Backend đưa các đoạn thuộc tài liệu đã lập chỉ mục vào Gemini và kiểm tra nguồn mà mô hình trả về. Bản tóm tắt có thể được chỉnh, lưu và xuất bản nháp học liệu. [Hợp đồng bản nháp](docs/contracts.md)
- **F20 giải bài có đăng nhập.** Ảnh được OCR trên thiết bị. Backend nhận câu hỏi đã rà soát, xác thực token Firebase và kiểm tra quyền của PDF được chọn trước khi lấy đoạn nguồn. Lời giải trả về theo từng bước và có thể kèm trích dẫn. [Tích hợp F20](backend/solve-integration.md)
- **F21 hỏi đáp theo nguồn.** Backend truy xuất đoạn tham chiếu trong chỉ mục seminar và gửi câu trả lời dần về app. Chỉ mục seminar của F07/F08/F21 dùng không gian demo. F20 kiểm tra riêng quyền tài liệu từ thư viện Firebase của tài khoản. [Gemini gateway](backend/gemini-gateway.md)

Nội dung câu hỏi và các đoạn văn bản cần thiết được gửi cho Gemini khi dùng các luồng AI thật. Dùng dữ liệu được phép chia sẻ và rà lại kết quả qua trang nguồn trước khi sử dụng.

## Kiến trúc và tài liệu nhóm

- Kotlin và Jetpack Compose dựng giao diện Android. ViewModel quản lý trạng thái. Room lưu thẻ, lịch ôn, ghi chú và dữ liệu học cục bộ.
- Firebase Auth, Firestore và Storage Emulator phục vụ tài khoản, metadata và tệp của bản demo. WorkManager xử lý tải tệp nền và nhắc lịch. ML Kit xử lý OCR trên thiết bị.
- Backend Python phục vụ tìm kiếm và AI. [Kiến trúc và quy ước nhóm](docs/Kien-truc-va-quy-uoc-DailyLearn.md) · [Hợp đồng tích hợp](docs/contracts.md)
- Bộ mẫu gồm PDF hai trang về đạo hàm và ảnh đề bài OCR. [Dữ liệu mẫu](fixtures/seminar) · [Kịch bản seminar](docs/Kich-ban-seminar-Nhat-Anh.md)
- Báo cáo ngày 16/12 ghi lại kết quả của commit tại thời điểm đó. Phần F07 và F20 đã được tích hợp thêm sau mốc này. [Báo cáo kiểm thử 16/12](docs/Bao-cao-kiem-thu-DailyLearn-main-2026-12-16.md)

## Chạy kiểm thử

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest

$env:PYTHONPATH = Join-Path (Get-Location) 'backend'
python -B -m unittest discover -s backend
```

Dùng `./gradlew` trên macOS/Linux. APK Debug nằm tại `app/build/outputs/apk/debug/app-debug.apk`. Các bài kiểm thử Android trên thiết bị cần máy ảo đang chạy và các dịch vụ tương ứng với ca kiểm thử.

### F07 · Tóm tắt theo tài liệu

Để chạy ca Android có phản hồi cố định, mở ba terminal tại thư mục gốc repo. Các giá trị `test-model` và `test-key` chỉ dùng với mô hình kiểm thử cục bộ.

```powershell
# Terminal 1
python -B backend/fake_summary_model.py
```

```powershell
# Terminal 2
$env:AI_BASE_URL = 'http://127.0.0.1:18082/v1'
$env:AI_MODEL = 'test-model'
$env:AI_API_KEY = 'test-key'
python -B backend/seminar_search.py
```

```powershell
# Terminal 3
adb reverse tcp:8081 tcp:8081
.\gradlew.bat -PfirebaseAuth=false -PseminarSearch=true :app:connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=com.example.dailylearn.SummaryLiveFlowTest' -Pandroid.testInstrumentationRunnerArguments.f07ModelTest=true
```
