# DailyLearn

Bản nền Android cho seminar mở được năm phần bằng cùng bộ mẫu Toán về đạo hàm. Bản debug mặc định dùng dữ liệu giả lập cho tìm kiếm và AI. Trích dẫn mở đúng trang của PDF đi kèm.

Cả nhóm theo dõi phân công, hạn chốt demo và hạn nộp trong [Kế hoạch Seminar 10 ngày và nộp đồ án](docs/Ke-hoach-DailyLearn-Seminar-10-ngay.md).

## Build và chạy

1. Mở thư mục `DailyLearn` bằng Android Studio. Cài Android SDK Platform 37.0, Platform Tools và Build Tools theo đề nghị của Android Studio. Cấu hình `local.properties` trên máy cá nhân bằng Android Studio hoặc đặt `ANDROID_HOME` tới SDK.
2. Dùng Gradle Wrapper trong repo. Repo ghim Gradle 9.6.0, AGP 9.4.1 và Gradle daemon JDK 25. Wrapper có thể cấp JDK 25 khi máy có mạng. Nếu máy có sẵn JDK 25, cấu hình Gradle JDK trong Android Studio hoặc đặt `JAVA_HOME`.
3. Build và chọn cấu hình `app` với biến thể `debug`. Chạy trên máy ảo hoặc thiết bị Android API 24 trở lên. Lần build đầu cần tải công cụ và thư viện qua mạng. Bản debug dùng tệp mẫu cục bộ khi app chạy.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
.\gradlew.bat :app:connectedDebugAndroidTest
```

Trên macOS/Linux, thay `.\gradlew.bat` bằng `./gradlew`. APK nằm tại `app/build/outputs/apk/debug/app-debug.apk`. Lệnh `connectedDebugAndroidTest` cần một thiết bị hoặc máy ảo đang chạy. Nhãn giao diện có tiếng Việt và tiếng Anh theo ngôn ngữ ứng dụng hoặc thiết bị. Tài liệu mẫu giữ nội dung tiếng Việt để cả nhóm đối chiếu cùng một nguồn.

## Làm song song sau khi nhận bản nền

Mỗi người tạo nhánh từ cùng bản nền. Trong bảng này, đường dẫn `feature/…` nằm dưới `app/src/main/java/com/example/dailylearn/`. Đầu ra seminar là từng phần nhỏ của chức năng, với phạm vi cuối kỳ theo đúng F01–F25.

| Người phụ trách | Phạm vi và thư mục | Việc đầu tiên và ca kiểm thử |
| --- | --- | --- |
| Phạm Bảo Huy | **F01–F05** · `feature/account` · `feat/f04-library` | Làm tải PDF và metadata F04. Dùng `session`, `document` và PDF mẫu. Xác nhận tệp tải lên xuất hiện trong thư viện và mã tài liệu/trang mở được. |
| Nguyễn Hưng Thịnh | **F06–F10** · `feature/knowledge` · `feat/f06-f08-retrieval` | Nạp thẳng PDF và metadata mẫu để lập chỉ mục. Tìm “quy tắc lũy thừa” và trả trích dẫn trang 2. |
| Lê Hoàng Nhật Anh | **F11–F15** · `feature/flashcard` · `feat/f12-f13-review` | Dùng ba thẻ trong mẫu cho luồng F12/F13. Tự kiểm tra lật thẻ, cập nhật lịch ôn và mở lại tiến độ sau khi khởi động app. |
| Lê Thành Công | **F16–F20** · `feature/assessment` · `feat/f20-text-solver` | Làm F20 chữ trước. Dùng phần `solve`, trích dẫn và OCR mẫu để thử backend với đáp án đối chiếu `2x`. |
| Trần Lê Đức Việt | **F21–F25** · `feature/assistant` · `feat/f21-chat` | Dùng `chat` để phát triển một lượt hỏi đáp kèm nguồn. Nhập `quota` để thử lỗi hạn mức, sau đó gửi lại câu mẫu. |

## Quy ước chung

- Giao diện Compose giữ trạng thái hiển thị. ViewModel công bố trạng thái qua StateFlow và gọi repository hoặc lớp nghiệp vụ. Dùng `KnowledgeViewModel` làm ví dụ cho hủy truy vấn cũ, trạng thái tải và lỗi.
- Giao tiếp giữa các phần qua ID, model và interface trong `core`. Leader duyệt thay đổi ở Navigation, Gradle, manifest, đường dẫn Firebase hoặc hợp đồng dùng chung. Thay đổi hợp đồng đi kèm dữ liệu mẫu cập nhật.
- Chuỗi giao diện đặt trong `values/strings.xml` và `values-vi/strings.xml`. Tính năng khi nghiệm thu có trạng thái tải, trống, thành công, ngoại tuyến và lỗi cùng cách thử lại hoặc khôi phục thích hợp.
- Tách nhánh theo mã F. PR ghi cách chạy lại, đầu vào và kết quả mong đợi. Dùng bản debug để tự thử, dùng bản tích hợp với dữ liệu thật khi nghiệm thu tính năng.
- Theo đề xuất cuối kỳ, dùng Coroutines/StateFlow cho UI, Room cho dữ liệu ngoại tuyến, WorkManager cho việc nền bền vững, RxJava/RxKotlin ở luồng tra cứu F08, và luồng nền có quản lý cho xử lý nhiều ảnh F05. Cài SDK khi bắt đầu luồng sử dụng tương ứng.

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

Chạy `python -B -m unittest discover -s backend` để kiểm thử thứ hạng, chi tiết trích dẫn và dữ liệu sau khi khởi động lại. Khi chạy kiểm thử Android, đặt `SEMINAR_DATABASE` tới một tệp SQLite mới để bộ kiểm thử dùng dữ liệu riêng. Kiểm thử tạo PDF hai trang, trả tệp qua kết quả của bộ chọn tệp, gửi tệp tới backend và kiểm tra màu nền riêng của trang trích dẫn.

## Firebase và backend ở giai đoạn tích hợp

Build debug chạy được trước khi có dự án Firebase hoặc khóa mô hình. Khi ghép dữ liệu thật, dùng [hợp đồng tích hợp](docs/contracts.md) và cấu hình Emulator Suite dưới project ID `demo-dailylearn`. Cần Firebase CLI và JDK tương thích với phiên bản CLI để chạy emulators.

```powershell
firebase emulators:start --project demo-dailylearn --only auth,firestore,storage
```

Máy Android Emulator dùng `10.0.2.2` để gọi dịch vụ trên máy phát triển. Auth dùng cổng 9099, Firestore 8080, Storage 9199. Backend demo dự kiến dùng cổng 8081 và có mẫu cấu hình tại [backend/.env.example](backend/.env.example). Adapter Firebase và backend chạy thật sẽ được nối vào các interface sau khi từng nhóm có luồng đầu tiên. Khóa mô hình nằm trong môi trường backend và file cấu hình cục bộ được loại khỏi Git.
