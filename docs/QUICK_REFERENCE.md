# Tra cứu nhanh (5 phút)

Bản tóm tắt của [ENGINEERING_GUIDE](ENGINEERING_GUIDE.md). Tra mã và phân công tại [`docs/Proposal-DailyLearn-Tro-ly-hoc-tap.md`](Proposal-DailyLearn-Tro-ly-hoc-tap.md).

## Kiến trúc ([chi tiết](PROJECT_STRUCTURE.md))
`presentation → domain ← data`; wiring ở `di/`; một module `:app`.

- Domain: không Android, Room, Firebase, HTTP. Repository **interface** ở domain, **impl** ở data.
- ViewModel không chạm DAO/Firebase/API. DTO và Entity không ra khỏi data.
- `core` không phụ thuộc `feature`; giữa tính năng chỉ qua hợp đồng trong `core/domain`.
- Không tạo package, interface, use case rỗng. Code cũ chỉ sửa phần chạm tới.

```text
core/{domain,data,ui,navigation,model}   di/   feature/<name>/{presentation,domain,data}
```

```kotlin
// Correct: presentation depends on a domain abstraction
class DeckViewModel(private val repository: DeckRepository) : ViewModel()

// Wrong: presentation reaches into persistence
class DeckViewModel(private val dao: FlashcardDao) : ViewModel()
```

## Đặt tên ([bảng đầy đủ](CODING_STANDARDS.md#3-đặt-tên))
Class `PascalCase` · biến, hàm, JSON `lowerCamelCase` · hằng `UPPER_SNAKE` · Python `snake_case` · package chữ thường · resource `<feature>_<name>` · `XViewModel`, `XUiState`, `XRepository`, `VerbNounUseCase`, `XDto`, `XEntity`, `XDao`.

## Code ([chi tiết](CODING_STANDARDS.md))
Kotlin official, PEP 8, 4 dấu cách · `val`, state chỉ đọc · I/O ngoài main thread · không nuốt exception · không log hay commit secret · không `java.time` (minSdk 24, chưa desugaring).

```kotlin
// Correct
catch (cancellation: CancellationException) { throw cancellation }
// Wrong: hides failures and cancellation
runCatching { repository.save(card) }
```

## Comment
Tiếng Anh, nói **vì sao** và ràng buộc. KDoc/docstring cho interface dùng chung. `TODO(F-KT04): …`.

```kotlin
// Correct: Reuse the requestId so a retry is not charged twice.
// Wrong:   Set requestId.
```

## Git ([chi tiết](GIT_WORKFLOW.md))
- Chỉ `main` là nhánh dài hạn. Nhánh: `<type>/<short-description>` với `feat fix docs refactor test chore style perf ci hotfix`.
- Đúng: `fix/duplicate-study-event`. Sai: `huy/fix`, `codex/quiz`, `feat/F-FC02`.
- Commit: `<type>(<scope>): <description>` (scope tùy chọn; không dùng type `hotfix`). Đúng: `fix(quiz): prevent duplicate submission`. Sai: `update`.

## Pull Request
Dùng mẫu PR cho mọi thay đổi vào `main`. Tác giả self-review, kiểm kết quả CI, có thể tự merge bằng **Merge Commit** và thông báo các bên liên quan. Giữ nhánh đã merge ở local lẫn remote. Review từ đồng đội là tùy chọn. Phần dùng chung và hợp đồng cần đồng thuận trước khi merge.

## Đổi hợp đồng ([8 bước](INTEGRATION_CONTRACTS.md#đổi-hợp-đồng-d09))
Nêu thay đổi → xác định bên và ảnh hưởng tương thích → thống nhất → cập nhật schema, interface, ví dụ và tài liệu → test → ghi đồng thuận → merge và thông báo.

## Cổng chất lượng ([lệnh](QUALITY_STANDARDS.md#2-cổng-chất-lượng-d11))
Build · lint · test liên quan · kiến trúc · hợp đồng · self-review · kết quả CI.

## Definition of Done
Đúng mã F (cả lỗi, ngoại tuyến) · đúng tầng · cách ly hồ sơ, không nhân đôi · vi + en · cổng đạt · merge và kiểm trên `main`.

## Hằng ngày
```bash
git fetch origin && git switch -c feat/pdf-import origin/main
# read requirement and contract, inspect existing code, implement, run gates
git add -p && git commit -m "feat: add PDF import"
git push -u origin feat/pdf-import     # open a PR
```
