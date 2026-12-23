# Decisions log

Format: `## D-<n> | <yyyy-mm> | <Accepted|Proposed|Superseded> | <title>` then why, what, consequences.
Newest at the bottom. Never edit history: supersede with a new entry. Owned by MASTER.

## D-001 | 2026-12 | Accepted | MASTER + role chats; the repo docs are the shared memory
One MASTER chat owns docs/ and merges; role chats own one folder each and end with a HANDOFF;
CONTRACTS.md is authoritative for every interface between folders. Why: chats share no memory.

## D-002 | 2026-12 | Accepted | Config over code, no secrets in git
Every deployment value comes from config; secrets live only on the machine or the server's secret store.

## D-003 | 2026-11 | Accepted | Replace Zotoc with Meta WhatsApp Cloud API, called directly
Why: no per-message markup, own control of templates and number, one setup for every product.
What: the backend sends templates to Meta and receives button events on its own webhook.
Consequence: we own template approvals, webhook uptime, tokens, quality rating.

## D-004 | 2026-11 | Accepted | One Meta setup for the whole company
One business portfolio (Insightzzaiml), one WhatsApp Business Account, one app (insightzz_alerter),
billing in INR (Meta stops delivering non-INR accounts of Indian businesses from 1 Jan 2027).

## D-005 | 2026-11 | Accepted | Button payload carries product, action and alert
`<PRODUCT>|<ACTION>|<alertId>` set per message; one webhook routes every product by the prefix.

## D-006 | 2026-11 | Accepted | Plant-facing APIs stay unchanged
Sites keep their sync, pending-action and ACK calls (CONTRACTS 2); only the backend's WhatsApp leg changes.

## D-007 | 2026-12 | Proposed | Provider switch per product and site
Config key per product/site: `ZOTOC` or `META`. Switch-over = change the key for one site; rollback =
change it back. Why: test one site while the others stay on Zotoc.

## D-008 | 2026-12 | Proposed | Close an alert on any ACK
The ACK endpoint closes the alert on SUCCESS and FAILURE and stores status + feedback. Why: a FAILURE
ACK kept an alert pending and blocked every later button press for 12 days (Nov 2026).

## D-009 | 2026-11 | Accepted | New WhatsApp number for Meta
+91 73910 11519 on Meta; Zotoc keeps +91 73910 24243 until it is switched off, so both can run in parallel.

## D-010 | 2026-12 | Accepted | WhatsApp code in its own folder inside the backend app
Why: keep the Meta code apart from the server backend without a second deployment.
What: package `whatsapp/` inside the existing Spring app; it imports nothing from the rest of the
backend; the two meet only through `AlertNotifier` and `ButtonActionListener` (CONTRACTS 6). One app,
one deployment, the webhook served on the existing HTTPS host.
Consequence: a WHATSAPP role chat owns that folder; BACKEND keeps the rest (config file, build file).

## D-011 | 2026-12 | Accepted | Project repo = zoltoc_removal (the alertService)
Q1 answered: the Zotoc calls live in the alertService, repo `purushottamkumar2004/zoltoc_removal`
(Spring Boot 3.5, Java 17, base package `com.insightzz.alertService`). This project's docs/ go there.
The main server backend (plant sync endpoints) is a separate service and is not changed.

## D-012 | 2026-12 | Proposed | Deploy by tag, not by push to main
Why: the "Deploy Alert" workflow deploys every push to `main` to production, so every merge by MASTER
would go live untested on site. What: trigger the workflow on tags `v*` (and manual dispatch).
Until F-D is done, MASTER treats every merge to `main` as a production deployment.

## D-015 | 2026-12 | Accepted | Follow-ups as plain text; a closed 24-hour window is accepted
SKIP_CONFIRMED, ACTION_COMPLETED and ALERT_CLOSED go as plain text to the person who pressed (F3). If the
plant ACK comes more than 24 h after the press, Meta refuses the text (error 131047): the send returns
ok=false and is logged; the alert itself still closes. Why: an ACK normally comes within minutes, and a
template for follow-ups would add three more approvals. Revisit if it happens in practice.

## D-016 | 2026-12 | Accepted | Switch a site's provider only when it has no open alert
The provider is chosen at send time, not at alert creation (F5). Switching (F9, F10, F11) or rolling back
while an alert is open can send its follow-up to the other provider: a Zotoc follow-up with a phone
number as sessionId, or a Meta text outside the 24-hour window. Rule: switch or roll back a site only
when it has no alert in DETECTED or ACTION_RECEIVED. Watch ERROR logs after a switch: a failed Meta send
is only logged (DPC is re-sent by the 4-hour reminder; conveyor is not).

## D-017 | 2026-12 | Accepted | D-008 done: a failed ACK closes the action (F6)
A non-SUCCESS ACK for an ACTION_RECEIVED alert sets ACTION_FAILED and `is_alert_sync=1`, so the plant's
queue moves on; no message is sent; the plant still gets `{status: FAILURE}` (CONTRACTS 3.4). Also
decided: conveyor keeps the failure feedback in the log only (no new column for now; add an append-only
column later if it is needed); an unknown or missing alertId answers FAILURE instead of HTTP 500.

## D-018 | 2026-12 | Accepted | DPC messages on Meta use Zotoc's wording; conveyor later
Owner decision (2026-12-10): operators should see the same messages as today. F14 matched the two DPC
templates and the follow-up texts to Zotoc's screenshots; F15 added the reply after a Raise Alarm /
False Defect tap (Zotoc's bot did it). Conveyor texts are done later, after Baga is on Meta.

## D-019 | 2026-12 | Accepted | Defect image links keep the 7-day expiry
Owner decision (2026-12-17): data_sync.py keeps the 7-day SAS expiry. Consequence, accepted: on Meta, any send
for an alert older than 7 days (mainly the 4-hour REMINDER of an alert nobody acted on) fails because Meta
cannot download the image; it is logged as a failed send. Baga cameras save .jpg (accepted by Meta).

## D-020 | 2026-12 | Accepted | New alertService on port 8097, side by side with the old one
Owner decision (2026-12-17): the new alertService (this repo) listens on 8097; the old one stays on 8092.
Meta's webhook goes to 8097 through the gateway (GW-1). The switch-over moves the gateway route
`/api/alerts/**` from 8092 to 8097, and rollback moves it back. Needs F21 first (own service name and folder).

## D-021 | 2026-12 | Accepted | Work in zoltoc_removal; deploy from whatsapp_deploymet
Owner decision (2026-12-19): all development continues in `purushottamkumar2004/zoltoc_removal` (with docs/).
`purushottamkumar2004/whatsapp_deploymet` is the deployment copy: code only, no docs/, no history (first push
2026-12-19 from zoltoc_removal main 6996e06 as commit be2851a). Before a deployment it is updated from
zoltoc_removal main (DEPLOYMENTS, "Updating the deployment repo"). The server runner (F-R) connects to
whatsapp_deploymet. Never change code only in whatsapp_deploymet.

## Open questions
- **Q2**: Zotoc contract notice period.
- ~~Q3~~: answered 2026-12-19: the two conveyor sites are UTCL-Dhar and UTCL-Dalla (`bot_configuration` rows 1 and 2).
- **Q4**: Who receives alerts per product and site? Today Zotoc's channel decides (`bot_configuration.channel_id`); our DB has no recipient list. Get the list from Zotoc before switching.
- **Q5**: Privacy policy URL on the company website (needed to switch the Meta app to Live mode).
- **Q6**: Should the plant code (`data_sync.py`, `plc_alarm.py`, conveyor sync) move into this repo?
  Before that, the Azure storage connection string hardcoded in `data_sync.py` must move to config and
  the exposed key must be rotated.
- **Q7**: Who besides Zotoc calls `/api/alerts/action`, `/status`, `/details`, `/history`? If only Zotoc,
  they can go after F11.
- ~~Q8~~: answered by F12 (PR #15): cutoff from `alerts.dpc.skip-realert-after`, default 3 days, same plant only.
- **Q11**: Conveyor button labels: defined in Zotoc's conveyor bot; F3 assumes the same 3 as DPC. Confirm from Zotoc or the site.
- ~~Q13~~: answered (DEPLOYMENTS, gateway section): 8082 is the HTTPS gateway, `/api/alerts/**` -> 8092; `/whatsapp/**` needs route GW-1. Open part: does Meta accept port 8082?
- ~~Q14~~: answered by D-019 (keep 7 days).
- ~~Q12~~: answered 2026-12-19 from `bot_configuration`: `project_location` = `plant_name` for every site (UTCL-Baga, UTCL-Dhar, UTCL-Dalla), so one `alerts.provider.<product>.<site>` key covers a site.
- **Q10**: Production runner: move it from MLIT18/AlertService to `zoltoc_removal`, or run both side by side?
- **Q9**: After Zotoc is off: remove `ZoTokClient`, `bot_configuration`, `zotok_token` and the Zotoc-only endpoints, or keep them as rollback for a while?

## D-013 | 2026-12 | Accepted | Security hardening postponed; repo stays public
Owner decision (2026-12-09): focus on the Meta switch-over first. F-S1 (secrets to env vars,
rotation) is postponed; the repo stays public. Consequence: the DB password and Zotoc credentials stay
readable in the repo until F-S1 is resumed.

## D-014 | 2026-12 | Accepted | Deploy by tag in place (D-012 done); no deployment until one combined release
F-D implemented D-012 (PR #5): a merge to `main` deploys nothing, a tag `v*` deploys. Owner decision
(2026-12-09): no production deployment for now; F3-F6 are built and tested locally, then shipped
together in one release. Before it, F-R registers a runner on this repo (none is online today, so no
deploy from this repo has ever run).

## D-022 (2026-12-19): keep polling; reduce its cost instead of a push connection
The plant keeps polling `pendingRaiseAlarm`. Its cost is cut by the database index (`idx_dpc_alert_pending`,
`idx_conveyor_alert_pending`) and F23 (in-memory "nothing pending" flag, plus `@Index` on the entities).
A push connection (SSE, "F24": stream + catch-up poll + heartbeat + stale-tap limit) was discussed and is
deferred; revisit after the Baga switch-over if needed.
D-022 addendum (2026-12-19), target 300 sites: smart polling. The plant polls every 3 s only while one of its
alerts waits for an operator response, and stops when the poll response field `openAlerts` (new, additive: count
of the plant's alerts still waiting) is 0. Safety poll every 5 min; one poll at startup; slow to 15-30 s after
10 min without a response. `openAlerts` is part of F23; the plant change is a plant-chat task after F23.
F24 (push) kept in reserve. F23 relies on one running copy of the service.

## D-023 (2026-12-22): site configuration in the database, built for 300 sites
Sites, people, templates and the provider per site move from application.properties to database tables
(design: DATABASE.md section 2). Adding a site or a person is a data change through the admin API, with no
rebuild or restart. Global Meta settings (token, App secret, graph version) stay in properties. Schema
changes go through Flyway. Replaces the narrower F19 (recipients only). WebSocket stays parked (D-022).

## D-024 (2026-12-22): new WhatsApp Business Account under the verified portfolio "Insightzz"
Meta disabled the business portfolio "Insightzzaiml" (1164608136538153) and its WhatsApp Business Account
2037221330291327 (number +91 73910 11519, phone number id 1458340350702465) on 2026-12-17 for "breach of
Terms of Acceptable Use"; the portfolio was not verified (verification had been done on "Insightzz" by
mistake). Owner's decision: create a new WhatsApp Business Account under the verified portfolio "Insightzz",
with its own app, system user, number and the same template names. All earlier Meta ids are retired.
Code impact: configuration only (phone number id, token, App secret, verify token, webhook subscription).
D-024 update (2026-12-22): the number's status is Banned (quality rating High, so not caused by user
reports); stated reason: WhatsApp Business Commerce Policy / Terms of Acceptable Use. A review was requested
and Meta confirmed the ban ("Business remains disabled"): final. The old number and account cannot be used
or moved. Next: confirm the verified "Insightzz" portfolio has no restriction, ask Meta Business Support
whether a new WhatsApp account there is allowed, then set it up with a new number and a complete business
profile (display name "Insightzz", website, description, category). Fallback: onboard through a Meta
Business Solution Provider (Cloud-API compatible, to keep code changes to configuration).
D-024 correction (2026-12-23): the disabled portfolio "Insightzzaiml" (1164608136538153) IS the verified one:
legal name MLIT-18 TECHNOLOGY PRIVATE LIMITED, website insightzz.com, verified 17 Dec 2026 (same day as the
ban), created 3 Dec 2026. The other portfolio "Insightzz" is NOT verified. Plan: verify "Insightzz" with the
same company documents, make insightzz.com show the legal name, a privacy policy and a contact email, then
create the new WhatsApp account there (new number, display name "Insightzz"). Fallback: a Meta Business
Solution Provider. Also subscribe the new app's webhook to `account_update` (enforcement notices).

