# Project status

Owned by MASTER; updated after every handoff and every real-world run. Last updated: 2026-12-11 (v0.3).

## Current state (five lines)
1. Goal: the 3 live projects alert through Meta WhatsApp Cloud API instead of Zotoc; Zotoc off by end of December 2026.
2. The alertService (`zoltoc_removal`, Spring Boot) sends every WhatsApp message through Zotoc's bot API (`ZoTokClient`) and receives button presses on `/api/alerts/action`; plants poll it for actions and ACK (CONTRACTS 3).
3. Safe baseline in v0.1 (c27cf0b): 8 offline tests (F-T), deploy only on tags (F-D). Nothing from this repo has ever been deployed: it has no online runner; production still runs the last deploy from MLIT18/AlertService.
4. Meta: portfolio, WhatsApp account and number (+91 73910 11519) exist; verification in review; app in Development mode; payment, token, templates, webhook not done.
5. Code complete for DPC (F3-F6, F12, F14, F15): tag v0.3 on 3677a9a = the version to go live (not deployed yet; F7). Before going live: F1 rest, F2 templates, Q4 recipients, F-R runner, F7. (code, tested locally). No deployment until one combined release (D-014); F-R (runner) before that. F-S1 postponed (D-013).

## Tasks
Status in the first cell: `F<n>` = open; `F<n> (DONE, PR #<n>: <test counts>)` = done;
`F<n> (DROPPED by D-<n>)` = not done. Dates are the plan of 2026-12-01 (Mon-Fri, 25 Dec off).

| Task | Owner chat | What | Done when |
|---|---|---|---|
| F0 (DONE 2026-12-07, code review) | setup chat | Read the alertService; CONTRACTS 1-5 confirmed against commit 9df4d90 | CONTRACTS marked CONFIRMED |
| F-S1 (POSTPONED by owner 2026-12-09; branch feat/backend-fs1-secrets kept, commit 8feec66) | You + BACKEND + DEPLOY | Repo stays public (owner decision 2026-12-07); `application.properties` holds the Azure MySQL user + password, the Zotoc `workspace-id`, `client-id` and `signature`, and (commented) an old local DB password: env vars on the server first, then code reads `${...}`, then rotate (DB password; Zotoc signature if Zotoc allows); restrict actuator to `health` (now `*`). Git history is public and keeps the old values, so rotation is mandatory | No secret in `main`; old DB password no longer works; service still healthy |
| F-T (DONE, PR #3: 8 passed, 0 failed, verified by MASTER on main a96367a) | BACKEND | Tests runnable without the production DB: a test profile (H2 or Testcontainers) so `./mvnw test` passes offline; first unit tests for `action`, `raiseAlarm`, `pendingRaiseAlarm` (DPC) | `./mvnw test` green on a machine with no Azure access |
| F-D (DONE, PR #5: 8 passed, 0 failed, verified by MASTER on v0.1) | BACKEND + DEPLOY | The workflow "Deploy Alert" deploys on every push to `main`: change it to deploy on tags `v*` (D-012) | A merge to `main` deploys nothing; pushing tag `v0.<n>` deploys |
| F1 (MOSTLY DONE: token verified 2026-12-11; prepaid funds via UPI 2026-12-15; WABA subscribed to app 2026-12-15; second admin open; see DEPLOYMENTS go-live checklist) | META-SETUP (You) | Payment method in INR; app linked to the WhatsApp account of +91 73910 11519; hello_world from that number; system-user token into the server environment; Shubham as second admin | hello_world from +91 73910 11519 arrives (plan: by 11 Dec) |
| F2 (DONE for DPC: dpc_defect_alert, dpc_defect_realert ACTIVE (approved, seen 2026-12-14); language `en`; conveyor later) | META-SETUP (You) | Submit templates (CONTRACTS 9) | Templates APPROVED |
| F3 (DONE, PR #7: 32 passed, 0 failed, verified by MASTER) | WHATSAPP | `whatsapp/api/` (CONTRACTS 6) + Meta sender implementing `AlertNotifier` for all 6 kinds (CONTRACTS 5, 7); recipients from config; unit tests with a mocked HTTP server | Request bodies match CONTRACTS 7; errors come back in `SendResult`; tests pass (plan: 2-9 Dec) |
| F4 (DONE, PR #9: 66 passed, 0 failed, verified by MASTER) | WHATSAPP | Webhook (CONTRACTS 8): verify, signature, dedupe, payload -> `ButtonActionListener`; tests with Meta sample payloads | A sample tap calls the listener once with the right values; a bad signature is rejected |
| F5 (DONE, PR #11: 90 passed, 0 failed, verified by MASTER) | BACKEND | Provider switch per product/location (D-007) at every `ZoTokClient.sendMessage` call (DPC + conveyor processors, reminder scheduler); implement `ButtonActionListener` via `AlertService.action`; config keys (CONTRACTS 10) | Provider ZOTOC: unchanged behaviour (tests); provider META: each kind reaches `AlertNotifier` (mock) |
| F6 (DONE, PR #13: 106 passed, 0 failed, verified by MASTER) | BACKEND | ACK closes the alert on any status, stores status + feedback (D-008, CONTRACTS 3.4) | A FAILURE ACK no longer blocks the next pending action (test) |
| F7 | DEPLOY (Shubham) | Release with F3-F6; webhook `/whatsapp/webhook` registered in the app (field `messages`); app to Live mode (Q5) | Meta verifies the webhook; a test tap reaches the service (plan: 10 Dec) |
| F8 (LOCAL PASS 2026-12-16/17, laptop + local profile: alert -> Meta -> tap -> webhook (signature OK) -> action stored -> plant poll -> ACK -> 'Alarm raised for 2 minutes / Action complete' + 'alert closed' on the phone; open: dpc_defect_alert delivery held by Meta pacing, app still Unpublished) | You + WHATSAPP + BACKEND | End-to-end on the test number: each message kind, each button, plant ACK, bad signature, duplicate event | Checklist passes (plan: 14-15 Dec) |
| F9 | SITE-Baga (You) | DPC UTCL-Baga provider = META, Zotoc kept as rollback | Alerts, reminders and all 3 buttons work through Meta for 3 working days (plan: 16-21 Dec) |
| F10 | SITE-conveyor (You) | Both conveyor projects provider = META (Q3) | Same check (plan: 22-24 Dec) |
| F11 | You + BACKEND | Zotoc off: provider META everywhere; contract closed (Q2); later remove `ZoTokClient`, `/action` endpoint, `bot_configuration`, `zotok_token` (Q9) | No traffic to Zotoc (plan: 28 Dec) |
| F12 (DONE, PR #15: 120 passed, 0 failed, verified by MASTER on main 26026d5) | BACKEND | Fix the testing value left in production: re-alert after skip uses a 5-minute cutoff (`minusMinutes(5)`, comment says 3 days) in `DpcAlertProcessor.createAlert` (Q8); and the skip lookup has no plant filter, so a skip at one plant affects another (found in F6) | Cutoff from config, default 3 days; lookup limited to the same plant; tests |
| F-R | DEPLOY (Shubham) | Before the first real release: register the production self-hosted runner on `whatsapp_deploymet` (D-021; was zoltoc_removal) (Q10: move it from MLIT18/AlertService or run a second one); confirm health-check port 8084 vs `server.port=8092`; check whether `deploy-service.ps1` uses `$env:VERSION` (now the tag, was the SHA) | A test tag deploys and the health check passes |
| F14 (DONE, PR #17) | WHATSAPP | DPC Meta messages read exactly like today's Zotoc messages (D-018); new kind ACTION_ACK | Templates and texts as CONTRACTS 5/9; tests |
| F15 (DONE, PR #18: main 146 passed, 0 failed, verified by MASTER) | BACKEND | Reply after an accepted Meta tap on Raise Alarm / False Defect (ACTION_ACK) | Tap -> reply to the tapper; IGNORED -> nothing |
| F17 (DONE, PR #26: 153 passed, verified by MASTER) | BACKEND | Local profile: run the real app on a laptop safely (H2, no Zotoc, scheduler off, DPC UTCL-Baga on META) for F8 | `--spring.profiles.active=local` starts with no external call; run steps in DEPLOYMENTS |
| F18 (DONE, PR #32: 166 passed, verified by MASTER) | BACKEND | A META site needs no Zotoc bot_configuration row (new sites) | META site with no row sends everything; ZOTOC unchanged |
| F20 (DONE, PR #32) | BACKEND | Deploy workflow health check points at 8084 (wagon service, always healthy); now `http://localhost:8097/actuator/health` (new alertService on 8097 since PR #35) | A broken alertService deploy fails the health check |
| GW-1 (PR READY: Gateway-Purush PR #1 into `purush`, compiles; Shubham to apply to the deployed gateway) | Gateway owner (Shubham / You) | In Gateway-Purush (`purush`, deployed): route `/whatsapp/**` -> localhost:8097 without JWT, and `^/whatsapp/.*$` in the JwtAuthFilter pass-through list | `GET https://insightzz-analytics.com:8082/whatsapp/webhook?hub.mode=subscribe&...` answers the challenge |
| F21 | BACKEND + Shubham | Deploy workflow: own Windows service name and folder for the NEW alertService (it now uses AlertService / C:\\Microservices\\Alert, the OLD service's), so a deploy does not replace the old one (D-020) | New service deploys next to the old one; old one untouched |
| F22 (DONE, PR #37: 171 passed, verified by MASTER) | BACKEND | Swagger/OpenAPI docs: http://localhost:8097/swagger-ui.html (spec /v3/api-docs); 9 operations in 5 tags with examples | Swagger shows every endpoint; `SWAGGER_ENABLED=false` turns it off |
| F13 (low; Zotoc only since F14) | BACKEND | SKIP_CONFIRMED still says return time = +3 days (hardcoded); on Meta DPC no longer shows it; take it from `alerts.dpc.skip-realert-after` (F12) so the message matches when the key is changed | Message return time follows the config; test |

## Releases
| Release | Who | What | Notes |
|---|---|---|---|
| R-v0.1 | You | F-T, F-D, docs (F-S1 postponed) | tag v0.1 on c27cf0b (2026-12-09); 8 tests pass; NOT deployed (no runner, D-014) |
| R-v0.2 | You | F3-F6, F12 merged; 120 tests pass; provider ZOTOC everywhere | tag on <commit>; not deployed (D-014) |
| R-v0.3 | You | DPC go-live version: F3-F6, F12, F14, F15; 146 tests pass; all sites still ZOTOC | tag v0.3 on 3677a9a (2026-12-11); not deployed yet (F7) |
| F23 | BACKEND | In-memory "nothing pending" flag + `openAlerts` in the poll response + `@Index` on dpc_alert/conveyor_alert (D-022) | open |
| SP-1 | PLANT | Smart polling in `data_sync.py`: poll only while `openAlerts` > 0, 5-min safety poll (D-022) | open, after F23 |
| F19a | BACKEND | Flyway + config tables (V2) + seed (V3) + SiteConfigService (snapshot in memory, background refresh) + properties fallback | in review: VERIFY 1 = changes needed (connection-pool stall, provider-change log) |
| F19b | BACKEND | Admin API (sites, contacts, site contacts, templates), validation, config_audit writes, immediate refresh after a write, alert_site.status (PAUSED/DISABLED) handling, alert_action_log | open, after F19a |
| F19c | BACKEND | Seed Baga contacts, remove properties fallback, SITE_NOT_CONFIGURED handling, ddl-auto=validate, Flyway script for the F23 indexes | open, after F19b |
| META-2 | OWNER | New WhatsApp Business Account under verified "Insightzz": app, number, system user, token, templates, webhook, payment (D-024, DEPLOYMENTS checklist) | open, BLOCKS go-live; old account review rejected 2026-12-22 |

