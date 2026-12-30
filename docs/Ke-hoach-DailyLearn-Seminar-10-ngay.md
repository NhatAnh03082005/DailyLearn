# DailyLearn · Kế hoạch Seminar 10 ngày và nộp đồ án

> Kế hoạch lịch sử của seminar. Phạm vi đồ án, mã yêu cầu và phân công hiện tại theo [proposal mới](Proposal-DailyLearn-Tro-ly-hoc-tap.md).

**Nhóm 15 · Deadline Dodgers · CSC13009 – Mobile Application Development**

Ngày 1 là ngày bắt đầu theo lịch nhóm. Các số ngày trong tài liệu đều tính từ mốc này. Phạm vi cuối kỳ theo đề xuất của nhóm gồm 25 chức năng F01–F25 và 10 màn hình bổ sung đề xuất, với 7 màn hình mỗi người.

## Hai deadline cần nhớ

| Deadline | Hạn | Phần cần hoàn thành |
| --- | --- | --- |
| **Chốt phần làm cho seminar** | **Cuối Ngày 8** là hạn nội bộ. **Ngày 9** tổng duyệt và sửa lỗi cản trở demo. **Ngày 10** trình bày với giảng viên. | APK demo có **15/25 chức năng chạy được luồng cơ bản (60%)** và giao diện xem được cho **10 chức năng nâng cao**. Kèm slide tiến độ, minh chứng và phương án dự phòng. Xem mục 1–4. |
| **Nộp đồ án cuối kỳ** | **Khoảng Ngày 30** theo khung kế hoạch. Ngày và giờ nộp chính thức theo thông báo của giảng viên. | F01–F25, 10 màn hình bổ sung đã chốt, APK, backend demo, dữ liệu mẫu, báo cáo và kết quả kiểm thử. Xem mục 5–8. |

**Ngày seminar và ngày/giờ nộp chính thức** được leader điền vào bảng này khi xác nhận lịch lớp. Mốc Ngày 8 và Ngày 25 là hạn nội bộ của nhóm.

## 1. Mục tiêu seminar

**Bản demo Android đạt mục tiêu 60% khi ít nhất 15 trong 25 mã F01–F25 vượt qua ca nghiệm thu cơ bản trên APK tích hợp.** Mỗi mã tính một lần. Một ca đạt khi người dùng hoàn thành thao tác, thấy kết quả đúng và dữ liệu được lưu hoặc tải lại nếu nghiệp vụ yêu cầu. Các tính năng cần dịch vụ dùng Firebase/backend môi trường demo. Bộ PDF, thẻ và đề mẫu có thể cấp sẵn. Phản hồi giả lập hoặc màn hình xem trước không được tính là ca đã đạt. Tỷ lệ này đo độ phủ luồng cơ bản ở seminar. Mốc nghiệm thu đủ 35 màn hình thuộc bản nộp.

**10 chức năng nâng cao** có giao diện điều hướng được từ 5 nhóm của app. Màn hình thể hiện bố cục và dữ liệu minh họa, gắn nhãn **“Xem trước · Đang phát triển”**. Nút thực thi có thể tắt hoặc thông báo trạng thái. Logic lưu dữ liệu, xử lý nghiệp vụ và gọi dịch vụ của các mục này triển khai sau seminar.

Luồng demo chính là **đăng nhập → mở thư viện → tải hoặc chọn PDF mẫu → tìm đoạn đã lập chỉ mục → mở đúng trang nguồn → ôn flashcard → làm bài kiểm tra ngắn → xem AI giải bài hoặc hỏi đáp theo tài liệu**. Dùng các màn hình xem trước để giới thiệu những phần sẽ hoàn thiện tiếp.

Dùng một tài khoản demo đã tạo trên Firebase Auth, một không gian học thử của tài khoản đó và một PDF 2–3 trang có văn bản chọn được, chẳng hạn tài liệu Toán về đạo hàm. Chuẩn bị một truy vấn tìm nguồn, một bộ thẻ ngắn và một bài giải có kết quả đối chiếu. Mỗi người có một đầu ra nhỏ có thể kiểm thử riêng với dữ liệu mẫu. Khi trình bày, đăng nhập bằng tài khoản demo để vào luồng chính. Có thể dùng PDF đã lập chỉ mục nếu cần và ghi rõ bước nào đã chuẩn bị trước.

## 2. Phân công song song cho seminar · Hạn cuối Ngày 8

| Thành viên | 3 chức năng thao tác được | 2 màn hình xem trước | Ca kiểm tra để tính đạt |
| --- | --- | --- | --- |
| **Phạm Bảo Huy · F01–F05** | **F01** đăng ký, đăng nhập, đăng xuất bằng email/mật khẩu qua Firebase Auth. **F02** mở một PDF trong trình đọc và chuyển trang. **F04** tải một PDF, lưu thông tin và hiện trong thư viện của tài khoản. | **F03** giao diện hồ sơ và nhiều không gian học. **F05** giao diện quét và rà soát OCR. | Tạo tài khoản, đăng xuất/đăng nhập lại. Tải PDF, kiểm tra tệp thuộc thư viện của đúng tài khoản, rồi mở và chuyển giữa hai trang. Dùng một không gian mặc định để chạy luồng cơ bản. |
| **Nguyễn Hưng Thịnh · F06–F10** | **F06** lập chỉ mục PDF có lớp văn bản. **F08** tìm đoạn và mở nguồn theo số trang. **F09** tạo một việc học có ngày, đánh dấu hoàn thành và lưu trạng thái. | **F07** giao diện cấu hình và xem tóm tắt AI. **F10** giao diện cây kiến thức. | PDF đã lập chỉ mục trả đúng đoạn và số trang với truy vấn mẫu. Việc học còn trạng thái sau khi mở lại app. |
| **Lê Hoàng Nhật Anh · F11–F15** | **F12** mở bộ thẻ, thêm hoặc sửa một thẻ và lưu. **F13** lật thẻ, chọn mức nhớ, lưu lần ôn tiếp theo. **F15** xuất một bộ thẻ thành tệp PDF có thể mở. | **F11** giao diện sinh flashcard bằng AI. **F14** giao diện luyện giọng nói và xem bản chép lời. | Mở lại app thấy thẻ đã chỉnh và lịch ôn của thẻ. Mở được tệp xuất và thấy nội dung bộ thẻ. |
| **Lê Thành Công · F16–F20** | **F17** thêm hoặc sửa một câu hỏi trong ngân hàng và lưu. **F18** làm đề trắc nghiệm ngắn, nộp và chấm điểm. **F20** ưu tiên giải một đề nhập bằng chữ qua backend, hiển thị từng bước và nguồn khi có tài liệu. | **F16** giao diện sinh đề AI. **F19** giao diện phân tích câu sai và luyện lại. Phần giải bằng ảnh trong F20 cũng để xem trước. | Tải lại câu hỏi đã lưu, nộp đề mẫu và đối chiếu điểm. Chạy một yêu cầu giải bài thật, kiểm tra lời giải và nguồn nếu có. |
| **Trần Lê Đức Việt · F21–F25** | **F21** hỏi đáp một lượt qua backend và mở nguồn. **F22** lưu và tải lại tên hoặc kiểu trả lời của một trợ lý. **F23** hiện số thẻ đã ôn và bài đã nộp từ sự kiện học. | **F24** giao diện gói và hạn mức. **F25** giao diện thiết bị và phiên. | Chat trả lời và mở đúng trang nguồn. Mở lại thấy cấu hình trợ lý. Thực hiện một lượt ôn hoặc nộp bài và xác nhận bộ đếm thay đổi. |

Công phụ trách kết nối mô hình dùng chung trong phần AI giải bài. Mỗi chủ chức năng chịu trách nhiệm về prompt, xử lý kết quả và kiểm thử luồng của mình khi tích hợp các tính năng AI khác. Leader điều phối ghép bản chung và rà khối lượng ngày 4 để có thể chuyển các phần việc như giao diện, dữ liệu thử hoặc kiểm thử khi một người bị quá tải.

Huy có thể kiểm thử F01/F04 với Firebase Emulator Suite và PDF mẫu khi Thịnh làm chỉ mục. Công và Việt dùng đoạn truy xuất mẫu để làm UI và thử tích hợp riêng trước khi kết nối RAG. Việt dùng sự kiện mẫu để triển khai F23, rồi đối chiếu với sự kiện thật từ Nhật Anh và Công khi ghép APK.

## 3. Lịch 10 ngày

| Ngày | Việc cần làm | Mốc kiểm tra |
| --- | --- | --- |
| **1** | Leader bàn giao repo build được, Navigation với 5 điểm vào, hợp đồng phiên/metadata/trích dẫn/API AI, PDF/JSON mẫu và cấu hình debug. Chốt câu hỏi, thiết bị và kịch bản seminar. | Một thành viên clone sạch, build APK và mở đủ 5 điểm vào bằng dữ liệu mẫu. Sau đó cả nhóm tách nhánh cùng lúc. |
| **2–4** | Mỗi người ưu tiên luồng chính và tự thử bằng bộ mẫu. Huy nối Auth với thư viện, Thịnh thử PDF, Nhật Anh thử lưu lịch ôn, Công thử giải bài, Việt thử chat và sự kiện học. Dựng sẵn điểm vào cho các màn hình xem trước. | Cuối Ngày 4, mỗi người có ít nhất một ca cơ bản chạy riêng và biết còn vướng gì để ghép. |
| **5–6** | Ghép cả 5 phần lên APK chung. Nối đăng nhập, thư viện, lập chỉ mục, mở nguồn và AI. Ghép sự kiện từ ôn thẻ/làm bài sang tiến độ. Mỗi người hoàn tất các ca còn lại và hai giao diện xem trước của mình. | Cuối Ngày 6 có APK tích hợp đầu tiên. Đánh dấu kết quả ban đầu cho từng mã trong nhóm 15 ca. |
| **7** | Mỗi người kiểm tra 3 ca trên cùng APK. Thử mở 10 màn hình xem trước từ dấu điều hướng của app. Sửa lỗi cản trở ca nghiệm thu trước. | Bảng tiến độ ghi theo mã F với trạng thái **Đạt cơ bản**, **Chưa đạt**, hoặc **Xem trước**. Có bằng chứng cho các ca đạt. |
| **8** | Chốt APK và dữ liệu demo. Chuẩn bị slide tiến độ, sơ đồ app và video dự phòng. | Mục tiêu **ít nhất 15/25 ca cơ bản đạt** và **10 màn hình xem trước mở được**. Báo số ca thực tế nếu còn thiếu. |
| **9** | Tổng duyệt, bấm giờ và sửa lỗi chặn trình bày. Kiểm tra phương án dùng PDF đã lập chỉ mục và video dự phòng khi mạng lỗi. | Người trình bày chạy hết một lượt từ màn hình mở app đến báo cáo tiến độ. |
| **10 · Seminar** | Giới thiệu mục tiêu, trình diễn luồng học từ tài liệu, báo cáo phần đã chạy và trình bày mốc tiếp theo. | Có APK, slide, dữ liệu demo và đường dẫn tới minh chứng. Ghi lại phản hồi của giảng viên để cập nhật kế hoạch. |

## 4. Cách trình bày tiến độ

- **Mở đầu:** Giới thiệu nhu cầu học từ tài liệu cá nhân và chỉ ra 5 nhóm chức năng trên sơ đồ app.
- **Demo:** Bắt đầu ở màn hình đăng nhập. Dùng tài khoản đã tạo sẵn để vào thư viện, rồi dùng cùng một PDF để tìm đoạn, mở nguồn, ôn thẻ và xem AI giải bài. Có thể trình diễn đăng ký nếu đủ thời lượng. Nếu chat đã ghép ổn định, trình diễn một lượt ngắn để minh họa điểm khác giữa hỏi đáp tài liệu và giải bài.
- **Báo cáo:** Ghi số ca đạt trên APK, chẳng hạn **15/25 luồng cơ bản**, và liệt kê các màn hình xem trước. Với mỗi ca chưa đạt, ghi phần chạy được và điểm còn vướng. Màn hình chỉ chạy dữ liệu giả lập ghi rõ là xem trước.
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


## 9. Checklist tiến độ đã làm

Checklist này phản ánh trạng thái trên nhánh feat/community-draft-composer. Mỗi mục được đánh dấu hoàn thành khi đã có code và ca kiểm tra tương ứng.

### Nền tảng và tài khoản

- [x] Cấu trúc Android Kotlin/Compose, Room và quy ước chung đã có trong repo.
- [x] Đăng ký, đăng nhập, đăng xuất và cách ly dữ liệu tài khoản cơ bản.
- [x] Hai ca FirebaseAccountFlowTest đạt 2/2 sau khi cập nhật selector theo giao diện Trang chủ hiện tại.
- [ ] Nối đầy đủ composition root và điều hướng tài khoản vào APK Release đã ký.
- [ ] Đồng bộ Room/Firestore, hàng đợi khi mất mạng và xử lý xung đột giữa hai thiết bị.

### Luyện tập và học liệu

- [x] F12 thêm/sửa flashcard và lưu dữ liệu.
- [x] F13 ôn flashcard với bốn mức đánh giá và lưu lịch ôn.
- [x] F15 xuất bộ flashcard thành PDF, chọn nơi lưu và kiểm tra tiếng Việt.
- [x] Quiz 10 câu từ 10 flashcard chạy ngoại tuyến.
- [x] Sự kiện hoàn thành ôn thẻ và làm bài có kiểm tra chống ghi trùng ở phần cục bộ.
- [ ] Nối sink F23 thật trên host tích hợp.
- [ ] Nối sinh flashcard AI, sinh đề AI và giải bài AI vào host chung có quota.
- [ ] Hoàn thiện F19 phân tích câu sai và luyện lại theo dữ liệu lượt làm.

### Cộng đồng hỏi đáp và Kho bộ ôn

- [x] C3 mở màn soạn bằng draftId.
- [x] Sửa nháp rồi thoát không đăng bài.
- [x] Chỉ đăng bài sau khi người dùng xác nhận.
- [x] Bảng tin đọc được bài hỏi và lời giải giữa hai tài khoản.
- [x] C4 xem trước bộ thẻ, công bố snapshot và thêm bản sao vào Luyện tập.
- [x] F-CD03 thả/bỏ thích và chia sẻ bài.
- [x] F-CD05 lưu bài, xem bài đã đăng, xem bài đã lưu và bỏ lưu.
- [x] Điều khoản, báo cáo, chặn và hàng đợi kiểm duyệt cho bài hoặc bình luận.
- [ ] F-CD02 thêm trạng thái câu hỏi đã được giải quyết.
- [ ] F-CD04 sửa/xóa bài theo quyền tác giả.
- [ ] Nối F-CD09/F-CD10 vào phòng chat.
- [ ] F-CD07 chat chữ và F-CD08 gửi ảnh, PDF hoặc bộ thẻ.
- [ ] Hoàn thiện C7 thêm PDF nhận từ chat vào thư viện.

### Kiểm thử đã chạy

- [x] Backend Cộng đồng đạt 11/11 ca ở lượt kiểm tra F-CD05.
- [x] Backend Cộng đồng đạt 10/10 ca ở lượt kiểm tra F-CD03.
- [x] Build assembleDebug và assembleDebugAndroidTest đạt cho các thay đổi Cộng đồng.
- [x] Lint report Debug ghi nhận 0 lỗi.
- [x] Các commit nhỏ của F-CD03 và F-CD05 đã được push lên PR #38.
- [ ] Chạy lại toàn bộ hồi quy trên APK Release có tài khoản.
- [ ] Chạy kiểm thử hai locale Việt và Anh trên bản tích hợp cuối.
- [ ] Chốt bằng chứng 35 màn hình cho bản nộp.

### Màn hình bổ sung trước hạn nộp

- [ ] Huy · Bản tải ngoại tuyến và rà soát bản quét nhiều trang.
- [ ] Thịnh · Điều phối chỉ mục và bộ sưu tập tri thức.
- [ ] Nhật Anh · Nhập/xuất bộ thẻ và lịch sử xuất học liệu.
- [ ] Công · Soạn đề từ ngân hàng và kho bài giải đã lưu.
- [ ] Việt · Kiểm thử phiên bản trợ lý và lịch sử quyền lợi.

### Quy tắc thực hiện tiếp

- [ ] Mỗi task nhỏ phải có test riêng trước khi commit.
- [ ] Task đạt mới được commit và push lên nhánh riêng.
- [ ] Dọn dữ liệu test và tệp tạm của từng lượt trước khi chuyển task.
- [ ] Không merge vào main cho tới khi các bên liên quan review và cổng chất lượng đạt.
