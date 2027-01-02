# Sổ quyết định

Trạng thái:
- **Leader đã xác nhận**: là baseline đề xuất, **chờ cả nhóm duyệt chính thức**.
- **Chờ nhóm** / **Chờ bên liên quan**: chưa được coi là quyết định.
- **Cần xác minh**: phát hiện kỹ thuật chưa kiểm chứng đủ.

## A. Leader đã xác nhận (chờ nhóm duyệt chính thức)

D03–D05 và quy tắc kiểm CI trong D11 áp dụng theo quyết định Git mới. Các đề xuất hợp đồng C1–C7 và các mục P01–P13 còn mở cho đến khi có quyết định ghi rõ phạm vi. D05 và D09 áp dụng quy trình chốt quyết định do project leader xác nhận.

| ID | Quyết định | Lý do | Tài liệu | Thực thi | Còn phải phối hợp |
| --- | --- | --- | --- | --- | --- |
| D01 | Giữ một module `:app`, package theo tính năng | giữ code chạy được | PROJECT_STRUCTURE §2 | review | P01 |
| D02 | Clean Architecture cho code mới và phần sửa | ranh giới rõ, test được | PROJECT_STRUCTURE, ARCHITECTURE_EXAMPLES | checker, review | P09 |
| D03 | `main` là nhánh tích hợp dài hạn. Mọi thay đổi vào `main` qua PR từ nhánh công việc ngắn hạn. Nhánh đã merge được giữ để tra cứu | truy vết thay đổi | GIT_WORKFLOW §1 | branch ruleset | chủ repo cấu hình |
| D04 | Merge Commit. Tác giả được tự merge, giữ nhánh local và remote, rồi thông báo cho bên liên quan | giữ lịch sử và bàn giao | GIT_WORKFLOW §1, §4 | PR, tắt tự động xóa nhánh và thông báo | chủ repo duy trì cấu hình |
| D05 | Tác giả self-review và kiểm build, lint, test, CI. Review của đồng đội là tùy chọn. Thay đổi xuyên ranh giới cần quyết định theo D09 trước khi merge | tác giả chịu trách nhiệm chất lượng và tương thích | GIT_WORKFLOW §3 | checklist PR, approvals = 0 | các bên bị ảnh hưởng khi có |
| D06 | Giữ code ngoài phạm vi đến khi nhóm xác nhận | tránh mất chức năng | REPOSITORY_ANALYSIS | review | P13 |
| D07 | Chuẩn hóa dần | tránh viết lại | PROJECT_STRUCTURE §6 | review phạm vi diff | — |
| D08 | Không thêm ràng buộc nghiệp vụ ngoài proposal | đúng phạm vi | INTEGRATION_CONTRACTS §0 | review schema | P04, P10, P11 |
| D09 | Đổi hợp đồng cần đồng thuận producer/consumer hoặc quyết định của project leader. Ghi phạm vi, lý do, tương thích, bên bị ảnh hưởng và thông báo sau merge | tránh phá tích hợp, xác định người chịu trách nhiệm | INTEGRATION_CONTRACTS §0 | quyết định và self-review trong PR | bàn giao cho producer và consumer |
| D10 | Người phụ trách theo proposal xử lý sớm vấn đề nền (không giao việc mới) | chặn tích hợp | REPOSITORY_ANALYSIS §2 | issue, PR | xem C |
| D11 | Tác giả kiểm cổng chất lượng và CI trước merge. Chưa bật required status checks khi CI chưa xác minh hoặc lint baseline còn lỗi | phát hiện lỗi sớm | QUALITY_STANDARDS | CI, mẫu PR | xác minh CI và xử lý lint baseline |

## B. Chờ quyết định

| ID | Nội dung | Ai đồng ý |
| --- | --- | --- |
| P01 | Ánh xạ package hiện có theo phân công proposal | cả nhóm |
| P02 | Định dạng ID và workspace khách; trường `profileKind` | Huy + consumer |
| P03 | Tên, kiểu các interface mới ngoài C2a v1, C2b v1 và C7 v1 | producer + consumer từng hợp đồng |
| P04 | Các giới hạn độ dài/số lượng ngoài số câu và số lựa chọn C2a v1 | Công, Việt |
| P05 | `authorDisplayName`, `publishedAtMillis` trong nội dung công khai | Việt, Nhật Anh |
| P06 | Migration bộ thẻ (`topic`, `importId`), giá trị cho dữ liệu cũ | Việt, Nhật Anh |
| P07 | Định dạng `eventId`, `importId` | Việt, Thịnh, Nhật Anh, Công |
| P08 | Tên route; đổi tab Tài liệu thành Cộng đồng | Huy, Công, Nhật Anh |
| P09 | Dời `StudyPorts.kt`/`core/model` vào `core/domain` | cả nhóm |
| P10 | Ngưỡng báo cáo chính thức; `details`; nơi chạy logic duyệt | Nhật Anh, Thịnh |
| P11 | Giới hạn tệp chat | Thịnh, Huy, Công |
| P12 | Cấu trúc collection/Storage và Rules | Huy, Nhật Anh, Thịnh, Việt |
| P13 | Số phận code ngoài phạm vi | cả nhóm |

### C2a v1 · quyết định của project leader

Công và Việt dùng `POST /v1/quizzes` với Firebase ID token và DTO v1. Giữ ID đề và câu hỏi khi phát lại, dùng `optionId` để đối chiếu đáp án. Chốt đúng 4 phương án để khớp mô hình câu hỏi hiện có của Việt. Chấp nhận 1–10 câu để giới hạn khối lượng một lượt sinh và tránh đề thiếu câu khi chạm ngân sách đầu ra. Giới hạn áp dụng cho API mới, dữ liệu câu hỏi đã lưu vẫn đọc theo vị trí như trước. Việt triển khai adapter, xem lại và lưu đề trong Luyện tập. Công bàn giao schema, mã lỗi và cách kiểm tại [hướng dẫn đề AI](quiz-api-draft.md). Theo dõi ở [PR #10](https://github.com/NhatAnh03082005/DailyLearn/pull/10).

### C7 v1 · quyết định của project leader

Thịnh xác minh quyền hội thoại và tải file thành công theo Storage Rules. Thành phần của Công nhận PDF ở app-private cache, xác minh lại phiên/workspace và kiểm PDF, rồi lưu bản mới qua WorkManager vào đường dẫn của người nhận. Giữ DTO C7 và các giới hạn thư viện hiện tại. Nhận diện trùng theo UID, workspace và bộ ID attachment để xử lý retry mà không ghi metadata chat. Huy cấp cổng bằng DI hiện có. Công bàn giao cho Huy và Thịnh theo [hướng dẫn C7](handoff-thinh-pdf-import.md). Phạm vi này không quyết định các định dạng ID khác của P07 hoặc giới hạn chat P11.

### Reader và CameraX · quyết định của project leader

[F-TL02/F-TL04 #19](https://github.com/NhatAnh03082005/DailyLearn/pull/19) dùng DI thủ công, factory Reader trong src/main và dữ liệu phiên do Huy cấp. Màn Debug gọi factory theo route hiện có. Huy nối Release vào cùng factory qua HTTPS để giữ token phía client Android và khóa AI phía server. Trích dẫn luôn mang ID, version và trang.

[F-TL01 #20](https://github.com/NhatAnh03082005/DailyLearn/pull/20) dùng CameraX 1.7.0 qua version catalog, xin CAMERA khi mở camera, hardware tùy chọn. Phương án giữ hỗ trợ thiết bị không có camera và đường nhập ảnh có sẵn. Huy cần giữ cấu hình khi ghép app, không thay Firebase Rules.

### C2b v1 · quyết định của project leader

Chốt port Kotlin `FlashcardDraftInbox` theo chữ ký hợp đồng C2b. Dùng DTO v1 và ID do producer cấp, giữ ID khi thử lại, để các tính năng truyền dữ liệu trong cùng module qua DI. Việt sở hữu inbox/review/lưu thẻ. Công gửi dữ liệu đã rà qua callback khi có receiver. Huy nối receiver và callback điều hướng theo phiên của app. Giữ schema và luồng hiện tại nếu chưa nối receiver, dùng tài liệu bàn giao cho [Việt](handoff-viet-study.md) và [Huy](handoff-huy-study.md).

### C3 của F20 · quyết định của project leader

Theo ủy quyền D09 cho phân hệ Trợ lý và yêu cầu nối phần còn lại sau #28, F20 dùng nguyên cổng và DTO đã merge trong #28. Debug đăng ký route soạn nháp riêng dưới assessment, dùng lại Room và phiên tài khoản/workspace hiện hành. Chế độ lưu nháp dùng khi chưa có publisher thật; composer hiện có vẫn đăng qua callback của bên gọi sau xác nhận. Giữ nguyên mã lỗi, schema, Firebase Rules và quyết định P08 về route chung. Huy và Nhật Anh nhận hướng dẫn tại [bàn giao C3](handoff-nhat-anh-study.md).

### Đề xuất của Huy cho P02, P08, P11, P12 · CHƯA CHỐT

Các mục dưới đây chờ consumer đồng ý hoặc project leader quyết định theo D09. Cột "Mã hiện tại" ghi điều bản ghép Release đang làm để thử, không phải quyết định.

| Mã | Đề xuất | Mã hiện tại | Cần ai trả lời |
| --- | --- | --- | --- |
| P02 | `userId=guest-local`, `workspaceId=offline`, `profileKind=GUEST`. Nhận biết khách bằng `profileKind`, không bằng ID. Giữ ID này để không mất bài luyện đã lưu từ bản Release trước. Dữ liệu khách không tự chuyển vào tài khoản | như đề xuất | cả nhóm |
| P08 | Bốn tab: Hôm nay `home`, Trợ lý `assistant`, Luyện tập `practice`, Cộng đồng `community`. Chat nhóm nằm trong Cộng đồng. Khách thấy lời mời đăng nhập ở Cộng đồng | ba tab `home`, `account`, `practice`; chat mở từ Hôm nay; chưa có tab Cộng đồng vì #38 chưa merge | Công, Nhật Anh |
| P11 | Giữ giới hạn Thịnh đang cài đặt và ghi thành hằng số dùng chung cho client, Rules và C7. Không tăng trước khi đo dung lượng thực tế | không đổi | Thịnh, Công |
| P12 | Dữ liệu riêng nằm dưới `users/{uid}/**`. Bản ghi đồng bộ ở `users/{uid}/workspaces/{ws}/sync/{entityType}/records/{id}`; ngày học ở `users/{uid}/sync/study-activity/records/{id}`. Dữ liệu nhiều người ghi nằm ngoài `users/`. Quyền kiểm duyệt chỉ do server cấp | như đề xuất, không sửa Rules | Nhật Anh, Thịnh, Việt |
| Tìm bạn chat | Thay ô nhập UID bằng mã mời ngẫu nhiên, hết hạn sau 24 giờ, do server tạo và đổi. Chỉ lộ tên hiển thị sau khi người nhận đồng ý. Không cho tra cứu theo email | vẫn nhập UID | Thịnh, Nhật Anh |

## C. Phát hiện kỹ thuật (D10)

| Phát hiện | Người phụ trách theo proposal | Mức xác minh |
| --- | --- | --- |
| Release dùng `di/AppHost.kt`; bản có tài khoản cần dự án Firebase thật và backend HTTPS | Huy | xem [bàn giao Release](handoff-release-app.md) |
| Hồ sơ khách và ranh giới phiên chung nằm ở `GuestMode`, `AccountGate` | Huy | chờ chốt P02 |
| Rules chỉ cho `users/{uid}/**` | Huy, Nhật Anh, Thịnh | đọc file; chưa xem Firebase đã triển khai |
| Chuỗi ngày theo UTC, tính cả hoạt động không hợp lệ | Thịnh | đọc code |
| Sự kiện học phát theo từng thẻ | Việt, Thịnh | đọc code |
| Thiếu các thành phần tích hợp (port nháp, import, sự kiện, báo cáo) | chủ từng hợp đồng | đọc code |
| Phân công package trong tài liệu cũ đã lỗi thời | cả nhóm | so tài liệu với proposal |
| Lint baseline; kết quả test Android; test 4 module backend; CI | chủ phần liên quan | **cần xác minh** |
