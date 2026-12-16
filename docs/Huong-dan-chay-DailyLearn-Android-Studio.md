# Chạy DailyLearn bằng Android Studio

Hướng dẫn này dành cho bản debug trên nhánh `main` khi demo seminar trên Windows. Đăng ký và đăng nhập dùng Firebase Emulator. **Trợ lý học tập F21** gọi Gemini qua backend cục bộ và dùng file `.env` của Công. Cấu hình đã được kiểm tra trên máy ảo Android bằng một lượt đăng ký, đăng xuất, đăng nhập lại và chat có trích dẫn.

## Chạy nhanh trên máy đã cấu hình

1. Mở thư mục `D:\Mobile\DATH\DailyLearn` trong Android Studio.
2. Chọn cấu hình **app** và máy ảo Android. Nếu Studio hiện **Sync Now**, bấm để nạp cấu hình Gradle.
3. Bấm **▶ Run**. Khi Firebase, backend và kết nối máy ảo đang hoạt động, chỉ cần thao tác trong Android Studio.

Sau khi khởi động lại Windows, khởi động lại các dịch vụ ở mục 2 và nối lại cổng ở mục 3. Khi chỉ khởi động lại máy ảo, nối lại cổng ở mục 3.

## 1. Cấu hình một lần trên máy mới

Chuẩn bị Android Studio với Android SDK 37 và máy ảo đã tạo, Git, Python, Node.js và Java tương thích với Firebase CLI. Trên máy đã chạy thử, Firebase Emulator dùng Java đi kèm Android Studio.

Mở PowerShell tại repo, cập nhật `main`, rồi kiểm tra file cấu hình backend.

```powershell
cd D:\Mobile\DATH\DailyLearn
git fetch origin
git switch main
git merge --ff-only origin/main
Test-Path -LiteralPath 'backend\.env'
```

Nếu file chưa có, đặt bản `.env` của Công vào `backend\.env`. File được Git bỏ qua. Giữ khóa API trong file này trên máy chạy backend.

Thêm hoặc cập nhật hai dòng sau trong `gradle.properties` ở thư mục gốc repo. Trên máy đã cấu hình, hai dòng này đã có sẵn. Đây là tùy chọn demo cục bộ.

```properties
firebaseAuth=true
seminarSearch=true
```

Cài thư viện backend một lần trong môi trường Python đang dùng cho DailyLearn.

```powershell
python -m pip install -r backend/requirements.txt -r backend/gemini-requirements.txt
```

## 2. Bật các dịch vụ cục bộ

Mở hai tab **Terminal** trong Android Studio. Chạy các lệnh ở thư mục gốc repo và giữ hai tab hoạt động trong lúc demo. Nếu dịch vụ tương ứng đang chạy, dùng phiên hiện tại.

**Tab 1 · Firebase Emulator**

```powershell
$studioJava = 'C:\Program Files\Android\Android Studio\jbr'
if (Test-Path -LiteralPath (Join-Path $studioJava 'bin\java.exe')) {
    $env:JAVA_HOME = $studioJava
    $env:Path = (Join-Path $studioJava 'bin') + ';' + $env:Path
}
npx.cmd --yes firebase-tools emulators:start --project demo-dailylearn --only auth,firestore,storage
```

Chờ thông báo `All emulators ready`. Có thể xem tài khoản vừa đăng ký trong mục **Authentication**. [Firebase Emulator UI](http://127.0.0.1:4000/auth)

**Tab 2 · Backend Gemini**

```powershell
python -m backend.gemini_cli check
python -m backend.gemini_cli run --confirm-free-project backend/seminar_search.py
```

Chạy lệnh thứ hai sau khi Công xác nhận khóa thuộc dự án Gemini chưa bật thanh toán. Lệnh `check` xác nhận đọc được cấu hình. Chờ `Search is listening on http://127.0.0.1:8081`. Lần đầu, backend có thể cần tải mô hình tìm kiếm.

## 3. Nối cổng máy ảo và bấm Run

Khởi động máy ảo. Trong tab Terminal thứ ba, dùng ADB đi kèm Android SDK.

```powershell
$adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
& $adb devices
& $adb reverse tcp:9099 tcp:9099
& $adb reverse tcp:8080 tcp:8080
& $adb reverse tcp:9199 tcp:9199
& $adb reverse tcp:8081 tcp:8081
& $adb reverse --list
```

Nếu máy dùng vị trí SDK khác, lấy đường dẫn `sdk.dir` trong `local.properties` để tìm `platform-tools\adb.exe`. Nếu có nhiều thiết bị, thêm `-s <mã-thiết-bị>` sau `& $adb` để chọn máy dùng cho seminar. Chọn cùng máy đó trong Android Studio rồi bấm **▶ Run**.

## 4. Kiểm tra luồng demo

1. Bấm **Chưa có tài khoản? Đăng ký**. Tạo tài khoản thử, vào **Hồ sơ và không gian học → Đăng xuất**, rồi đăng nhập lại. Nếu app mở thẳng trang chính, phiên trước vẫn hoạt động và có thể đăng xuất để bắt đầu demo từ màn hình tài khoản.
2. Giữ không gian mặc định **Ôn Toán**. Mở **Trợ lý học tập**, gửi câu có sẵn **Đạo hàm cho biết điều gì?** và bấm **Mở nguồn** khi thấy trích dẫn.
3. Trong terminal backend, kiểm tra dòng `gemini_attempt` của `F21` có `category` là `success`. Đây là dấu hiệu lượt chat đã gọi Gemini thành công.

Màn hình **AI giải bài tập F20** trong bản debug dùng dữ liệu mẫu. Dùng **Trợ lý học tập F21** khi trình diễn AI trực tiếp. [Hướng dẫn Gemini trong repo](../backend/gemini-gateway.md)

## Xử lý nhanh khi demo

| Hiện tượng | Cách kiểm tra |
| --- | --- |
| App hiện trang chính ở chế độ dữ liệu mẫu và thiếu mục hồ sơ tài khoản | Kiểm tra `firebaseAuth=true`, sync Gradle rồi bấm Run lại. |
| Không đăng ký hoặc đăng nhập được | Kiểm tra Firebase Emulator đã sẵn sàng và `adb reverse --list` có cổng `9099`, `8080` và `9199`. |
| Chat báo dịch vụ tạm thời không phản hồi | Kiểm tra `seminarSearch=true`, backend đang nghe cổng `8081` và `adb reverse --list` có cổng đó. Xem log Gemini để phân biệt lỗi kết nối, xác thực và hạn mức. |
| `npx` báo `Lock compromised` | Dùng bộ nhớ đệm npm riêng bằng `$env:npm_config_cache = Join-Path (Get-Location) '.gradle\seminar-firebase-npm-cache'`, rồi chạy lại lệnh Firebase. |

[README của dự án](../README.md)
