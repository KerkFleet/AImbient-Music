---
name: issues
description: Create AIM Linear issues from Dev Lead specs. Use when asked to file or draft an AIM issue.
---

# /issues

Follow [`.cursor/rules/linear-issue-creation.mdc`](../../rules/linear-issue-creation.mdc).

Create issues only on Linear team `AIM`, leave them in `Backlog` until the plan passes, and use the done-when checklist. Each done-when item names the test or check that proves it and maps to spec `DW-*` numbers. Bug issues require a regression test. Tests ship in the same issue as the code. Run the pre-build readiness checklist before treating an issue as ready.
