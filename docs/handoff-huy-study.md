# Bàn giao cho Huy · Phiên, điều hướng và cấu hình Trợ lý

**C1 · F-TL01–05 và MH-TL01–05.** Backend và adapter Android đã có. **WAITING_FOR_MEMBER_IMPLEMENTATION** cho composition root và điều hướng Release, cấu hình HTTPS và xác minh đăng nhập Firebase của APK Release. Không đưa khóa Groq/Gemini vào Gradle hay APK.

- Đưa `StudySession(userId, displayName, workspaceId, workspaceName)` của tài khoản đang hoạt động vào các factory. Phiên lấy từ [AccountSessionViewModel](../app/src/main/java/com/example/dailylearn/feature/account/session/AccountSessionViewModel.kt). Dùng [AuthRepository.idToken](../app/src/main/java/com/example/dailylearn/feature/account/auth/AuthModels.kt) để cấp Firebase ID token, và hủy tác vụ khi UID hoặc workspace đổi. Backend suy UID từ token và kiểm quyền Firestore/Storage trước khi trả nội dung.
- Nối Reader, bộ điều hướng chính và [factory DocumentAnswer](https://github.com/NhatAnh03082005/DailyLearn/blob/cb91dd2db8632ff848f4b3d84d16c1ce6227503d/app/src/main/java/com/example/dailylearn/di/DocumentAnswerModule.kt). Chữ ký nội bộ là `provideDocumentAnswer(baseUrl: String, workspace: String, document: String, version: Int, language: String, emulator: Boolean, token: suspend () -> String?, checkScope: () -> Unit): DocumentAnswerRepository`. [DocumentAnswerRoutes.kt](https://github.com/NhatAnh03082005/DailyLearn/blob/cb91dd2db8632ff848f4b3d84d16c1ce6227503d/app/src/debug/java/com/example/dailylearn/debug/DocumentAnswerRoutes.kt) là mẫu wiring chạy ở Debug. Với Release, truyền HTTPS và `emulator = false`. Dùng tọa độ `(documentId, documentVersion, pageNumber)` từ Citation để mở đúng trang, trang bắt đầu từ 1.
- F20 dùng [HttpSolveRepository](../app/src/main/java/com/example/dailylearn/feature/assessment/HttpSolveRepository.kt) và các route `POST /v1/solve/hint`, `POST /v1/solve`. HTTPS phải trỏ đến host triển khai thật. Mã lỗi theo [hướng dẫn F20](../backend/solve-integration.md). Dùng lại Firebase Auth/Firestore/Storage của cùng project và workspace đang mở.
- [PR #20](https://github.com/NhatAnh03082005/DailyLearn/pull/20) thêm CameraX 1.7.0, quyền CAMERA hỏi khi người dùng chọn chụp và hardware camera tùy chọn. Giữ manifest và Version Catalog khi ghép. Lưu bản chụp qua WorkManager và metadata DocumentMetadata hiện có, giữ trạng thái upload và version tách biệt.

## Ví dụ tích hợp

```kotlin
val answers = provideDocumentAnswer(
    httpsBaseUrl, session.workspaceId, documentId, version, "vi",
    emulator = false, token = { authRepository.idToken() }, checkScope = ::checkActiveSession,
)
```

`checkActiveSession` ở composition root so sánh UID và workspace hiện hành với session lúc mở màn. Mẫu API SSE dùng `POST /v1/documents/answer`, body `{"workspaceId":"math","documentVersions":{"lesson":1},"kind":"qa","question":"Đạo hàm của x^2?","language":"vi","allowProviderProcessing":true}`. Kết quả `delta` chứa text, `done` có citations/coverage/page lists, `error` có `code`. HTTP 401, 403 và 404 trả trước SSE khi có vấn đề xác thực, quyền hoặc nguồn. Xem [hướng dẫn chạy](study-provider-routing.md).

Nghiệm thu Debug qua Firebase Emulator và Groq 20B SSE trên Pixel 8 API 34 đạt câu hỏi thật với trích dẫn trang 2. CameraX chụp JPEG đạt. Lệnh backend `python -m backend.smoke_study_rag --port 8085 --confirm-free-project`. Lệnh thiết bị `adb shell am instrument -w -e documentAnswerAcceptance true -e class com.example.dailylearn.feature.account.reader.data.DocumentAnswerAcceptanceTest com.example.dailylearn.test/androidx.test.runner.AndroidJUnitRunner`. Build Release unsigned đạt, luồng Release cần chạy lại bằng bản ký và có điều hướng thực. Tham chiếu [PR #19](https://github.com/NhatAnh03082005/DailyLearn/pull/19), [PR #20](https://github.com/NhatAnh03082005/DailyLearn/pull/20) và [PR #18](https://github.com/NhatAnh03082005/DailyLearn/pull/18).

> Huy nối DI và các route Trợ lý vào Release, truyền session hiện tại và URL HTTPS của backend. Reader QA và CameraX đã chạy trên Debug. [PR #19](https://github.com/NhatAnh03082005/DailyLearn/pull/19) ghi factory Reader và test SSE, [PR #20](https://github.com/NhatAnh03082005/DailyLearn/pull/20) ghi cấu hình quyền camera. Sau khi nối Release, mình cần chạy lại đăng nhập, mở trích dẫn đúng trang và chuyển tài khoản.
