# Luyện tập · Trần Lê Đức Việt

Phạm vi theo [proposal §2.3 và §3](Proposal-DailyLearn-Tro-ly-hoc-tap.md), trên nền `origin/main@5b0f1ab`. Nhánh `feat/practice-sessions`. Đây là bản bàn giao kỹ thuật để nhóm đối chiếu trước PR. Các lựa chọn dưới đây chưa thay đổi trạng thái [D09 và các mục P](DECISIONS.md).

## Nhận xét dự án

| Quan sát | Tác động và hướng xử lý |
| --- | --- |
| Android đã có SessionScope tách ViewModel, kho dữ liệu theo UID và workspace, UI dùng chung, Room xuất schema. | Dùng lại cho Luyện tập. Phải thử cùng UID ở hai workspace, rồi hai UID trùng workspace để phát hiện truy vấn thiếu khóa. |
| Backend dùng JSON Schema, C2a có kiểm tra mã câu và nguồn. C2b và C3 có port nhận nháp. | Có thể kiểm adapter bằng fixture khi chưa có Gemini. Khi thử thật vẫn cần xác nhận token, quyền PDF và phản hồi 429, 503. |
| Luồng seminar dùng một bộ cố định, chấm theo vị trí, ghi từng thẻ. Nhánh cũ 619b16e đã có mã lựa chọn nhưng gom cả câu trống vào danh sách sai. | Tách luồng mới, giữ dữ liệu cũ. Chỉ đưa câu đã trả lời sai của đề thi thử vào sổ. |
| Host Release trên main chỉ hiện placeholder. Luồng đăng nhập, chọn PDF và giải bài nằm ở Debug. | Release của nhánh này mở Học thử Luyện tập cục bộ. Huy cần tích hợp với host đầy đủ trước nghiệm thu APK chung. |
| C3 dùng màn soạn nháp riêng của tài khoản. C4 cần ghép với kho chia sẻ. C5 đã dùng recorder của Hành trình. | Không ghi trực tiếp dữ liệu chia sẻ hoặc tự công bố nháp. Ghép qua hợp đồng và kiểm hai tài khoản. |
| CI quality chạy kiểm kiến trúc, schema và một phần backend, chưa chạy Gradle hoặc bộ test quiz Python. | Chạy Android riêng trước PR. Đề xuất bổ sung backend.test_quiz vào CI và kiểm thử đường đi Luyện tập trên máy ảo. |

## Quy tắc và nghiệm thu

| ID | Thao tác | Kết quả cần thấy |
| --- | --- | --- |
| F-FC01 · LT01 | Tạo bộ có tên, chủ đề. Thêm, sửa, xóa thẻ, xuất PDF. Gửi lại cùng lô nháp rồi duyệt một thẻ hai lần. | Chỉ có một thẻ được thêm. Giữ nguồn sau khi sửa. Thẻ chưa duyệt còn ở hộp nháp. Bản chụp công khai chỉ gồm tên, chủ đề, hai mặt thẻ. |
| F-FC02 · LT02 | Ôn nhanh một bộ. Chọn Quên, thoát, mở lại. So hai thẻ có lịch sử khác nhau cùng chọn Nhớ. | Tối đa 5 thẻ khác nhau, đến hạn sớm nhất trước rồi thẻ mới. Thẻ quên quay lại cuối hàng một lần. Lưu sau từng đánh giá. Chỉ ghi hoàn tất khi hết hàng. |
| F-KT06 · LT01, 02, 04, 05 | Tắt mạng, lật đủ 10 thẻ đầu theo thứ tự. Làm quiz, chọn sai một câu và bỏ trống 9 câu. Sau đó sửa hoặc xóa thẻ nguồn. | 10 câu, mỗi câu 4 phương án phân biệt sau chuẩn hóa khoảng trắng và hoa thường. 0 đúng, 1 sai, 9 trống. Điểm và nội dung cũ giữ nguyên, mở nguồn thấy thẻ mới nhất hoặc thông báo đã xóa. Không thêm vào sổ. |
| F-KT01 · LT03 | Đăng nhập Debug, dùng PDF đã lập chỉ mục hoặc nhập chủ đề, chọn 1–10 câu và ngôn ngữ. Thử lỗi mạng, thử lại, duyệt và lưu. | Lỗi giữ cấu hình, được chọn đề mẫu. Kiểm đáp án theo ID và nguồn đúng tài liệu, phiên bản, trang. Có nhãn AI. Chỉ lưu sau xác nhận. |
| F-KT03 · LT04 | Chọn đề, đặt thời lượng, chọn đáp án và đánh dấu. Đưa app vào nền rồi mở lại từ Lượt làm. | Lưu vị trí, cờ và lựa chọn. Thời gian chỉ chạy ở tiền cảnh. Hết giờ tự nộp. |
| F-KT04 · LT05 | Đảo vị trí phương án, nộp lặp, xóa đề đã lưu rồi mở lại kết quả. | Chấm bằng mã, đúng + sai + trống bằng tổng số câu. Điểm phần trăm lấy phần nguyên của 100 × đúng / tổng. Một kết quả cho một mã lượt. |
| F-KT05 · LT06 | Trong Lượt làm mở Sổ câu sai. Làm lại một câu, tạo thẻ, soạn câu hỏi. | Mỗi lần sai thuộc lượt gốc. Làm lại tạo lượt mới. Người học sửa nháp trước khi lưu. Khách không gửi C3. |

Quy ước triển khai cục bộ để kiểm thử. Mức Quên hẹn 10 phút và đặt lại chuỗi nhớ. Ba mức còn lại dùng mốc 1, 3 và 7 ngày nhân với 1 cộng số lần nhớ liên tiếp, tối đa 10 lần mốc. Đây là quy tắc đơn giản có thể chỉnh sau khi nhóm thử. Phiên 10 thẻ chỉ lật không tính ngày học. Bài đã bắt đầu được lưu trong Room. Khi ứng dụng bị dừng đột ngột giữa hai lần lưu đồng hồ, thời gian có thể lệch khoảng 5 giây.

## Bàn giao và giới hạn

- **Huy** — ghép `di/PracticeHost.kt` theo phiên. Nhánh chuyển Navigation Compose có sẵn từ debugImplementation sang implementation để Release chạy được. Không đổi phiên bản hay thêm thư viện. Xác nhận D09 cho cấu hình và host, P02 cho khách, P08 cho route. Debug giữ lối vào flashcard seminar ở Trang chủ, luồng mới ở Luyện tập. Ba database Room v1 mới trong noBackupFilesDir, giữ nguyên dữ liệu cũ. Chưa chuyển dữ liệu seminar khi P06 còn mở.
- **Công** — Debug dùng `documentBackendUrl()` cho C2a, C2b đi từ PDF và lời giải đến `FlashcardDraftInbox`. Đối chiếu [hướng dẫn API](handoff-viet-study.md). Cần thử backend thật và lỗi hạn mức cùng tài khoản có PDF.
- **Nhật Anh** — C3 dùng mã do CommunityDraftInbox trả về để mở màn soạn riêng cùng phiên. Đăng công khai còn chờ publisher. C4 ở `feature/flashcard/domain/DeckStore.kt` có read và import. Gọi lại cùng nguồn và importId khi bản sao còn tồn tại trả lại mã cũ. Xóa rồi nhập lại tạo bản mới, chờ xác nhận P07. Không chia sẻ trích dẫn, lịch ôn hay mã thẻ cá nhân.
- **Thịnh** — C5 dùng StudyJourneyModule.recorder ở phiên Debug và khách Release. Lưu ngày theo múi giờ lúc hoàn tất. Khi recorder trả RECORDED hoặc DUPLICATE, đánh dấu đã gửi. Thử lại sau 5 giây khi lỗi SQLite, dừng khi thay hồ sơ. Luồng nhập từ chat đã ghép trong PR #40. Quy ước mã importId và eventId vẫn chờ chốt P07.

Chỉ merge qua PR sau khi ghi nhận đồng thuận của thành viên liên quan hoặc quyết định có phạm vi cụ thể của leader. Chưa gửi thông báo ra ngoài.

## Nghiệm thu sau khi ghép main

- F-FC02 · Đánh giá một thẻ, sửa câu hỏi rồi kiểm tra chuỗi nhớ, ngày hẹn và nguồn vẫn giữ nguyên.
- F-KT01 · Với HTTP 429 hoặc 503 có Retry-After, nút tạo đề tạm khóa theo số giây hoặc ngày HTTP. Thử lại cùng cấu hình trong màn hiện tại sử dụng lại requestId. Kiểm thử API thật còn chờ backend.
- F-KT05 · Đăng nhập, sửa câu hỏi từ sổ sai rồi lưu. Kiểm tra màn soạn mở đúng nội dung và tài khoản khác không đọc được.
- F-KT06 · Lật 10 thẻ chưa ghi ngày. Nộp quiz có câu trả lời ghi một hoạt động vào Hành trình. Mở lại ứng dụng và kiểm tra không tạo bản ghi thứ hai.
- F-TC01 / F-TC02 (C5) · Đối chiếu đủ 6 ca ghép với [handoff F-TC01](handoff-viet-study-completion.md) và ca 1 của [handoff F-TC02](handoff-study-calendar.md): phiên ôn (`FLASHCARD_REVIEW`) + quiz khác workspace tạo 2 hoạt động / 1 ngày trên `StudyJourney`, gửi lại cùng `eventId` trả `DUPLICATE`, mốc `00:30` Việt Nam / qua năm giữ nguyên ngày sau khi đổi múi giờ và hợp lệ qua `StudyEventValidator`, đổi hồ sơ (`FORBIDDEN`) giữ hàng đợi chờ không rò sang hồ sơ mới, và lỗi `SQLiteException` trước/sau khi ghi retry cùng `eventId` không mất hoặc nhân đôi hoạt động.

## Kết quả kiểm tra mã tại 1e7bbfa sau khi ghép main

| Kiểm tra | Kết quả |
| --- | --- |
| `git diff --check origin/main`, `python tools/check_architecture.py`, `python contracts/validate.py` | Sạch diff, 196 tệp được checker kiểm (0 vi phạm), 16 schema đạt |
| `python -m compileall -q backend`, `python -B -m unittest backend.test_quiz backend.test_assistant_backend backend.test_gemini_gateway backend.test_solve backend.test_study_provider backend.test_routed_solve_gateway` với `PYTHONPATH=backend` | Biên dịch sạch, 68/68 ca đạt (6.232s; chạy tại `1e8446d`, phần backend không đổi ở `1e7bbfa`) |
| `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest` | Build đạt, 63/63 unit test đạt (gồm `RetryAfterTest` và 3 ca `PracticeCompletionTest` kiểm `00:30` VN, đóng băng múi giờ và `StudyEventValidator`) |
| `.\gradlew.bat :app:lintDebug :app:assembleRelease` | Release chưa ký build đạt. Lint Debug 0 lỗi, 44 cảnh báo, 4 gợi ý |
| `adb -s emulator-5554 shell am instrument -w -e class … com.example.dailylearn.test/androidx.test.runner.AndroidJUnitRunner` | Máy ảo API 37, Debug mặc định, 17/17 ca đạt (17.543s) trong `LocalDeckStoreTest` (3), `ExamLibraryTest` (4), `AttemptDatabaseTest` (1), `PracticeJourneyTest` (2), `PracticeCompletionIntegrationTest` (3), `StudyJourneyDatabaseTest` (3) và `StudyCalendarIntegrationTest` (1) |

Trên máy Windows này, Gradle tự chọn JRE của VS Code thiếu jlink. Dùng JDK 25.0.2 cài sẵn và đặt JAVA_HOME cho tiến trình chạy. Lần chạy đầu trong khi sửa mã gặp lỗi biên dịch test C5 và lỗi nội bộ lint. Bản ổn định chạy lại đạt với các cờ sau, dùng 1 worker khi chạy lint và Release.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-25.0.2'
.\gradlew.bat "-Porg.gradle.java.installations.auto-detect=false" "-Porg.gradle.java.installations.paths=$env:JAVA_HOME" --no-configuration-cache --max-workers=1 "-Dorg.gradle.jvmargs=-Xmx3300m -XX:ActiveProcessorCount=4 -Dfile.encoding=UTF-8 -Djava.awt.headless=true" "-Pkotlin.compiler.execution.strategy=in-process" :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug :app:assembleRelease
```

Chưa chạy toàn bộ connectedDebugAndroidTest, CI trên PR, Firebase/Gemini thật, kho cộng đồng hai tài khoản hoặc Release ký trên điện thoại. Chưa có số liệu lint đối chiếu riêng từ bản main cùng môi trường.


## Nghiệm thu tiếp F-CD07 và F-CD08

Nhánh `fix/chat-deck-practice` xuất phát từ `origin/main@3bc4726`, đã bao gồm PR #33, #39 và #40. [Bàn giao chat chữ](handoff-group-chat-text.md) mô tả phiên đăng nhập, tin chưa đọc và hàng đợi gửi. [Bàn giao tệp và bộ thẻ](handoff-chat-attachments.md) mô tả đường gửi bản chụp bộ thẻ và nhận vào Luyện tập. Chat mở từ Debug có Firebase Auth. Release hiện mở Học thử Luyện tập.

- C4/C5 · Bản sao thuộc UID và workspace người nhận, giữ thứ tự thẻ, có mã riêng và chỉ mang hai mặt thẻ. Kiểm thử có bộ 128 thẻ, gửi lại cùng nguồn, nhập vào workspace khác và xóa rồi nhập lại. Xóa bản gốc không xóa bản sao.
- F-KT06 · Kiểm thử Compose tạo bản sao qua DeckStore với nguồn CHAT, lật 10 thẻ đầu từ bộ 12 thẻ, nộp một câu sai, mở nguồn và kiểm tra Hành trình nhận đúng một hoạt động. Ca Firebase riêng đi qua adapter chat thật với bộ 12 thẻ và kiểm nhập lại.
- Truy vấn chống nhập trùng chỉ lấy mã bộ và số thẻ, tránh nạp JSON của các bộ khác vào bộ nhớ. Giữ phạm vi UID, workspace và nguồn, cùng định dạng ID đang dùng. Không đổi schema Room.
- D09 · Phạm vi thay đổi là truy vấn nội bộ của Luyện tập và kiểm thử. Thịnh và Việt vẫn cần chốt P03/P07 nếu muốn công bố cổng dùng chung hoặc thay định dạng ID, hành vi xóa rồi nhập lại. Tình trạng Rules và các quyết định P11/P12 xem bàn giao của Thịnh.
- Các ca nghiệm thu còn lại gồm tạo đề Android bằng chủ đề và PDF với backend thật, nhận bộ qua Kho bộ ôn, chạy trên Release có đăng nhập và chạy trên điện thoại thật. Huy phụ trách host Release và đồng bộ. Nhật Anh phụ trách đầu nhận Kho bộ ôn.

### Kiểm thủ công trên Debug

1. Dùng hai tài khoản Firebase Emulator cùng phòng. Người gửi chọn bộ từ 10 thẻ trở lên và kiểm tra bản xem trước trước khi gửi.
2. Người nhận bấm **Thêm vào Luyện tập** hai lần. Kiểm tra chỉ có một bộ ở workspace hiện tại. Đổi workspace và nhập lại để kiểm tra bản sao được lưu riêng.
3. Vào **Luyện tập → Bộ thẻ**, mở đúng bản sao, tắt mạng sau khi nhập xong. Lật 10 thẻ đầu rồi nộp quiz có ít nhất một câu trả lời. Kiểm tra thẻ nguồn và một ngày học mới trong Hành trình nếu hồ sơ chưa học trong ngày.
4. Xóa bộ đã nhập, bật mạng, quay lại tin nhắn và thêm lại. Xác nhận mở được bản sao mới, còn kết quả quiz cũ vẫn xem được.

### Kết quả trên nhánh fix/chat-deck-practice

| Kiểm tra | Kết quả |
| --- | --- |
| `gradlew.bat -PfirebaseAuth=true :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest` | 70 unit test đạt. APK Debug và APK kiểm thử build đạt. |
| `gradlew.bat -PfirebaseAuth=true :app:lintDebug :app:assembleRelease` | Build đạt, lint 0 lỗi, 46 cảnh báo, 4 gợi ý. |
| `adb shell am instrument -w -e class … com.example.dailylearn.test/androidx.test.runner.AndroidJUnitRunner` | API 37 với Firebase Emulator project demo-dailylearn. 11 ca đạt, 1 ca mô phỏng cắt mạng được bỏ qua do chưa bật proxy. Nhóm gồm LocalDeckStoreTest, PracticeJourneyTest, ChatAttachmentIntegrationTest và GroupChatIntegrationTest. |
| `python tools/check_architecture.py`, `python contracts/validate.py`, `git diff --check` | 210 tệp qua checker, 16 schema đạt, diff sạch. |
| `python -B -m unittest backend.test_quiz backend.test_assistant_backend backend.test_gemini_gateway backend.test_solve backend.test_study_provider backend.test_routed_solve_gateway` với PYTHONPATH=backend | 68 ca đạt. |

Dùng cấu hình JDK 25 và các cờ Gradle ở trên. Lần chạy máy ảo đầu còn một kỳ vọng dữ liệu một thẻ trong bộ giả. Đã cho bộ giả dùng cùng dữ liệu 12 thẻ với bên gửi, build lại APK test và chạy lại nhóm ca. Ca Compose và Firebase kiểm các phần của luồng ở hai lớp. Việc thao tác liên tục bằng hai tài khoản trên điện thoại thật vẫn còn chờ.
