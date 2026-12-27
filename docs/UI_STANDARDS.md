# UI và resource

Không thiết kế lại nhận diện; mỗi người tự bố cục màn hình của mình. UI thuộc tầng Presentation ([kiến trúc](PROJECT_STRUCTURE.md)).

| Chủ đề | Luật |
| --- | --- |
| Theme | MUST dùng `DailyLearnTheme`, `MaterialTheme.colorScheme` và `typography` (`ui/theme`). MUST NOT `Color(0x…)` mới ngoài `ui/theme` |
| Khung màn hình | SHOULD dùng `FeatureScreen`, `FeatureTopBar`, `StudySection`, `StudyPanel` (`core/ui`) |
| Lưu ý `FeatureScreen` | đã có `verticalScroll`: không đặt `LazyColumn` cuộn dọc bên trong; danh sách dài dùng `Scaffold` + `FeatureTopBar` |
| Spacing | SHOULD theo giá trị đang dùng: 4, 10, 12, 16, 20 dp; nội dung rộng tối đa 720 dp |
| Icon | SHOULD dùng `StudyIcon`/`StudyGlyph`; thêm glyph mới ở `core/ui`, không thêm bộ icon |
| Trích dẫn, lỗi | MUST dùng `CitationLink`, `StudyError`. Chuỗi `NOT_FOUND` hiện nói về fixture: Huy sửa khi chạm tới |
| Trạng thái | MUST có đang tải, rỗng (kèm hành động tiếp theo), lỗi (kèm thử lại), ngoại tuyến (vẫn hiện dữ liệu cục bộ) khi phù hợp |
| Chuỗi | MUST thêm cả `values/` (tiếng Anh) và `values-vi/`; khóa `<feature>_<mô_tả>`; dùng placeholder, không nối chuỗi. Tính năng mới dùng file riêng `strings_<feature>.xml` để giảm conflict |
| Accessibility | MUST có `contentDescription` cho icon tương tác, tiêu đề dùng `semantics { heading() }`, không chỉ dùng màu để báo trạng thái; SHOULD vùng chạm ≥ 48 dp, chịu được cỡ chữ lớn |
| Sáng/tối | SHOULD kiểm cả hai |
| Điều hướng | Back quay về màn trước; nháp chưa lưu cần xác nhận; thông báo nhắc học mở tab Luyện tập (F-TC04) |
| Quyền thiết bị | MUST xử lý trường hợp bị từ chối (camera, thông báo) |
| Preview chưa làm thật | MUST gắn nhãn như các màn “Xem trước” hiện có |
| Nội dung AI | MUST gắn nhãn đề AI (F-KT01); thẻ/bài nháp phải được người dùng duyệt trước khi lưu/đăng |

Kiểm: mở màn hình ở hai ngôn ngữ, đính ảnh vào PR.
