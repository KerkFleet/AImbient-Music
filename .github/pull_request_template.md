Fixes AIM-n

## Summary

<!-- What changed and why. Call out any AGENTS.md or .cursor/rules/* change. -->

## Tests

<!-- List every test or check added or updated in this PR. New behavior ships with unit tests in the same PR. Bug fixes include a regression test that fails before the fix. Cooldown, probability, and timer tests use fake clocks and fixed random seeds. Do not invent a numeric coverage gate. -->

- 

## Self-check

<!-- One line per issue done-when criterion. ✅ verified, ⚠ needs a manual confirm, ❌ not met. An honest ❌ is allowed. -->

- 

## Checklist

- [ ] Scope matches the Linear issue; out-of-scope files were left alone
- [ ] New behavior ships with unit tests in the same PR
- [ ] Bug fixes include a regression test that fails before the fix
- [ ] Cooldown, probability, and timer tests use fake clocks and fixed random seeds
- [ ] Tests added or updated are listed above
- [ ] Per-criterion `✅` / `⚠` / `❌` self-check is included
- [ ] Built and tested with Java 17: `./gradlew test check`
- [ ] CI must be green on the final commit before merge
- [ ] No real AI music generation credits spent (generation stays mocked in tests)
- [ ] PR targets `master` and is ready for review (not draft)
- [ ] `AGENTS.md` / `.cursor/rules/*` changed only if this issue asked, and that change is called out
- [ ] No secrets, hostnames, webhook URLs, or personal emails in this PR
