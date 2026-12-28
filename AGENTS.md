# Agent instructions (DailyLearn)

Use `docs/ENGINEERING_GUIDE.md` to locate standards when needed. For each task, read only the applicable requirements in `docs/Proposal-DailyLearn-Tro-ly-hoc-tap.md` and the relevant sections below. For a cross-feature task, read the relevant contract and pending decision.

| Task involves | Read |
| --- | --- |
| New or restructured Kotlin/Python code | `docs/PROJECT_STRUCTURE.md`, `docs/CODING_STANDARDS.md` |
| Layering example | `docs/ARCHITECTURE_EXAMPLES.md` |
| Another member's feature | `docs/INTEGRATION_CONTRACTS.md` (section 0 and the relevant C#), `docs/DECISIONS.md` pending items |
| Storage, JSON, errors, sync | `docs/DATA_STANDARDS.md` |
| UI | `docs/UI_STANDARDS.md` |
| Git, commit, PR | `docs/GIT_WORKFLOW.md` |
| Tests, security, dependencies | `docs/QUALITY_STANDARDS.md` |

Rules:
1. Use the proposal's requirement IDs for current work. Read legacy F01–F25 references as historical context.
2. Inspect the existing implementation before modifying it; reuse it where practical.
3. Follow Clean Architecture for new and modified code. Do not perform unrelated architectural migrations, moves or formatting.
4. Treat pending decisions as open until an applicable decision is recorded. Follow D09 and record explicit project-leader authorization when used.
5. Select feature-local dependencies independently under the quality standards and disclose them in the PR. Coordinate changes that affect shared components, build configuration, or other features. Follow D09 for shared changes. Record agreement or a project-leader decision, compatibility impact, and affected members before merge.
6. Work on a short-lived `<type>/<short-description>` branch from `main`; put all changes to `main` through a PR and use Merge Commit.
7. Self-review the diff and check applicable build, lint, test, and CI results. Report commands, results, baseline failures, and any gaps. Authors may merge their own PR after the gates and any decision required by D09. Peer review is optional.
8. Commit, push, merge, and notify external recipients only as authorized. Retain all local and remote branches after merging. Prepare the handoff described in `docs/GIT_WORKFLOW.md` for affected members. Never expose secrets.
