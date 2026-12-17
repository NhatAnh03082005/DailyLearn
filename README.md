# DailyLearn

Bản nền Android cho seminar mở được năm phần bằng cùng bộ mẫu Toán về đạo hàm. Bản debug mặc định dùng dữ liệu giả lập cho tìm kiếm và AI. Trích dẫn mở đúng trang của PDF đi kèm.

Mục tiêu seminar là 15/25 chức năng có luồng cơ bản thao tác được trên APK và 10 màn hình xem trước. Cả nhóm theo dõi ca nghiệm thu, hạn chốt demo và hạn nộp trong [Kế hoạch Seminar 10 ngày và nộp đồ án](docs/Ke-hoach-DailyLearn-Seminar-10-ngay.md).

## Build và chạy

- [Setup Android Studio, Firebase Emulator và chat Gemini](docs/Huong-dan-chay-DailyLearn-Android-Studio.md)
- [Báo cáo kiểm thử F01–F25](docs/Bao-cao-kiem-thu-DailyLearn-main-2026-12-16.md) · [Nghiệm thu flashcard Ngày 8](docs/Ket-qua-kiem-thu-Ngay-8.md) · [Kịch bản tổng duyệt Ngày 9](docs/Kich-ban-seminar-Nhat-Anh.md)

1. Mở thư mục `DailyLearn` bằng Android Studio. Cài Android SDK Platform 37.0, Platform Tools và Build Tools theo đề nghị của Android Studio. Cấu hình `local.properties` trên máy cá nhân bằng Android Studio hoặc đặt `ANDROID_HOME` tới SDK.
2. Dùng Gradle Wrapper trong repo. Repo ghim Gradle 9.6.0, AGP 9.4.1 và Gradle daemon JDK 25. Wrapper có thể cấp JDK 25 khi máy có mạng. Nếu máy có sẵn JDK 25, cấu hình Gradle JDK trong Android Studio hoặc đặt `JAVA_HOME`.
3. Build và chọn cấu hình `app` với biến thể `debug`. Chạy trên máy ảo hoặc thiết bị Android API 24 trở lên. Lần build đầu cần tải công cụ và thư viện qua mạng. Bản debug dùng tệp mẫu cục bộ khi app chạy.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
.\gradlew.bat :app:connectedDebugAndroidTest
```

Trên macOS/Linux, thay `.\gradlew.bat` bằng `./gradlew`. APK nằm tại `app/build/outputs/apk/debug/app-debug.apk`. Lệnh `connectedDebugAndroidTest` cần một thiết bị hoặc máy ảo đang chạy. Nhãn giao diện có tiếng Việt và tiếng Anh theo ngôn ngữ ứng dụng hoặc thiết bị. Tài liệu mẫu giữ nội dung tiếng Việt để cả nhóm đối chiếu cùng một nguồn.

## Làm song song sau khi nhận bản nền

Mỗi người tạo nhánh từ cùng bản nền. Trong bảng này, đường dẫn `feature/…` nằm dưới `app/src/main/java/com/example/dailylearn/`. Mỗi người phụ trách 3 luồng cơ bản và 2 màn hình xem trước theo kế hoạch seminar. Cột cuối ghi việc nên bắt đầu trước của từng người.

| Người phụ trách | Phạm vi và thư mục | Việc đầu tiên và ca kiểm thử |
| --- | --- | --- |
| Phạm Bảo Huy | **F01–F05** · `feature/account` · `feat/f04-library` | Làm F01 tối thiểu với đăng ký, đăng nhập và đăng xuất qua Firebase Auth email/mật khẩu. Nối F04 để chọn PDF, tải tệp và lưu metadata vào thư viện của tài khoản đã xác thực. Dùng PDF mẫu để thử độc lập. |
| Nguyễn Hưng Thịnh | **F06–F10** · `feature/knowledge` · `feat/f06-f08-retrieval` | Nạp thẳng PDF và metadata mẫu để lập chỉ mục. Tìm “quy tắc lũy thừa” và trả trích dẫn trang 2. |
| Lê Hoàng Nhật Anh | **F11–F15** · `feature/flashcard` · `feat/f12-f13-review` | Dùng ba thẻ trong mẫu cho luồng F12/F13. Tự kiểm tra lật thẻ, cập nhật lịch ôn và mở lại tiến độ sau khi khởi động app. |
| Lê Thành Công | **F16–F20** · `feature/assessment` · `feat/f20-text-solver` | Làm F20 chữ trước. Dùng phần `solve`, trích dẫn và OCR mẫu để thử backend với đáp án đối chiếu `2x`. |
| Trần Lê Đức Việt | **F21–F25** · `feature/assistant` · `feat/f21-chat` | Dùng `chat` để phát triển một lượt hỏi đáp kèm nguồn. Nhập `quota` để thử lỗi hạn mức, sau đó gửi lại câu mẫu. |

## Quy ước chung

Cả nhóm dùng [Kiến trúc và quy ước phát triển DailyLearn](docs/Kien-truc-va-quy-uoc-DailyLearn.md) cho cấu trúc mã nguồn, cách đặt tên, tích hợp dữ liệu, kiểm thử và review PR.

## F09 · Kế hoạch học tập

Trong bản debug, mở **Tìm kiếm tri thức → Kế hoạch học tập**. Nhập tên việc học, chọn ngày và nhấn **Thêm việc học**. Nhấn **Đánh dấu hoàn thành**, đóng ứng dụng rồi mở lại màn hình để kiểm tra ngày và trạng thái. Room lưu việc học trên thiết bị theo người dùng và không gian học tập của phiên hiện tại.

Với việc học chưa hoàn thành, chọn **Nhắc tôi lúc 9 giờ** để nhận thông báo vào ngày học theo múi giờ của thiết bị. Trên Android 13 trở lên, cho phép thông báo khi ứng dụng yêu cầu. Dời lịch sẽ cập nhật lời nhắc, hoàn thành hoặc tắt nhắc sẽ hủy lời nhắc. WorkManager chạy tác vụ nền theo điều kiện hệ thống, vì vậy thông báo có thể đến sau 9 giờ. Lời nhắc chứa nội dung chung và mở DailyLearn.

Chạy ca kiểm thử F09 trên thiết bị hoặc máy ảo.

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.example.dailylearn.StudyPlannerFlowTest,com.example.dailylearn.StudyPlannerDatabaseTest"
```

## F07 và F10 · Giao diện xem trước

Trong bản debug, mở **Tìm kiếm tri thức → Tóm tắt AI** để xem cấu hình và bản tóm tắt mẫu, hoặc **Tìm kiếm tri thức → Cây kiến thức** để xem các chủ đề và trang nguồn trong `derivatives.pdf`. Cả hai màn hình hiển thị nhãn **Xem trước · Đang phát triển** và nội dung minh họa.

### F07 · Tóm tắt theo tài liệu

Trong bản debug tích hợp (`-PseminarSearch=true`), mở **Tìm kiếm tri thức → Tạo tóm tắt AI**. Chọn tài liệu đã lập chỉ mục và độ dài, sau đó tạo bản tóm tắt. Có thể sửa từng phần, mở trang nguồn, lưu nhiều phiên bản và chuyển một phần vào bộ sưu tập dưới dạng ghi chú.

Chọn **Tạo học liệu** ở một đoạn đã có trích dẫn. Chọn **Thẻ ghi nhớ** hoặc **Câu hỏi trả lời ngắn**, viết câu hỏi và rà lại câu trả lời điền sẵn từ đoạn tóm tắt. **Lưu bản nháp JSON** tạo tệp ở vị trí người dùng chọn, kèm mã tài liệu, phiên bản, trang, đoạn và nội dung trích dẫn. F11/F16 có thể dùng bản nháp này làm đầu vào theo [hợp đồng tích hợp](docs/contracts.md).

F07 dùng chung Gemini gateway với F21. Cài `backend/gemini-requirements.txt`, điền `GEMINI_API_KEYS` và cấu hình dự án trong `backend/.env`, rồi dùng `python -m backend.gemini_cli check`. Sau khi chủ dự án xác nhận dự án Gemini chưa bật billing, chạy `python -m backend.gemini_cli run --confirm-free-project backend/seminar_search.py`. Giữ `AI_BASE_URL`, `AI_MODEL`, `AI_API_KEY` trống để dùng Gemini gateway. Phần văn bản tài liệu được gửi tới Gemini; chỉ sử dụng tài liệu phù hợp. Backend kiểm tra mã nguồn Gemini trả về, nhưng người dùng vẫn cần rà soát nội dung và trích dẫn. Khi mô hình chưa cấu hình hoặc không phản hồi, ứng dụng hiển thị lỗi dịch vụ và các phiên bản đã lưu vẫn mở được.

Để dùng nhà cung cấp thử nghiệm tương thích Chat Completions thay cho Gemini, đặt đủ cả ba biến `AI_BASE_URL`, `AI_MODEL`, `AI_API_KEY` trong môi trường tiến trình backend trước khi chạy `python -B backend/seminar_search.py`. Cấu hình này được ưu tiên hơn Gemini và chỉ nên dùng khi chủ động thử nhà cung cấp đó.

Để chạy kiểm thử F07 từ đầu đến cuối bằng mô hình giả lập cục bộ, mở ba terminal trong thư mục gốc.

```powershell
# Terminal 1
python -B backend/fake_summary_model.py
```

```powershell
# Terminal 2
$env:AI_BASE_URL = "http://127.0.0.1:18082/v1"
$env:AI_MODEL = "test-model"
$env:AI_API_KEY = "test-key"
python -B backend/seminar_search.py
```

```powershell
# Terminal 3
adb reverse tcp:8081 tcp:8081
.\gradlew.bat -PseminarSearch=true :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.example.dailylearn.SummaryLiveFlowTest" "-Pandroid.testInstrumentationRunnerArguments.f07ModelTest=true"
```

Mô hình kiểm thử chỉ phục vụ ví dụ đạo hàm và trả dữ liệu cố định. Việc kiểm tra tóm tắt tạo bởi mô hình thật cần cấu hình dịch vụ của nhóm.

Mở **Tìm kiếm tri thức → Cây kiến thức của tôi** để tạo các chủ đề và chủ đề con, chọn chủ đề tiên quyết, gắn trang PDF, đánh dấu đã học và sắp xếp thứ tự các chủ đề cùng cấp. Ứng dụng lưu cây cục bộ theo tài khoản và không gian học tập. Hãy xóa các chủ đề con trước khi xóa chủ đề tiên quyết. Nguồn chỉ mở được khi phiên bản PDF tương ứng còn trong thư viện.

Khi sửa chủ đề, mục **Trang nguồn đã lưu** cho phép gắn trang từ bộ sưu tập vào chủ đề, dùng đúng phiên bản và số trang đã lưu. Có thể tiếp tục sửa thông tin chủ đề khi trang nguồn tạm thời không khả dụng.

Chọn **Mở sơ đồ chủ đề** để xem các quan hệ và kéo một chủ đề đến vị trí mong muốn. Cũng có thể chọn chủ đề rồi dùng các nút hướng. Vị trí được lưu trên thiết bị khi di chuyển.

## F08 · Bộ sưu tập tri thức

Chọn **Lưu vào bộ sưu tập** ở kết quả tìm kiếm, trang PDF, lời giải hoặc chat. Nhập ghi chú hoặc để trống để lưu đoạn trích hay đánh dấu trang PDF. Mở **Tìm kiếm tri thức → Bộ sưu tập tri thức** để lọc theo loại, tìm theo văn bản hoặc tên tài liệu, sửa ghi chú và mở lại trang nguồn. Room lưu bản ghi theo tài khoản và không gian học tập, gồm mã tài liệu, phiên bản, số trang, đoạn trích và ghi chú. Khi phiên bản nguồn không còn trong thư viện, ứng dụng giữ nội dung đã lưu và báo nguồn không khả dụng.

## F01–F05 · Tài khoản, thư viện, đọc và quét

Mặc định, build debug giữ luồng dữ liệu mẫu để các nhóm khác chạy kiểm thử như cũ. Để dùng tài khoản thật trên Firebase Emulator Suite, chạy emulators rồi build với `-PfirebaseAuth=true`:

```powershell
firebase emulators:start --project demo-dailylearn --only auth,firestore,storage
adb reverse tcp:9099 tcp:9099; adb reverse tcp:8080 tcp:8080; adb reverse tcp:9199 tcp:9199
./gradlew :app:installDebug -PfirebaseAuth=true
```

Ứng dụng gọi emulators qua `127.0.0.1` nhờ `adb reverse`. Android 17 chặn ứng dụng nhắm SDK 37 gọi vào địa chỉ mạng nội bộ như `10.0.2.2` nếu chưa có quyền mạng cục bộ. Muốn dùng dự án Firebase thật, đặt `firebaseProjectId`, `firebaseApiKey`, `firebaseAppId` và `firebaseStorageBucket` trong `~/.gradle/gradle.properties`. Không đưa các giá trị này vào Git.

Các màn hình chính:

- **Đăng nhập, đăng ký, quên mật khẩu** (F01). Ứng dụng gửi email xác minh sau khi đăng ký và kiểm tra lại phiên khi mở. Phiên hết hạn đưa người dùng về màn hình đăng nhập.
- **Hồ sơ và không gian học** (F03). Từ trang chủ, chọn **Hồ sơ và không gian học** để sửa tên, mục tiêu học, số phút mỗi ngày, tạo và chuyển không gian học. Mỗi tài khoản và mỗi không gian học có dữ liệu riêng.
- **Tài khoản và thư viện** (F04). Màn hình cho phép tạo thư mục, tải PDF hoặc tệp văn bản lên, xem trạng thái tải lên, thay phiên bản, xem lịch sử phiên bản, chuyển vào thùng rác và khôi phục. WorkManager tải tệp lên Storage ở nền và thử lại khi mất mạng.
- **Trình đọc** (F02). Trình đọc mở PDF hoặc văn bản, tìm trong tài liệu, nhớ trang đang đọc và đánh dấu trang. Vị trí đọc được đồng bộ giữa các máy theo thời điểm sửa mới nhất.
- **Tải xuống ngoại tuyến** (F02). Màn hình liệt kê bản tải xuống theo không gian học. Bạn có thể thử lại hoặc xóa bản tải xuống, và tài liệu đã tải vẫn mở được khi không có mạng.
- **Quét tài liệu** (F05). Bạn chụp hoặc chọn nhiều ảnh, chỉnh bốn góc để nắn phối cảnh, xoay, đổi thứ tự trang và tăng tương phản. ML Kit nhận dạng chữ ngoại tuyến. Sau khi sửa văn bản nhận dạng, lưu thành PDF có lớp chữ tìm kiếm được vào thư viện. Ảnh được xử lý bằng RxJava trên luồng tính toán.

Kiểm thử của phần này nằm trong `feature/account`. Chạy kiểm thử đầu cuối trên emulators bằng lệnh sau. Nếu build không có `-PfirebaseAuth=true`, kiểm thử này được bỏ qua.

```powershell
./gradlew :app:connectedDebugAndroidTest -PfirebaseAuth=true "-Pandroid.testInstrumentationRunnerArguments.class=com.example.dailylearn.feature.account.FirebaseAccountFlowTest"
```

## Dữ liệu seminar

Tất cả nằm trong [fixtures/seminar](fixtures/seminar). Bản debug lấy trực tiếp từ thư mục này để Android, backend và các bài kiểm thử dùng cùng một nguồn.

- `day-one.json` có phiên, workspace, metadata, truy vấn, trích dẫn, ba thẻ, lời giải, chat, OCR, hạn mức, sự kiện học và phiên thiết bị mẫu.
- `derivatives.pdf` có hai trang văn bản trích xuất được. Quy tắc lũy thừa ở trang 2 và định nghĩa đạo hàm ở trang 1.
- `ocr-power-rule.png` là ảnh của trang 2 dùng cho F05/F20.

Từ trang đầu **DailyLearn**, vào từng phần. Trong **Tìm kiếm tri thức**, dùng truy vấn điền sẵn rồi nhấn **Mở nguồn · trang 2**. Thử chuỗi tìm kiếm bất kỳ để thấy kết quả trống. Nhập `offline` ở tìm kiếm, giải bài hoặc chat để thử trạng thái ngoại tuyến. Trong hai phần AI, kết quả và luồng phản hồi được tạo từ dữ liệu mẫu, với nhãn giả lập trên màn hình.

## Chạy F06/F08 với PDF mẫu

Ở thư mục gốc repo, dùng Python 3.10 trở lên và khởi động API trong một terminal.

```powershell
python -m pip install -r backend/requirements.txt
python -B backend/seminar_search.py
```

API đọc metadata từ `day-one.json` và tạo embedding cho các đoạn trích xuất trực tiếp từ `derivatives.pdf`. F08 xếp cụm từ trùng khớp lên trước, sau đó xếp các kết quả liên quan theo độ tương đồng cosine. Kết quả giữ nguyên mã tài liệu, phiên bản và số trang nguồn.

Lần đầu chạy, API tải mô hình [paraphrase-multilingual-MiniLM-L12-v2](https://huggingface.co/sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2) bản ONNX lượng tử hóa (khoảng 120 MB, gồm bộ tách từ) vào bộ nhớ đệm Hugging Face. Các truy vấn chạy trên CPU máy phát triển, không cần khóa API. Dịch vụ chỉ lắng nghe tại `127.0.0.1:8081` và dùng workspace seminar cục bộ.

Khởi động máy ảo hoặc kết nối thiết bị qua ADB. Trong terminal thứ hai, chuyển tiếp cổng và cài bản debug dùng API.

```powershell
adb reverse tcp:8081 tcp:8081
.\gradlew.bat -PseminarSearch=true :app:installDebug
.\gradlew.bat -PseminarSearch=true :app:connectedDebugAndroidTest
```

Trong **Tìm kiếm tri thức**, truy vấn **quy tắc lũy thừa** hoặc **Cách lấy đạo hàm của biểu thức có số mũ?** trả công thức từ PDF. Nhấn **Mở nguồn · trang 2** để xem trang. Truy vấn **Tìm độ dốc đường cong tại một điểm** mở trang 1. Truy vấn **sinh học phân tử** trả danh sách trống. Giữ API chạy khi thử app. Bản debug mặc định vẫn dùng bộ giả lập để các nhánh khác có thể kiểm thử độc lập.

Để thử PDF mới, vào **Tài khoản và thư viện**, nhấn **Tải PDF lên** và chọn tệp có lớp văn bản, tối đa 10 MiB và 100 trang. Khi tệp xuất hiện trong thư viện, tìm nội dung từ tệp trong **Tìm kiếm tri thức** rồi mở trang trích dẫn. Backend lưu PDF cục bộ và dựng lại chỉ mục khi khởi động lại. Chế độ seminar dùng chung workspace mẫu, còn tích hợp Firebase sử dụng hợp đồng xác thực riêng.

Để cập nhật nội dung, chọn **Thay PDF** ở tài liệu đã tải và chọn tệp mới. Mã tài liệu giữ nguyên, phiên bản tăng và bản mới được lập chỉ mục trước khi xuất hiện trong thư viện. Kết quả tìm kiếm sử dụng phiên bản hiện tại. Các ghi chú và bản tóm tắt cũ vẫn mở đúng trang của phiên bản nguồn đã lưu. Nếu có thay đổi đồng thời, hãy làm mới thư viện trước khi thử thay lại.

Mở **Tìm kiếm tri thức → Điều phối chỉ mục** để lọc tài liệu theo trạng thái, làm mới, gỡ khỏi tìm kiếm hoặc lập lại chỉ mục. Lọc **Chỉ mục lỗi thời** để tìm các PDF cần lập chỉ mục lại sau khi cập nhật xử lý văn bản hoặc mô hình embedding. PDF vẫn mở được từ thư viện trong khi chờ lập lại chỉ mục.

Chạy `python -B -m unittest discover -s backend` để kiểm thử thứ hạng, chi tiết trích dẫn và dữ liệu sau khi khởi động lại. Khi chạy kiểm thử Android, đặt `SEMINAR_DATABASE` tới một tệp SQLite mới để bộ kiểm thử dùng dữ liệu riêng. Kiểm thử tạo PDF hai trang, trả tệp qua kết quả của bộ chọn tệp, gửi tệp tới backend và kiểm tra màu nền riêng của trang trích dẫn.

## Firebase và backend ở giai đoạn tích hợp

Build debug chạy được trước khi có dự án Firebase hoặc khóa mô hình. Khi ghép dữ liệu thật, dùng [hợp đồng tích hợp](docs/contracts.md) và cấu hình Emulator Suite dưới project ID `demo-dailylearn`. Cần Firebase CLI và JDK tương thích với phiên bản CLI để chạy emulators.

```powershell
firebase emulators:start --project demo-dailylearn --only auth,firestore,storage
```

Máy Android Emulator dùng `10.0.2.2` để gọi dịch vụ trên máy phát triển. Với ứng dụng nhắm SDK 37 trên Android 17, hãy dùng `127.0.0.1` kèm `adb reverse` như mục F01–F05. Auth dùng cổng 9099, Firestore 8080, Storage 9199. Backend demo dự kiến dùng cổng 8081 và có mẫu cấu hình tại [backend/.env.example](backend/.env.example). Adapter Firebase và backend chạy thật sẽ được nối vào các interface sau khi từng nhóm có luồng đầu tiên. Khóa mô hình nằm trong môi trường backend và file cấu hình cục bộ được loại khỏi Git.
