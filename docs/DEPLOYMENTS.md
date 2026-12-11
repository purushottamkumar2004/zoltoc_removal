# Deployments (services, sites, accounts)

One entry per deployment. Owned by MASTER; deployment chats send their entry via handoff. No secrets here.

## alertService (this repo, live)
Windows service "AlertService" on the Azure server (access: Shubham). Deployed by the GitHub Actions
workflow "Deploy Alert" on a self-hosted Windows runner: on every tag `v*` (D-012/D-014; before
2026-12-09 on every push to `main`) it runs
`mvn clean package -DskipTests` and `C:\CICDScripts\deploy-service.ps1` (jar folder
`C:\Microservices\Alert`, health check `https://localhost:8084/actuator/health`). Status 2026-12-09: no runner is online for this repo, so no deploy from it has
ever run; production runs the last deploy from MLIT18/AlertService (F-R, Q10). `VERSION` is now the tag
name. Note:
`application.properties` says `server.port=8092`, the health check uses 8084: confirm which is real.
DB: Azure MySQL `rawan_db`, schema managed by JPA `ddl-auto=update`. WhatsApp provider: Zotoc,
sender +91 73910 24243; channels and bots per product/site in `bot_configuration`.

## Main server backend (separate service, not in this repo)
Public base URL https://insightzz-analytics.com:8082 used by the plants; receives the sync posts and
calls `/api/alerts/internal/create` (ASSUMED). How the plants reach `/api/alerts/...` on that host
(gateway or proxy): confirm.

## Meta account (setup in progress, 2026-12-04)
Portfolio "Insightzzaiml"; business verification in review; legal name and address to be checked.
Number +91 73910 11519: Connected, display name "Insightzzaiml", limit 250 customers / 24 h.
Extra +1 555 numbers are Meta test numbers. App `insightzz_alerter`, Development mode. Not done:
payment (INR), hello_world from the +91 number, system-user token, templates, webhook, Live mode
(privacy policy URL), Shubham as admin.

## DPC UTCL-Baga (live on Zotoc)
Machine `dpcserver`, DB `dpcbagadb`, service folder `~/Insightzz/Code/whatsapp/`, PLC 192.168.1.5:502
(SIMULATION=false). Product `DPC`, location `UTCL-Baga`. Rate limit 3 per hour.
History: 2026-11-03 first live alerts; 2026-11-13 to 11-26 button queue blocked by a FAILURE ACK
(deleted defect 3144, CONTRACTS 3.4); 2026-11-27 repeat check fixed to honour skips.

## Conveyor UTCL-Dhar (live on Zotoc)
Product `CONVEYOR`, location `UTCL-Dhar`. From the plant test code of 14 Oct: image upload commented
out; the "Raise Alarm" check never matches, so the PLC stop never runs. Confirm the live version.

## Conveyor project 2 (live on Zotoc)
Q3: probably UTCL-Dalla (listed in the code's `ProjectLocation` enum).

## Meta WhatsApp configuration values (not secret)
| Key | Value | Since |
|---|---|---|
| `whatsapp.phone-number-id` (number +91 73910 11519) | `1458340350702465` | 2026-12-11 |
| `whatsapp.graph-version` | `v23.0` (F3 default suggestion; confirm at F7) | |
| `whatsapp.template-language` | `en` (templates are "English") | 2026-12-11 |
Secrets (`WHATSAPP_TOKEN`, `WHATSAPP_APP_SECRET`, `WHATSAPP_VERIFY_TOKEN`) are set only as environment
variables on the server, never here.

