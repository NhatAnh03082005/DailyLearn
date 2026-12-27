# Assessment seminar storage

> Tư liệu seminar theo mốc triển khai ghi trong tài liệu. Dùng [proposal](Proposal-DailyLearn-Tro-ly-hoc-tap.md) cho phạm vi hiện tại và [hướng dẫn kỹ thuật hiện hành](ENGINEERING_GUIDE.md) cho tiêu chuẩn.

F17 stores questions in a private, non-backed-up Android file scoped to the
injected account and workspace. The debug fixture namespace is separate from
signed-in data. The file uses schema version 1 and atomically replaces records.
Question edits preserve the ID, increment the version and reject stale updates.
A question has a topic, exactly four distinct options, a zero-based correct
option, and an optional shared Citation. F16 and F20 can reuse
QuestionBankRepository.save after their own review flow.

The debug entry performs actual local writes and reads. The fixture session
selects an isolated local scope. Firestore and Room are integration decisions
for review. This storage declares no public API endpoint or cloud schema.

Synthetic sample for rehearsal: “Derivative of x²?” with topic “Calculus”,
options x, 2x, x², 2, and correct option 2 (stored index 1).

## F18 short quiz

The debug route selects two bank questions if available, and provides an explicit
sample quiz. The sample uses the power rule for x² and x³. The known rehearsal
score for choices 2x and 3x is 1/2 (50%). Each correct choice counts one point.
Wrong and unanswered choices count zero. Percentages use integer division.

Submitting atomically persists a locked attempt with copies of the ordered
question versions and options, selected answer indices, and a millisecond UTC
submission timestamp. A repeated attempt ID returns the original result.
The score can be reconstructed after relaunch or later F17 edits.
The adapter publishes F18 after persistence, with eventId f18-{attemptId};
a successful delivery is marked locally and interrupted delivery uses the same
ID. F23 must deduplicate by event ID and supply an authenticated sink.
