<!-- Title: <type>(<scope>): <description> · Merge method: Create a merge commit -->
## Requirement
Proposal requirement or issue. For docs and tooling, state the purpose.

## Summary
-

## How to test
Screen or command, input, expected result:

## Quality gates
| Gate | Result (passed / failed / not run + reason / n/a) |
| --- | --- |
| `:app:assembleDebug` (and `assembleRelease` if applicable) | |
| `:app:lintDebug` | |
| Unit / device tests | |
| `tools/check_architecture.py` | |
| `contracts/validate.py` | |
| Backend compile and tests | |
| GitHub Actions on the final commit | |

## Screenshots (UI changes, vi + en)

## Impact
- [ ] Contract change — producers/consumers tagged, compatibility:
- [ ] Database change (migration, schema JSON, old-data test):
- [ ] Dependency change (reason and scope). Record the applicable D09 decision for shared or build changes.
- [ ] Firebase Rules change:
- [ ] Removes legacy code (dependencies checked and affected parties agreed):
- [ ] None of the above

## Self-review
- [ ] Only related changes; no secrets or sensitive logs
- [ ] New and modified code follows the layer dependency rules
- [ ] Profile isolation, safe retry, errors and cancellation handled
- [ ] Strings in both languages
- [ ] Checked build, lint, tests and GitHub Actions for the final changes. Baseline failures have evidence.
- [ ] Resolved merge conflicts and blocking issues raised on the PR.
- [ ] Recorded the agreement or project-leader decision (D09), rationale, compatibility impact and affected members for shared changes.

The author can merge using a Merge Commit after completing self-review and the applicable gates.
Retain the head branch locally and on the remote after merging.

## Post-merge handoff

- Affected members and notification channel
- PR link and merge SHA
- Changes or new features, API and contract impact, compatibility or migration notes
- How to verify, integration steps and remaining work
