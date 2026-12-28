# Git, commit, Pull Request và quy trình hằng ngày

## 1. Nhánh

`main` là nhánh dài hạn **duy nhất**; không có `develop`, không có nhánh cá nhân (D03). Tên nhánh MUST là `<type>/<short-description>`: tiếng Anh, chữ thường, kebab-case, mô tả công việc; không tên người, tên AI/agent/công cụ; không bắt buộc đoạn module hay mã F (mã F ghi ở issue/PR).
Type: `feat fix docs refactor test chore style perf ci` và `hotfix` (chỉ khi `main` hỏng giữa lúc demo/nộp).

| Đúng | Sai | Lý do |
| --- | --- | --- |
| `feat/pdf-import` | `feat/f04-library` | không để mã F trong tên |
| `fix/duplicate-quiz-submission` | `huy/fix` | không để tên người |
| `test/study-event-deduplication` | `codex/test` | không để tên AI/công cụ |
| `feat/community-posts` | `feat/community/posts` | chỉ một dấu `/` |

Kiểm: `^(feat|fix|docs|refactor|test|chore|style|perf|ci|hotfix)/[a-z0-9]+(-[a-z0-9]+)*$`. Nhánh cũ trên remote giữ nguyên, không đổi tên.

- MUST tạo từ `origin/main` mới: `git fetch origin && git switch -c feat/pdf-import origin/main`.
- SHOULD mỗi nhánh một việc, sống ngắn.
- MUST đưa mọi thay đổi vào `main` qua PR. Cấm push trực tiếp lên `main`.

### Đồng bộ và conflict (D04)
```bash
git fetch origin
git merge origin/main          # resolve, run checks, then commit the merge
git push origin HEAD           # push the work branch only
```
- Người mở PR xử lý conflict; conflict ở file của người khác thì xử lý cùng họ; chạy lại cổng chất lượng sau đó.
- MUST NOT rebase hay force-push nhánh đã chia sẻ.

### Merge và giữ nhánh
- MUST merge PR bằng **Create a merge commit**, giữ các commit và lịch sử nhánh. Không dùng Squash hay Rebase merge.
- Sau merge, giữ toàn bộ nhánh ở cả local và remote. Tắt **Automatically delete head branches** trên GitHub. Giữ nhánh đã merge để tra cứu. Việc mới bắt đầu bằng nhánh công việc mới từ `origin/main`.
- Kiểm lại trên `main` và gửi [thông báo](#4-thông-báo-sau-merge).

### Bảo vệ `main`

Chủ repo tạo branch ruleset **Active** cho đúng `refs/heads/main`.

| Thiết lập | Giá trị |
| --- | --- |
| Require a pull request before merging | Bật |
| Required approvals | 0 |
| Require review from Code Owners | Tắt |
| Block force pushes và Restrict deletions | Bật cả hai |
| Bypass list | Để trống |
| Allowed merge methods | Merge commit |
| Require status checks to pass | Tắt cho tới khi CI được xác minh và lỗi lint baseline được xử lý |

Giữ **Allow merge commits** trong cài đặt repository. Require a pull request chặn push trực tiếp. Tác giả vẫn kiểm tra CI trước khi tự merge.
[Tài liệu GitHub về branch rulesets](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/available-rules-for-rulesets)

## 2. Commit

`<type>(<optional-scope>): <description>` — tiếng Anh, mệnh lệnh, chữ thường, không dấu chấm cuối, SHOULD ≤ 72 ký tự.
Type: `feat fix docs refactor test chore style perf ci`. Scope tùy chọn (`quiz`, `community`).

| Đúng | Sai |
| --- | --- |
| `feat: add PDF import` | `update` |
| `fix(quiz): prevent duplicate submission` | `fix bug` |
| `test: add flashcard review tests` | `done`, `final code` |
| `refactor: simplify session management` | `AI generated code` |

- MUST atomic: một thay đổi logic, build được; không trộn format với logic.
- Body khi cần giải thích vì sao; mã F ghi ở footer: `Refs: F-FC02`.
- Phá vỡ hợp đồng: `feat(quiz)!: use option ids` và footer `BREAKING CHANGE: …`.
- MUST NOT commit: secret, `.env`, `google-services.json`, `local.properties`, APK, dữ liệu thật, cache.

## 3. Pull Request

- Title theo đúng định dạng commit. Dùng [mẫu PR](../.github/PULL_REQUEST_TEMPLATE.md).
- MUST ghi mã F, cách thử, kết quả test thực tế; ảnh cho thay đổi UI; nêu thay đổi hợp đồng, database, dependency.
- Review từ đồng đội là tùy chọn. Mọi tác giả phải self-review và được phép tự merge PR của mình bằng Merge Commit sau khi hoàn thành cổng chất lượng (D05).
- Trước khi merge thay đổi ảnh hưởng ranh giới, ghi trong PR quyết định của các bên liên quan hoặc quyết định được project leader chốt theo D09. Nêu lý do, ảnh hưởng tương thích và các thành viên cần nhận bàn giao. Các cổng chất lượng vẫn áp dụng.

| Thay đổi | Bên cần phối hợp và nhận bàn giao |
| --- | --- |
| Hợp đồng, `core/domain`, `core/model`, port trong `core/data` | producer **và** consumer liên quan (D09) |
| `core/ui`, theme, điều hướng, session, sync, `di/`, Gradle, Manifest | Huy và người bị ảnh hưởng |
| Firebase Rules | Huy và chủ dữ liệu |
| Database chung và migration | chủ database và tính năng sử dụng dữ liệu |
| Thay đổi ảnh hưởng tính năng khác | chủ các tính năng bị ảnh hưởng |
| Xóa code ngoài phạm vi | người bị ảnh hưởng, theo D06 |

Giữ hợp đồng đã thống nhất. Khi cần đổi, làm theo [quy trình hợp đồng](INTEGRATION_CONTRACTS.md#đổi-hợp-đồng-d09) với producer và consumer. Ghi quyết định trong PR hoặc issue, đồng bộ sổ quyết định và chuẩn bị thông báo cho các bên bị ảnh hưởng.

- Chỉ merge sau khi kiểm tra kết quả build, lint, test và CI của bản cuối, ghi bằng chứng cho lỗi baseline nếu có, xử lý các vấn đề chặn đã nêu và giải quyết conflict. [Cổng chất lượng](QUALITY_STANDARDS.md#2-cổng-chất-lượng-d11)
- Khi có góp ý, xử lý trên nhánh công việc và chạy lại các kiểm tra liên quan.

### Checklist self-review

- [ ] Đọc toàn bộ diff cuối. Kiểm tra đúng phạm vi, đúng chiều phụ thuộc, cách ly hồ sơ, lỗi và hủy ở luồng bị ảnh hưởng.
- [ ] Rà secret, dữ liệu riêng, log, bản build và file cấu hình cá nhân.
- [ ] Chạy build, lint và các test áp dụng. Ghi lệnh, kết quả thật, lỗi baseline và các mục không áp dụng.
- [ ] Xem kết quả GitHub Actions trên commit sẽ merge. Nếu có commit mới, kiểm tra lại.
- [ ] Ghi đồng thuận của các bên bị ảnh hưởng nếu PR chạm ranh giới. Xác nhận tương thích, migration và hướng dẫn tích hợp khi cần.

## 4. Thông báo sau merge

Tác giả thông báo cho các thành viên liên quan sau khi kiểm lại trên `main`.
Nêu link PR, SHA merge, thay đổi hoặc tính năng mới, API và contract bị ảnh
hưởng, lưu ý tương thích hoặc migration, cách chạy và phần cần bên nhận tích
hợp. Ghi rõ đầu việc hoặc giới hạn còn lại nếu có.

## 5. Quy trình hằng ngày

1. Chọn mã F được giao trong proposal.
2. Đọc phần liên quan theo [ONBOARDING](ONBOARDING.md).
3. Đọc hợp đồng liên quan.
4. `git fetch`, tạo nhánh đúng tên.
5. Xem code hiện có trước khi viết.
6. Làm, theo quy ước code và tên; cần bên kia thì dùng fake theo ví dụ trong `contracts/examples`.
7. Chạy test liên quan, tự xem diff.
8. Commit atomic, push, mở PR.
9. Self-review, kiểm kết quả CI và xác nhận đồng thuận nếu thay đổi phần dùng chung. Tác giả có thể tự merge bằng Merge Commit.
10. Kiểm lại trên `main`, thông báo cho các bên liên quan và giữ nhánh ở local lẫn remote.

## 6. Quy trình ngắn cho trường hợp riêng

| Việc | Cách làm |
| --- | --- |
| Sửa lỗi | `fix/…`; viết test tái hiện khi được; PR ghi nguyên nhân |
| Refactor | `refactor/…`; không đổi hành vi; tách khỏi PR tính năng; test trước và sau |
| Tài liệu | `docs/…`, self-review và kiểm liên kết |
| Đổi hợp đồng | theo [8 bước](INTEGRATION_CONTRACTS.md#đổi-hợp-đồng-d09) |
| Xóa code cũ | kiểm phụ thuộc, xác nhận không yêu cầu nào cần, phối hợp, được đồng ý (D06) |
| Component dùng chung | giữ tham số cũ có mặc định; liệt kê nơi dùng |
| Migration | chỉ một PR tăng version của một database tại một thời điểm; báo nhóm trước |
| Dependency | Chủ tính năng tự chọn thư viện dùng nội bộ. Phối hợp trước nếu ảnh hưởng build, thành phần dùng chung hoặc tính năng khác. [Quy tắc dependency](QUALITY_STANDARDS.md#5-dependency) |
