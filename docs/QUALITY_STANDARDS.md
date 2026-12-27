# Kiểm thử, Definition of Done, bảo mật và áp dụng

## 1. Test

Giữ công cụ hiện có: JUnit 4, AndroidX/Compose UI test, Espresso, work-testing, `unittest`. Không đặt tỷ lệ coverage.

| Loại | Vị trí | Khi nào |
| --- | --- | --- |
| Unit | `app/src/test`, `backend/test_*.py` | logic nghiệp vụ, mapper, validation (MUST) |
| Integration | `app/src/androidTest` | Room, migration, Firebase emulator, WorkManager |
| UI | `app/src/androidTest` | luồng nghiệm thu (SHOULD) |
| Contract | cả hai | producer tạo đúng schema; consumer đọc được `contracts/examples` (MUST khi hiện thực hợp đồng) |

- MUST test độc lập: clock giả (`LocalQuizRepository(clock=…)`), database/thư mục tạm, không mạng thật, không Gemini thật trong test thường.
- Fake đặt trong test source set hoặc `src/debug`, theo cùng interface; fixture không chứa dữ liệu cá nhân.
- Lỗi đã sửa SHOULD có regression test.

## 2. Cổng chất lượng (D11)

Chạy các mục **áp dụng được** trước khi merge:

| Cổng | Khi nào | Lệnh / cách làm |
| --- | --- | --- |
| Build | sửa Android | `./gradlew :app:assembleDebug`; thêm `:app:assembleRelease` khi sửa `src/main`, Gradle, Manifest, keep rules |
| Lint | sửa Android | `./gradlew :app:lintDebug`: đối chiếu lỗi mới với baseline |
| Unit test | luôn khi đổi logic | `./gradlew :app:testDebugUnitTest` |
| Device test | Room, migration, Firebase, WorkManager, luồng UI | `./gradlew :app:connectedDebugAndroidTest` (ghi rõ cờ `-PfirebaseAuth`, `-PseminarSearch`) |
| Kiến trúc | sửa Kotlin | `python tools/check_architecture.py` |
| Hợp đồng | sửa `contracts/` hoặc code hiện thực hợp đồng | `python contracts/validate.py` và contract test |
| Python tĩnh | sửa backend | `python -m compileall -q backend` |
| Backend test | sửa backend | xem dưới |
| Self-review, kiểm tra kết quả CI của commit cuối và xử lý vấn đề chặn | luôn | [GIT_WORKFLOW](GIT_WORKFLOW.md#checklist-self-review) |

Windows dùng `.\gradlew.bat`. Backend, từ thư mục gốc, sau khi cài `backend/requirements.txt` và `backend/gemini-requirements.txt`:

```bash
PYTHONPATH=backend python -B -m unittest \
  backend.test_assistant_backend backend.test_gemini_gateway backend.test_solve \
  backend.test_document_versions backend.test_index_lifecycle \
  backend.test_seminar_search backend.test_summary
```

PowerShell: đặt `$env:PYTHONPATH = "backend"` rồi chạy lệnh trên một dòng. `discover -s backend` hiện lỗi import tương đối ở 3 module; 4 module cuối cần tải model embedding lần đầu.

Cổng có lỗi sẵn cần bằng chứng đối chiếu với `main`. Tác giả ghi kết quả thật, liên kết issue và xác nhận PR không thêm lỗi trước khi merge.

Ở lần tích hợp tiêu chuẩn, `lintDebug` báo hai lỗi `NetworkSecurityConfig` do
thiếu `includeSubdomains` ở hai thẻ `domain` trong
[`seminar_network_security.xml`](../app/src/debug/res/xml/seminar_network_security.xml).
Tệp này trùng với `main@a2f429e`.

### CI (SHOULD)
[`quality.yml`](../.github/workflows/quality.yml) kiểm schema, kiến trúc, compile Python và ba module backend không tải model. Cổng Android và các ca dùng mô hình embedding chạy theo lệnh ở trên khi liên quan. Tác giả kiểm kết quả GitHub Actions trước khi merge. Chưa đặt required status checks cho tới khi CI được xác minh và lint baseline được xử lý.

## 3. Definition of Done

- [ ] Đúng hành vi của mã F, gồm lỗi/rỗng/ngoại tuyến liên quan.
- [ ] Code mới và phần sửa đúng tầng Clean Architecture.
- [ ] Dữ liệu còn sau khi mở lại app; hai hồ sơ không thấy dữ liệu nhau; thử lại không nhân đôi.
- [ ] Chuỗi Anh và Việt.
- [ ] Hợp đồng, schema, ví dụ khớp code.
- [ ] Chạy được trên Release, hoặc ghi rõ đang chờ Release host.
- [ ] Đã self-review, kiểm các cổng chất lượng và CI, ghi đồng thuận của các bên liên quan khi có thay đổi xuyên ranh giới.
- [ ] Đã kiểm trên `main` sau Merge Commit, giữ nhánh local và remote, rồi gửi thông báo tích hợp.

## 4. Bảo mật

| Luật (MUST) | Kiểm |
| --- | --- |
| API key chỉ ở backend (`backend/.env`); không trong APK, Git, log | diff, `git grep -nE "AIza[0-9A-Za-z_-]{20}"` |
| Biến mới ghi vào `.env.example` không kèm giá trị | review |
| Backend xác thực ID token và quyền từng tài liệu; không tin `userId` từ client; Admin SDK bỏ qua Rules | test từ chối |
| Đổi dữ liệu Firestore/Storage đi cùng Rules; mặc định từ chối; trạng thái duyệt, ngưỡng báo cáo chỉ server ghi | test hai tài khoản bằng emulator |
| Dữ liệu khách và tài khoản tách theo `userId` | test đổi hồ sơ |
| Kiểm kiểu, kích thước, số trang tệp ở client **và** nơi nhận theo giới hạn đã duyệt (thư viện hiện có: 10 MiB, 100 trang) | test biên |
| HTTP thường chỉ ở cấu hình debug cho `127.0.0.1`/`10.0.2.2` | `seminar_network_security.xml` |
| Server seminar dùng `demo-student` không xác thực: chỉ chạy loopback | cấu hình chạy |
| Không log token, nội dung riêng | review |

Rules `users/{uid}/**` hiện cho chủ sở hữu ghi mọi thứ: MUST NOT đặt hạn mức, quyền duyệt hay dữ liệu do server sở hữu ở đó.

## 5. Dependency

- Thành viên MAY tự chọn thư viện dùng nội bộ tính năng. Ghi lý do, phiên bản, phạm vi và các ca đã chạy trong PR. Khai báo mục thư viện trong version catalog hoặc requirements hiện có.
- MUST phối hợp trước với người chịu ảnh hưởng khi thay đổi dependency dùng chung, BOM, plugin, SDK, cấu hình build hoặc hành vi của tính năng khác. Việc thêm khai báo thư viện cục bộ theo mẫu hiện có thuộc quyền của chủ tính năng.
- MUST kiểm tra khả năng tái sử dụng thư viện đã có. Với dependency Android, kiểm tra Debug và Release.
- RxJava hiện có cho luồng tra cứu; chuyển sang `Flow` ở ranh giới repository, không để Rx trong hợp đồng.

## 6. Áp dụng dần cho code cũ

- **KEEP**, **UPDATE WHEN TOUCHED**, **COORDINATED CHANGE**, **REVIEW REQUIRED**: xem bảng trong [REPOSITORY_ANALYSIS](REPOSITORY_ANALYSIS.md).
- [ ] Nhóm duyệt các quyết định và đổi trạng thái tài liệu cũ.
- [ ] Tác giả self-review PR tiêu chuẩn và ghi kết quả CI. Các quyết định và hợp đồng còn mở tiếp tục theo quy trình đồng thuận.
- [ ] Bật bảo vệ `main`.
- [ ] Code mới và đoạn được sửa theo chuẩn và Clean Architecture; không format, đổi tên hay di chuyển hàng loạt (D07).
- [ ] Code ngoài phạm vi được giữ đến khi nhóm xác nhận bỏ (D06).
- [ ] Thay đổi phá vỡ: chủ và consumer đồng ý trước.
