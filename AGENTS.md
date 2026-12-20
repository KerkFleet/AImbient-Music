# AImbient Music

- Build and test with Java 17: `./gradlew test check`.
- Follow the 5-layer architecture in [`.cursor/rules/architecture.mdc`](.cursor/rules/architecture.mdc) and [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).
- Follow Minecraft/Forge guidance in [`.cursor/rules/rules.mdc`](.cursor/rules/rules.mdc). Config is YAML, not `ForgeConfigSpec`.
- Follow build, test, and workflow guidance in [`.cursor/rules/development.mdc`](.cursor/rules/development.mdc).
- Player and runtime checks live in [`docs/RELEASE_CHECKLIST.md`](docs/RELEASE_CHECKLIST.md). Desktop sandbox Forge/audio checks are owned by AImbient QA & Release.
- PRs target `master`. There is no staging branch. Merge only when CI is green on the final commit.
- `v*` release tags require Shelby's explicit OK.
- CI and development use mocked or fake generation. Never spend real AI music generation credits.
- Linear team `AIM` is the live tracker. Do not append every PR or session to `docs/IMPLEMENTATION_LOG.md`.
- Create Linear issues per [`.cursor/rules/linear-issue-creation.mdc`](.cursor/rules/linear-issue-creation.mdc).
- Pick up Linear issues per [`.cursor/rules/linear-issue-pickup.mdc`](.cursor/rules/linear-issue-pickup.mdc).
- Worker PRs use the Linear branch name, title `[AIM-n] …`, body `Fixes AIM-n`, open ready (not draft), and never wait on CI or merge.
- After 3 failed attempts on a stuck issue: stop, open no partial PR, and mark the issue Blocked.
- If rules conflict, stop and ask. Do not guess.
- Java shortcut bans: no `@SuppressWarnings` hiding bugs, no disabling checkstyle, no `@Disabled` or commented-out tests, and no empty `catch` blocks.
- This repository is public. Keep secrets, hostnames, webhook URLs, and personal emails out of repo docs, rules, PR bodies, and commits.
