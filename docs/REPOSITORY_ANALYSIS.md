# Hiện trạng repository và cách áp dụng dần

Khảo sát trước tích hợp ở `main@a2f429e127947aa170667fffc534ad68a05f5658` (2026-12-18). Phạm vi tham chiếu trong [`docs/Proposal-DailyLearn-Tro-ly-hoc-tap.md`](Proposal-DailyLearn-Tro-ly-hoc-tap.md).
Ký hiệu đường dẫn: `…/` = `app/src/main/java/com/example/dailylearn/`.

## 1. Quy ước đang làm tốt (KEEP)

| Quy ước | Bằng chứng |
| --- | --- |
| Một module `:app`, package theo tính năng | `settings.gradle.kts`, `…/feature/*` |
| Compose → ViewModel/StateFlow → Repository (ở phần lớn luồng flashcard, quiz; ngoại lệ ở §2b) | `…/feature/flashcard/FlashcardViewModel.kt` |
| Dữ liệu chung ở `core/model`, hợp đồng ở `core/data`, UI chung ở `core/ui` | `StudyModels.kt`, `StudyPorts.kt`, `FeatureScreen.kt` |
| Khóa dữ liệu theo `userId` + `workspaceId` | `FlashcardEntities.kt`, `AssessmentStorage.kt`, `SessionScope.kt` |
| Trích dẫn gồm đủ 5 trường, trang từ 1 | `Citation`, `DocumentMetadata.canResolve` |
| 8 mã lỗi chung | `ErrorCode`, `docs/contracts.md`, `Throwable.toErrorCode()` |
| ID ổn định, gửi lại không nhân đôi | `FlashcardRepository.recordReview`, `LocalQuizRepository.submit`, `SolveEventOutbox` |
| Không nuốt `CancellationException` | `FlashcardViewModel`, `QuizViewModel.deliver` |
| Chuỗi song ngữ `values` (Anh) và `values-vi` (Việt), tiền tố theo tính năng | `res/values*/strings*.xml` |
| Version catalog, Room export schema | `gradle/libs.versions.toml`, `app/schemas/` |

## 2. Vấn đề ảnh hưởng tích hợp

Mức: **A** chặn nghiệm thu, **B** gây lỗi ghép, **C** sửa khi chạm tới.

| Mức | AS-IS | TO-BE theo proposal | Phân loại | Chủ trì |
| --- | --- | --- | --- | --- |
| A | `app/src/release/.../DailyLearnEntry.kt` chỉ hiện placeholder. `AppNavHost`, `AccountGate` ở `src/debug/.../debug/`; `navigation-compose` là `debugImplementation` | Nghiệm thu APK Release | COORDINATED | Huy |
| A | Không có Học thử. `StudySession` không phân biệt khách và tài khoản | F-TK03 | COORDINATED | Huy |
| A | `ProgressAnalytics.computeStreakDays` chia ngày theo UTC (`millis / 86_400_000`) và tính cả task, giải bài, chat | F-TC01: ngày địa phương, chỉ phiên ôn có đánh giá hoặc bài nộp có trả lời | COORDINATED | Thịnh, Việt |
| A | F13 phát sự kiện **mỗi lượt đánh giá thẻ** (`recordReview`) | Phiên hoàn tất gửi **một** sự kiện | COORDINATED | Việt, Thịnh |
| A | `firestore.rules`, `storage.rules` chỉ cho chủ sở hữu trong `users/{uid}/**` | Cộng đồng, chat, báo cáo cần dữ liệu dùng chung | COORDINATED | Huy, Nhật Anh, Thịnh |
| B | Đáp án lưu theo vị trí (`correctOption: Int`, `answers: List<Int?>` trong `Question.kt`, `QuizAttempt.kt`) | F-KT04: chấm theo mã lựa chọn | UPDATE WHEN TOUCHED (đọc được dữ liệu cũ) | Việt |
| B | `FlashcardDeck` không có `topic`; `AppNavHost` cố định một bộ `demo-derivatives` | Nhiều bộ thẻ, có chủ đề | COORDINATED (migration) | Việt |
| B | `ReviewRating.interval` cố định theo mức nhớ | F-FC02: dùng cả lịch sử thẻ | UPDATE WHEN TOUCHED | Việt |
| B | `featureId` dùng mã cũ `F09/F13/F18/F20/F21` (cả `learning_events_service.py`) | Sự kiện học mới dùng `activityType` | COORDINATED | Việt, Thịnh |
| B | `core/data/CombinedLearningEventRepository` import `feature.planner`; `DailyLearnDatabase` import `feature.flashcard.data` | `core` không phụ thuộc `feature` | File thứ nhất: UPDATE WHEN TOUCHED. Database: COORDINATED | Thịnh |
| B | Client HTTP tìm kiếm/tóm tắt/upload là `debug/SeminarSearchRepository.kt` | Cần dùng được trên Release | COORDINATED | Công, Huy |
| B | `/v1/quota`, `/v1/learning-events`, trường chat `assistantInstructions` chưa có trong `docs/contracts.md` | Hợp đồng khớp code | UPDATE WHEN TOUCHED | Công |
| B | `solve_http.py` không ánh xạ `CONFLICT` (rơi về `UNAVAILABLE`) | Giữ đủ mã chung | UPDATE WHEN TOUCHED | Công |
| C | `ProgressViewModel.recordSampleReview` ghi sự kiện mẫu từ `src/main` | Dữ liệu mẫu không tính chuỗi ngày | UPDATE WHEN TOUCHED | Thịnh |
| C | Nhiều Room DB và file JSON riêng (`AssessmentStorage`) | Đồng bộ F-TK04 | KEEP, đồng bộ qua hợp đồng | Huy |
| C | `CornerEditor.kt` hardcode màu; `colors.xml` còn màu mẫu | Dùng theme | UPDATE WHEN TOUCHED | chủ file |
| C | `gradle.properties` commit `firebaseAuth=true`, `seminarSearch=true` | Cấu hình demo không quyết định kết quả test | REVIEW REQUIRED | Huy |
| C | Kiểu lệnh test trong README không chạy được 3 module Python | Xem [QUALITY_STANDARDS](QUALITY_STANDARDS.md) | UPDATE | Công |
| C | Lịch sử commit: 25/94 theo Conventional Commits; không có `.github/`, không có CI | [GIT_WORKFLOW](GIT_WORKFLOW.md) | Áp dụng cho commit mới | cả nhóm |

## 2b. Khoảng cách so với Clean Architecture (D02)

Đã xác minh bằng đọc import và chữ ký constructor. Đây là phát hiện, **không** phải task mới; xử lý khi chạm tới (D07).

| Phát hiện | Bằng chứng |
| --- | --- |
| ViewModel nhận thẳng DAO | `KnowledgeViewModel`, `KnowledgeTreeViewModel`, `SummaryViewModel`, `StudyPlannerViewModel`, `ChatViewModel`, `AssistantProfileViewModel` |
| ViewModel import `toErrorCode` từ package Firebase | `AccountSessionViewModel`, `LibraryViewModel`, `ProfileViewModel`, `ReaderViewModel`, `ScanViewModel`, `OfflineDownloadsViewModel` |
| Entity đi tới presentation | `LibraryViewModel`, `OfflineDownloadsViewModel` import `OfflineDocumentEntity` |
| `core` phụ thuộc `feature` | 6 import: `CombinedLearningEventRepository` (1), `DailyLearnDatabase` (5) — do `tools/check_architecture.py` báo |
| Chưa có package `presentation/domain/data` thống nhất | `…/feature/*` |

`DailyLearnDatabase` khai báo entity của flashcard là vi phạm AR-7 có sẵn; tách database cần migration nên phải phối hợp.

**Chưa xác minh:** màn Compose dùng Entity cùng package (không hiện qua import); build Release sau khi chuyển code sang `src/main`; lint baseline.

## 3. Mã cũ F01–F25 và mã mới

Mã cũ và mã mới **không** tương đương theo số. Issue và PR mới chỉ dùng mã mới. Đối chiếu dưới đây là đề xuất theo nội dung.

| Mã cũ | Mã mới liên quan | Ghi chú |
| --- | --- | --- |
| F01, F03 | F-TK01, F-TK02 | Tái sử dụng |
| F02, F04, F05 | F-TL01, F-TL02 | Tái sử dụng; chủ mới là Công |
| F06, F07, F08, F21 | F-TL01, F-TL03, F-TL04 | Tái sử dụng |
| F20 | F-TL05 | Tái sử dụng |
| F11, F16 | F-TL04 (thẻ nháp), F-TL06, F-KT01 | Đang là preview |
| F12, F13, F15 | F-FC01, F-FC02 | Tái sử dụng |
| F17, F18, F19 | F-KT03, F-KT04, F-KT05 | F17 REVIEW REQUIRED |
| F09 | F-TC04 (hạ tầng nhắc) | Phần kế hoạch học nằm ngoài proposal |
| F23 | F-TC01, F-TC02 | Phải đổi quy tắc tính ngày |
| F10, F14, F22, F24, F25 | không có | Ngoài phạm vi: giữ code (D06) |

## 4. Tài liệu hiện có

| Tài liệu | Xử lý khi duyệt |
| --- | --- |
| `docs/Kien-truc-va-quy-uoc-DailyLearn.md` | Đánh dấu **historical**, được thay bằng bộ này (phân công, mã F, tên nhánh đã cũ) |
| `docs/contracts.md` | **Giữ** làm chuẩn cho HTTP `/v1/search`, `/v1/summary`, `/v1/solve`, `/v1/chat`, `/v1/documents`; sửa các dòng nhắc mã cũ khi chạm tới |
| `docs/Ke-hoach-…`, `Kich-ban-…`, `Bao-cao-…`, `Ket-qua-…`, `assessment-…` | Historical |
| `backend/gemini-gateway.md`, `backend/solve-integration.md`, `docs/Huong-dan-chay-…` | Giữ |
| [`README.md` của repo](../README.md) | Giữ làm hướng dẫn dựng app và mô tả demo hiện có. Điểm vào tiêu chuẩn nằm ở [ENGINEERING_GUIDE](ENGINEERING_GUIDE.md). |

## 5. Giới hạn khảo sát trước tích hợp

- **Chưa build hay chạy test Android** (không có Android SDK; không tải được Gradle distribution).
- Backend: 58 test qua (`test_assistant_backend` 4, `test_gemini_gateway` 39, `test_solve` 15). `test_document_versions`, `test_index_lifecycle`, `test_seminar_search`, `test_summary` không chạy được vì không tải được model từ huggingface.co.
- Đọc theo chọn lọc: các file Compose màn hình, phần lớn test, `.md` trong `docs/` ngoài hai file chính, và một phần backend chưa được đọc toàn văn.
- Không xem được cấu hình GitHub (branch protection, review của PR cũ), Firebase thật, hay nội dung các nhánh khác `main`.
