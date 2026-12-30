# Kế hoạch triển khai chat học nhóm và gửi tệp

Phạm vi: F-CD07 và F-CD08 trong proposal. Đây là kế hoạch kỹ thuật để bắt đầu triển khai, không phải quyết định thay thế các mục còn mở trong `DECISIONS.md`.

## Mục tiêu trải nghiệm

Người học đăng nhập, mở danh sách hội thoại, chọn một cuộc trò chuyện trực tiếp hoặc nhóm, rồi gửi và nhận tin nhắn. Người nhận thấy tin chưa đọc; người gửi thấy trạng thái gửi và có thể thử lại khi gặp lỗi. Sau khi chat chữ hoạt động ổn định, người học có thể chia sẻ ảnh, PDF hoặc bộ thẻ và sử dụng lại tài liệu được chia sẻ.

## Hiện trạng trên main

- Chưa có tính năng chat giữa người dùng; chat với trợ lý AI là tính năng khác.
- Firestore và Storage Rules hiện chỉ cho tài khoản truy cập nhánh `users/{ownerId}/...` của chính mình; không thể dùng nguyên các rules này cho một cuộc hội thoại có nhiều thành viên.
- Cổng nhận PDF C7 `AttachmentDocumentImporter` đã có. Chat phải xác minh thành viên, tải PDF qua Storage Rules vào cache riêng của ứng dụng rồi mới gọi cổng. Thư viện giới hạn PDF nhập vào là 10 MiB và 100 trang; đây không tự động là giới hạn gửi tệp trong chat.
- `main` đã có `DeckStore` của Việt với thao tác nhập C4 và nguồn `CHAT`. Cổng hiện nằm trong `feature/flashcard/domain`, còn P03 về hợp đồng xuyên tính năng; cần phối hợp với Việt trước khi nối từ chat.
- P11 (giới hạn tệp chat), P07 (định dạng ID chung), P08 (điều hướng) và các thay đổi dùng chung vẫn cần xử lý theo quyết định của nhóm. Không tự coi các đề xuất dưới đây là đã được duyệt.

## Thứ tự thực hiện

1. **Chat chữ F-CD07:** chốt mô hình hội thoại và quyền thành viên; thực hiện danh sách hội thoại và phòng chat, tạo cuộc trò chuyện trực tiếp/nhóm, gửi và nhận chữ, trạng thái gửi, chưa đọc, retry cùng ID, trạng thái rỗng/lỗi/mất mạng và cách ly theo tài khoản. Kiểm thử bằng ít nhất hai tài khoản thành viên và một tài khoản ngoài hội thoại.
2. **Tệp F-CD08:** thêm chọn và gửi ảnh/PDF, hiển thị tiến trình và lỗi, kiểm loại và kích thước theo P11 sau khi được chốt, kiểm quyền khi gửi và tải. Tệp không được truy cập bằng đường dẫn công khai. Tích hợp PDF qua C7 với ID nhập ổn định; thử nhập lại cùng tệp và thử từ tài khoản ngoài hội thoại.
3. **Bộ thẻ và an toàn cộng đồng:** tích hợp lưu bộ thẻ theo C4/C5 sau khi cổng của Việt sẵn sàng; kết nối điều khoản, báo cáo và chặn theo C6 cùng Nhật Anh. Không tự mô phỏng thành công các chức năng này khi cổng chưa sẵn sàng.
4. **Thông báo đẩy:** làm sau khi chat chữ ổn định, đúng thứ tự proposal. Kiểm quyền thông báo và xử lý chuyển tài khoản.

## Các nguyên tắc cần kiểm chứng khi thiết kế

- Định danh người gửi lấy từ phiên xác thực; backend/rules không được tin ID người gửi do client tự khai. Khách chưa xác thực không có quyền đọc hoặc ghi dữ liệu chat dùng chung.
- Chỉ thành viên hiện tại được đọc tin và tải tệp; thử cả trường hợp mất quyền trong lúc đang dùng app. Quy tắc tạo hội thoại, thêm/xóa thành viên và quyền quản trị cần được xác định và kiểm thử, tránh để người ngoài tự thêm mình.
- Lưu ID tin trước lần gửi đầu; retry dùng cùng ID và nội dung, kiểm thử trường hợp server đã ghi nhưng client chưa nhận phản hồi. Không tạo hai tin khi thử lại hoặc mở lại ứng dụng.
- Trạng thái gửi cần phân biệt dữ liệu đang chờ cục bộ, đã được server chấp nhận và lỗi; không báo đã gửi chỉ vì ghi vào hàng đợi offline. Cần định nghĩa rõ hành vi tin chưa đọc khi nhiều thiết bị hoạt động và tin đến gần lúc người dùng mở phòng.
- Với tệp: hạn chế metadata và loại nội dung; kiểm tra ở cả client và nơi nhận theo giới hạn đã thống nhất. Tách các bước tải lên, công bố tin đính kèm và dọn tệp dở dang; không để người ngoài đọc tệp chỉ vì đoán được đường dẫn.
- Khi đổi tài khoản, hủy listener/tác vụ thuộc phiên cũ và không hiện dữ liệu cache của tài khoản trước. Dữ liệu và lỗi không chứa token trong log.

## Phối hợp trước khi merge

- **Huy:** thay đổi Firestore/Storage Rules, phiên, điều hướng/DI và P11; thống nhất cách tìm người dùng, tạo nhóm, quản lý thành viên và quyền truy cập.
- **Công:** giữ nguyên C7; đối chiếu trường hợp mất quyền, tệp bị gỡ và giới hạn nhập thư viện.
- **Việt:** thống nhất ranh giới dùng chung cho `DeckStore.import`/C4, ID ổn định và luồng lưu bộ thẻ.
- **Nhật Anh:** điểm vào điều khoản, báo cáo/chặn và cách phản ánh nội dung bị gỡ theo C6.

Ghi rõ quyết định D09, tương thích, thành viên chịu ảnh hưởng và kết quả kiểm thử trước khi merge các thay đổi xuyên ranh giới. Không chờ các phần tích hợp hoàn tất mới bắt đầu thiết kế và phát triển chat chữ.
