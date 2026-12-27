# Bàn giao trước tích hợp F16–F20

> Tư liệu seminar theo mốc triển khai ghi trong tài liệu. Dùng [proposal](Proposal-DailyLearn-Tro-ly-hoc-tap.md) cho phạm vi hiện tại và [hướng dẫn kỹ thuật hiện hành](ENGINEERING_GUIDE.md) cho tiêu chuẩn.

## Trạng thái

| Phạm vi | Mức sẵn sàng | Điều kiện còn lại |
| --- | --- | --- |
| F17 và F18 | `LOCAL_READY` | APK debug lưu và đọc lại dữ liệu thật trên thiết bị. Leader xác nhận phương án lưu và nghiệm thu với phiên đã ghép. |
| F20 Android và HTTP/model adapter | `F20_LOCAL_READY` | Fixture có nhãn rõ. Host chung, chỉ mục theo UID, quota và F23 còn chờ ghép. |
| F20 Firebase Auth và metadata | `INTEGRATION_READY` | Adapter đã chạy với Auth và Firestore emulator. Chủ Auth/host cần nối session, cấu hình và đường dẫn nguồn của app tích hợp. |
| F16, F19, F20 ảnh | `SEMINAR_READY` ở mức preview | Giữ nhãn song ngữ. Xử lý AI, phân tích và OCR đầy đủ thuộc mốc sau. |
| Shared Gemini gateway | `GATEWAY_IMPLEMENTATION_READY`, `REAL_PROVIDER_VERIFIED` | Ba model trả kết quả hợp lệ trong lượt Free Tier. Flash-Lite gặp lỗi tạm thời. |
| APK nhóm và F23 | `BLOCKED` | Chờ bằng chứng end-to-end trên host chung với chỉ mục có phân quyền, quota và đích nhận F23 thật. |

`INTEGRATION_READY` ở đây xác nhận điểm nối đã kiểm chứng, còn
`SEMINAR_READY` cho ba mục preview chỉ xác nhận đúng phạm vi trình diễn.
Luồng thực trên APK tích hợp của nhóm hiện có **0/3** tiêu chí được ký nghiệm thu.

## Nhánh và thứ tự review

PR seminar từ `feat/shared-gemini-gateway` vào `main` chứa toàn bộ F16–F20,
QA, bản sửa trước tích hợp và gateway. PR F06–F10 đã vào `main` tại `5ebb541`
và là tổ tiên của nhánh Công. Các nhánh cũ trong bảng là mốc đọc lịch sử
trong cùng PR. Reviewer có thể dùng `git log --oneline origin/main..HEAD`.

| Thứ tự | Nhánh | Base review | Nội dung |
| --- | --- | --- | --- |
| 1 | `feat/f20-text-solver` | `main` | `70b873d` backend, `97383c5` Android |
| 2 | `feat/f17-question-bank` | `feat/f20-text-solver` | `0a5b279` kho câu hỏi |
| 3 | `feat/f18-quiz` | `feat/f17-question-bank` | `15bef09` chấm điểm và lưu lượt làm |
| 4 | `feat/f16-f19-preview` | `feat/f18-quiz` | `9323033` ba preview |
| 5 | `qa/cong-seminar` | `feat/f16-f19-preview` | `3deefb9`, `f67d14e` hồi quy seminar |
| 6 | `fix/assessment-preintegration` | `qa/cong-seminar` | Rà tích hợp, phân quyền, lưu sự kiện, callback F08 và bằng chứng mới |
| 7 | `feat/shared-gemini-gateway` | `fix/assessment-preintegration` | Gateway, kiểm thử lỗi, nghiệm thu provider và đối chiếu main |

`AssessmentRoutes` giữ phần điều hướng F16–F20. Host truyền callback mở PDF
đúng phiên bản và `collection::startSave` của F08. Debug dùng cấu hình mạng
của main với loopback và địa chỉ host Android Emulator. F20 dùng chung kiểu
`core.model.LearningEvent` với nhánh nhóm.

Nhánh `integration/f06-f13-verification` còn ngoài main ở `6b14428`. Khi ghép,
giữ route Assessment và route flashcard/F12–F13, giữ test F08 khoanh đúng
tài liệu từ nhánh của chủ F08, rồi chạy lại các test luồng F08, F12–F13 và F23.

[PR #2](https://github.com/NhatAnh03082005/DailyLearn/pull/2) ghi kết quả
so sánh test với base `5ebb541` và thử trên ứng viên ghép. Ở lần tự rà cuối,
F20 từ chối cấu hình khác project giữa Auth và Firestore. Gateway phân loại
lỗi bên trong SSE để giữ quota chung và áp dụng fallback trước khi có delta.
Kết quả sau merge được lưu trong `state/evidence/FINAL.md` của kit Công.

## Lưu trữ và quyết định cần duyệt

- F17 dùng ID ổn định, tăng phiên bản khi sửa và báo lỗi xung đột nếu bản đang
  sửa đã cũ. F18 lưu snapshot câu và lựa chọn, điểm được tái lập từ snapshot.
  Hai luồng dùng file atomic trong `noBackupFilesDir`, khóa theo UID/workspace,
  tách namespace seminar, và serialize thao tác trong cùng tiến trình.
- Kiến trúc đã chốt dùng Firestore cho dữ liệu nghiệp vụ và Room cho cache
  hoặc hàng đợi offline. Leader và chủ dữ liệu cần chốt quyền ghi, đường dẫn,
  schema, migration theo UID/workspace và chính sách hợp nhất xung đột.
  Phương án đề xuất là đưa câu hỏi và lượt làm sang repository Firestore
  đã duyệt, giữ Room cho cache/outbox. Giữ ID, phiên bản, snapshot và trạng
  thái ACK khi chuyển dữ liệu của phiên đã xác thực. Dữ liệu namespace
  seminar chỉ phục vụ demo.
- F20 lưu hàng đợi sự kiện trước khi thử gửi khi có sink cấu hình. Khi mở
  lại màn hình, app đọc hàng đợi cùng UID/workspace và gửi lại cùng
  `eventId`. F18 giữ ID từ lượt nộp và ACK trong bản ghi. Việt cần chốt mốc
  sự kiện, quota và đích nhận F23, cùng cơ chế loại trùng phía server.
  Công việc nền dùng WorkManager/Room thuộc đợt ghép dữ liệu.

## Cấu hình và điểm nối

| Phía | Cấu hình cần có |
| --- | --- |
| Provider backend | `GEMINI_API_KEYS` nhận danh sách khóa của dự án chưa bật billing. `AI_MODELS` có sẵn thứ tự Gemini đã kiểm tra. Khởi động qua wrapper sau khi xác nhận Free Tier. [Hướng dẫn gateway](../backend/gemini-gateway.md). |
| Firebase emulator | `FIREBASE_PROJECT_ID=demo-dailylearn`, `FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099`, `FIRESTORE_EMULATOR_HOST=127.0.0.1:8080`. Dùng `FIREBASE_STORAGE_EMULATOR_HOST=127.0.0.1:9199` nếu runbook PDF dùng Storage emulator. Đồng nhất project ID giữa app, CLI và server. |
| Firebase host tích hợp | Admin app và Firestore client cùng project, ADC hoặc thông tin xác thực do chủ host cấp. Nếu cài ADC bằng file, `GOOGLE_APPLICATION_CREDENTIALS` là **đường dẫn file riêng trên server**. App dùng cấu hình Firebase do Huy cung cấp và gửi ID token của phiên đăng nhập. |
| Android | `http://10.0.2.2:8081` chỉ cho Android Emulator trong cấu hình debug. Host tích hợp dùng HTTPS và truyền session/token, tài liệu đã chọn và callback PDF vào `AuthenticatedAssessmentScreen`. |

Chủ host ghép `handle_solve_post` vào `do_POST` và dựng service bằng
`build_firebase_solve_service`. Thịnh cung cấp hàm tìm kiếm nhận UID,
workspace, câu hỏi và tập phiên bản tài liệu được cấp quyền. Chỉ mục
SQLite seminar hiện có kiểm tra workspace dùng chung. Việt cung cấp
quota reservation atomic và F23 callback xác thực cho
`AuthenticatedLearningEventSink`. Cả hai dùng hợp đồng hiện có, giữ
nguyên payload và mã lỗi. Chủ host đặt hạn đọc request và giới hạn worker.
Nếu client hủy sau khi backend đã gọi model, quota vẫn xử lý theo chính
sách của chủ dịch vụ. [Chi tiết backend](../backend/solve-integration.md).

| Thành viên | Việc cần đóng trước khi nghiệm thu APK nhóm |
| --- | --- |
| Huy | Nối phiên Firebase và ID token vào Android, duyệt đường dẫn metadata/quyền PDF, xác minh chọn và mở đúng phiên bản nguồn. |
| Thịnh | Nối `POST /v1/solve` vào host chung, dùng chỉ mục lọc UID/workspace/version và giữ callback F08 lưu trích dẫn. |
| Việt | Cấp quota reservation atomic theo UID/workspace và sink F23 có chống ghi trùng theo `eventId`. Xác nhận mốc phát sự kiện F18/F20. |
| Leader | Duyệt Firestore/Room cho F17/F18, thứ tự ghép với F12/F13, rồi chốt ma trận P06 trên APK nhóm. |

Khóa provider và ADC nằm ở backend. Firebase ID token phục vụ từng phiên app
và backend dùng Admin SDK để xác minh, kể cả trạng thái thu hồi. Hai biến
emulator chỉ dùng trong môi trường demo. Thiết lập emulator smoke dùng Auth
thật trong emulator và Firestore metadata thật trong emulator, không cần khóa
AI. [Xác minh ID token](https://firebase.google.com/docs/auth/admin/verify-id-tokens) ·
[Auth emulator](https://firebase.google.com/docs/emulator-suite/connect_auth) ·
[Firestore emulator](https://firebase.google.com/docs/emulator-suite/connect_firestore).

## Runbook tái hiện

### Kiểm tra trên máy phát triển

Tại root repo, mở một AVD API 34 trở lên. Đặt `ANDROID_HOME` trỏ vào SDK
đã cấu hình và dùng Gradle Wrapper.

```powershell
python -m unittest backend.test_solve -v
.\gradlew.bat --no-configuration-cache :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest
.\gradlew.bat --no-configuration-cache :app:connectedDebugAndroidTest
```

Trên Android 13 trở lên, có thể chọn locale của app trước từng lượt, ví dụ
`adb shell cmd locale set-app-locales com.example.dailylearn --locales vi`.
Lặp lại với `en` và kiểm tra đúng SHA của APK. Nếu dùng adb trực tiếp,
cài APK debug và test APK tương ứng, rồi chạy
`adb shell am instrument -w -r com.example.dailylearn.test/androidx.test.runner.AndroidJUnitRunner`.
Đọc dòng `OK` và mã thoát gốc khi ghi bằng chứng.

Smoke phân quyền backend chạy trong môi trường Python tách biệt với
`firebase-admin` và `google-cloud-firestore`. Các phiên bản đã thử là
7.8.0 và 2.34.3. Cấu hình biến emulator như trên và chạy:

```powershell
npx.cmd --yes firebase-tools@15.39.0 emulators:exec --non-interactive --project demo-dailylearn --only auth,firestore "python -m backend.smoke_firebase_solve"
```

Nếu cổng mặc định đang có ứng dụng khác, dùng bản sao tạm của
`firebase.json` cùng `firestore.rules` và đổi đồng bộ các cổng trong
config và env. Lượt rà này dùng Auth 19099 và Firestore 18080.

### Demo local trên APK debug

1. Từ màn hình chính mở phần giải bài tập. Vào F17, thêm “Đạo hàm của
   x² là gì?” với chủ đề “Đạo hàm”, đáp án `x`, `2x`, `x²`, `2`
   và chọn `2x`. Lưu, sửa chủ đề, dừng tiến trình app rồi mở lại và
   kiểm tra nội dung, chủ đề đã sửa.
2. Vào F18 và dùng bài mẫu hai câu. Nếu đã có hai câu trong ngân hàng,
   chọn nút làm bài mẫu. Chọn `2x` cho câu đầu và `3x` cho câu thứ hai.
   Nộp, kiểm tra **1/2 (50%)**, mở lại lịch sử sau khi dừng app. Vào F17
   sửa câu hỏi và xem điểm của lượt đã khóa.
3. Vào F20 chữ ở chế độ có nhãn AI giả lập. Thử trống, `offline`,
   `quota`, rồi nhập “Tính đạo hàm của x^2.” và kiểm tra `2x` cùng
   liên kết mở PDF trang 2. Mở các preview và xác nhận nút tương lai bị khóa.

### Demo F20 với dịch vụ đã ghép

1. Bật emulator theo cấu hình được duyệt, đăng nhập bằng tài khoản demo
   thực và kiểm tra workspace cùng `derivatives.pdf` đã upload và index
   đúng phiên bản. Khởi động host dùng chung với khóa Gemini được phép
   và quota của tài khoản thử.
2. Chọn PDF, nhập “Tính đạo hàm của x^2.”. Kiểm tra đáp án tương đương
   `2x`, các bước và trích dẫn đúng phiên bản ở trang 2. Bỏ lựa chọn
   tài liệu, hỏi “Tính đạo hàm của 3x^3.”. Kiểm tra `9x²`, bước giải
   và mảng trích dẫn rỗng. Ghi thời điểm, SHA, build, trạng thái model
   và trích dẫn từ log đã lọc.
3. Thử phiên hết hiệu lực, tài liệu của UID khác và phiên bản cũ.
   Khi quota còn một lượt, gửi hai yêu cầu có kiểm soát và xác nhận
   đúng một yêu cầu được nhận. Thử gửi lại cùng eventId sau gián đoạn
   và xác nhận F23 chỉ ghi một lần. Đưa kết quả vào ma trận P06.

## Bằng chứng và các mục còn chờ

Mã APK đã kiểm thử ở `e3a57d062908894457f4e08f843ff864a50f5c6b`. Build
debug và test APK thành công. Có **10/10** Android unit tests, **15/15**
instrumentation tests ở `en`, **15/15** ở `vi` trên Android 14, và **14/14**
backend tests với doubles. Smoke thật với hai tài khoản Firebase emulator
đọc được hai bản metadata hiện hành trong cùng lượt kiểm tra, từ chối UID
khác, nguồn chưa lập chỉ mục và tài khoản đã vô hiệu hóa. Smoke trả
`UNAVAILABLE` khi chưa cấu hình model.

Lệnh, exit code, hai báo cáo locale và checksum APK nằm trong
`state/evidence/REVIEW-*` của kit Công. Các ca signed-in trên APK nhóm,
model thật, chỉ mục phân quyền với PDF và lượt ghi F23 cần bằng chứng mới.
Review manifest, navigation, schema dữ liệu và chính sách quota với chủ
tương ứng trước khi ghép.

### Cập nhật nghiệm thu Gemini ngày 12/12/2026

Trong 10 lượt upstream, ba model đã trả lời đúng với JSON hợp lệ.
`gemini-3.5-flash-lite` gặp lỗi tạm thời và chưa có kết quả xác minh.
Fixture HTTP F20 với Firebase emulator trả `200`, đúng `2x` và đúng
trích dẫn phiên bản 2, trang 2. Truy cập thiếu token và sai UID trả
`401` và `403` trước khi gọi model. Xem phép thử, độ trễ và token
trong [bàn giao Gemini](../backend/gemini-gateway.md).

F20 đã có bằng chứng thực tại ranh giới HTTP với fixture được cấp quyền.
APK nhóm vẫn chờ host chung, chỉ mục PDF có quyền theo UID, quota người
dùng và F23 thật. Kết quả Android ở đợt này là hồi quy trên APK debug.
