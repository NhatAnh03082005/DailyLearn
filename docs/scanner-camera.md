# CameraX trong trình scan · F-TL01

Trong Thư viện, mở **Quét tài liệu** rồi **Chụp trang** để xem camera trong ứng dụng. Android hỏi quyền camera khi người dùng chọn chụp. Nếu từ chối, người dùng vẫn có thể chọn ảnh trong thư viện. Khi CameraX không mở được camera đã cấp quyền, màn hình cung cấp lựa chọn camera hệ thống hiện có.

[ScanCameraDialog](../app/src/main/java/com/example/dailylearn/feature/account/scan/presentation/ScanCameraDialog.kt) sử dụng `Preview` và `ImageCapture` gắn với lifecycle, giải phóng đúng hai use case khi đóng. Ảnh trả về thư mục tạm của phiên scan và màn xem lại tiếp tục xử lý nhiều trang. Camera không tải ảnh lên mạng khi chụp.

CameraX `1.7.0` là stable trong [AndroidX release notes](https://developer.android.com/jetpack/androidx/releases/camera), với ba thành phần camera2, lifecycle và view. [Tài liệu capture](https://developer.android.com/media/camera/camerax/take-photo) mô tả cách lưu ảnh trực tiếp vào tệp. Phạm vi Android hiện có giữ minSdk, compileSdk và các dependency dùng chung ở phiên bản hiện tại.

Build Debug, lint và JVM tests đã chạy thành công. Pixel 8 API 34 Emulator đã chụp một ảnh JPEG qua CameraX và xác minh ảnh đọc được. Chạy lại bằng `gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.dailylearn.feature.account.scan.presentation.ScanCameraAcceptanceTest`. Giữ nhánh review đến khi Huy xác nhận quyền camera và phần thêm dependency trong APK tích hợp.

> Huy xem giúp quyền CAMERA khi người dùng chụp trang và dependency CameraX bổ sung riêng cho scan. APK còn chọn ảnh được khi từ chối quyền; hạng mục này không đổi luồng đăng nhập hoặc Firebase.
