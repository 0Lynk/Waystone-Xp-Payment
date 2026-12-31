## What changed

<!-- One paragraph: what a player now sees or can do differently. -->

## Why

<!-- The problem this solves. What was tried first, and why it was rejected. -->

## How it was verified

- [ ] `./gradlew :<mc>:test --offline` (plus `:core:test`) — suites / tests / failures:
- [ ] `./gradlew :<mc>:build --offline` — jar path, bytes and sha256:
- [ ] deployed to the test instances, `./gradlew :<mc>:runServer` smoke passed
- [ ] clicked through in game (what was clicked, what happened):

## Change log

<!-- docs/变更记录/<short-name>_<YYYY-MM-DD>.md, Chinese like the rest of docs/ -->

## Language policy

- [ ] commit messages and this description are English
- [ ] paths added or renamed under `src/` are English
- [ ] docs stay Chinese
