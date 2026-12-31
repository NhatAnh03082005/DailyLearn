# Bàn giao thử nghiệm F-CD08: tệp và bộ thẻ trong chat

Nhánh `feat/chat-attachments` phát triển tiếp từ F-CD07. Đây là bản tích hợp thử, **chưa phải xác nhận P11/P12 và chưa được triển khai Firebase Rules**. Không coi việc build Release thành công là có lối vào chat trong Release: host Release hiện chưa được Huy nối phiên đăng nhập và điều hướng chat.

## Luồng cho người dùng

1. Đăng nhập, vào **Chat học nhóm**, mở một phòng mà mình là thành viên.
2. Chọn **Đính kèm**, chọn PDF, JPEG, PNG hoặc WebP. Sau khi app kiểm tệp và tải lên, tin xuất hiện trong phòng. Tệp chưa gửi được nằm trong hàng chờ, có **Thử lại** hoặc **Xóa khỏi hàng chờ**; xóa ở đây chỉ xóa hàng chờ trên máy, không thu hồi tin đã được server ghi.
3. Người nhận chọn **Mở** để mở bằng ứng dụng tương thích trên thiết bị. Với PDF có thêm **Thêm PDF vào thư viện**. Kết quả mới đưa vào hàng đợi tải của thư viện; không đồng nghĩa đã tải hoặc lập chỉ mục xong.
4. Chọn **Bộ thẻ**, chọn bộ và xem toàn bộ câu hỏi/đáp án trước khi gửi. Người nhận có thể xem và chọn **Thêm vào Luyện tập**. Bộ thẻ được sao chép sang workspace của người nhận; dữ liệu riêng như lịch ôn, trích dẫn và ID thẻ gốc không được app đưa vào bản chụp.

Lúc bắt đầu gửi hoặc nhận cần mạng để kiểm tra quyền thành viên với server. Bản này chưa tự gửi nền; mở lại phòng và nhấn thử lại tin trong hàng chờ. Chưa có cơ chế thu hồi tin/tệp hoặc dọn tự động object tải lên nhưng chưa công bố.

## Đề nghị Huy và các bên liên quan xem P11/P12

- **P11 chưa chốt**: giới hạn **10 MiB mỗi PDF/ảnh chỉ là giá trị thử nghiệm do Thịnh chọn**, đang được áp ở client và Rules. Không tự suy ra đây là quyết định chính thức của nhóm. Thư viện có giới hạn riêng 10 MiB/100 trang; chat chỉ kiểm định dạng đầu tệp và dung lượng, C7 tiếp tục kiểm PDF đầy đủ.
- Đề xuất P12: object ở `studyChatAttachments/{conversationId}/{messageId}/{attachmentId}/{senderUid}`. Chỉ thành viên hiện tại được truy cập; người gửi chỉ tạo object một lần, người nhận chỉ đọc object đã được gắn với tin. Firestore ghi tin và tăng sequence trong cùng transaction; tin chữ cũ vẫn đọc và ghi theo cấu trúc cũ. Bản chụp bộ thẻ được ghi trong document tin nên chịu giới hạn kích thước document của Firestore; đây là giới hạn kỹ thuật, không phải giới hạn nghiệp vụ được nhóm chốt.
- Xem lại Rules, mô hình mời/rời phòng, cấp quyền Firestore cho Storage Rules khi triển khai, vận hành dọn object mồ côi, chi phí, chính sách lưu giữ và D09 **trước merge/triển khai**. Không đưa Rules thử nghiệm lên production khi chưa thống nhất. Rules kiểm cấu trúc ngoài cùng của bộ thẻ; client kiểm từng thẻ và chỉ xuất các trường C4. Rules hiện **không đảm bảo kiểm từng trường của mọi phần tử** do giới hạn biểu thức Rules: cần nhóm đánh giá biện pháp server tin cậy/thiết kế khác nếu yêu cầu cưỡng chế schema C4 đối với client tùy biến.
- Route thử nghiệm nối trong `AppNavHost.kt`. `GroupChatModule.create(...)` tạo chat; `GroupChatModule.files(context, session, chat)` nối tệp, C7 và adapter bộ thẻ. Huy cần cấp đúng `StudySession` ứng với Firebase UID hiện tại, hủy ViewModel khi đổi phiên/workspace, và nối route tương đương vào host Release. FileProvider mới chỉ cấp URI tạm cho file đã tải vào cache riêng.

## Đề nghị Công kiểm C7

Chat kiểm thành viên online, đọc lại tin từ server, tải file qua Storage Rules, kiểm MIME, dung lượng, chữ ký đầu tệp và SHA-256, rồi chuyển bản sao trực tiếp trong `cacheDir/chat-attachments` cho `AttachmentDocumentImporter.import`. C7 vẫn kiểm phiên, PDF thực, số trang và tạo bản sao của người nhận. Chat xóa file tạm sau khi gọi. ID nhập và bộ ID hội thoại/tin/tệp ổn định khi bấm lại; C7 quyết định trùng theo quy ước hiện tại. Hãy cùng thử PDF thực, PDF sai định dạng, tệp vượt 100 trang, nhập lại và tài khoản ngoài phòng.

## Đề nghị Việt kiểm C4/C5

Adapter trong `GroupChatModule` tạm dùng `DeckStore.read` và `DeckStore.import`, với `DeckImportSource.CHAT`. ID nhập ổn định được tạo từ cặp ID hội thoại/tin; mỗi bản sao được `DeckStore` quản lý theo UID và workspace người nhận. Cần thống nhất P03/P07 và D09 trước merge; không xem định dạng UUID tạm là quyết định chung. Nhờ Việt thử bộ có nhiều thẻ, nhập hai lần, xóa bản sao rồi nhập lại và học/quiz bằng bản sao. Chưa có quyết định nghiệp vụ về giới hạn trên cho số thẻ.

## Kiểm thử và các điểm cần tiếp tục

Ba ca Android/Firebase Emulator của nhánh kiểm Storage/Firestore với thành viên và người ngoài, từ chối đọc object chưa công bố và ghi đè, gửi lại cùng ID, lưu outbox tách theo UID/workspace, cùng luồng gửi PDF, ảnh PNG tạo trong test và bộ thẻ qua repository. Luồng tích hợp cũng gọi C7 thật, chờ tài liệu được tải lên thư viện, gọi `DeckStore` thật và kiểm bản sao; nhập lặp được kiểm ở cả hai. Các ca dùng proxy ngắt rồi khôi phục Firestore và Storage: file đã tải hoặc chưa tải cùng bộ thẻ giữ nguyên mã, được gửi lại và chỉ tạo một tin. Một ca khác cắt Storage sau khi dữ liệu của file 2 MiB bắt đầu truyền, rồi xác nhận gửi lại thành công. Đây vẫn chưa thay cho kiểm thủ công toàn bộ giao diện, đổi phiên, ảnh thực tế và tệp sát giới hạn trên thiết bị thật.

Lượt test package chat trước các ca bổ sung chạy 10 ca: 9 ca hoàn thành, một ca cắt mạng của chat chữ bỏ qua do chưa bật proxy; ca đó sau đó đã chạy riêng và đạt. Unit test, build Debug và Release, lint Debug, kiểm kiến trúc và 16 schema đã đạt.

Test giao diện chạy riêng 4/4 ca, trong đó có chọn và xem trước bộ thẻ, gửi bộ thẻ, thêm PDF và thêm bộ thẻ nhận được; ca giao diện dùng repository giả. Một lượt Gradle ban đầu báo không tải được lớp test, sau khi cài lại APK và chạy lại thì cả chạy trực tiếp lẫn Gradle đều đạt.

Ví dụ thử cục bộ: chạy Firebase Emulator theo `handoff-group-chat-text.md`, `adb reverse` các cổng 9099/8080/9199, cài Debug có `firebaseAuth=true`, tạo hai tài khoản và một tài khoản ngoài phòng. Không dùng dữ liệu thật hoặc credential production cho các ca Rules thử nghiệm.

Để chạy lại các ca cắt mạng tự động, cài APK Debug và Android test, đặt `ANDROID_HOME` và `ANDROID_SERIAL`, sau đó chạy `python tools/test_chat_network.py --attachments` (Firestore), `python tools/test_chat_network.py --storage` (Storage trước khi tải) và `python tools/test_chat_network.py --mid-upload` (Storage giữa lúc tải). Công cụ xóa logcat trên emulator được chọn và tạm đổi `adb reverse`; nó khôi phục cấu hình reverse ban đầu sau mỗi lượt.
