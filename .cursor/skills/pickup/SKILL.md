---
name: pickup
description: Pick up an AIM Linear issue and open a ready PR. Use when asked to implement an AIM-n issue.
---

# /pickup

Follow [`.cursor/rules/linear-issue-pickup.mdc`](../../rules/linear-issue-pickup.mdc).

Branch from `master` using the Linear branch name, open a ready PR titled `[AIM-n] …` with `Fixes AIM-n`, list the tests added, include a per-criterion `✅` / `⚠` / `❌` self-check, then report the PR URL and head SHA. Never wait on CI or merge.
