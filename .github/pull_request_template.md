<!--
PR title: BLINK-N: what changed (imperative, no full stop)
  e.g. BLINK-26: Repo hygiene: .gitignore, .gitattributes, PR template
Branch: type/BLINK-N-short-desc · Commits: BLINK-N type(scope): what · All commits signed
Delete any section that does not apply.
-->

Jira: BLINK-

## What

<!-- One or two sentences: what this PR changes. -->

## Why

<!-- The problem or story behind it. Link the bug, audit or Q&A item if there is one. -->

## How

## <!-- Main changes, file by file or step by step. -->

## How I tested it

<!-- Red → green: which test failed first, which tests pass now. Plus any manual checks. -->
<!-- - [x] `git check-ignore -v` shows a matching rule for `backend/env.prod.yaml`, `x.asc`, `blinkstay-config-files.txt`, `ticked.txt`, `some.dump` -->

- [ ] `./mvnw verify` green locally (backend)
- [ ] `npm run lint` and `npm run build` green (frontend)
- [ ] Manual check:

## Checklist

- [ ] PR title starts with the Jira key (`BLINK-N: ...`)
- [ ] Every commit is signed (`git log --pretty="%h %G? %s" main..HEAD` shows `G`)
- [ ] No secrets or local files added (`.env`, `env.prod.yaml`, `*.dump`, `*.asc`, chat dumps, cookie jars)
- [ ] New or changed URL rule → row in `SecurityRulesTest`; new 401 code → test in `JWTFilterTest`
- [ ] Booking or payment change → `BookingFlowIT` and `ConcurrencyIT` still green
- [ ] Backend and frontend parts of a story are both merged before the story is marked Done
- [ ] Docs updated if needed (backlog, interview Q&A, runbook)

## Deploy notes

<!-- New environment variables on Render, database changes, anything to do after the merge. "None" if nothing. -->

None

## Screenshots

<!-- Frontend changes only. -->
