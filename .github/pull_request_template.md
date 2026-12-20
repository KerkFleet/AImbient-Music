## Summary

<!-- What changed and why. Call out any AGENTS.md or .cursor/rules/* change. -->

## Tests

<!-- List every test or check added or updated in this PR. New behavior ships with unit tests in the same PR. Bug fixes include a regression test that fails before the fix. Cooldown, probability, and timer tests use fake clocks and fixed random seeds. Do not invent a numeric coverage gate. -->

- 

## Self-check

<!-- One line per done-when criterion. ✅ verified, ⚠ needs a manual confirm, ❌ not met. An honest ❌ is allowed. -->

- 

## Checklist

- [ ] Scope matches the requested work; out-of-scope files were left alone
- [ ] New behavior ships with unit tests in the same PR
- [ ] Bug fixes include a regression test that fails before the fix
- [ ] Cooldown, probability, and timer tests use fake clocks and fixed random seeds
- [ ] Tests added or updated are listed above
- [ ] Per-criterion `✅` / `⚠` / `❌` self-check is included
- [ ] Built and tested with Java 17: `./gradlew test check`
- [ ] CI must be green on the final commit before merge
- [ ] No real AI music generation credits spent (generation stays mocked in tests)
- [ ] PR targets `master` and is ready for review (not draft)
- [ ] `AGENTS.md` / `.cursor/rules/*` changed only if this work asked, and that change is called out
- [ ] No secrets, hostnames, or personal emails in this PR
- [ ] Maintainer references use `KerkFleet`; no personal names in public files, commits, PRs, or branch names
- [ ] No Co-authored-by trailers or AI-agent attribution in commits or the PR body when that text is controllable
- [ ] No private service internals, infrastructure, pricing, billing, or server prompt text; client docs may say remote API or hosted service
- [ ] No tracker IDs or internal links in public files, commits, or the PR title and body; branch names use `feat/`, `fix/`, or `chore/`
