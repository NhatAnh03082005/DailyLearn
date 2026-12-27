# Tiêu chuẩn viết code

Kiến trúc: [PROJECT_STRUCTURE](PROJECT_STRUCTURE.md) (có thẩm quyền). Mọi ví dụ ở đây tuân theo đó.

## 1. Nguyên tắc

| ID | Luật | Cách kiểm |
| --- | --- | --- |
| EN-1 MUST | Giữ code đang chạy; sửa dần, không viết lại nếu chưa được đồng ý | diff đúng phạm vi |
| EN-2 MUST | Một PR không kèm format, đổi tên, refactor ngoài nhiệm vụ | review file thay đổi |
| EN-3 MUST | Hợp đồng chỉ đổi theo [quy trình](INTEGRATION_CONTRACTS.md#0-quy-tắc-chung) | reviewer |
| EN-4 SHOULD | Ngoài ranh giới Clean Architecture bắt buộc, không thêm abstraction/dependency khi chưa có nhu cầu | review |
| EN-5 MAY | Thuật toán, pattern, thư viện trong tính năng của mình | |

## 2. Định dạng

- MUST: UTF-8, 4 dấu cách, Kotlin official style (`kotlin.code.style=official`), PEP 8 cho Python, theo `.editorconfig`.
- SHOULD: dòng ≤ 120 ký tự; xuống dòng mỗi tham số một dòng khi dài; dùng trailing comma.
- MUST: không wildcard import mới; xóa import thừa (Android Studio *Optimize Imports* trên file đang sửa).
- SHOULD: mỗi file một kiểu chính; các kiểu nhỏ liên quan được ở chung (`FlashcardViewModel.kt`).
- Không đặt giới hạn độ dài hàm/file; tách khi một phần có trách nhiệm riêng cần đọc hoặc test riêng.

## 3. Đặt tên

Tên trong code bằng tiếng Anh. MUST giữ tên trường hợp đồng đã công bố. Không đổi tên chỉ để đẹp.

| Loại | Quy ước | Đúng | Sai |
| --- | --- | --- | --- |
| Biến, tham số, property | lowerCamelCase | `documentVersion` | `DocVer` |
| Boolean | is/has/can | `isLoading` | `loading_flag` |
| Hằng | UPPER_SNAKE | `MAX_PDF_BYTES` | `maxPdfBytesConst` |
| Collection | số nhiều / `xById` | `cardsById` | `cardList2` |
| Hàm, method | động từ | `recordReview()` | `reviewData()` |
| Callback UI | `on…` | `onOpenCitation` | `clickCitation` |
| Class | PascalCase theo vai trò | `QuizRepository` | `QuizManager2` |
| Interface | không tiền tố `I` | `AuthRepository` | `IAuthRepository` |
| Enum / giá trị | PascalCase / UPPER_SNAKE | `IndexStatus.READY` | `indexStatus.ready` |
| Package, thư mục | chữ thường | `feature.groupchat` | `feature.GroupChat` |
| File | theo kiểu chính | `ReviewSchedule.kt`, `solve_service.py` | `review-schedule.kt` |
| Composable | PascalCase | `FlashcardScreen` | `flashcardScreen` |
| ViewModel | `<X>ViewModel` | `SolveViewModel` | `SolveVM` |
| UI state | `<X>UiState` | `FlashcardUiState` | `FlashcardData` |
| Sự kiện UI | hàm ViewModel hoặc `<X>UiEvent` | `rateCard()` | `handle(type: String)` |
| Use case | `<Verb><Noun>UseCase` | `GenerateQuizUseCase` | `QuizHelper` |
| Repository | `<X>Repository`; impl `Local/Firebase/Http<X>Repository` | `LocalQuizRepository` | `QuizRepositoryImpl1` |
| DTO / Entity / DAO | `…Dto` / `…Entity` / `…Dao` | `ReviewProgressEntity` | `ReviewTable` |
| Mapper | `toX()` | `toEntity()` | `convert()` |
| Endpoint | `/v1/` + danh từ số nhiều, chữ thường | `POST /v1/quizzes` | `/v1/makeQuiz` |
| JSON, trường Firestore | lowerCamelCase | `workspaceId` | `workspace_id` |
| Collection Firestore | lowerCamelCase số nhiều | `sharedDecks` | `Shared_Deck` |
| Bảng Room | lower_snake số nhiều | `flashcard_decks` | `FlashcardDeck` |
| Cột Room | lowerCamelCase (như hiện có) | `nextReviewAtMillis` | `next_review` |
| Bảng/cột SQLite backend | snake_case | `learning_events.event_id` | `eventId` |
| Loại sự kiện / SSE | UPPER_SNAKE / lower_snake | `QUIZ_SUBMISSION`, `text_delta` | `QuizDone` |
| Mã lỗi | UPPER_SNAKE từ `ErrorCode` | `NOT_FOUND` | `ERR_404` |
| Biến môi trường | UPPER_SNAKE | `GEMINI_API_KEYS` | `geminiKey` |
| Python | snake_case; class PascalCase | `record_event` | `recordEvent` |
| Class test | `<X>Test` / `test_<x>.py` | `QuizGradeTest` | `TestStuff` |
| Hàm test | camelCase mô tả hành vi / `test_…` | `switchedWorkspaceRejectsBeforeNetwork` | `test1` |
| Resource | `<feature>_<mô_tả>` | `flashcard_next_review` | `text12` |

## 4. Kotlin

- MUST: `val` mặc định; state công khai là chỉ đọc (`asStateFlow()`), `MutableStateFlow` để `private`.
- MUST: không `!!` mới khi có thể dùng biến cục bộ hoặc `requireNotNull` có lý do.
- MUST: bắt `CancellationException` trước `Exception` và ném lại.
- MUST: I/O ngoài main thread (`Dispatchers.IO` ở repository); không `GlobalScope`; đóng tài nguyên bằng `use`.
- MUST: ghi nhiều bản ghi liên quan trong một transaction (`database.withTransaction`).
- MUST: không dùng `java.time` khi `minSdk = 24` và chưa bật desugaring.
- SHOULD: dùng `sealed interface`/`enum` thay chuỗi trạng thái.

```kotlin
// Good (ViewModel; repository is a domain interface)
try {
    repository.recordReview(deck, cardId, eventId, rating, now)
} catch (cancellation: CancellationException) {
    throw cancellation
} catch (_: Exception) {
    mutableReviewSubmission.value = ReviewSubmission(eventId, ReviewSubmissionStatus.FAILED)
}

// Bad: swallows cancellation and the failure
runCatching { repository.recordReview(deck, cardId, UUID.randomUUID().toString(), rating, now) }
```

Ví dụ sai còn tạo ID mới mỗi lần thử lại, làm mất chống trùng.

## 5. Android và Compose

- MUST: màn hình đọc state bằng `collectAsStateWithLifecycle()`; state đi xuống, sự kiện đi lên.
- MUST: composable tái sử dụng nhận dữ liệu và callback, không nhận ViewModel.
- MUST: side effect đặt trong `LaunchedEffect`/`DisposableEffect` với key đúng, không chạy trong thân composable.
- MUST: ViewModel gắn với phiên nằm trong `SessionScope` để đổi tài khoản không lộ dữ liệu cũ.
- MUST: việc phải chạy tiếp sau khi đóng app dùng WorkManager với unique work theo ID; việc gắn màn hình dùng `viewModelScope`.
- MUST: chỉ tầng data truy cập Room/Firebase/HTTP; ViewModel chỉ dùng use case hoặc repository interface. SHOULD: state tạm của UI dùng `rememberSaveable`.

```kotlin
// Good
@Composable internal fun DeckRow(title: String, onOpen: () -> Unit)
// Bad
@Composable internal fun DeckRow(context: Context) { DailyLearnDatabase.get(context) /* presentation reaching into data */ }
```

## 6. Python

- MUST: handler (`*_http.py`) chỉ đọc request, gọi service, ghi response; nghiệp vụ ở `*_service.py`, nhận adapter qua tham số ([tách lớp](PROJECT_STRUCTURE.md#5-backend-python-tương-đương-giữ-thư-mục-phẳng)).
- MUST: kiểm độ dài, kiểu, tập trường của input (như `SolveInput.parse`); xác thực và kiểm quyền trước khi đọc nguồn.
- MUST: cấu hình đọc từ môi trường qua một điểm (`gemini_config.py`); thêm biến mới vào `.env.example`.
- MUST: ánh xạ lỗi ngoài dự kiến sang `UNAVAILABLE` và ghi sự kiện đã lược dữ liệu nhạy cảm. Chỉ ghi traceback khi đã xác minh log không chứa token, khóa hoặc nội dung riêng.
- SHOULD: type hints cho hàm công khai; `@dataclass(frozen=True)` cho dữ liệu vào.

```python
# Good
def record_event(self, uid: str, payload: dict) -> tuple[bool, dict]: ...

# Bad: trusts the client-supplied identity and leaks internals
def record(payload):
    try:
        save(payload["uid"], payload)
    except Exception as e:
        return {"error": str(e)}
```

## 7. Hằng số, log, TODO

- MUST: giới hạn **đã được duyệt** đặt trong một object (`LibraryValidation`, `AuthValidation`), không lặp số ở nhiều nơi.
- MUST: không log token, API key, email, nội dung tài liệu, câu trả lời, tin nhắn.
- MUST: xóa code chết và code bị comment do chính mình thêm.
- TODO/FIXME MUST theo mẫu:

```kotlin
// TODO(F-KT04): persist option IDs once legacy attempts are migrated.
// FIXME(#42): streak uses UTC days; wrong between 00:00 and 07:00 in Vietnam.
```

## 8. Comment và tài liệu

Comment tiếng Anh, giải thích **vì sao**, ràng buộc, giả định. Tài liệu giải thích trong `docs/` bằng tiếng Việt.

| Bắt buộc (MUST) | Không cần |
| --- | --- |
| interface/kiểu trong `core` (KDoc: ý nghĩa, đơn vị, lỗi ném ra) | getter, tên đã rõ |
| quy tắc nghiệp vụ (kèm mã F), thuật toán khó hiểu | lặp lại lệnh bên dưới |
| workaround (nguyên nhân, khi nào bỏ) | lịch sử thay đổi (đã có Git) |
| chỗ nhạy cảm bảo mật (giả định tin cậy) | |

```kotlin
/** Records one study day per profile and local date (F-TC01). Safe to retry with the same eventId. */
suspend fun record(event: StudyCompletionEvent): RecordResult

// Good: AtomicFile can log a failed rename without throwing, so verify before acknowledging.
// Bad:  write the file
```

```python
def record_event(self, uid: str, payload: dict):
    """Store an event once per (uid, eventId); uid must come from a verified token."""
```
