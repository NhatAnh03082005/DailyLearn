# Bàn giao: ứng dụng Release, Học thử và đồng bộ (F-TK01–04)

## Thành phần

| Việc | Mã |
| --- | --- |
| Điểm vào, chọn khách hoặc tài khoản | `di/AppHost.kt`, `di/AccountGate.kt`, `feature/account/session/GuestMode.kt` |
| Điều hướng chung | `di/AppNavigation.kt`, `di/AccountRoutes.kt`, `di/SolverRoutes.kt`, `di/DocumentAnswerRoutes.kt` |
| Đồng bộ | `core/data/sync/`, `di/SyncModule.kt`, `feature/account/sync/` |

Host Debug (`debug/AppNavHost.kt`) giữ các màn demo và dùng chung các route trên.

## Cấu hình Release

Đặt các giá trị trong `~/.gradle/gradle.properties`, không đưa vào repo:

```properties
releaseFirebaseProjectId=...
releaseFirebaseApiKey=...
releaseFirebaseAppId=...
releaseFirebaseStorageBucket=...
releaseBackendUrl=https://...
releaseStoreFile=C:/keys/dailylearn.jks
releaseStorePassword=...
releaseKeyAlias=...
releaseKeyPassword=...
```

- Chỉ dùng các tên có tiền tố `release` trong tệp chung này. Các tên `firebaseProjectId`, `f20BaseUrl` cũng áp dụng cho Debug và sẽ đưa test vào dự án thật.
- Backend: `python -m backend.serve_production` gộp API tài liệu và giải bài trên một cổng; `Dockerfile` dựng image. Quota lưu bằng SQLite trong container nên chỉ chạy một instance và số đếm mất khi khởi động lại.
- Thiếu Firebase: ứng dụng chỉ có Học thử. Thiếu keystore: APK không ký. URL `http://` bị bỏ qua và Gradle in cảnh báo.
- Một địa chỉ HTTPS phục vụ API tài liệu, giải bài và Cộng đồng. Khóa AI chỉ nằm trong `backend/.env`.
- Trước khi phát hành phải triển khai `firestore.rules` và `storage.rules` lên dự án Firebase thật.

## Chạy thử bằng Emulator Suite

```text
firebase emulators:start --project demo-dailylearn --only auth,firestore,storage
adb reverse tcp:9099 tcp:9099
adb reverse tcp:8080 tcp:8080
adb reverse tcp:9199 tcp:9199
./gradlew :app:installDebug -PappHost=true -PfirebaseAuth=true
```

`-PappHost=true` mở đúng điều hướng của Release trong bản Debug.

## Quy tắc đồng bộ

- Đồng bộ bộ thẻ, lịch ôn, kết quả đã nộp và ngày học. Bài đang làm dở, bản nháp chưa duyệt và dữ liệu khách ở lại trên máy.
- Kết quả và ngày học được hợp theo ID, không ghi đè. Ngày học giữ ngày địa phương lúc hoàn thành.
- Hai máy sửa cùng một thẻ: giữ cả hai bản trong bộ thẻ, người dùng chọn ở màn Hồ sơ. Một máy xóa, máy kia sửa: giữ bản sửa.
- Bộ thẻ trên 1 MB không gửi được (giới hạn document của Firestore); màn Hồ sơ báo lỗi, các dữ liệu khác vẫn đồng bộ.
- Đồng bộ chạy khi mở app, sau khi dữ liệu đổi và khi có mạng trở lại. Hàng đợi còn nguyên khi tắt app.

Thêm loại dữ liệu: cài đặt `SyncParticipant`, đăng ký trong `SyncModule`. Cùng một dữ liệu phải luôn mã hóa ra cùng một chuỗi.

## Việc của từng người

- **Nhật Anh:** sau khi #38 merge, gắn `authenticatedCommunityRoutes` vào nhánh tài khoản của `AppNavigation`. Bên merge sau xử lý xung đột import trong `debug/AppNavHost.kt`.
- **Việt:** ID bộ thẻ mẫu nay cố định (`sample-times-7`) để hai máy không tạo hai bản. Sổ câu sai lấy từ kết quả đã đồng bộ.
- **Thịnh:** `FlameReminderModule.activateGuest` đã được gọi trong Học thử. Rules hiện có vẫn đủ cho dữ liệu đồng bộ.
- **Công:** Trợ lý dùng `documentBackendUrl()`. Lưu trích dẫn vào sổ câu hỏi chưa có trong Release vì màn đó còn ở Debug.
