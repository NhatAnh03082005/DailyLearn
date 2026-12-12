# DailyLearn · Kế hoạch Seminar 10 ngày và nộp đồ án

**Nhóm 15 · Deadline Dodgers · CSC13009 – Mobile Application Development**

Ngày 1 là ngày bắt đầu theo lịch nhóm. Các số ngày trong tài liệu đều tính từ mốc này. Phạm vi cuối kỳ theo đề xuất của nhóm gồm 25 chức năng F01–F25 và 10 màn hình bổ sung đề xuất, với 7 màn hình mỗi người.

## Hai deadline cần nhớ

| Deadline | Hạn | Phần cần hoàn thành |
| --- | --- | --- |
| **Chốt phần làm cho seminar** | **Cuối Ngày 8** là hạn nội bộ. **Ngày 9** tổng duyệt và sửa lỗi cản trở demo. **Ngày 10** trình bày với giảng viên. | APK demo đã tích hợp, kịch bản chạy từ một PDF mẫu, slide tiến độ, minh chứng cho từng phần và phương án dự phòng. Xem mục 1–4. |
| **Nộp đồ án cuối kỳ** | **Khoảng Ngày 30** theo khung kế hoạch. Ngày và giờ nộp chính thức theo thông báo của giảng viên. | F01–F25, 10 màn hình bổ sung đã chốt, APK, backend demo, dữ liệu mẫu, báo cáo và kết quả kiểm thử. Xem mục 5–8. |

**Ngày seminar và ngày/giờ nộp chính thức** được leader điền vào bảng này khi xác nhận lịch lớp. Mốc Ngày 8 và Ngày 25 là hạn nội bộ của nhóm.

## 1. Mục tiêu seminar

Giảng viên có thể hình dung cách một tài liệu cá nhân trở thành học liệu. Luồng demo chính dự kiến là **đăng nhập → mở thư viện → tải hoặc chọn PDF mẫu → tìm một đoạn đã lập chỉ mục → mở đúng trang nguồn → ôn flashcard từ tài liệu → xem AI giải một câu hỏi**. Phần chat theo tài liệu có thể minh họa bằng một lượt hỏi đáp nếu bản tích hợp đã ổn định.

Dùng một tài khoản demo đã tạo trên Firebase Auth, một không gian học thử của tài khoản đó và một PDF 2–3 trang có văn bản chọn được, chẳng hạn tài liệu Toán về đạo hàm. Chuẩn bị một truy vấn tìm nguồn, một bộ thẻ ngắn và một bài giải có kết quả đối chiếu. Mỗi người có một đầu ra nhỏ có thể kiểm thử riêng với dữ liệu mẫu. Khi trình bày, đăng nhập bằng tài khoản demo để vào luồng chính. Có thể dùng PDF đã lập chỉ mục nếu cần và ghi rõ bước nào đã chuẩn bị trước.

## 2. Phân công song song cho seminar · Hạn cuối Ngày 8

| Thành viên | Phần làm cho seminar | Bằng chứng cần có | Để sau seminar |
| --- | --- | --- | --- |
| **Phạm Bảo Huy · F01–F05** | Làm **F01 tối thiểu** bằng Firebase Auth email/mật khẩu. Hỗ trợ đăng ký, đăng nhập, đăng xuất và mở thư viện sau khi xác thực. Dùng một không gian học mặc định cho mỗi tài khoản. Làm **F04 tối thiểu** để chọn PDF, tải tệp, lưu metadata và hiển thị trạng thái tải. | Tạo tài khoản mới, đăng xuất rồi đăng nhập lại. Tải PDF và thấy tệp trong thư viện của đúng tài khoản. Thử mật khẩu sai và kiểm tra thư viện của hai tài khoản tách biệt. Thịnh nhận được mã tài liệu, phiên bản và đường dẫn để lập chỉ mục. | Bổ sung xác minh email, khôi phục mật khẩu và các tình huống phiên nâng cao của F01. Hoàn thiện thư viện F04, nhiều không gian F03, trình đọc ngoại tuyến F02 và OCR nhiều trang F05. |
| **Nguyễn Hưng Thịnh · F06–F10** | Làm một luồng **F06/F08** cho PDF có lớp văn bản. Lập chỉ mục, tìm được đoạn liên quan và trả mã tài liệu cùng số trang để app mở nguồn. | Truy vấn mẫu trả đúng đoạn và số trang. Thử API với PDF và metadata do leader cấp trước khi nối upload của Huy. | Hoàn thiện cập nhật và gỡ chỉ mục, lịch sử và kho ghi chú, tóm tắt F07, lịch học F09 và cây kiến thức F10. |
| **Lê Hoàng Nhật Anh · F11–F15** | Làm phiên ôn ngắn thuộc **F12/F13**. Mở bộ 3–5 thẻ mẫu, lật thẻ, chọn mức nhớ và lưu lần ôn tiếp theo. Hiển thị liên kết với tài liệu mẫu. | Sau khi đóng và mở lại app, kết quả ôn còn lưu. Bộ thẻ mẫu được ghi rõ nguồn chuẩn bị. | Nối sinh thẻ AI F11, mở rộng biên tập bộ thẻ, luyện nói F14, xuất học liệu F15 và hoàn thiện các trạng thái. |
| **Lê Thành Công · F16–F20** | Ưu tiên **F20**, giải một đề nhập bằng chữ và hiển thị lời giải từng bước. Gọi mô hình qua backend. Dùng ngữ cảnh giả lập để phát triển, sau đó thử nguồn thật của F06/F08. | Một lời giải từ yêu cầu backend thật, có kết quả đã đối chiếu và trích dẫn nếu dùng tài liệu. Giữ một lần chạy thành công làm bằng chứng nếu kết nối tại seminar gặp lỗi. | Mở rộng F20 sang ảnh/OCR, sinh đề F16, ngân hàng F17, làm bài/chấm điểm F18 và luyện câu sai F19. |
| **Trần Lê Đức Việt · F21–F25** | Làm giao diện **F21** cho một lượt hỏi đáp theo tài liệu, có trạng thái tải và vị trí hiển thị nguồn. Dùng phản hồi mẫu để tự kiểm thử. Ghép backend thật nếu luồng chính đã ổn định. | Trình diễn bằng một câu hỏi khác với bài giải F20. Gắn nhãn rõ nếu phần chat vẫn đang dùng phản hồi giả lập. | Hoàn thiện ngữ cảnh nhiều lượt, streaming/hủy, cấu hình trợ lý F22, thống kê F23, hạn mức F24 và thiết bị F25. |

Công phụ trách kết nối mô hình dùng chung trong phần AI giải bài. Mỗi chủ chức năng chịu trách nhiệm về prompt, xử lý kết quả và kiểm thử luồng của mình khi tích hợp các tính năng AI khác. Leader điều phối ghép bản chung và rà khối lượng ngày 4 để có thể chuyển các phần việc như giao diện, dữ liệu thử hoặc kiểm thử khi một người bị quá tải.

Huy có thể kiểm thử F01/F04 với Firebase Emulator Suite và PDF mẫu khi Thịnh đang làm chỉ mục. Khi ghép thật, tệp và metadata thuộc UID của người dùng Firebase. Phiên giả lập trong bản debug vẫn dùng được để các thành viên khác phát triển độc lập.

## 3. Lịch 10 ngày

| Ngày | Việc cần làm | Mốc kiểm tra |
| --- | --- | --- |
| **1** | Leader bàn giao repo build được, Navigation với 5 điểm vào, hợp đồng phiên/metadata/trích dẫn/API AI, PDF/JSON mẫu và cấu hình debug. Chốt câu hỏi, thiết bị và kịch bản seminar. | Một thành viên clone sạch, build APK và mở đủ 5 điểm vào bằng dữ liệu mẫu. Sau đó cả nhóm tách nhánh cùng lúc. |
| **2–4** | Mỗi người triển khai và tự thử đầu ra trong bảng phân công. Huy thử đăng ký, đăng nhập và tải PDF với Firebase. Ngày 4, rà những phần đã chạy được và những phần đang chờ tích hợp. | Có bằng chứng từ từng nhánh. Huy kiểm tra tài khoản vào đúng thư viện, Thịnh thử truy xuất với PDF mẫu, Công thử giải với ngữ cảnh mẫu và Việt kiểm tra chat bằng phản hồi mẫu. |
| **5–6** | Ghép phiên đăng nhập với thư viện, lập chỉ mục và mở nguồn. Đưa bản ôn thẻ vào app. Nối một lần giải bài từ backend thật với tài liệu mẫu. | Có APK tích hợp đầu tiên. Chạy trọn đường đi đăng nhập → tải PDF → mở đoạn nguồn. Lưu được một kết quả ôn và kiểm tra một lời giải. |
| **7** | Thử đi hết kịch bản trên thiết bị trình bày. Quyết định phần chat có vào demo trực tiếp. Chuyển phần chưa ổn định sang mục tiến độ. | Mỗi phần có trạng thái đã chạy tích hợp, đã chạy riêng hoặc dự kiến. Mỗi trạng thái có ảnh, clip hoặc kết quả kiểm thử nếu phù hợp. |
| **8** | Chốt APK demo và dữ liệu CSDL mẫu. Chuẩn bị slide tiến độ, ảnh sơ đồ app và video ngắn ghi lại lần chạy thật. | Cài lại APK trên thiết bị demo. Kiểm tra tài khoản, tài liệu, mạng và đường dẫn trích dẫn. |
| **9** | Tổng duyệt, bấm giờ và sửa lỗi chặn trình bày. Kiểm tra phương án dùng PDF đã lập chỉ mục và video dự phòng khi mạng lỗi. | Người trình bày chạy hết một lượt từ màn hình mở app đến báo cáo tiến độ. |
| **10 · Seminar** | Giới thiệu mục tiêu, trình diễn luồng học từ tài liệu, báo cáo phần đã chạy và trình bày mốc tiếp theo. | Có APK, slide, dữ liệu demo và đường dẫn tới minh chứng. Ghi lại phản hồi của giảng viên để cập nhật kế hoạch. |

## 4. Cách trình bày tiến độ

- **Mở đầu:** Giới thiệu nhu cầu học từ tài liệu cá nhân và chỉ ra 5 nhóm chức năng trên sơ đồ app.
- **Demo:** Bắt đầu ở màn hình đăng nhập. Dùng tài khoản đã tạo sẵn để vào thư viện, rồi dùng cùng một PDF để tìm đoạn, mở nguồn, ôn thẻ và xem AI giải bài. Có thể trình diễn đăng ký nếu đủ thời lượng. Nếu chat đã ghép ổn định, trình diễn một lượt ngắn để minh họa điểm khác giữa hỏi đáp tài liệu và giải bài.
- **Báo cáo:** Đánh dấu mỗi mục **Đã chạy trên APK**, **Đã chạy riêng hoặc dùng dữ liệu mẫu**, hoặc **Đang làm / dự kiến**. Các phần còn lại có thể trình bày bằng sơ đồ hoặc mockup ghi nhãn. Một luồng đã demo một phần vẫn được báo cáo theo phần đã kiểm chứng.
- **Dự phòng:** Giữ APK với PDF đã lập chỉ mục và video của một lần chạy thành công. Dùng video nếu dịch vụ lỗi tại chỗ. Nếu một chức năng chỉ dùng dữ liệu giả lập, ghi rõ trên slide và khi trình bày.

## 5. Từ sau seminar đến hạn nộp

| Khoảng thời gian | Trọng tâm | Deadline nội bộ và đầu ra |
| --- | --- | --- |
| **Ngày 11–18** | Tiếp thu phản hồi. Hoàn thiện luồng tài liệu và OCR, tóm tắt và truy xuất, sinh flashcard AI, sinh đề/làm bài, AI giải từ ảnh và chat nhiều lượt. | **Cuối Ngày 18:** có bản tích hợp cho các luồng sử dụng chính, gồm các phần chưa trình bày trong seminar. |
| **Ngày 19–25** | Hoàn thành các chức năng lõi còn lại như lịch và roadmap, giọng nói/xuất học liệu, luyện câu sai, tiến độ, hạn mức và phiên thiết bị. Nghiệm thu F01–F25 theo người phụ trách. | **Cuối Ngày 25:** đủ 25 chức năng lõi. Người nào đạt đủ 5 chức năng lõi có thể chuyển sang hai màn hình bổ sung của mình. |
| **Từ Ngày 26 đến hai ngày trước hạn nộp** | Hoàn tất 10 màn hình bổ sung, chạy hồi quy và chuẩn bị APK, backend demo, dữ liệu mẫu, báo cáo. | **Hai ngày trước hạn nộp:** chốt bản nộp với kết quả kiểm thử cho 35 màn hình. |
| **Hai ngày cuối và ngày nộp** | Tổng duyệt bằng tài khoản mới, sửa lỗi chặn, kiểm tra bộ hồ sơ và nộp theo kênh lớp yêu cầu. | **Hạn giảng viên công bố:** nộp bản cuối và kiểm tra trạng thái nộp thành công. |

## 6. Phân công đầy đủ F01–F25 · Hạn nghiệm thu cuối Ngày 25

| Thành viên | Phạm vi cần nghiệm thu cho bản nộp |
| --- | --- |
| **Phạm Bảo Huy** | **F01** đăng ký, đăng nhập, đăng xuất, xác minh, khôi phục và kiểm tra phiên.<br>**F02** đọc PDF/văn bản, tìm trong tài liệu, vị trí đọc, dấu trang, tải ngoại tuyến và đồng bộ.<br>**F03** hồ sơ, mục tiêu, tạo/chuyển không gian và cách ly dữ liệu.<br>**F04** thư mục, tệp, trạng thái tải, phiên bản và xóa/khôi phục.<br>**F05** quét nhiều trang, cắt/xoay/chỉnh góc, sắp xếp, tăng tương phản, OCR, sửa chữ và nhập thư viện. |
| **Nguyễn Hưng Thịnh** | **F06** trích xuất, chia đoạn, embedding, theo dõi chỉ mục, lập lại chỉ mục theo phiên bản và gỡ nguồn.<br>**F07** tạo tóm tắt AI, kiểm tra nguồn, chỉnh sửa, lưu phiên bản và chuyển sang tạo học liệu.<br>**F08** tìm kiếm ngữ nghĩa, lọc, mở đúng nguồn, lịch sử và kho điểm đánh dấu/ghi chú dùng chung.<br>**F09** kế hoạch tuần/tháng, ưu tiên, thời lượng, thời hạn, dời lịch, hoàn thành và nhắc lịch.<br>**F10** cây kiến thức, quan hệ tiên quyết, gắn học liệu, lưu vị trí nút và trạng thái học. |
| **Lê Hoàng Nhật Anh** | **F11** sinh flashcard AI theo số lượng/độ khó/kiểu câu, kiểm tra trùng, trích dẫn và duyệt.<br>**F12** quản lý bộ thẻ, tag, phiên bản, sửa hàng loạt, đổi thứ tự, nhập/xuất và xử lý trùng hoặc sai nguồn.<br>**F13** phiên học, bốn mức đánh giá, tự lưu, lịch ôn, hàng đợi và nhắc ôn.<br>**F14** luyện nghe/nói với TTS/STT, sửa nội dung nhận dạng và lưu kết quả.<br>**F15** chọn học liệu, bố cục, xuất PDF hoặc định dạng nhập lại, theo dõi lỗi, lịch sử và tải lại. |
| **Lê Thành Công** | **F16** AI sinh câu hỏi, đáp án và giải thích theo cấu hình, kiểm tra và duyệt trước khi lưu.<br>**F17** ngân hàng câu hỏi, phân nhóm, tái sử dụng, xây đề, nguồn và phiên bản.<br>**F18** làm bài có thời gian, tự lưu, tiếp tục, nộp/khóa, chấm theo đáp án/rubric và lưu lượt làm.<br>**F19** phân tích câu sai, chủ đề yếu và lượt luyện lại.<br>**F20** giải đề chữ/ảnh bằng OCR, dùng RAG khi có nguồn, trình bày từng bước, LaTeX và trích dẫn, lưu/đánh dấu/xuất và chuyển sang F17. |
| **Trần Lê Đức Việt** | **F21** chat RAG nhiều lượt, streaming, thử lại/hủy, lịch sử và mở nguồn.<br>**F22** cấu hình vai trò, nguồn, phong cách, hướng dẫn, kiểm thử và chọn phiên bản trong F21.<br>**F23** tổng hợp tiến độ tuần/tháng từ lịch học, flashcard, bài kiểm tra và AI Tutor, đối chiếu mục tiêu và gợi ý ưu tiên.<br>**F24** quyền lợi gói, mức dùng AI/dung lượng, hạn mức backend, lịch sử và nâng cấp mô phỏng.<br>**F25** danh sách thiết bị, giới hạn tối đa 3 thiết bị hoạt động theo chính sách Premium, thu hồi từ xa và nhật ký. |

## 7. Danh sách 10 màn hình bổ sung đề xuất · Hạn chốt hai ngày trước khi nộp

Mỗi thành viên hoàn thiện 5 chức năng lõi trước khi chuyển sang hai màn hình bổ sung trong phạm vi tương ứng.

| Thành viên | Màn hình thứ 6 | Màn hình thứ 7 |
| --- | --- | --- |
| **Huy** | **Bản tải ngoại tuyến · F02.** Xem theo không gian học tập, quản lý bản tải trên thiết bị và thử tải lại khi lỗi. | **Rà soát bản quét nhiều trang · F05.** Sắp xếp/cắt/xoay trang, đối chiếu và sửa OCR rồi lưu thành tài liệu tìm được. |
| **Thịnh** | **Điều phối chỉ mục · F06.** Lọc tài liệu lỗi hoặc lỗi thời, yêu cầu lập chỉ mục lại, gỡ nguồn và xem trạng thái xử lý. | **Bộ sưu tập tri thức · F08.** Lưu, tổ chức và mở lại ghi chú/highlight từ trình đọc, AI giải bài và chat theo đúng nguồn. |
| **Nhật Anh** | **Nhập/xuất bộ thẻ · F12.** Xem trước nội dung nhập, xử lý lỗi định dạng và thẻ trùng trước khi ghi vào bộ đã chọn. | **Lịch sử xuất học liệu · F15.** Theo dõi trạng thái tác vụ nền, thử xuất lại khi lỗi và tải lại gói còn quyền truy cập. |
| **Thành Công** | **Soạn đề từ ngân hàng · F17.** Chọn, sắp xếp và tái sử dụng câu theo chủ đề/độ khó, lưu phiên bản đề. | **Kho bài giải đã lưu · F20.** Mở lại bài đã giải, truy cập bước đã đánh dấu, xuất bài hoặc chuyển vào ngân hàng qua API F17. |
| **Đức Việt** | **Kiểm thử và phiên bản trợ lý · F22.** Thử cấu hình với nguồn cho phép, lưu phiên bản và chọn phiên bản dùng trong F21. | **Lịch sử quyền lợi · F24.** Xem thay đổi quyền lợi, nâng cấp mô phỏng và kiểm tra hạn mức cập nhật qua backend. |

## 8. Quy ước tích hợp và nghiệm thu

- **Bắt đầu từ bản nền.** Cả nhóm clone `main`, tách nhánh theo chức năng và tự kiểm thử bằng bộ mẫu. Leader rà các thay đổi chung về Gradle, Navigation, dữ liệu và API. PR ghi cách chạy, dữ liệu đầu vào và kết quả mong đợi. [README bàn giao](../README.md)
- **Tài liệu và quyền.** Dùng chung mã tài liệu, phiên bản, không gian và vị trí trích dẫn. F08/F20/F21 mở đúng nội dung nguồn. Backend xác thực token và kiểm tra quyền trên từng tài liệu, kể cả khi nguồn bị thay hoặc xóa. [Hợp đồng tích hợp](contracts.md)
- **AI và tiến độ học.** F07/F11/F16/F20/F21 gọi qua backend dùng chung. Kiểm thử hủy luồng và hai yêu cầu đồng thời khi hạn mức còn một lượt. F09, F13, F18 và F20 phát sự kiện có mã ổn định để F23 loại trùng khi đồng bộ. F19 đọc kết quả lượt làm, F20 chuyển câu hỏi qua F17 và các luồng ghi chú dùng kho F08. Thanh toán dùng mô phỏng trong MVP theo đề xuất.
- **Kiến trúc và chất lượng.** Giữ Kotlin/Compose, Firebase, Room và WorkManager theo đề xuất. Dùng Coroutines/StateFlow trong ViewModel, RxJava/RxKotlin tại luồng tra cứu F08 và xử lý nền cho ảnh nhiều trang F05. Khi nghiệm thu, từng màn hình cần dữ liệu thật, kiểm tra đầu vào, trạng thái tải/trống/thành công/ngoại tuyến/lỗi và cách thử lại hoặc khôi phục phù hợp. Chạy lại các luồng bằng tiếng Việt và tiếng Anh trên bản tích hợp.
