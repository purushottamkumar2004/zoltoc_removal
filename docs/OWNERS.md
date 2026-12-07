# Folder ownership

One owner per folder. A chat changes only the folder it owns. Anything that crosses folders is a
contract (CONTRACTS.md): MASTER first. Repo `zoltoc_removal` (D-011); base package
`com.insightzz.alertService`.

| Folder | Owner chat | Others may |
|---|---|---|
| `docs/` | MASTER | read; DEPLOY/SITE chats send their entry via handoff |
| `src/main/java/com/insightzz/alertService/whatsapp/` and `src/test/java/com/insightzz/alertService/whatsapp/` | WHATSAPP | read |
| everything else in the repo: other packages, `src/main/resources/`, `pom.xml`, `.github/workflows/` | BACKEND | read |
| `plant/` (optional, Q6; not created yet) | PLANT | read |

Boundary rules (D-010):
- WHATSAPP code imports nothing from the rest of the backend. BACKEND code uses only the two
  interfaces in `whatsapp/api/` (CONTRACTS 6). A change to those interfaces is a contract change.
- New `whatsapp.*` config keys and the build file belong to BACKEND: WHATSAPP asks for them in the handoff.

Non-code roles: **META-SETUP** (Meta account screens, templates, token handling) and **DEPLOY** (Azure
server, Shubham has the access) change no folder; they report through a handoff.

Rules: one task per chat, one branch per task; changes elsewhere are requests in the handoff; a
contract change needs a D-entry.
