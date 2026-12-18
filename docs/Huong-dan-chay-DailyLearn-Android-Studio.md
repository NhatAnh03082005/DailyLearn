# Chạy DailyLearn bằng Android Studio

## Máy demo đã cấu hình

1. Mở `D:\Mobile\DATH\DailyLearn` trong Android Studio.
2. Chọn cấu hình **app** và thiết bị **Medium Phone API 37.0**. Nếu Android Studio hiện **Sync Now**, bấm để nạp cấu hình Gradle.
3. Bấm **Run**. Gradle trên máy demo gọi bộ khởi động cục bộ để bật Firebase Emulator, backend F07/F08/F21 ở cổng `8081` và backend F20 ở cổng `8082`. Khi máy ảo kết nối lại, bộ khởi động tự khôi phục chuyển tiếp cổng.
4. Nếu app hiện **Sign in**, dùng tài khoản demo đã chuẩn bị. Thông tin tài khoản được giữ trong `.gradle/dailylearn-demo/account.local.json` trên máy demo.

Đã kiểm tra bằng nút **Run** khi máy ảo và các dịch vụ đang tắt. Android Studio build, cài APK và mở màn hình đăng nhập. Firebase xác thực được tài khoản demo và PDF đã chuẩn bị vẫn có trong thư viện.

Cấu hình tự khởi động nằm trong Gradle user home và thư mục `.gradle/dailylearn-demo` của máy demo. Khi một thành viên clone repo trên máy mới, họ dùng mục sau để cấu hình môi trường của họ.

## Cấu hình trên máy mới

Cài hoặc mở Android Studio, chuẩn bị Android SDK 37, Platform Tools, một máy ảo Android và Gradle JDK 25. Dùng Gradle Wrapper đã có trong repo. Cấu hình SDK qua Android Studio để IDE tạo `local.properties`.

- **Chạy bản dữ liệu mẫu** chọn **app → Run** với cờ mặc định của repo. Bản này dùng dữ liệu mẫu cho tài khoản, tìm kiếm và AI.
- **Chạy bản Firebase và Gemini thật** chuẩn bị thêm Python, Node.js/npm và Java phù hợp cho Firebase Emulator. Các lệnh bên dưới dùng PowerShell ở thư mục gốc repo.

Đặt cấu hình Gemini của nhóm tại `backend/.env`. Có thể xem tên biến trong [mẫu cấu hình](../backend/.env.example). Giữ khóa trên máy backend và lưu file này ngoài Git. Cài các thư viện vào môi trường Python dùng cho DailyLearn.

```powershell
python -m pip install -r backend/requirements.txt -r backend/gemini-requirements.txt firebase-admin==7.8.0
python -m backend.gemini_cli check
```

Đặt hai tùy chọn sau trong cấu hình Gradle cục bộ của dự án, rồi Sync trong Android Studio.

```properties
firebaseAuth=true
seminarSearch=true
```

### Khởi động ba dịch vụ

Giữ mỗi dịch vụ chạy trong một tab Terminal riêng. Chỉ dùng `--confirm-free-project` khi người quản lý khóa đã xác nhận dự án Gemini của nhóm dùng cấu hình không bật thanh toán.

**Terminal 1 · Firebase Emulator**

```powershell
$studioJava = 'C:\Program Files\Android\Android Studio\jbr'
if (Test-Path -LiteralPath (Join-Path $studioJava 'bin\java.exe')) {
    $env:JAVA_HOME = $studioJava
    $env:Path = (Join-Path $studioJava 'bin') + ';' + $env:Path
}
npx.cmd --yes firebase-tools@15.39.0 emulators:start --project demo-dailylearn --only auth,firestore,storage
```

Chờ Firebase báo các emulator đã sẵn sàng. [Firebase Emulator UI](http://127.0.0.1:4000/auth)

**Terminal 2 · Tìm kiếm, tóm tắt và chat**

```powershell
python -m backend.gemini_cli run --confirm-free-project backend/seminar_search.py
```

Chờ cổng `8081` sẵn sàng. Lần đầu, backend có thể tải mô hình embedding. Để dùng Gemini cho F07, giữ các biến nhà cung cấp kiểm thử `AI_BASE_URL`, `AI_MODEL` và `AI_API_KEY` trống.

**Terminal 3 · AI giải bài F20**

```powershell
$env:FIREBASE_PROJECT_ID = 'demo-dailylearn'
$env:FIREBASE_AUTH_EMULATOR_HOST = '127.0.0.1:9099'
$env:FIRESTORE_EMULATOR_HOST = '127.0.0.1:8080'
$env:FIREBASE_STORAGE_EMULATOR_HOST = '127.0.0.1:9199'
python -m backend.gemini_cli run --confirm-free-project backend/serve_solve.py
```

Chờ cổng `8082` sẵn sàng. [Tài liệu riêng của F20](../backend/solve-integration.md)

### Nối máy ảo và bấm Run

Trên máy mới chưa có bộ khởi động tự động, khởi động máy ảo từ **Device Manager**, rồi chạy các lệnh sau trong một tab Terminal. Nếu SDK nằm ở vị trí khác, lấy đường dẫn từ `local.properties`. Nếu đang nối nhiều thiết bị, thêm `-s <mã-thiết-bị>` vào mỗi lệnh ADB.

```powershell
$adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
& $adb devices
& $adb reverse tcp:9099 tcp:9099
& $adb reverse tcp:8080 tcp:8080
& $adb reverse tcp:9199 tcp:9199
& $adb reverse tcp:8081 tcp:8081
& $adb reverse tcp:8082 tcp:8082
& $adb reverse --list
```

Chọn đúng thiết bị trong Android Studio rồi bấm **Run**. Khi máy ảo kết nối lại trên máy mới, chạy lại các lệnh chuyển tiếp cổng.

## Kiểm tra nhanh trước khi demo

| Luồng | Thao tác và kết quả mong đợi |
| --- | --- |
| Tài khoản và thư viện | Vào tài khoản demo, mở **Tài liệu** rồi mở PDF đã chuẩn bị. |
| F08 tìm kiếm | Tìm **quy tắc lũy thừa** trong PDF mẫu, bấm trích dẫn và đối chiếu trang 2. |
| F07 tóm tắt AI | Từ **Tìm kiếm tri thức**, mở **Tạo tóm tắt AI**, chọn PDF trong chỉ mục và mở thử một trích dẫn. |
| F20 giải bài | Mở **AI giải bài tập**, nhập đề hoặc chọn ảnh rồi rà chữ nhận dạng. Có thể chọn PDF từ thư viện Firebase để đối chiếu lời giải với trang nguồn. |
| F21 trợ lý học tập | Mở **Hỏi AI**, hỏi **Đạo hàm cho biết điều gì?**, chờ câu trả lời và thử nút mở nguồn. |

## Khi gặp lỗi

| Hiện tượng | Cách kiểm tra |
| --- | --- |
| App chỉ hiện dữ liệu mẫu | Kiểm tra hai cờ Gradle và Sync lại trước khi bấm Run. |
| App yêu cầu đăng nhập lại | Dùng lại tài khoản đã chuẩn bị. Kiểm tra cổng `9099` nếu màn hình báo không kết nối được. |
| Tìm kiếm, tóm tắt hoặc chat báo lỗi kết nối | Kiểm tra backend và đường chuyển tiếp cổng `8081`. |
| Giải bài F20 báo lỗi kết nối | Kiểm tra dịch vụ F20, cổng `8082` và cấu hình Firebase của dịch vụ. |
| Backend nhận yêu cầu nhưng AI hết thời gian chờ hoặc hết hạn mức | Xem sự kiện `gemini_attempt` để phân biệt lỗi kết nối, hết thời gian và hạn mức. Các luồng AI cần kết nối tới Gemini. |
| Firebase Storage không mở được PDF | Kiểm tra Storage Emulator ở `9199` và tình trạng dữ liệu demo. |
| Firebase CLI báo `Lock compromised` | Đặt bộ nhớ đệm npm riêng bằng `$env:npm_config_cache = Join-Path (Get-Location) '.gradle\seminar-firebase-npm-cache'`, rồi chạy lại lệnh Firebase. |

[README của dự án](../README.md)
