# DailyLearn Implementation Plan — Trần Lê Đức Việt (Quiz Packs & Mistakes, Pet & Streak, Community Q&A)

> **Execution guide:** 12 clean, atomic commits on branch `feat/quiz-pet-community` off `main` (`a2f429e`).

**Goal:** Deliver Trần Lê Đức Việt's full scope from `Proposal-DailyLearn-Tro-ly-hoc-tap.md`: versioned approved quiz packs with shuffle-safe `optionId` grading and Mistake Notebook (`feature/quiz`), local-calendar-date Streak & 3-stage Pet (`feature/streak`), Community Q&A with Room/Firestore & Android Share (`feature/community`), and 4-tab navigation wiring.

**Architecture:** Clean Kotlin MVVM packages (`feature/streak`, `feature/quiz`, `feature/community`), Room persistence with KSP schema export scoped by `(userId, workspaceId)` / `profileId`, API-24-safe `Calendar` + `TimeZone` date logic (zero `java.time`), and semantic Material 3 Compose UI with custom Canvas vector art.

**Tech Stack:** Kotlin 2.2, Jetpack Compose Material 3, Navigation Compose, Room 2.8.5 (KSP), Coroutines/StateFlow, Firebase Firestore & Auth, JUnit 4, Compose UI Test.

**Spec:** `Proposal-DailyLearn-Tro-ly-hoc-tap.md` (Sections 2, 5, 7, 8, 9, 10, 11)

## Ponytail + Superpowers Critique
1. **Must-fix bug in `ProgressAnalytics.kt`:** Computes streak in UTC (breaks midnight in UTC+7) and counts F09/F20/F21 instead of real study ignition (F13 >= 1 card OR F18 >= 1 answered question). Fixed via dedicated `feature/streak` using local calendar dates, `PRIMARY KEY (profileId, localDateIso)`, and non-regressing 3-stage Pet (`EGG` 0, `HATCHLING` 1..6, `ADULT` 7+).
2. **Must-fix gap in `QuizAttempt.kt` / `QuizScreen.kt`:** Grades by array index (breaks on shuffle), only 2 hardcoded questions, no explanations, no versioned offline pack, fake `MistakeReviewPreview`, and emits F18 even with 0 answered questions. Fixed via `feature/quiz` with bundled `derivatives-v1.json` (10 MCQs, stable `optionId`, citations, explanations), immutable attempt snapshots, instant Mistake Notebook, Create Flashcard into `FlashcardRepository`, and Ask Community handoff.
3. **Must-build Community Q&A (`feature/community`):** 4th bottom tab with Firestore rules isolating `/community_posts/{postId}` from `/users/{ownerId}/`, per-UID `likes/{uid}` deduplication, edit/delete/resolve for authors, report, public-only Android ShareSheet, and Room-backed `LocalCommunityRepository` for offline/demo.

## Global Constraints
- Android `minSdk = 24`, `compileSdk = 37`, NO core-library desugaring (no `java.time.*` in `app/src/main`).
- All new UI strings localized in both `values/strings_viet.xml` (EN) and `values-vi/strings_viet.xml` (VI).
- UI/UX Pro Max: zero emojis as icons, consistent rounded stroke vector glyphs, >=48dp touch targets, Light/Dark >=4.5:1 contrast, `LazyColumn` with stable keys, accessible semantics.
- Keep existing `feature_account`, `feature_flashcard`, `feature_knowledge`, `feature_assessment`, `feature_assistant` entries on `StudyHome` and legacy `assessment/quiz` / `assessment/mistakes` intact so existing tests stay green.

## Review Focus
1. Local timezone midnight boundary (UTC+7 at 00:30) credits local date, not UTC yesterday.
2. Duplicate study ignitions on same day (F13 + F18 + retries) record strictly 1 study day row.
3. Quiz submitted with 0 answered questions grades 0/N without igniting streak or emitting F18 credit.
4. Shuffled options grade by `optionId`; pack v1 -> v2 upgrade preserves historical attempt snapshots.
5. Cross-account isolation hides previous user's streak/pet/mistakes; repeated likes by same UID never double-count.

## Atomic Commits
1. `docs(plan): add implementation plan for quiz packs, pet streak, and community`
2. `feat(streak): add local-date streak and 3-stage pet domain calculator`
3. `feat(streak): persist local study days in Room and sync F13/F18 events`
4. `feat(ui): add vector pet artwork, flame badge, and home streak hero`
5. `feat(quiz): add versioned Derivatives approved pack and option-id grading`
6. `feat(quiz): persist versioned quiz packs, attempt snapshots, and mistakes in Room`
7. `feat(quiz): build approved quiz screen with option shuffle and instant mistake review`
8. `feat(quiz): add mistake notebook with retry, flashcard creation, and practice wiring`
9. `feat(community): add Q&A models, Room/Firestore repositories, and security rules`
10. `feat(community): build Q&A feed, post detail, composer, and Android share`
11. `feat(nav): wire 4-tab navigation with Community tab and mistake-to-community handoff`
12. `test(viet): add end-to-end instrumentation tests for quiz packs, pet streak, and community`
