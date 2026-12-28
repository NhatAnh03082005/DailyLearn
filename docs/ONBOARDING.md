# Bắt đầu theo từng thành viên

## Ai cũng làm
**Đọc:** yêu cầu được giao trong [`docs/Proposal-DailyLearn-Tro-ly-hoc-tap.md`](Proposal-DailyLearn-Tro-ly-hoc-tap.md), [QUICK_REFERENCE](QUICK_REFERENCE.md) và mục hợp đồng của mình. Phần khác chỉ mở khi cần.
**Kiến trúc:** [PROJECT_STRUCTURE](PROJECT_STRUCTURE.md) §1–2 và §6 khi viết code đầu tiên.

1. `git fetch origin && git switch -c <type>/<short-description> origin/main`
2. Đọc mã F trong proposal, mở hợp đồng, xem code hiện có.
3. Viết theo tầng domain (model, interface, quy tắc) → data → presentation → `di/`. Dùng [ví dụ hợp đồng](../contracts/examples) để tạo fixture độc lập. Các điểm đang chờ duyệt xem trong [DECISIONS](DECISIONS.md#b-chờ-quyết-định).
4. Kiểm: `./gradlew :app:assembleDebug :app:lintDebug :app:testDebugUnitTest`, `python tools/check_architecture.py`, và cổng khác nếu [áp dụng](QUALITY_STANDARDS.md#2-cổng-chất-lượng-d11).
5. Tự xem `git diff`; commit trên nhánh công việc, push nhánh đó và mở PR theo mẫu. Kiểm tra CI và ghi quyết định theo D09 nếu thay đổi phần dùng chung. Khi đủ điều kiện, tác giả được tự merge bằng Merge Commit.
6. Kiểm lại trên `main`, giữ nhánh local và remote, rồi báo các bên liên quan theo [mẫu nội dung bàn giao](GIT_WORKFLOW.md#4-thông-báo-sau-merge).

### Các mục cần xác nhận cùng nhóm

Cả nhóm đọc C1, xác nhận nguyên tắc giữ nhánh D03–D04, đọc quy trình Git và cùng xem P01, P09, P13. Với P03, mỗi người xác nhận tên và kiểu interface ở những hợp đồng mà mình triển khai hoặc sử dụng. Các quyết định còn mở phân theo bên liên quan như sau. [Sổ quyết định](DECISIONS.md#b-chờ-quyết-định)

| Thành viên | Quyết định đang chờ |
| --- | --- |
| Huy | P02, P08, P11, P12 |
| Công | P04, P07, P08, P11 |
| Việt | P04, P05, P06, P07, P12 |
| Nhật Anh | P05, P06, P07, P08, P10, P12 |
| Thịnh | P07, P10, P11, P12 |

Các consumer liên quan cũng xác nhận P02. Bảng này chỉ tóm tắt đầu mối trong sổ quyết định. Tra trạng thái mới nhất của C1–C7 và P01–P13 trong sổ quyết định.

## Phạm Bảo Huy · F-TK01–04
- Hợp đồng: [C1](INTEGRATION_CONTRACTS.md#c1-phiên-điều-hướng-đồng-bộ-huy--cả-nhóm).
- Kiến trúc: `di/`, điều hướng; port phiên ở `core/domain`, port đồng bộ ở `core/data/sync`.
- Tái sử dụng: `AccountSessionViewModel`, `SessionScope`, `AccountServices`, `FirebaseEnvironment`, `FirestorePaths`, `core/ui`.
- Nhánh: `feat/guest-mode`, `feat/release-host`.
- Phối hợp: `StudySession`, điều hướng, Gradle, Manifest, Rules.

## Lê Thành Công · F-TL01–06
- Hợp đồng [C2](INTEGRATION_CONTRACTS.md#c2-đề-ai-và-thẻ-nháp-công--việt), [C3](INTEGRATION_CONTRACTS.md#c3-bản-nháp-cộng-đồng-công--nhật-anh), [C7](INTEGRATION_CONTRACTS.md#c7-nhập-pdf-từ-chat-thịnh--công) và [HTTP hiện có](contracts.md).
- Kiến trúc: HTTP, DTO ở `data/`; backend theo §5 của PROJECT_STRUCTURE.
- Tái sử dụng: `account/library|reader|scan`, `knowledge`, `HttpChatRepository`, `HttpSolveRepository`, `SolveService`.
- Nhánh: `feat/quiz-generation-api`.
- Phối hợp: HTTP API, `Citation`, `DocumentMetadata`.

## Trần Lê Đức Việt · F-FC01–02, F-KT01, F-KT03–06
- Hợp đồng [C2](INTEGRATION_CONTRACTS.md#c2-đề-ai-và-thẻ-nháp-công--việt), [C4](INTEGRATION_CONTRACTS.md#c4-bộ-thẻ-chia-sẻ-việt--nhật-anh), [C5](INTEGRATION_CONTRACTS.md#c5-sự-kiện-học-và-nhập-thẻ-từ-chat-việt--thịnh).
- Kiến trúc: quy tắc lịch ôn, chấm điểm ở `domain/`; Room ở `data/local`.
- Tái sử dụng: `feature/flashcard`, `LocalQuizRepository`, `QuestionBankRepository`, `ReviewSchedule`, `CitationLink`.
- Nhánh: `feat/flashcard-review`, `fix/duplicate-quiz-submission`.
- Phối hợp: schema `DailyLearnDatabase`, sự kiện học, định dạng đề.

## Lê Hoàng Nhật Anh · F-CD01–06, F-CD09–10
- Hợp đồng [C3](INTEGRATION_CONTRACTS.md#c3-bản-nháp-cộng-đồng-công--nhật-anh), [C4](INTEGRATION_CONTRACTS.md#c4-bộ-thẻ-chia-sẻ-việt--nhật-anh), [C6](INTEGRATION_CONTRACTS.md#c6-điều-khoản-báo-cáo-chặn-nhật-anh--thịnh).
- Kiến trúc: tính năng mới, đặt đủ tầng từ đầu trong `feature/community`; Firestore chỉ ở `data/`.
- Tái sử dụng: `core/ui`, `SessionProvider` (khi Huy có), mẫu `FirestorePaths`.
- Nhánh: `feat/community-posts`.
- Phối hợp: Rules, tab Cộng đồng, báo cáo trong chat.

## Nguyễn Hưng Thịnh · F-TC01–04, F-CD07–08
- Hợp đồng [C5](INTEGRATION_CONTRACTS.md#c5-sự-kiện-học-và-nhập-thẻ-từ-chat-việt--thịnh), [C6](INTEGRATION_CONTRACTS.md#c6-điều-khoản-báo-cáo-chặn-nhật-anh--thịnh), [C7](INTEGRATION_CONTRACTS.md#c7-nhập-pdf-từ-chat-thịnh--công).
- Kiến trúc: quy tắc ngày học ở `domain/`; worker, listener ở `data/`.
- Tái sử dụng: `PlannerReminders`, `PlannerCalendar`, `assistant/Progress*` (đổi quy tắc ngày trước), `DeckImporter`, `AttachmentDocumentImporter`.
- Nhánh: `feat/study-streak`, `test/study-event-deduplication`.
- Phối hợp: quyền và giới hạn tệp (Huy), báo cáo (Nhật Anh), nhập PDF (Công).

## Prompt cho Codex CLI (tự đọc `AGENTS.md`)
```text
Implement requirement [REQUIREMENT_ID] from docs/Proposal-DailyLearn-Tro-ly-hoc-tap.md.
Read only the documents AGENTS.md routes you to. Inspect the existing implementation first.
Keep the dependency rules; do not migrate unrelated code. Stop before changing a contract.
Run the applicable quality gates and report real results, including anything not run.
```
## Prompt cho Claude Code (tự đọc `CLAUDE.md`)
```text
Implement requirement [REQUIREMENT_ID] from docs/Proposal-DailyLearn-Tro-ly-hoc-tap.md using
the relevant section of contract [C#]. First inspect the existing code and
show a short plan listing the files per layer. Then implement, test, and report real results.
Do not commit or push unless I ask.
```
