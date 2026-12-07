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
`<ROLE> | <task>`.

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

Today the only test is `contextLoads`, which starts the app against the production Azure DB. Until F-T
gives a test profile, a test run needs that DB or fails: never run tests against production data.

Deployment: until F-D is done, **every push or merge to `main` deploys to production** through the
"Deploy Alert" workflow. MASTER merges only what is meant to go live.

## Git and releases
- One `main`. Branches `feat/...` (tasks), `fix/...` (bugs), `docs/...` (MASTER). PR per branch.
- Commit message `<area>: <what> (F<n>, D-<n>)`.
- Tags `v0.<n>`, created by the owner in GitHub (Releases > Draft a new release). Deployments run a tag.
- Never in git: secrets (Meta token, app secret, verify token, number PIN, Azure keys, DB passwords),
  real configs (only `*.example.*`), large binaries, data, logs.
