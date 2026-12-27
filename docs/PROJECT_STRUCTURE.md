# Cấu trúc dự án và Clean Architecture

Tài liệu **có thẩm quyền** về kiến trúc. MUST = bắt buộc · SHOULD = lệch thì ghi lý do trong PR · MAY = tự chọn.
Áp dụng cho code mới và phần được sửa (D02, D07). Ví dụ đầy đủ: [ARCHITECTURE_EXAMPLES](ARCHITECTURE_EXAMPLES.md).

## 1. Ba tầng và chiều phụ thuộc

```text
presentation ──▶ domain ◀── data
        ▲                     ▲
        └──── di (wiring) ────┘
```

| Tầng | Chứa | Không được phụ thuộc |
| --- | --- | --- |
| Presentation | Compose, component, ViewModel, UiState, sự kiện UI, logic hiển thị | data, Room, Firebase, HTTP |
| Domain | domain model, quy tắc nghiệp vụ, use case, repository interface, logic thuần | presentation, data, Android/AndroidX, Room, Firebase, HTTP, `org.json` |
| Data | repository impl, data source local/remote, DTO, Entity, DAO, serialization, mapper, dịch vụ ngoài, worker đồng bộ | presentation |

Domain MAY dùng Kotlin stdlib và `kotlinx.coroutines` (`suspend`, `Flow`).

| ID | Luật MUST | Cách kiểm |
| --- | --- | --- |
| AR-1 | Presentation và Data phụ thuộc Domain, không ngược lại | `tools/check_architecture.py`, review |
| AR-2 | Domain độc lập framework | như trên |
| AR-3 | Repository interface ở domain (của tính năng hoặc dùng chung); impl ở data | review |
| AR-4 | ViewModel không gọi database, Firebase, API client | checker, review |
| AR-5 | DTO, Entity không đi qua ranh giới domain/presentation; map tại data | review chữ ký hàm |
| AR-6 | Wiring nằm ngoài domain | review |
| AR-7 | `core` không phụ thuộc `feature` | checker |
| AR-8 | Giao tiếp giữa tính năng chỉ qua hợp đồng đã duyệt trong `core/domain` hoặc route | checker, review |
| AR-9 | Không vòng phụ thuộc | review |
| AR-10 | Code cần cho Release nằm ở `src/main`; `src/debug` chỉ chứa fixture, fake, preview | `assembleRelease` |

Checker đọc `package` và `import` trong Kotlin ở `src/main/java` và `src/main/kotlin`. Reviewer kiểm thêm phụ thuộc cùng package, vòng phụ thuộc và các ranh giới checker chưa bao quát.

## 2. Cấu trúc trong một module `:app`

```text
app/src/main/java/com/example/dailylearn/
├── MainActivity.kt
├── di/                      (new)  composition root, manual wiring
├── core/
│   ├── model/               (existing)  logically domain
│   ├── data/StudyPorts.kt   (existing)  logically domain contracts, legacy location
│   ├── data/                (existing)  data, incl. local/, later sync/
│   ├── domain/model/        (new)  shared contract models
│   ├── domain/repository/   (new)  shared abstractions
│   ├── ui/                  (existing)  presentation
│   └── navigation/          (new)  presentation
├── ui/theme/                (existing)  presentation
└── feature/<name>/
    ├── presentation/        screens, ViewModel, UiState
    ├── domain/              model/, repository/, usecase/
    └── data/                local/, remote/, mapper/
```

- `<name>`: `account knowledge assistant flashcard assessment planner` (đang có), `community journey groupchat` (thêm khi có code; `groupchat` để không lẫn chat AI).
- MUST chỉ tạo package khi có code. Không tạo interface, use case, wrapper rỗng nghĩa.
- Use case SHOULD chỉ có khi chứa quy tắc nghiệp vụ, phối hợp nhiều repository hoặc được dùng lại. Nếu không, ViewModel gọi thẳng repository **interface**.
- Kiểu chỉ một tính năng dùng ở `feature/<x>/domain`; kiểu đi qua ranh giới ở `core/domain`. Không khai báo trùng.
- File cũ nằm ở gốc `feature/<x>/` **không phải di chuyển**.

**Ngoại lệ chuyển tiếp:** domain và presentation MAY import `core.model.*`, `core.data.ErrorCode`, `core.data.StudyDataException` và các port/kiểu khác trong `StudyPorts.kt`. Dời file này sang `core/domain` là thay đổi phối hợp, chưa quyết (P09).

## 3. Đặt file

| Loại | Vị trí (code mới) |
| --- | --- |
| Screen, composable riêng, ViewModel, UiState, UiEvent | `feature/<x>/presentation` |
| Composable dùng chung | `core/ui` |
| Domain model, use case, business rule | `feature/<x>/domain` |
| Repository interface | `feature/<x>/domain/repository` hoặc `core/domain/repository` |
| Repository impl | `feature/<x>/data` |
| DTO, API client | `data/remote` · Entity, DAO: `data/local` · mapper: `data/mapper` hoặc cạnh DTO |
| Wiring | `di/<Feature>Module.kt` |
| Utility | cạnh nơi dùng; không tạo `Utils.kt` gom mọi thứ |
| Test | cùng package trong `app/src/test` hoặc `androidTest` |
| Backend | `backend/`; Python `test_<x>.py` cạnh module |
| Hợp đồng JSON | `contracts/schemas`, `contracts/examples` |
| Cấu hình | `gradle/libs.versions.toml`, `backend/.env.example` |
| Tài liệu | `docs/` |

## 4. Wiring

Không chọn thư viện DI. Tạo đối tượng trong `di/` và truyền qua constructor; `AccountServices` hiện có đóng vai trò tương tự. Nav host nhận factory từ `di/`.

## 5. Backend Python (tương đương, giữ thư mục phẳng)

| Vai trò | File hiện có | Luật MUST cho code mới |
| --- | --- | --- |
| Interface (HTTP) | `*_http.py` | chỉ parse, gọi service, ghi response |
| Domain/application | `*_service.py` | nhận phụ thuộc qua tham số, không import HTTP handler |
| Data/adapter | `solve_firebase.py`, `gemini_*`, store SQLite | che giấu SDK và SQL |
| Wiring | `serve_solve.py`, phần khởi động của `seminar_search.py` | nơi ghép đối tượng |

`SolveService(verify_token, authorize, retrieve, admit, provider)` là mẫu nên theo. File đang trộn nhiều vai trò được tách dần khi sửa.

## 6. Migration tăng dần (D07)

- Code mới MUST đúng tầng.
- Khi sửa code cũ: MUST NOT thêm vi phạm mới; SHOULD tách trách nhiệm đang chạm tới (ví dụ DAO mà ViewModel dùng cho hành vi đó → interface domain + impl data).
- Cần tách lớn hơn: ghi lý do, làm PR `refactor/…` riêng.
- Sửa lỗi gấp MAY giữ cấu trúc cũ nếu PR nêu rõ.

## 7. Điều hướng

- Truyền ID qua route, không truyền object. Giữ định dạng trang nguồn hiện có `source/{documentId}/{version}/{page}`.
- Mỗi người khai báo `NavGraphBuilder.xxxRoutes(...)` như `accountRoutes`, `assessmentRoutes`.
- Hiện có tab `home`, `account`, `practice`, `assistant`; proposal cần Trang chủ, Trợ lý, Luyện tập, Cộng đồng.

## 8. Ánh xạ package (chờ duyệt, P01)

Đề xuất ánh xạ code hiện có theo phân công trong [`docs/Proposal-DailyLearn-Tro-ly-hoc-tap.md`](Proposal-DailyLearn-Tro-ly-hoc-tap.md). Việc tổ chức lại package chờ P01.

| Dưới `feature/` | Người phụ trách theo proposal | Mã F |
| --- | --- | --- |
| `account/auth, session, profile` | Huy | F-TK01–02 |
| `account/library, reader, scan, offline` | Công | F-TL01–02 |
| `knowledge/` tìm kiếm, tóm tắt, chỉ mục; `assistant/` chat | Công | F-TL03–04 |
| `assessment/*Solve*` | Công | F-TL05 |
| `assessment/` quiz, ngân hàng câu hỏi; `flashcard/` | Việt | F-FC, F-KT |
| `community/` | Nhật Anh | F-CD01–06, 09–10 |
| `journey/`, `planner/` (nhắc học), `assistant/Progress*` | Thịnh | F-TC01–04 |
| `groupchat/` | Thịnh | F-CD07–08 |
| `knowledge/KnowledgeTree*, KnowledgeCollection*`, `assistant/AssistantProfile*` | chưa xác định, giữ (D06) | ngoài proposal |

`core/`, điều hướng, Gradle, Manifest, Rules: Huy điều phối; người bị ảnh hưởng review.
