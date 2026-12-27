# DailyLearn Engineering Standards v2

Bộ tiêu chuẩn dựa trên `main@a2f429e` và proposal cập nhật tại
[`docs/Proposal-DailyLearn-Tro-ly-hoc-tap.md`](Proposal-DailyLearn-Tro-ly-hoc-tap.md).
Quy trình Git dùng self-review, tự merge qua PR bằng Merge Commit và giữ nhánh sau merge ở cả local và remote. Các nguyên tắc còn lại dùng baseline leader đã xác nhận trong [sổ quyết định](DECISIONS.md).
Các quyết định P01–P13 và hợp đồng C1–C7 đang chờ các bên duyệt.

## Nguồn tham chiếu

- Phạm vi, mã tính năng và phân công hiện tại theo [proposal](Proposal-DailyLearn-Tro-ly-hoc-tap.md).
- Kiến trúc và cách làm việc theo bộ tiêu chuẩn dưới đây. Giữ một module Gradle `:app` và áp dụng Clean Architecture dần cho mã mới hoặc phần đang sửa.
- Hợp đồng HTTP đang dùng theo [contracts.md](contracts.md). Hợp đồng mới, schema và ví dụ dùng để phối hợp theo [INTEGRATION_CONTRACTS.md](INTEGRATION_CONTRACTS.md).
- Mã nguồn và cấu hình cho biết hiện trạng. [README gốc](../README.md) và [hướng dẫn chạy app](Huong-dan-chay-DailyLearn-Android-Studio.md) vẫn là tài liệu dựng và chạy repo.
- [Quy ước cũ](Kien-truc-va-quy-uoc-DailyLearn.md) và [kế hoạch seminar](Ke-hoach-DailyLearn-Seminar-10-ngay.md) lưu bối cảnh của giai đoạn trước.

## Đọc gì

| Tài liệu | Khi cần |
| --- | --- |
| [Tra cứu nhanh](QUICK_REFERENCE.md) · [Onboarding](ONBOARDING.md) | Bắt đầu một việc hoặc tìm hướng dẫn theo thành viên |
| [Cấu trúc dự án](PROJECT_STRUCTURE.md) · [Ví dụ kiến trúc](ARCHITECTURE_EXAMPLES.md) | Đặt code đúng tầng và tìm cách nối các tầng |
| [Coding](CODING_STANDARDS.md) · [Dữ liệu](DATA_STANDARDS.md) · [UI](UI_STANDARDS.md) | Xem quy ước cho phần đang sửa |
| [Hợp đồng tích hợp](INTEGRATION_CONTRACTS.md) · [Quyết định](DECISIONS.md) | Phối hợp producer và consumer hoặc tra quyết định đang chờ |
| [Git](GIT_WORKFLOW.md) · [Chất lượng](QUALITY_STANDARDS.md) | Chuẩn bị review và chạy các cổng liên quan |
| [Hiện trạng repository](REPOSITORY_ANALYSIS.md) · [Leader review](LEADER_REVIEW.md) | Đọc khảo sát baseline và duyệt bộ tiêu chuẩn |

Codex bắt đầu từ [AGENTS.md](../AGENTS.md). Claude Code đọc
[CLAUDE.md](../CLAUDE.md) và quy tắc chung được dẫn từ đó. Cả hai chỉ mở
mục yêu cầu, hợp đồng và tiêu chuẩn liên quan đến việc đang làm.

Chạy `python tools/check_architecture.py` và `python contracts/validate.py`
ở thư mục gốc. [Các lệnh kiểm tra và phạm vi CI](QUALITY_STANDARDS.md#2-cổng-chất-lượng-d11).
