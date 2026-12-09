# How the chats work together

Chats do not share memory. Everything they share is in this repo: the plan (STATUS), the decisions
(DECISIONS), the interfaces (CONTRACTS), who owns what (OWNERS). Each chat is a session with the repo
attached, so it reads the code itself and pushes its own branch. No tokens in chats.

## Roles
| Chat | Owns | Never touches |
|---|---|---|
| **MASTER** (one, long-lived) | `docs/*`, backlog, contract changes, reviews, merges | code folders |
| **BACKEND** | everything except `whatsapp/` (incl. `application.properties`, `pom.xml`, workflows) | `whatsapp/` |
| **WHATSAPP** | `<base>/whatsapp/` and its tests folder (OWNERS) | the rest of the backend |
| **PLANT** | `plant/` | other folders |
| **META-SETUP** | nothing in git; Meta screens, templates, token handling (via handoff) | code |
| **DEPLOY** / **SITE-<name>** | its entry in `docs/DEPLOYMENTS.md` (via handoff) | code |

One task per role chat. New chat when the task is done or the chat gets long. Name chats
`<ROLE> | F<n> <short task>`; a second chat for the same task adds `v2`. Every role chat ends with a
HANDOFF for MASTER.

| Task | Chat name |
|---|---|
| (all) | `MASTER \| WhatsApp Alerter` |
| F-S1 | `BACKEND \| F-S1 secrets to env vars` |
| F-T | `BACKEND \| F-T offline tests` |
| F-D | `BACKEND \| F-D deploy by tag` |
| F-R | `DEPLOY \| F-R production runner` |
| F1 | `META-SETUP \| F1 account, payment, token` |
| F2 | `META-SETUP \| F2 templates` |
| F3 | `WHATSAPP \| F3 Meta sender` |
| F4 | `WHATSAPP \| F4 webhook` |
| F5 | `BACKEND \| F5 provider switch` |
| F6 | `BACKEND \| F6 ACK closes alert` |
| F7 | `DEPLOY \| F7 release and webhook live` |
| F8 | `TEST \| F8 end-to-end on test number` |
| F9 | `SITE-Baga \| F9 DPC switch to Meta` |
| F10 | `SITE-Conveyor \| F10 conveyor switch to Meta` |
| F11 | `BACKEND \| F11 Zotoc off` |
| F12 | `BACKEND \| F12 skip cutoff from config` |

## The loop for every task
1. **MASTER** adds a STATUS row `F-<n>` and writes the opener.
2. You start a **new session with the repo attached** and paste the opener.
3. The role chat works on `feat/<role>-f<n>-<short>`, runs the suites, pushes, writes the HANDOFF.
4. You paste the HANDOFF into MASTER.
5. MASTER reviews, runs every suite, merges (or sends it back), updates STATUS/DECISIONS/CONTRACTS.
6. When a set of tasks is merged and green: you create the release tag `v0.<n>`; MASTER verifies it.

## Role opener (MASTER fills it in)
```
ROLE: <ROLE>. Task F<n> (<D-entry if any>). Start from docs/STATUS.md.
Branch feat/<role>-f<n>-<short>. You own <folder>/.
1. <step>
2. <step>
Contract: <the CONTRACTS lines that apply; never change them here>
Tests: <exact cases>. Run <suite commands> before the handoff.
Handoff: files, tests (counts), contract lines for MASTER, requests for other folders.
```

## Handoff (the role chat ends with this; paste it into MASTER)
```
HANDOFF <ROLE> <date> (F<n>), branch <name>, <commit>
Changed files: ...
Behaviour change: ...
Contract impact: none | <exact new/changed lines for CONTRACTS>
Install/deploy impact: none | ...
Decision to record: none | ...
Tests: <suite: passed/failed counts>
Open risks / follow-ups / requests for other folders: ...
```

## Test suites (MASTER runs all of them before a merge)
| Suite | Command |
|---|---|
| alertService, all tests (includes `whatsapp/`) | `./mvnw test` (Maven wrapper in the repo root) |

`./mvnw test` runs offline (F-T): H2 in memory, reminder scheduler off, Zotoc mocked.
**Never** run the app locally with the default `application.properties` (`./mvnw spring-boot:run`):
it connects to the production DB with real Zotoc credentials and the reminder scheduler can send real
WhatsApp messages. Safe local run: a local MySQL, `--alerts.scheduling.enabled=false`, dummy Zotoc URLs.

Deployment: only a tag `v*` deploys (F-D). A merge to `main` deploys nothing. No deployment until the
combined release (D-014).

## Git and releases
- One `main`. Branches `feat/...` (tasks), `fix/...` (bugs), `docs/...` (MASTER). PR per branch.
- Commit message `<area>: <what> (F<n>, D-<n>)`.
- Tags `v0.<n>`, created by the owner in GitHub (Releases > Draft a new release). Deployments run a tag.
- Never in git: secrets (Meta token, app secret, verify token, number PIN, Azure keys, DB passwords),
  real configs (only `*.example.*`), large binaries, data, logs.
