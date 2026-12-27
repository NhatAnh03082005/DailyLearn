# Kiến trúc và quy ước phát triển DailyLearn

> Bản lịch sử giai đoạn seminar. Kiến trúc hiện tại theo [PROJECT_STRUCTURE.md](PROJECT_STRUCTURE.md), quy trình theo [ENGINEERING_GUIDE.md](ENGINEERING_GUIDE.md) và phân công theo [proposal hiện tại](Proposal-DailyLearn-Tro-ly-hoc-tap.md). Nội dung dưới đây lưu bối cảnh và các liên kết tham khảo của giai đoạn trước.

Tài liệu này áp dụng cho cả 5 thành viên và mọi nhánh tính năng. DailyLearn là **ứng dụng Android viết bằng Kotlin**, phát triển bằng Android Studio trên Windows. Đầu ra của dự án là APK chạy trên máy ảo hoặc thiết bị Android. Ngày chốt demo, phạm vi seminar và phân công theo từng mốc nằm trong [kế hoạch dự án](Ke-hoach-DailyLearn-Seminar-10-ngay.md).

## 1. Kiến trúc đã chốt

Dùng **một module Android `:app`**, chia package theo nhóm tính năng. UI dùng Jetpack Compose, Material 3 và Navigation Compose. Mỗi màn hình có nghiệp vụ giữ trạng thái qua ViewModel/StateFlow. Repository là điểm vào dữ liệu chung cho cả bản mẫu và bản tích hợp. [Khuyến nghị kiến trúc Android](https://developer.android.com/topic/architecture/recommendations)

```text
Thao tác người dùng → Compose → ViewModel → Repository → Nguồn dữ liệu
Trạng thái hiển thị ← StateFlow ← ViewModel ← Repository ← Nguồn dữ liệu
```

| Thành phần | Trách nhiệm |
| --- | --- |
| **Compose** | Vẽ từ trạng thái và gửi thao tác như `onSearch`, `onSubmitAnswer`. Giữ trạng thái trình bày ngắn hạn như tab đang chọn hoặc trạng thái mở hộp thoại. |
| **ViewModel** | Điều phối nghiệp vụ màn hình, giữ trạng thái bất biến, công bố `StateFlow` chỉ đọc và dùng `viewModelScope`. Compose đọc trạng thái bằng `collectAsStateWithLifecycle()`. |
| **Nghiệp vụ** | Đặt logic thuần Kotlin cần kiểm thử hoặc tái sử dụng cạnh tính năng, ví dụ tính lịch ôn, chấm bài và chuẩn hóa dữ liệu. Bổ sung use case khi có logic cần chia sẻ hoặc phối hợp nhiều repository. |
| **Repository** | Cung cấp hàm `suspend` cho tác vụ một lần và `Flow` cho dữ liệu quan sát. Repository quyết định đọc cache, gọi dịch vụ, ánh xạ lỗi và đồng bộ. Firebase, Room, HTTP và truy cập tệp nằm sau lớp này. |
| **Điểm lắp ghép** | Tạo repository và truyền qua constructor của ViewModel hoặc lớp nghiệp vụ từ điểm khởi tạo app. Navigation truyền ID cần dùng, ví dụ `documentId` và `documentVersion`. Màn hình đích đọc nội dung qua repository. |

Giữ `core/model` cho dữ liệu chia sẻ, `core/data` cho hợp đồng như `KnowledgeRepository` và `AiGateway`, `core/ui` cho thành phần UI dùng lại. Các phần giao tiếp qua ID, kiểu dữ liệu và interface chung. Đặt lớp nội bộ trong package tính năng của mình. Khi nhóm tích hợp cần định tuyến chung cho bản thật, đưa phần điều hướng dùng chung vào `src/main` và giữ cách cấp dữ liệu riêng theo biến thể.

| Thành viên | Mã chức năng | Package phụ trách |
| --- | --- | --- |
| Phạm Bảo Huy | F01–F05 | `feature/account` |
| Nguyễn Hưng Thịnh | F06–F10 | `feature/knowledge` |
| Lê Hoàng Nhật Anh | F11–F15 | `feature/flashcard` |
| Lê Thành Công | F16–F20 | `feature/assessment` |
| Trần Lê Đức Việt | F21–F25 | `feature/assistant` |

Đường dẫn gốc của các package trên là `app/src/main/java/com/example/dailylearn/`. Tách thư mục `ui`, `domain` hoặc `data` bên trong tính năng khi có đủ mã cần nhóm lại. Chủ tính năng quản lý luồng từ giao diện đến nghiệm thu. Những thay đổi ở Gradle, manifest, Navigation, schema Room, hợp đồng trong `core` và Firebase Rules cần được leader rà trước khi ghép.

## 2. Dữ liệu, backend và ranh giới tích hợp

| Thành phần | Vai trò trong bản tích hợp |
| --- | --- |
| **Firebase Auth** | Quản lý phiên đăng nhập. Dùng UID đã xác thực cho các thao tác thuộc người dùng. Backend kiểm tra Firebase ID token và quyền đối với workspace/tài liệu trước khi đọc, ghi hoặc truy xuất. [Xác minh Firebase ID token](https://firebase.google.com/docs/auth/admin/verify-id-tokens) |
| **Cloud Firestore** | Dữ liệu nghiệp vụ phía máy chủ như không gian, metadata tài liệu, học liệu, lượt học và lịch sử. Các đường dẫn, trường dữ liệu và trách nhiệm ghi theo [hợp đồng tích hợp](contracts.md). |
| **Cloud Storage** | Lưu PDF, ảnh và tệp nguồn. Tải PDF bằng trình chọn tệp Android, xử lý qua `Uri` và luồng dữ liệu. Với upload trì hoãn, giữ quyền đọc URI khi nguồn hỗ trợ hoặc sao chép vào bộ nhớ riêng của app trước khi lên lịch. |
| **Room** | Lưu dữ liệu cục bộ cần dùng lại hoặc dùng ngoại tuyến như tiến độ ôn, vị trí đọc và hàng đợi đồng bộ. Repository đọc Room cho màn hình hỗ trợ ngoại tuyến. Giới hạn dữ liệu theo tài khoản và workspace. Thay đổi schema có migration để giữ dữ liệu cũ. |
| **Backend Python dùng chung** | Tái sử dụng phần trích xuất PDF, embedding và truy xuất của F06/F08 đang phát triển trên nhánh tính năng. Backend đặt trong `backend/`. Tách lớp HTTP khỏi truy xuất, gọi mô hình và lưu trữ. Công phụ trách tích hợp gọi mô hình dùng chung. Chủ từng tính năng phụ trách prompt, kết quả và kiểm thử nghiệp vụ của luồng mình. |

- **Luồng tài liệu và AI.** F04 tải tệp và ghi metadata. F06 lập chỉ mục PDF theo tài liệu và phiên bản. F08 truy xuất trong phạm vi được phép. F07/F11/F16/F20/F21 đưa ngữ cảnh qua backend AI. Citation giữ đủ `documentId`, `documentVersion`, `pageNumber`, `chunkId` và `excerpt`. Trang tính từ 1 theo hợp đồng. Các API `/v1/search`, `/v1/solve`, `/v1/chat` và mã lỗi dùng định dạng trong [hợp đồng tích hợp](contracts.md).
- **Phân quyền và trạng thái máy chủ.** Firebase Rules kiểm tra chủ sở hữu khi Android truy cập trực tiếp. Backend tự kiểm tra quyền vì SDK máy chủ có thể bỏ qua Firestore Rules. Hạn mức, quyền lợi và trạng thái thu hồi phiên do backend quản lý. Khi thêm dữ liệu do server sở hữu, cập nhật Rules để chặn ghi từ app. Khóa mô hình và thông tin xác thực server đặt trong môi trường backend. Tách cấu hình emulator khỏi môi trường thật, dùng HTTPS cho backend tích hợp và giới hạn HTTP nội bộ ở cấu hình debug cần dùng. [Tài liệu Firestore Security Rules](https://firebase.google.com/docs/firestore/security/get-started)
- **Đồng bộ và thử lại.** Dùng ID ổn định theo từng bản ghi. Giữ `eventId` khi gửi lại sự kiện F09/F13/F18/F20 để F23 loại trùng. Gắn tác vụ đang chờ với tài khoản và workspace. Kiểm tra lại phiên và quyền trước khi gửi, kể cả sau khi đổi tài khoản hoặc kết nối lại.
- **Phân biệt dữ liệu demo.** Fixture trong `src/debug` và `fixtures/seminar` dùng để phát triển độc lập. Backend seminar cục bộ trên nhánh F06/F08 dùng dữ liệu mẫu và SQLite. Khi đưa lên môi trường cho người dùng thật, kết nối Firebase Auth, kiểm tra quyền theo UID và dùng kho dữ liệu tích hợp. Bản `release` trên `main` hiện đang ở mức khung khởi động.

## 3. Đa luồng, trạng thái và giao diện

- **Coroutines/StateFlow là luồng chính trên Android.** Chạy I/O chặn ở lớp dữ liệu trên dispatcher phù hợp, xử lý CPU nặng ngoài main thread và giữ hủy tác vụ khi rời màn hình. Dùng RxJava/RxKotlin trong luồng tra cứu F08 theo đề xuất dự án. Chuyển sang `Flow` tại biên repository để ViewModel và Compose dùng chung một cách quan sát dữ liệu.
- **WorkManager cho tác vụ cần tiếp tục sau khi đóng app.** Dùng cho upload, đồng bộ, xuất gói học liệu hoặc nhắc ôn theo nghiệp vụ. Thiết lập điều kiện mạng và khóa công việc theo ID để thử lại được. Việc tìm kiếm tức thời và phản hồi chat gắn với vòng đời màn hình. Xử lý ảnh nhiều trang F05 trên luồng nền có quản lý, đóng tài nguyên khi hoàn thành hoặc hủy. [Hướng dẫn tác vụ nền Android](https://developer.android.com/develop/background-work/background-tasks/persistent)
- **Trạng thái đầy đủ cho chức năng nghiệm thu.** Thể hiện đang tải, trống, có dữ liệu, ngoại tuyến và lỗi khi phù hợp. Kiểm tra đầu vào và cung cấp cách thử lại, hoàn tác hoặc khôi phục theo nghiệp vụ. Màn hình nâng cao ở seminar có nhãn **“Xem trước · Đang phát triển”**. Bằng chứng dùng dữ liệu mẫu cần ghi rõ trạng thái.
- **Chuỗi và quyền Android.** Đặt nhãn, lỗi, mô tả hỗ trợ truy cập trong `res/values/strings.xml` và `res/values-vi/strings.xml`. Kiểm thử luồng bị từ chối quyền khi dùng camera, mic hoặc thông báo. Giữ phần camera/OCR, giọng nói và truy cập tệp ở lớp tích hợp Android của tính năng tương ứng.

## 4. Đặt tên và viết code

Dùng tiếng Anh cho tên trong mã nguồn. Tên biến mô tả dữ liệu, tên hàm mô tả hành động. Dùng Kotlin official style, thụt 4 dấu cách và lưu tệp văn bản UTF-8. Định dạng phạm vi đang sửa để PR dễ review. [Quy ước Kotlin](https://kotlinlang.org/docs/coding-conventions.html)

| Loại | Quy tắc | Ví dụ |
| --- | --- | --- |
| Biến, tham số, property | `lowerCamelCase`, danh từ rõ nghĩa. Mặc định dùng `val`, dùng `var` khi cần cập nhật. | `documentId`, `selectedCard`, `nextReviewAtMillis` |
| Boolean | Dùng tên đọc được như một mệnh đề. | `isLoading`, `hasUnsavedChanges`, `canSubmit` |
| Danh sách hoặc ánh xạ | Danh từ số nhiều hoặc ghi rõ khóa ánh xạ. | `reviewCards`, `documentsById` |
| Hàm và thao tác UI | `lowerCamelCase`, bắt đầu bằng động từ. Callback hành động dùng `on…`. | `uploadDocument()`, `observeReviewCards()`, `onRatingSelected` |
| Lớp, interface, tệp Kotlin | `PascalCase`. Đặt tên theo vai trò. Tệp có một kiểu chính lấy tên kiểu đó. | `FlashcardViewModel.kt`, `ReviewRepository`, `ReviewProgressEntity`, `DocumentDto` |
| Compose | Hàm composable dựng UI dùng `PascalCase`, tên theo màn hình hoặc thành phần. | `FlashcardScreen`, `CitationLink` |
| Hằng và enum | Hằng `const val` dùng `UPPER_SNAKE_CASE`. Giữ nguyên giá trị enum đã công bố trong hợp đồng. | `MAX_PDF_SIZE_BYTES`, `QUOTA_EXCEEDED` |
| Package và resource Android | Package viết thường. Chuỗi dùng `lower_snake_case` và tiền tố theo tính năng cho khóa mới. | `feature.flashcard`, `flashcard_next_review` |
| ID, JSON và thời gian | Giữ trường tích hợp theo hợp đồng. Ghi rõ đơn vị với số đo hoặc timestamp dạng số. | `userId`, `workspaceId`, `documentVersion`, `fileSizeBytes`, `nextReviewAtMillis` |
| Ranh giới mô hình | Dùng `Dto` cho mạng, `Entity` cho Room và `UiState` cho trạng thái màn hình khi tách kiểu hữu ích. | `CitationDto` → `Citation`, `ReviewProgressEntity` → `ReviewProgress` |

Dùng `null` cho giá trị chưa có theo nghiệp vụ, ví dụ `conversationId` khi bắt đầu chat. Truyền ID đúng trường và giữ tên như `userId` thay cho `uid` bên ngoài lớp ánh xạ Firebase. Trong backend Python, tên biến và hàm nội bộ dùng `snake_case`. JSON gửi cho Android giữ tên trường theo hợp đồng.

## 5. Làm việc trên Windows và chuẩn bàn giao

- Mở thư mục repo bằng Android Studio. Dùng Gradle Wrapper và giữ phiên bản SDK, Gradle, AGP, JDK theo cấu hình đã commit. `minSdk` hiện là 24. Tránh đường dẫn tuyệt đối vào mã nguồn. `local.properties`, `.env` và thông tin xác thực là cấu hình của từng máy. [Hướng dẫn build](../README.md#build-và-chạy)
- Trên Android Emulator, dùng `10.0.2.2` để truy cập dịch vụ chạy trên máy Windows. Dùng cấu hình endpoint dành cho thiết bị thật khi chạy qua USB hoặc mạng nội bộ. Firebase Emulator Suite dùng project `demo-dailylearn`. [Mạng Android Emulator](https://developer.android.com/studio/run/emulator-networking-address)
- Lấy `main` mới bằng `git pull --ff-only origin main` khi đang ở `main`. Dùng nhánh `feat/fXX-ten-ngan` cho việc mới. Nhánh đang dùng theo bảng trong README. Tạo PR vào `main`, ghi mã F, đầu ra, cách thử và bằng chứng trên APK. Khi thay đổi hợp đồng, cập nhật tài liệu, fixture và phần triển khai trong cùng đợt tích hợp.
- Chạy build và unit test trước khi gửi PR. Nếu thay đổi màn hình, Navigation hoặc quyền thiết bị, chạy thêm kiểm thử Android và kiểm tra ca liên quan trên máy ảo hoặc máy thật. Với dữ liệu, thử đọc lại sau khi đóng app, mất mạng rồi kết nối lại, và tách biệt hai tài khoản khi thay đổi phạm vi truy cập.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
.\gradlew.bat :app:connectedDebugAndroidTest
```

Mỗi PR cần cho người review biết màn hình cần mở, dữ liệu đầu vào, kết quả mong đợi và phần đã nối dịch vụ thật. Với seminar, leader nghiệm thu các luồng cơ bản trên bản tích hợp theo kế hoạch. Mỗi phần xem trước được ghi rõ trên APK và slide.
