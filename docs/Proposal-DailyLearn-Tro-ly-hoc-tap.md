# Proposal đồ án DailyLearn

**Học phần** CSC13009 · Mobile Application Development  
**Nhóm** 15 · Deadline Dodgers  
**Nền tảng** Android  
**Trạng thái** Bản đề xuất cập nhật để cả nhóm thống nhất và gửi giảng viên

## 1. Mục tiêu và phạm vi

DailyLearn giúp học sinh, sinh viên ôn tập từ tài liệu môn học trên điện thoại. Người dùng có thể nhập hoặc chụp tài liệu, đọc và hỏi trên đúng nguồn, tạo Flashcard, làm bài kiểm tra và luyện lại câu sai. Cộng đồng là nơi đặt câu hỏi, chia sẻ cách giải và tìm bộ thẻ để học. Thú cưng và chuỗi ngày học khuyến khích người dùng quay lại đều đặn.

Ứng dụng có bốn tab **Trang chủ**, **Trợ lý**, **Luyện tập** và **Cộng đồng**. Tài khoản mở ở màn hình chào hoặc từ ảnh đại diện. **Học thử** cho phép đọc tài liệu mẫu, học thẻ, làm đề mẫu và ghi nhận ngày học trên thiết bị. Đề mẫu do nhóm tự biên soạn giúp nghiệm thu trên bản cài mới khi ngắt mạng. Tạo đề AI là nguồn bổ sung cho người đã đăng nhập và có kết nối. Cộng đồng cần tài khoản và mạng.

**F** là mã nghiệp vụ và **MH** là mã màn hình. Nhiều nghiệp vụ có thể dùng cùng một màn hình. Các bước tải, báo lỗi, xác nhận và chia sẻ thuộc màn hình chứa chúng. Bản này có **31 mã F và 28 màn hình** trong toàn bộ phạm vi đề xuất. Trong đó, **26 màn hình** phục vụ các luồng chính, còn **2 màn chat** thuộc đợt mở rộng. Mỗi thành viên có ít nhất **5 màn hình nghiệp vụ** ngay trong phạm vi chính.

## 2. Chức năng, màn hình và phân công

| Thành viên | Phần phụ trách | Màn hình đề xuất |
| --- | --- | ---: |
| **Phạm Bảo Huy · 23120131** | Tài khoản, Học thử, tích hợp bản cài và khung đồng bộ | 5 |
| **Lê Thành Công · 23120222** | Trợ lý học tập và AI. Ưu tiên hỏi đúng PDF và mở trích dẫn, sau đó hoàn thiện giải bài, sinh thẻ nháp và API tạo đề. | 5 |
| **Trần Lê Đức Việt · 24120245** | Luyện tập, Flashcard, thi thử, quiz và sổ câu sai | 6 |
| **Lê Hoàng Nhật Anh · 23120209** | Cộng đồng hỏi đáp và Kho bộ ôn. Phụ trách điều khoản, báo cáo và quy trình duyệt nội dung trong đợt mở rộng. | 5 |
| **Nguyễn Hưng Thịnh · 23120200** | Hành trình học, thú cưng và nhắc học. Phụ trách chat học nhóm và gửi tệp trong đợt mở rộng. | 5 chính + 2 mở rộng |

### 2.1. Phạm Bảo Huy · Tài khoản và tích hợp bản cài

**5 màn hình**  
**MH-TK01** Đăng nhập và Học thử · **MH-TK02** Đăng ký · **MH-TK03** Khôi phục mật khẩu · **MH-TK04** Hồ sơ và bảo mật · **MH-TK05** Không gian học

| Mã F | Chức năng | Màn hình tương ứng |
| --- | --- | --- |
| **F-TK01** | Đăng ký, đăng nhập, đăng xuất, xác minh email và đặt lại mật khẩu. | MH-TK01–04 |
| **F-TK02** | Sửa hồ sơ, tạo hoặc chuyển không gian học, mở đúng dữ liệu theo chủ sở hữu. | MH-TK04–05, dùng chung MH-TL01 |
| **F-TK03** | Mở chế độ Học thử trên cùng APK và lưu tiến độ trong hồ sơ cục bộ riêng. | MH-TK01 → học liệu mẫu, Luyện tập và Trang chủ |
| **F-TK04** | Đồng bộ giữa thiết bị qua Room và Firestore. Xếp hàng thay đổi khi mất mạng và hiển thị trạng thái. | MH-TK04, tác vụ nền |

Huy phụ trách điều hướng chung, cấu hình Firebase và tích hợp APK Release. Với F-TK04, Huy làm khung đồng bộ và chọn dữ liệu ưu tiên để thử trên hai máy. Các thành viên tích hợp dữ liệu của nhóm mình. Kết quả và ngày học được gộp theo mã ổn định. Nếu hai máy sửa cùng thẻ, giữ hai phiên bản để người dùng chọn. Thao tác xóa được ghi nhận để các máy cập nhật cùng trạng thái.

### 2.2. Lê Thành Công · Trợ lý học tập

**5 màn hình chính**  
**MH-TL01** Thư viện tài liệu · **MH-TL02** Trình đọc PDF · **MH-TL03** Tra cứu trong thư viện · **MH-TL04** Hỏi và tóm tắt tài liệu · **MH-TL05** Giải bài tập

| Mã F | Chức năng | Màn hình tương ứng |
| --- | --- | --- |
| **F-TL01** | Nhập PDF hoặc chụp nhiều trang, rà OCR, tổ chức theo chủ đề và theo dõi tải lên, lập chỉ mục hoặc thử lại. | MH-TL01 → MH-TL02 |
| **F-TL02** | Đọc, tìm chữ, lưu vị trí và ghi chú. Chọn đoạn đã trích xuất của trang để hỏi hoặc tạo thẻ. | MH-TL02 → MH-TL04 hoặc MH-LT01 |
| **F-TL03** | Tra cứu từ khóa trên dữ liệu đã lưu, tìm theo ngữ nghĩa khi có mạng và mở đúng tệp, phiên bản, trang. Kiểm tra quyền với tài liệu cá nhân. | MH-TL03 → MH-TL02 |
| **F-TL04** | Hỏi và tóm tắt tài liệu có trích dẫn, giữ câu hỏi để thử lại khi lỗi. Bổ sung phản hồi hiện dần, nút dừng và sinh 10 thẻ nháp để người học duyệt trước khi lưu. | MH-TL02 ↔ MH-TL04, chuyển thẻ sang MH-LT01 |
| **F-TL05** | Giải bài từ chữ hoặc ảnh. Rà lại đề OCR, xem gợi ý rồi mở lời giải. Có thể chuyển nội dung sang thẻ hoặc bản nháp cộng đồng. | MH-TL05 → MH-TL02, MH-LT01 hoặc MH-CD03 |
| **F-TL06** | Cung cấp API sinh đề qua Gemini. Kiểm tra quyền nguồn, kiểm tra cấu trúc câu hỏi và trả trạng thái lỗi để Luyện tập cho thử lại. | Backend phục vụ MH-LT03 |

Công ưu tiên nghiệm thu luồng nhập PDF → lập chỉ mục → hỏi trên đúng tài liệu → mở trích dẫn. Giải bài và API sinh đề dùng chung phần kiểm tra quyền đối với PDF đã chọn. Khi hoàn thành chức năng hỏi trên tài liệu lập chỉ mục một phần, câu trả lời cần ghi rõ phạm vi trang được dùng.

### 2.3. Trần Lê Đức Việt · Luyện tập

**6 màn hình**  
**MH-LT01** Bộ thẻ · **MH-LT02** Ôn thẻ · **MH-LT03** Tạo và quản lý đề · **MH-LT04** Làm đề · **MH-LT05** Kết quả bài làm · **MH-LT06** Sổ câu sai

| Mã F | Chức năng | Màn hình tương ứng |
| --- | --- | --- |
| **F-FC01** | Tạo, sửa và xuất bộ thẻ. Nhận thẻ mẫu, thẻ nháp từ PDF, lời giải hoặc câu sai và bản sao từ Cộng đồng. Người dùng rà lại thẻ nháp trước khi lưu. | MH-LT01, nhận dữ liệu từ MH-TL02, MH-TL04–05, MH-LT06 hoặc MH-CD05 |
| **F-FC02** | Ôn nhanh tối đa 5 thẻ trong bộ đang chọn, ưu tiên thẻ đến hạn rồi đến thẻ mới. Hiện lịch ôn dự kiến theo mức nhớ và lịch sử, đưa thẻ vừa quên trở lại và lưu vị trí phiên. | MH-LT01 → MH-LT02 |
| **F-KT01** | Chọn PDF hoặc nhập chủ đề, cấu hình đề trắc nghiệm AI, xem trước, xác nhận và lưu đề hợp lệ. Khi lỗi, giữ cấu hình để thử lại hoặc mở đề mẫu. | MH-LT03, dùng API F-TL06 |
| **F-KT03** | Làm đề mẫu hoặc đề AI đã lưu. Chọn thời lượng, tự lưu, đánh dấu câu cần xem lại và tiếp tục lượt dở. | MH-LT03 → MH-LT04 |
| **F-KT04** | Chấm theo mã lựa chọn, hiện điểm và số câu đúng, sai, bỏ trống. Lưu nội dung của lượt khi nộp để có thể mở lại sau khi đề thay đổi. | MH-LT04 → MH-LT05 |
| **F-KT05** | Xem các câu đã trả lời sai trong đề thi thử, làm lại, tạo thẻ hoặc soạn bài hỏi cộng đồng. | MH-LT05 → MH-LT06, mở MH-LT04, MH-LT01 hoặc MH-CD03 |
| **F-KT06** | Học bộ 10 thẻ, làm quiz 10 câu ngoại tuyến và mở lại thẻ nguồn của câu sai từ kết quả. | MH-LT01 → MH-LT02 → MH-LT04 → MH-LT05 |

Bộ tính lịch ôn chạy trên thiết bị và dùng lịch sử của từng thẻ. Kiểm thử bằng đồng hồ giả lập để thấy hai thẻ có lịch sử khác nhau nhận khoảng ôn khác nhau. Lượt ôn lại trong phiên có thể cập nhật lịch theo quy tắc đã chốt. Phiên hoàn tất chỉ gửi một sự kiện học.

**Quy tắc thi thử đề xuất.** Lượt có hẹn giờ tạm dừng khi app vào nền và tiếp tục từ thời gian đã lưu. Hết giờ khi đang làm bài thì tự nộp. Lưu kết quả theo mã lượt làm để tránh nộp trùng. Câu bỏ trống hiện riêng trong kết quả. Đề AI được gắn nhãn để người học kiểm tra nội dung và đáp án trước khi sử dụng.

**Quy ước mã.** F-KT01 trong bản này là tạo đề AI. Kho đề mẫu dùng nội dung nhóm tự biên soạn và đóng gói sẵn cho Học thử. Công việc crawl và chuẩn hóa đề từ website của bản cũ được đưa ra khỏi danh mục bản này.

### 2.4. Lê Hoàng Nhật Anh · Cộng đồng hỏi đáp và chia sẻ

| Mã MH | Màn hình | Tác vụ chính |
| --- | --- | --- |
| **MH-CD01** | **Xem bài hỏi đáp** | Duyệt, lọc và mở bài. Đọc lời giải, bình luận, thả tim, chia sẻ hoặc lưu ngay trong luồng xem bài. |
| **MH-CD02** | **Bài đã đăng** | Tìm và quản lý câu hỏi hoặc lời giải của mình. |
| **MH-CD03** | **Soạn bài** | Đặt câu hỏi hoặc chia sẻ lời giải. Có thể nhận bản nháp từ sổ câu sai hoặc Trợ lý để rà lại trước khi đăng. |
| **MH-CD04** | **Bài đã lưu** | Tìm lại bài hữu ích, mở bài gốc hoặc bỏ lưu. |
| **MH-CD05** | **Kho bộ ôn cộng đồng** | Duyệt bộ thẻ công khai, xem trước và chọn **Thêm vào bộ thẻ của tôi**. |

| Mã F | Chức năng | Màn hình tương ứng |
| --- | --- | --- |
| **F-CD01** | Lọc bài theo môn và đăng câu hỏi hoặc chia sẻ lời giải. | MH-CD01 ↔ MH-CD03 |
| **F-CD02** | Bình luận, trao đổi cách giải và đánh dấu câu hỏi đã giải quyết. | MH-CD01, trạng thái hiện ở MH-CD02 |
| **F-CD03** | Thả hoặc bỏ tim và chia sẻ bài công khai qua Android. | MH-CD01 |
| **F-CD04** | Sửa hoặc xóa bài theo quyền tác giả và báo cáo bài hoặc bình luận. | MH-CD02 → MH-CD03, báo cáo từ MH-CD01 |
| **F-CD05** | Lưu bài và mở lại từ danh sách riêng. | MH-CD01 ↔ MH-CD04 |
| **F-CD06** | Công bố, xem trước và thêm bản sao của bộ thẻ cộng đồng. | Bắt đầu chia sẻ từ MH-LT01, xem và thêm tại MH-CD05 |

Nhật Anh phụ trách công bố và Kho bộ ôn. Việt phụ trách đọc dữ liệu bộ thẻ từ Luyện tập và lưu bản sao cho người nhận. Nội dung công khai giới hạn ở tên bộ, chủ đề và hai mặt thẻ mà tác giả đã xác nhận. PDF riêng, ghi chú và lịch ôn thuộc hồ sơ của người học. Kho báo **Đã thêm** sau khi lưu. Người nhận vào **Luyện tập → Bộ thẻ** để học và làm quiz trên bản sao.

#### Điều khoản và xử lý báo cáo · đợt mở rộng

| Mã F | Chức năng | Màn hình tương ứng |
| --- | --- | --- |
| **F-CD09** | Ghi nhận chấp thuận điều khoản chia sẻ theo phiên bản. Dùng quy trình chung để báo cáo bài, bình luận, tin nhắn hoặc tệp và chặn người dùng. Nhật Anh phụ trách nghiệp vụ và các thao tác trên bảng tin. Thịnh tích hợp các thao tác tương ứng trong chat. | MH-CD01, MH-CD03, MH-CD07 |
| **F-CD10** | Tiếp nhận báo cáo phía máy chủ, đưa nội dung vào hàng chờ duyệt, ghi quyết định và cập nhật trạng thái cho người liên quan. | Tác vụ nền và công cụ duyệt nội bộ. Trạng thái ở MH-CD01 hoặc MH-CD07. |

Nghiệm thu bằng trường hợp một tài khoản gửi lại cùng báo cáo và trường hợp ba tài khoản khác nhau cùng báo cáo một nội dung. Báo cáo trùng chỉ tính một lần. Ngưỡng đề xuất để thử tạm ẩn chờ duyệt là ba tài khoản. Người có quyền duyệt xác nhận quyết định xử lý. Dùng công cụ duyệt nội bộ trong đợt này.

### 2.5. Nguyễn Hưng Thịnh · Hành trình học, thú cưng và chat học nhóm

**5 màn hình**  
**MH-TC01** Trang chủ · **MH-TC02** Lịch ngày học · **MH-TC03** Chi tiết ngày học · **MH-TC04** Hành trình thú cưng · **MH-TC05** Nhắc giữ lửa

| Mã F | Chức năng | Màn hình tương ứng |
| --- | --- | --- |
| **F-TC01** | Ghi nhận ngày học từ phiên ôn có thẻ đã đánh giá hoặc bài đã nộp có câu trả lời. Mỗi hồ sơ tính một lần mỗi ngày sau khi kết quả đã lưu. | Sự kiện từ MH-LT02 hoặc MH-LT04, hiện tại MH-TC01–03 |
| **F-TC02** | Hiện lửa hôm nay, chuỗi liên tiếp và lịch theo tháng. Chọn ngày để xem hoạt động đã ghi. | MH-TC01 → MH-TC02 → MH-TC03 |
| **F-TC03** | Thú cưng đồng hành trên bản đồ sao. Mỗi ngày học tích lũy đóng góp một sao. Các mốc 1, 3, 7 và 14 ngày mở cảnh mới và giữ nguyên khi chuỗi bị ngắt. | MH-TC01 → MH-TC04 |
| **F-TC04** | Bật, tắt và chọn giờ nhắc. Khi đến lượt chạy, kiểm tra quyền thông báo và hôm nay đã thắp lửa hay chưa. | MH-TC05 → Luyện tập khi mở thông báo |

Một phiên học 10 thẻ chỉ lật thẻ sẽ ghi nhận ngày học khi người dùng nộp quiz có câu trả lời. Lịch đã ghi dùng ngày địa phương tại lúc hoàn thành. Chi tiết ngày hiển thị loại hoạt động đã lưu. Thịnh sở hữu phần Hành trình và nhận sự kiện hoàn thành từ Việt.

#### Chat học nhóm và gửi tệp · đợt mở rộng

**2 màn hình bổ sung**  
**MH-CD06** Danh sách chat · **MH-CD07** Phòng chat

| Mã F | Chức năng | Màn hình tương ứng |
| --- | --- | --- |
| **F-CD07** | Chat trực tiếp hoặc theo nhóm học, hiện tin chưa đọc và trạng thái gửi. Dùng mã tin ổn định khi gửi lại. Bổ sung thông báo đẩy sau khi chat chữ ổn định. | MH-CD06 → MH-CD07 |
| **F-CD08** | Gửi ảnh, PDF hoặc bộ thẻ theo giới hạn tệp. Người nhận có thể thêm PDF vào thư viện hoặc lưu bộ thẻ vào Luyện tập. | MH-CD07 → MH-TL01 hoặc MH-LT01 |

Thịnh triển khai theo thứ tự chat chữ, gửi tệp, rồi tích hợp điều khoản và báo cáo với Nhật Anh. Khi kiểm thử gửi lại do mất mạng, cùng một tin nhắn phải xuất hiện một lần. Giới hạn tệp và quyền truy cập hội thoại dùng cấu hình đã thống nhất với Huy.

## 3. Luồng học 10 Flashcard và làm quiz 10 câu

1. Vào **Luyện tập → Bộ thẻ**. Chọn 10 thẻ hoàn chỉnh từ bộ mẫu, bộ cá nhân hoặc bộ vừa thêm từ Cộng đồng. Với bộ lớn hơn 10 thẻ, dùng 10 thẻ đầu theo thứ tự của bộ cho bản đầu.
2. Chọn **Học bộ 10 thẻ**, xem mặt sau của cả 10 thẻ rồi bấm **Làm bài trắc nghiệm**. Bộ cần ít nhất 4 đáp án khác nhau sau khi chuẩn hóa khoảng trắng và chữ hoa, chữ thường.
3. App tạo đúng 10 câu, mỗi thẻ thành một câu có một đáp án đúng và ba đáp án nhiễu lấy từ các thẻ khác. App lưu câu hỏi, phương án và nguồn của lượt khi bắt đầu để tiếp tục được sau khi đóng mở.
4. Người học nộp bài, xem điểm và bấm **Mở lại thẻ này** ở câu sai. Kết quả giữ nội dung của lượt bắt đầu. Nếu thẻ còn trong bộ thì mở thẻ hiện tại, nếu thẻ đã xóa thì báo trạng thái. Câu sai của quiz từ thẻ được ôn tại đây. Sổ câu sai dùng cho đề thi thử.

Luồng này tạo và chấm quiz trên thiết bị. **Kho bộ ôn cộng đồng** phục vụ xem trước và thêm bộ thẻ. Toàn bộ phần học và làm bài diễn ra trong **Luyện tập**.

## 4. Điểm bàn giao để làm song song

| Nhóm phối hợp | Nội dung bàn giao |
| --- | --- |
| **Huy ↔ cả nhóm** | Định danh tài khoản và Học thử, trạng thái phiên, cấu hình Firebase và điều hướng. Dùng hồ sơ mẫu trong lúc triển khai độc lập. |
| **Công ↔ Việt** | Đề AI gồm mã đề, phiên bản, câu hỏi, lựa chọn có mã, đáp án đúng, giải thích và nguồn nếu có. Thẻ nháp gồm hai mặt và tham chiếu nguồn. Việt lưu dữ liệu và thực hiện luồng người dùng. |
| **Công ↔ Nhật Anh** | Trợ lý chuyển nội dung lời giải người dùng đã chọn sang bản nháp ở màn Soạn bài. Người dùng rà lại rồi quyết định đăng. |
| **Việt ↔ Nhật Anh** | Bản chụp bộ thẻ chia sẻ gồm tên, chủ đề và hai mặt thẻ. Sau khi thêm, bản sao có mã riêng và thuộc người nhận. |
| **Việt ↔ Thịnh** | Việt phát sự kiện hoàn thành để Hành trình ghi ngày học. Thịnh chuyển bộ thẻ nhận qua chat đến luồng nhập bộ thẻ của Việt. |
| **Nhật Anh ↔ Thịnh** | Nhật Anh cung cấp trạng thái chấp thuận điều khoản và quy trình nhận, duyệt báo cáo. Thịnh gửi mã hội thoại, mã nội dung và loại nội dung từ Phòng chat. Hai bên dùng dữ liệu mẫu để triển khai trước khi ghép. |
| **Thịnh ↔ Công** | Khi người nhận chọn **Thêm vào thư viện**, Phòng chat chuyển tệp PDF được phép đọc sang luồng nhập tài liệu của Trợ lý. Công tiếp tục xử lý tài liệu từ thư viện. |

## 5. Thứ tự triển khai và nghiệm thu

- **Đợt 1 · Luồng chính.** Hoàn thành 26 màn hình chính trên cùng APK. Kiểm tra Học thử ngoại tuyến với PDF, bộ thẻ và đề mẫu. Dùng PDF cá nhân để hỏi và mở đúng nguồn. Demo hai tài khoản đăng hỏi đáp, chia sẻ bộ thẻ, thêm vào Luyện tập, học 10 thẻ và làm quiz 10 câu. Đóng mở app để đối chiếu dữ liệu và kiểm tra thắp lửa một lần trong ngày.
- **Đợt 2 · Mở rộng sau khi luồng chính ổn định.** Công và Việt ghép tạo đề AI, Công hoàn thiện sinh thẻ nháp và OCR, Huy tích hợp khung đồng bộ. Thịnh triển khai chat chữ rồi gửi tệp. Nhật Anh triển khai điều khoản và duyệt báo cáo, sau đó ghép các điểm vào trên Phòng chat với Thịnh.
- **Kiểm thử đợt 2.** Kiểm tra lỗi Gemini và thử lại với Công, gửi tin và tệp bằng hai tài khoản với Thịnh, báo cáo trùng và duyệt nội dung với Nhật Anh. Dùng cùng một hồ sơ để kiểm tra đồng bộ và dùng hai hồ sơ để kiểm tra cách ly dữ liệu.
- **Công nghệ.** Kotlin, Jetpack Compose và ViewModel cho giao diện. Room lưu dữ liệu theo hồ sơ. CameraX và ML Kit xử lý ảnh, WorkManager xử lý tải, đồng bộ và nhắc học. Firebase Auth, Firestore và Storage phục vụ dữ liệu online. Backend Python kiểm tra quyền nguồn trước khi gọi Gemini. Tài khoản Học thử dùng dữ liệu cục bộ. Nhóm nghiệm thu bản APK Release trên điện thoại.

Nhóm đề nghị giảng viên xác nhận phạm vi **26 màn hình chính và 2 màn hình mở rộng** trước khi chốt cam kết bàn giao. Các quy tắc thời gian, nhắc học, giới hạn tệp và đồng bộ trong tài liệu là phương án triển khai để nhóm đối chiếu trong quá trình kiểm thử.
