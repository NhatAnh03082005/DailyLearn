# Assessment seminar storage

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
