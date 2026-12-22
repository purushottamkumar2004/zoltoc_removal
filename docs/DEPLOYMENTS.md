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
| `whatsapp.graph-version` | `v23.0` works; app is on v27.0, prefer `v27.0` at F7 | 2026-12-15 |
| Meta app id (`insightzz_alerter`) | `1494438792541484` | 2026-12-15 |
| WhatsApp Business Account id | `2037221330291327` | 2026-12-15 |
| `whatsapp.template-language` | `en` (templates are "English") | 2026-12-11 |
Secrets (`WHATSAPP_TOKEN`, `WHATSAPP_APP_SECRET`, `WHATSAPP_VERIFY_TOKEN`) are set only as environment
variables on the server, never here.

## Meta go-live checklist (found in live tests, 2026-12-15)
1. The WhatsApp account must be subscribed to the app, or no tap or status ever reaches the webhook:
   `GET /v23.0/2037221330291327/subscribed_apps` must list `insightzz_alerter` (done 2026-12-15 with
   `POST .../subscribed_apps`). Check again after any Meta account change.
2. Webhook Callback URL = the server's `/whatsapp/webhook` (F7); verify token = `WHATSAPP_VERIFY_TOKEN`;
   `messages` field subscribed. A laptop tunnel was used for tests; replace it at F7.
3. Payment: prepaid funds (UPI, Rs 301 on 2026-12-15). When funds run out ALL alerts stop: top up
   regularly or switch to a card with auto-pay before go-live.
4. Template pacing: a new template's first sends come back `held_for_quality_assessment` (Meta holds
   them until quality is known; released later or dropped with error 132015). Before switching Baga
   (F9), send a few real-looking alerts to people at the site so `dpc_defect_alert` gets a quality rating.
5. Image header: the link must be a direct public HTTPS image (not a share page); Meta fetches it.
6. App is Unpublished (development mode). Meta says unpublished apps receive only dashboard test webhooks; publish it before go-live (needs icon 1024x1024, privacy policy URL, category).
7. `WHATSAPP_APP_SECRET` must be the App secret of `insightzz_alerter` (App settings > Basic), or every webhook POST is refused with "signature invalid". Reset the secret and the token at go-live (both were shared in chat during tests).

## Local end-to-end run (F17, laptop, never production)
```
./mvnw -q package -DskipTests
export WHATSAPP_TOKEN=... WHATSAPP_APP_SECRET=... WHATSAPP_VERIFY_TOKEN=... LOCAL_TEST_PHONE=91XXXXXXXXXX
java -jar target/alertService-0.0.1-SNAPSHOT.jar --spring.profiles.active=local     # port 8097, H2 in memory
cloudflared tunnel --url http://localhost:8097      # Meta Callback URL = https://<tunnel>/whatsapp/webhook
curl -s -X POST localhost:8097/api/alerts/internal/create -H 'Content-Type: application/json' -d '{"product":"DPC","projectLocation":"UTCL-Baga","payload":{"assetId":101,"plant":"UTCL-Baga","defectType":"Wheel Missing","defectSide":"LEFT","wheelCount":3,"defectImageUrl":"https://upload.wikimedia.org/wikipedia/commons/3/3f/Fronalpstock_big.jpg","createDateTime":"2026-12-15 20:15:00"}}'
curl -s localhost:8097/api/alerts/DPC/UTCL-Baga/pendingRaiseAlarm
curl -s -X POST localhost:8097/api/alerts/UTCL-Baga/raiseAlarm -H 'Content-Type: application/json' -d '{"alertId":"<alertId>","location":"UTCL-Baga","status":"SUCCESS","feedback":"local test"}'
```
Stopping the app clears everything (in memory).
8. Defect images are SAS links that expire after 7 days: a REMINDER (every 4 h) or any Meta send for an alert
   older than 7 days fails, because Meta must download the image (Zotoc may show a broken image instead).
   Accepted by the owner (D-019): expiry stays 7 days.
9. Images must be JPEG or PNG and at most 5 MB for Meta; check the camera format at each site (.bmp fails). Baga: .jpg.
10. The plant reaches the alertService through `https://insightzz-analytics.com:8082/api/alerts/...`. Meta's
   webhook must reach `/whatsapp/webhook` of the same alertService over HTTPS: confirm with Shubham how
   8082 routes to the alertService and add that path (Q13).

## Gateway in front of the alertService (from purushottamkumar2004/Gateway-Purush, branch `purush`, 2026-12-17)
- `insightzz-analytics.com:8082` = Spring Cloud Gateway with HTTPS (server.ssl, JKS for insightzz-analytics.com,
  profile prod), deployed by its own workflow "Deploy Gateway" on the same self-hosted Windows runner
  (C:\CICDScripts\deploy-service.ps1, C:\Microservices\Gateway).
- Route `alert-service`: `/api/alerts/**` -> `http://localhost:8092` (our alertService, plain HTTP behind the
  gateway). JwtAuthFilter lets `^/api/alerts/.*$` through without a JWT (plants send none).
- Port question answered: the alertService runs on 8092. 8084 is the WAGON service, so the old health check on 8084 checked the wrong service; fixed by F20 (PR #32), and since
  PR #35 the new alertService runs on 8097: `http://localhost:8097/actuator/health` (Shubham to confirm deploy-service.ps1 accepts http://).
- Meta webhook (Q13): add a gateway route `/whatsapp/**` -> `http://localhost:8097` (new alertService) with NO JWT filter (also add
  `^/whatsapp/.*$` to the JwtAuthFilter pass-through list). The gateway passes the body and the
  X-Hub-Signature-256 header unchanged. Callback URL at F7: `https://insightzz-analytics.com:8082/whatsapp/webhook`.
  Not verified yet whether Meta accepts a non-443 port: check with "Verify and save" right after the route exists.

## Two alertServices side by side (D-020, 2026-12-17)
- OLD alertService (MLIT18/AlertService, Zotoc): port 8092, gateway route `/api/alerts/**` -> 8092. Plants and the
  main server keep using it until the switch-over.
- NEW alertService (this repo): port 8097. Gateway `/whatsapp/**` -> 8097 (GW-1).
- Switch-over = change the gateway route `/api/alerts/**` from 8092 to 8097; rollback = change it back.
- MUST be settled before F7: the deploy workflow still uses `-ServiceName AlertService` and
  `-JarPath C:\Microservices\Alert`, the same as the OLD service, so a deploy would REPLACE the old service
  while the gateway still sends `/api/alerts/**` to 8092 (plants would get errors). Give the new service its own
  name and folder (e.g. AlertServiceMeta, C:\Microservices\AlertMeta) with Shubham (task F21).
- Both services use the same database; only one of them may serve the plants at a time.
11. Swagger (F22) is ON by default: decide at F7 whether production sets `SWAGGER_ENABLED=false`. On the server it is
   only on the service port (8097), not through the gateway.

## Updating the deployment repo (D-021)
`whatsapp_deploymet` = code from zoltoc_removal `main`, without `docs/`. To update it before a deployment (Linux):
```
cd ~/Documents
rm -rf wa-sync wa-sync-src
git clone https://github.com/purushottamkumar2004/zoltoc_removal.git wa-sync-src
git clone https://github.com/purushottamkumar2004/whatsapp_deploymet.git wa-sync
cd wa-sync && git rm -rq . && cd ..
git -C wa-sync-src archive main | tar -x -C wa-sync && rm -rf wa-sync/docs
cd wa-sync && git add -A && git commit -m "Update from zoltoc_removal $(git -C ../wa-sync-src rev-parse --short main)" && git push
cd .. && rm -rf wa-sync wa-sync-src
```
Then tag the release in whatsapp_deploymet (Releases > tag v0.N), which deploys once the runner is connected (F-R).

## Production WhatsApp settings (2026-12-19)
All Meta settings for the new service are now in `src/main/resources/application.properties` (inside the jar):
graph version, phone number id, templates, Baga recipients (test phone only until Q4), verify token,
`alerts.provider.dpc.UTCL-Baga=META`, and `alerts.scheduling.enabled=false` (until the switch-over F9).
The token and App secret are also in the repo file (owner's decision, 2026-12-19). Anything can still be
overridden without a rebuild in a `config` folder next to the jar on the server:

```
C:\Microservices\AlertMeta\config\application.properties   (optional; e.g. a new token at final deployment)
```
Spring Boot reads `config\application.properties` from the folder the service is started in, and its values
win over the ones in the jar, so any setting can be changed there without a rebuild (e.g. the recipients).
If the Windows service starts in another folder, add
`--spring.config.additional-location=file:C:/Microservices/AlertMeta/config/` to its java command.
At the switch-over: `alerts.scheduling.enabled=true` and the real Baga list, in the jar or in this file.



## Database migrations (Flyway, from F19a)
- Before the first start of a version with new Flyway scripts: take a backup of the alert service database.
- The DB user needs CREATE, ALTER, INDEX and REFERENCES rights (plus the usual SELECT/INSERT/UPDATE/DELETE).
- First start: Flyway baselines the existing tables as version 1 and runs V2 (config tables), V3 (seed).
  The old tables are not changed; the old service on 8092 keeps working on the migrated database.
- If a script fails, it rolls back, but Flyway records the failure and blocks every later start.
  Fix the cause, then run `flyway repair` (or delete the failed row in `flyway_schema_history`) before
  starting again.
- From F19a on, switching a site between META and ZOTOC (and rollback) means changing
  `alert_site.provider`; the `alerts.provider.*` property is only the fallback until F19c.

## New Meta account under "Insightzz" (D-024): setup checklist
The ids, number and token from the disabled account (2037221330291327 / 1458340350702465) no longer work.
1. App: developers.facebook.com, Create app, type Business, business portfolio **Insightzz**; add the
   WhatsApp product. Settings > Basic: app icon 1024x1024, privacy policy URL, category, App secret.
2. WhatsApp Business Account under Insightzz (created with the WhatsApp product, or Business Settings >
   Accounts > WhatsApp accounts). Business profile: description, website, email, category.
3. Phone number: a number not active on the WhatsApp app; display name matching "Insightzz" (Meta reviews
   it); confirm by SMS/voice; set the two-step PIN and register it for the Cloud API
   (`POST /{phone-number-id}/register` with `messaging_product=whatsapp` and the PIN).
4. Payment method on the WhatsApp account.
5. System user (Business Settings > Users > System users, admin), assign the app and the WhatsApp account
   with full control, generate a never-expiring token with whatsapp_business_messaging and
   whatsapp_business_management.
6. Templates (Utility, en): `dpc_defect_alert` and `dpc_defect_realert`, exactly as CONTRACTS 5.
7. Webhook: callback `https://insightzz-analytics.com:8082/whatsapp/webhook` (or a tunnel for a local test),
   verify token, subscribe the `messages` field, then `POST /{waba-id}/subscribed_apps` with the token.
8. Publish the app (Live), so real users' taps reach the webhook.
9. Warm-up: first only internal testers who agreed to receive alerts, then Baga's staff, then more sites.
10. Service: new values in application.properties (whatsapp.phone-number-id, whatsapp.token,
    whatsapp.app-secret, whatsapp.verify-token) and in the `whatsapp_account` seed (F19).

