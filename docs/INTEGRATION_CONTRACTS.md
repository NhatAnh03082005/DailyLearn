# Hợp đồng tích hợp

**Đề xuất v2, chờ producer/consumer duyệt.** Phạm vi và người phụ trách lấy từ [`docs/Proposal-DailyLearn-Tro-ly-hoc-tap.md`](Proposal-DailyLearn-Tro-ly-hoc-tap.md). Trường và kiểu nằm trong [schemas dự thảo](../contracts/schemas) và [ví dụ](../contracts/examples). Các mục chờ duyệt nằm trong [DECISIONS](DECISIONS.md). API HTTP đang chạy theo [`docs/contracts.md`](contracts.md).

## Mục lục
[0 Chung](#0-quy-tắc-chung) · [C1 Phiên](#c1-phiên-điều-hướng-đồng-bộ-huy--cả-nhóm) · [C2 Quiz & thẻ nháp](#c2-đề-ai-và-thẻ-nháp-công--việt) · [C3 Bản nháp cộng đồng](#c3-bản-nháp-cộng-đồng-công--nhật-anh) · [C4 Bộ thẻ chia sẻ](#c4-bộ-thẻ-chia-sẻ-việt--nhật-anh) · [C5 Sự kiện học](#c5-sự-kiện-học-và-nhập-thẻ-từ-chat-việt--thịnh) · [C6 Điều khoản & báo cáo](#c6-điều-khoản-báo-cáo-chặn-nhật-anh--thịnh) · [C7 PDF từ chat](#c7-nhập-pdf-từ-chat-thịnh--công)

## 0. Quy tắc chung

### Đặt ở đâu (D02)

| Thứ | Vị trí | Ghi chú |
| --- | --- | --- |
| Model đi qua ranh giới | `core/domain/model/<contract>/` | khai báo **một lần**; không JSON, Room, Firebase |
| Port / repository interface | `core/domain/repository/` | |
| `StudySession`, `Citation`, `ErrorCode`, `UploadStatus`, `IndexStatus` | giữ ở `core/model`, `core/data/StudyPorts.kt` | domain về logic |
| Impl, DTO, mapper | `feature/<owner>/data/` | không lộ cho bên dùng |
| Fake | `app/src/test`, `androidTest` hoặc `src/debug` | |
| Wiring | `di/` | |

Bên dùng chỉ thấy interface và model ở `core/domain`; `di/` cắm impl của bên chủ vào. JSON Schema mô tả hình dạng **DTO** khi truyền/lưu (vì vậy có `schemaVersion`), không phải domain model. Lời gọi trong app là gọi hàm Kotlin, không HTTP, không event bus.

- Hàm `suspend` lỗi bằng `StudyDataException(ErrorCode)`. Quyền sở hữu lấy từ phiên/token, không từ payload.
- Tên trường JSON trùng tên property Kotlin.

### Ba loại ràng buộc (D08)

| Loại | Gồm | Xử lý |
| --- | --- | --- |
| Proposal quy định | trang từ 1; thẻ nháp có hai mặt và nguồn; nội dung công khai chỉ tên bộ, chủ đề, hai mặt thẻ; bản sao có mã riêng; ngày học cần thẻ đã đánh giá hoặc bài có câu trả lời, một lần/ngày, ngày địa phương; báo cáo trùng tính một lần; sinh 10 thẻ nháp; quiz từ thẻ: 10 thẻ, 10 câu, ≥4 đáp án khác nhau (logic nội bộ của Việt) | bắt buộc |
| Kỹ thuật (đúng đắn, bảo mật, tương thích) | trường bắt buộc không rỗng; số trang/phiên bản ≥1; ≥2 lựa chọn, đáp án đúng thuộc lựa chọn; danh sách cần xử lý có ≥1 phần tử; ID không chứa `/` và ≤128 (đường dẫn Firestore, `valid_id` của backend); enum đã biết | bắt buộc |
| Ràng buộc nghiệp vụ tùy chọn | số câu tối đa, số lựa chọn cố định cho đề AI, độ dài chuỗi, số thẻ tối đa, ngưỡng ẩn (proposal mới chỉ **đề xuất** 3), lý do báo cáo | **chưa áp dụng**, chờ các bên |

Code hiện có đang tự kiểm một số giới hạn (`QuestionDraft.isValid`: 4 lựa chọn, 500/200 ký tự; `LibraryValidation`: 10 MiB, 100 trang; `solve_service`: câu hỏi 4.000 ký tự). Đó là **hiện trạng của từng thành phần**, không tự động thành điều khoản hợp đồng, và không được gỡ nếu chưa đồng ý. Producer và consumer phải đối chiếu trước khi ghép.

### Đổi hợp đồng (D09)

1. Nêu thay đổi cần thiết (issue). 2. Xác định producer và consumer. 3. Giải thích ảnh hưởng tương thích. 4. Thống nhất bản sửa với các bên hoặc ghi quyết định do project leader chốt. Project leader có quyền quyết định kỹ thuật và tích hợp mà không cần từng thành viên phê duyệt. 5. Cập nhật schema, interface, ví dụ, tài liệu cùng lúc. 6. Cập nhật test. 7. Ghi quyết định, lý do, tương thích và các bên cần nhận bàn giao trong PR rồi hoàn thành [self-review](GIT_WORKFLOW.md#checklist-self-review). 8. Merge qua PR bằng Merge Commit rồi thông báo các bên bị ảnh hưởng.

Không ai được đơn phương đổi phá vỡ (đổi tên/nghĩa/kiểu, xóa trường, thêm trường bắt buộc, siết kiểm tra).

## C1. Phiên, điều hướng, đồng bộ (Huy ↔ cả nhóm)

| Mục | Nội dung |
| --- | --- |
| Mã | F-TK01–04 |
| Chủ / producer | Huy |
| Consumer | tất cả |
| Mục đích | một nguồn duy nhất cho hồ sơ, không gian học, trạng thái phiên |
| Vào → ra | đăng nhập / Học thử / đổi workspace → `SessionState` |

```kotlin
enum class ProfileKind { ACCOUNT, GUEST }

// Pending P02: additive change; the default keeps current callers compiling.
data class StudySession(
    val userId: String, val displayName: String,
    val workspaceId: String, val workspaceName: String,
    val profileKind: ProfileKind = ProfileKind.ACCOUNT,
)

sealed interface SessionState {
    data object Loading : SessionState
    data class SignedOut(val sessionExpired: Boolean) : SessionState
    data class Active(val session: StudySession, val isOffline: Boolean) : SessionState
    data class Failed(val code: ErrorCode) : SessionState
}
interface SessionProvider { val state: StateFlow<SessionState> }

// presentation (core/navigation); new route names are pending P08
object AppRoutes {
    const val HOME = "home"
    const val ASSISTANT = "assistant"
    const val PRACTICE = "practice"
    const val COMMUNITY = "community"              // new tab
    const val COMPOSER = "community/compose/{draftId}"
    const val DRAFT_REVIEW = "flashcard/drafts/{batchId}"
    const val SOURCE = "source/{documentId}/{version}/{page}"  // existing
}

// core/domain/repository/StudySync.kt: what screens may show and do
interface StudySync {
    fun observe(session: StudySession): Flow<SyncSummary>   // pending count, last sync, last error, conflicts
    fun request(session: StudySession)
    suspend fun resolve(session: StudySession, conflictId: String, keepItemId: String?)  // null keeps both
}

// core/data/sync/SyncParticipant.kt: one kind of local data, exposed as opaque payloads
interface SyncParticipant {
    val entityType: String
    val perWorkspace: Boolean
    val appendOnly: Boolean
    val changes: Flow<*>
    suspend fun snapshot(session: StudySession): Map<String, String>
    suspend fun apply(session: StudySession, entityId: String, expected: String?, payload: String?): Boolean
    fun merge(base: String?, local: String, remote: String): SyncMerge
    suspend fun removeItem(session: StudySession, entityId: String, itemId: String)
}
```

- Kiểm: `userId`, `workspaceId` không rỗng; `GUEST` không gửi request online.
- Lỗi: `UNAUTHENTICATED` (hết phiên, khách dùng Cộng đồng), `FORBIDDEN` (workspace khác).
- Sở hữu: chỉ Huy tạo/đổi phiên. Đổi `userId` hoặc `workspaceId` hủy ViewModel cũ (`SessionScope` hiện có).
- Đồng bộ: `SyncEngine` so dữ liệu hiện tại với bản đã đồng bộ gần nhất để tìm thay đổi, nên chủ dữ liệu không cần thêm cột. Bản đề xuất cũ của `SyncParticipant` không trả nội dung cần gửi nên đã được thay, chưa có consumer nào dùng. Cách thêm loại dữ liệu: [bàn giao Release](handoff-release-app.md).
- Trùng: revision tăng dần theo `(entityType, entityId)`; gửi hoặc áp dụng lại không tạo bản ghi mới.
- Tương thích: `AccountSessionState.Ready` hiện có ánh xạ sang `Active`; `Workspace` giữ nguyên.
- Fake: [session.example.json](../contracts/examples/session.example.json), [sync-record.example.json](../contracts/examples/sync-record.example.json).
- Nghiệm thu: mỗi tính năng chạy với hồ sơ khách và tài khoản mẫu; đổi hồ sơ không thấy dữ liệu cũ.

## C2. Đề AI và thẻ nháp (Công ↔ Việt)

| Mục | C2a Đề AI | C2b Thẻ nháp |
| --- | --- | --- |
| Mã | F-TL06, F-KT01, F-KT03–04 | F-TL02, F-TL04, F-TL05, F-FC01 |
| Chủ | Công | Việt |
| Producer → consumer | backend Công → Việt | Công (và sổ câu sai) → Việt |
| Mục đích | sinh đề có kiểm cấu trúc | đưa nháp sang màn duyệt |
| Vào → ra | [quiz-request](../contracts/schemas/quiz-request.schema.json) → [quiz](../contracts/schemas/quiz.schema.json) | [flashcard-draft-batch](../contracts/schemas/flashcard-draft-batch.schema.json) → `batchId` |

**C2a v1 đã chốt theo D09.** Bên Luyện tập gọi HTTP; `QuizGenerationRepository` dưới đây mô tả adapter phía Việt. C2b dùng [FlashcardDraftInbox](../app/src/main/java/com/example/dailylearn/core/domain/repository/StudyDraftInboxes.kt). Việt triển khai receiver và route review.

**C2a là HTTP** vì F-TL06 yêu cầu API: `POST /v1/quizzes`, `Authorization: Bearer <ID token>`.

```kotlin
interface QuizGenerationRepository { suspend fun generate(request: QuizRequest): GeneratedQuiz }

interface FlashcardDraftInbox {
    suspend fun submit(session: StudySession, batch: FlashcardDraftBatch): String   // returns batchId
    suspend fun get(session: StudySession, batchId: String): FlashcardDraftBatch?
}
```

Request: `requestId`, `workspaceId`, `sourceType` (`DOCUMENT` cần `documentId`, `documentVersion`; `TOPIC` cần `topic`), `questionCount` từ 1 đến 10, `language` (`vi`/`en` như `/v1/summary` hiện có).
Response: `quizId`, `quizVersion`, `generatedByAi`, mỗi câu có `questionId`, `prompt`, `topic` (tùy chọn), đúng 4 `options{optionId,text}`, `correctOptionId`, `explanation`, `sources` (rỗng với `TOPIC`).
Draft: `batchId`, `origin`, `drafts{draftId, question, answer, citations}`. `question`/`answer` là hai mặt thẻ, giữ tên đang dùng.

- Kiểm thêm ngoài schema (backend và client): `correctOptionId` thuộc `options`; `optionId`, `questionId` không trùng; text các lựa chọn khác nhau không phân biệt hoa thường; không trả đề thiếu một phần.
- Lỗi: `INVALID_INPUT`, `UNAUTHENTICATED`, `FORBIDDEN` (tài liệu), `NOT_FOUND`, `CONFLICT` (version cũ, hoặc `requestId` dùng lại với nội dung khác), `QUOTA_EXCEEDED`, `UNAVAILABLE` (AI lỗi/đầu ra hỏng), `OFFLINE`. Khi lỗi Việt giữ cấu hình để thử lại hoặc mở đề mẫu.
- Sở hữu: đề/thẻ đã lưu thuộc người dùng, Việt lưu. Công kiểm quyền nguồn.
- Trùng: với C2b, giữ nguyên batchId/draftId khi sửa nháp hoặc retry. Với C2a, cùng `requestId` + cùng body trả cùng đề, không trừ quota lần hai. `submit` cùng `batchId` không tạo batch mới. Lưu thẻ dùng `draftId` để không nhân đôi.
- Tương thích: `Question.options: List<String>` + `correctOption: Int` → khi đọc dữ liệu cũ gán `opt-1…opt-4` theo vị trí; không xáo thứ tự dữ liệu cũ. Nháp học liệu F07 (`schemaVersion: 1`, `kind: FLASHCARD`) ánh xạ sang một draft. Thẻ hiện lưu một `citation`: lấy phần tử đầu.
- Nghiệm thu: Việt làm đủ luồng bằng [quiz.example.json](../contracts/examples/quiz.example.json) không cần backend; thẻ nháp không được lưu khi người dùng chưa duyệt; đề AI có nhãn.

## C3. Bản nháp cộng đồng (Công ↔ Nhật Anh)

| Mục | Nội dung |
| --- | --- |
| Mã | F-TL05, F-KT05, F-CD01 (MH-CD03) |
| Chủ / consumer | Nhật Anh |
| Producer | Công (lời giải); Việt (câu sai, cùng port) |
| Mục đích | chuyển nội dung **người dùng đã chọn** để rà trước khi đăng |
| Vào → ra | [community-draft](../contracts/schemas/community-draft.schema.json) → `draftId`, mở `COMPOSER` |

```kotlin
interface CommunityDraftInbox {
    suspend fun submit(session: StudySession, draft: CommunityDraft): String
    suspend fun get(session: StudySession, draftId: String): CommunityDraft?
}
```

- Trường: `draftId`, `origin`, `postType`, `body` bắt buộc; `title`, `subject` tùy chọn.
- Kiểm: `body` không rỗng; **không** chứa `documentId`, `storagePath`, ghi chú, trích đoạn PDF mà người dùng không chọn.
- Lỗi: `INVALID_INPUT`, `UNAUTHENTICATED` (khách).
- Sở hữu: nháp cục bộ của `userId` người tạo. **Không bao giờ tự đăng.**
- Trùng: cùng `draftId` ghi đè nháp, không tạo bài.
- Tương thích: `schemaVersion` 1.
- Nghiệm thu: thoát màn soạn không tạo bài; nội dung sửa được trước khi đăng.

## C4. Bộ thẻ chia sẻ (Việt ↔ Nhật Anh)

| Mục | Nội dung |
| --- | --- |
| Mã | F-CD06, F-FC01 |
| Chủ | Việt (đọc, nhập), Nhật Anh (công bố, kho) |
| Producer → consumer | công bố: Việt → Nhật Anh; thêm về: Nhật Anh → Việt |
| Mục đích | chia sẻ bản chụp, người nhận có bản sao riêng |
| Vào → ra | `deckId` → `DeckContent`; [deck-import-request](../contracts/schemas/deck-import-request.schema.json) → [deck-import-result](../contracts/schemas/deck-import-result.schema.json) |

```kotlin
data class SharedCard(val question: String, val answer: String)
data class DeckContent(val title: String, val topic: String, val cards: List<SharedCard>)
enum class DeckImportSource { COMMUNITY, CHAT }
data class DeckImportRequest(
    val importId: String, val source: DeckImportSource,
    val title: String, val topic: String, val cards: List<SharedCard>,
)
data class DeckImportResult(val deckId: String, val cardCount: Int, val alreadyImported: Boolean)

interface DeckSnapshotReader { suspend fun read(session: StudySession, deckId: String): DeckContent }
interface DeckImporter { suspend fun import(session: StudySession, request: DeckImportRequest): DeckImportResult }
```

Nội dung công khai ([shared-deck-snapshot](../contracts/schemas/shared-deck-snapshot.schema.json)): `title`, `topic`, `cards`, cùng định danh kỹ thuật `sharedDeckId`, `snapshotVersion`. `authorDisplayName`, `publishedAtMillis` là tùy chọn và **chờ P05**, vì proposal giới hạn nội dung công khai.

- Kiểm: có ít nhất 1 thẻ (không đặt giới hạn trên). Schema **cấm trường thừa**: không `citation`, ghi chú, lịch ôn, ID gốc, email. UID tác giả dùng cho quyền sửa/xóa lưu ngoài snapshot công khai.
- Tác giả xem và xác nhận nội dung trước khi công bố.
- Lỗi: `NOT_FOUND`, `INVALID_INPUT`, `UNAUTHENTICATED`, `FORBIDDEN`, `OFFLINE`.
- Sở hữu: bản sao có `deckId`, `cardId` mới, thuộc `userId` + workspace người nhận; sửa/xóa bản gốc không ảnh hưởng.
- Trùng: `importId` ổn định cho cùng một nguồn (định dạng chờ P07, ví dụ `community:{sharedDeckId}:{snapshotVersion}`); nhập lại trả `alreadyImported = true`. Hành vi khi người nhận đã xóa bản sao rồi thêm lại: chờ Việt và Nhật Anh (P07).
- Tương thích: bộ thẻ hiện chưa lưu `topic`, `importId`. Migration và giá trị mặc định cho bộ cũ **chờ P06**.
- Nghiệm thu: kho chỉ báo “Đã thêm” sau khi `import` trả về; bộ sao học và làm quiz được ở MH-LT01.

## C5. Sự kiện học và nhập thẻ từ chat (Việt ↔ Thịnh)

| Mục | Nội dung |
| --- | --- |
| Mã | F-TC01–03, F-FC02, F-KT04, F-KT06, F-CD08 |
| Chủ | Thịnh (`StudyActivityRecorder`), Việt (`DeckImporter`) |
| Producer → consumer | sự kiện: Việt → Thịnh; bộ thẻ chat: Thịnh → Việt |
| Mục đích | ghi ngày học đúng một lần |
| Vào → ra | [study-completion-event](../contracts/schemas/study-completion-event.schema.json) → `RecordResult` |

```kotlin
enum class ActivityType { FLASHCARD_REVIEW, QUIZ_SUBMISSION, EXAM_SUBMISSION }
data class StudyCompletionEvent(
    val eventId: String, val userId: String, val workspaceId: String,
    val activityType: ActivityType, val sessionId: String,
    val completedAt: String, val localDate: String, val timeZoneId: String, val topic: String,
    val ratedCardCount: Int? = null, val answeredQuestionCount: Int? = null,
)
enum class RecordResult { RECORDED, DUPLICATE }
interface StudyActivityRecorder { suspend fun record(event: StudyCompletionEvent): RecordResult }
```

- Điều kiện phát: phiên ôn hoàn tất có ≥1 thẻ đã đánh giá, hoặc bài đã nộp có ≥1 câu trả lời. Chỉ lật thẻ không phát. `FLASHCARD_REVIEW` cần `ratedCardCount`; hai loại còn lại cần `answeredQuestionCount`. `QUIZ_SUBMISSION` là quiz 10 câu từ thẻ, `EXAM_SUBMISSION` là đề thi thử.
- ID: `eventId` ổn định và duy nhất cho một phiên (định dạng chờ P07, ví dụ `study:{activityType}:{sessionId}`); `sessionId` là mã phiên/lượt làm đã lưu.
- Giao nhận: Việt lưu kết quả **và** cờ chờ gửi trong cùng giao dịch, gọi `record`, đánh dấu đã gửi; lỗi thì gửi lại cùng `eventId` (giống `QuizAttempt.eventDelivered`).
- Trùng: Thịnh loại theo `(userId, eventId)`; ngày học duy nhất theo `(userId, localDate)` **qua mọi workspace**.
- Lỗi: `INVALID_INPUT` (không gửi lại), `FORBIDDEN` (khác hồ sơ đang mở: giữ chờ), lỗi lưu (gửi lại).
- Sở hữu: kết quả thuộc Việt; ngày học thuộc Thịnh. Khách ghi cục bộ.
- Tương thích: `LearningEvent` cũ (`featureId`) giữ cho màn tiến độ hiện có; **không** tính chuỗi ngày từ nó. Dữ liệu F13 cũ (mỗi thẻ một sự kiện) không chuyển đổi nếu nhóm không yêu cầu.
- Nhập từ chat: Thịnh gọi `DeckImporter` (C4) với `source = CHAT`, `importId` ổn định theo tệp đính kèm (chờ P07).
- Nghiệm thu: gửi hai lần cho một ngày, `localDate` đúng lúc 00:30 giờ Việt Nam (ví dụ trong `examples`), một lửa mỗi ngày.

## C6. Điều khoản, báo cáo, chặn (Nhật Anh ↔ Thịnh)

| Mục | Nội dung |
| --- | --- |
| Mã | F-CD04, F-CD07, F-CD09, F-CD10 |
| Chủ / producer quy trình | Nhật Anh |
| Consumer | Thịnh (chat), Nhật Anh (bảng tin) |
| Mục đích | một quy trình chung cho bài, bình luận, tin, tệp |
| Vào → ra | [content-report](../contracts/schemas/content-report.schema.json) → [report-result](../contracts/schemas/report-result.schema.json); [terms-status](../contracts/schemas/terms-status.schema.json) |

```kotlin
data class TermsStatus(val userId: String, val currentVersion: Int, val acceptedVersion: Int?, val acceptedAtMillis: Long?) {
    val isAccepted: Boolean get() = acceptedVersion == currentVersion
}
interface TermsRepository {
    fun observeStatus(session: StudySession): Flow<TermsStatus>
    suspend fun accept(session: StudySession, version: Int)
}
enum class ContentType { POST, COMMENT, CHAT_MESSAGE, CHAT_ATTACHMENT }
enum class ModerationStatus { VISIBLE, PENDING_REVIEW, REMOVED }
// `details` is optional and not required by the proposal (pending P10)
data class ContentReport(val contentType: ContentType, val contentId: String, val conversationId: String? = null, val details: String? = null)
data class ReportResult(val reportId: String, val alreadyReported: Boolean, val moderationStatus: ModerationStatus)
interface ModerationGateway {
    suspend fun report(session: StudySession, report: ContentReport): ReportResult
    fun observeStatus(session: StudySession, contentType: ContentType, contentId: String, conversationId: String? = null): Flow<ModerationStatus>
    suspend fun blockUser(session: StudySession, blockedUserId: String)
}
```

- Kiểm: `conversationId` bắt buộc với loại chat; `reporterId` lấy từ token; phiên bản điều khoản phải là bản hiện hành (cũ → `CONFLICT`).
- Lỗi: `UNAUTHENTICATED`, `FORBIDDEN` (không thuộc hội thoại, chưa chấp thuận điều khoản khi chia sẻ), `NOT_FOUND`, `OFFLINE`.
- Sở hữu: báo cáo và trạng thái duyệt chỉ server ghi; client không đọc báo cáo của người khác.
- Trùng: khóa `(reporterId, contentType, conversationId?, contentId)`; gửi lại trả `alreadyReported = true` và tính một lần.
- Ngưỡng ẩn chờ duyệt: proposal đề xuất 3 tài khoản khác nhau để **thử**; giá trị chính thức chờ P10. Người có quyền duyệt quyết định. Khôi phục đưa về `VISIBLE`.
- Tương thích: client gặp trạng thái lạ thì ẩn nội dung.
- Cần server tin cậy (Cloud Function hoặc endpoint trong backend): **quyết định của chủ tính năng và nhóm**.
- Nghiệm thu: một tài khoản gửi lại cùng báo cáo; số tài khoản đạt ngưỡng đã chốt báo cáo một nội dung (P10).

## C7. Nhập PDF từ chat (Thịnh ↔ Công)

| Mục | Nội dung |
| --- | --- |
| Mã | F-CD08, F-TL01 |
| Chủ / consumer | Công |
| Producer | Thịnh |
| Mục đích | “Thêm vào thư viện” tạo tài liệu của người nhận |
| Vào → ra | [document-import-request](../contracts/schemas/document-import-request.schema.json) + file cục bộ → [document-import-result](../contracts/schemas/document-import-result.schema.json) |

```kotlin
data class DocumentImportRequest(
    val importId: String, val conversationId: String, val messageId: String, val attachmentId: String,
    val fileName: String, val mimeType: String, val sizeBytes: Long,
)
data class LocalFileRef(val path: String)   // app-private file, never serialized
data class DocumentImportResult(
    val documentId: String, val documentVersion: Int,
    val uploadStatus: UploadStatus, val indexStatus: IndexStatus, val alreadyImported: Boolean,
)
interface AttachmentDocumentImporter {
    suspend fun import(session: StudySession, request: DocumentImportRequest, file: LocalFileRef): DocumentImportResult
}
```

- Quyền: Thịnh kiểm người nhận là thành viên hội thoại và tải tệp qua Storage Rules về bộ nhớ riêng **trước khi** gọi. `LocalFileRef` không nằm trong JSON.
- Kiểm: PDF thật; Công kiểm lại nội dung, không tin metadata; tên qua `safeFileName`. Thư viện hiện giới hạn 10 MiB, 100 trang (`LibraryValidation`); giới hạn tệp chat do Thịnh thống nhất với Huy (proposal), chờ P11. Tệp vượt giới hạn thư viện trả `INVALID_INPUT`.
- Lỗi: `INVALID_INPUT`, `UNAUTHENTICATED`, `FORBIDDEN`, `NOT_FOUND` (tệp bị gỡ), `QUOTA_EXCEEDED`, `OFFLINE`.
- Sở hữu: tài liệu mới thuộc người nhận, `documentId` mới; không trỏ vào tệp của người gửi.
- Trùng: chat giữ `importId` ổn định khi retry. C7 xác định tài liệu nhận bằng UID, workspace, hội thoại, tin nhắn và attachment. Các định dạng ID ngoài C7 tiếp tục theo P07.
- Tương thích: dùng `LibraryRepository.enqueueUpload`; thêm `DocumentOrigin.CHAT` (bản cũ đọc thành `UPLOAD` nhờ `enumOrDefault`).
- Nghiệm thu: cổng nhận thật chạy qua Android và Firebase Emulator; bấm hai lần chỉ có một tài liệu theo phạm vi workspace. Xem [bàn giao C7](handoff-thinh-pdf-import.md).
