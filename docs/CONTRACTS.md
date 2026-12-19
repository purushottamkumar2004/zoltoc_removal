# Contracts (authoritative)

Everything that crosses a folder boundary is defined here and only here. A change needs a DECISIONS
entry first (MASTER). Marks: `[CONFIRMED]` read in the code of `zoltoc_removal` at commit 9df4d90
(2026-11-26), `[LIVE]` running at a site, `[ASSUMED]` not checked in code, `[PROPOSED]` new.

## 1. Layout
- Repo `purushottamkumar2004/zoltoc_removal` = the **alertService** (Spring Boot 3.5, Java 17, Maven),
  base package `com.insightzz.alertService` [CONFIRMED].
- New WhatsApp code: `src/main/java/com/insightzz/alertService/whatsapp/` and
  `src/test/java/com/insightzz/alertService/whatsapp/` (D-010) [PROPOSED].
- DPC plant machine (UTCL-Baga): `~/Insightzz/Code/whatsapp/` with `data_sync.py`, `plc_alarm.py`,
  `whatsapp_sync_config.xml`, `auto_alarm_state.json`, `whatsapp_rate_limit.json` [LIVE, not in git].

## 2. Who calls the alertService
```
plant sync ──POST /api/dpc|conveyor/{site}/syncAlertDataDPCTableHandler──> main server backend [ASSUMED, not in this repo]
main server backend ──POST /api/alerts/internal/create──> alertService ──> Zotoc (WhatsApp)
Zotoc bot ──POST /api/alerts/action (button press)──> alertService
Zotoc bot ──GET /api/alerts/status|details|history──> alertService (conveyor only; DPC returns null)
plant ──GET /api/alerts/{product}/{location}/pendingRaiseAlarm──> alertService
plant ──POST /api/alerts/{location}/raiseAlarm (ACK)──> alertService
```

## 3. alertService endpoints (`AlertController`, prefix `/api/alerts`) [CONFIRMED]
### 3.1 Create alert (from the main server backend)
`POST /internal/create`, body `{product: DPC|CONVEYOR, projectLocation, payload}`.
- DPC payload: assetId (int), plant, defectType, defectSide, wheelCount (int), defectImageUrl,
  createDateTime (`yyyy-MM-dd HH:mm:ss`).
- Conveyor payload: assetId, plant, defectType, defectSize, defectSide, defectReason (sent to Zotoc as
  variable `defectAlertReason`), defectImageUrl,
  createDateTime.
Creates `alert_master` + `dpc_alert`/`conveyor_alert` rows (status DETECTED, new UUID alertId) and
sends the WhatsApp alert. Response `{status: SUCCESS, message, alertId}`.

### 3.2 Button press (today called by Zotoc; target: called inside the app by the WhatsApp module)
`POST /action`, body `{alertId, assetId, sessionId, action, actionSender: {name, empId}}`.
- `action` values the code checks: `Raise Alarm`, `Skip Defect`, `False Defect` (button label
  "Skip 3 days", value "Skip Defect"). `empId` carries the sender's phone; `sessionId` is stored as
  `action_by` and used to reply to the person who pressed.
- Only when status = DETECTED: store action, sender, time; status ACTION_RECEIVED; `is_alert_sync=0`
  (= pending for the plant). Otherwise answer IGNORED ("Action already processed").
- Skip Defect: sends the skip confirmation to the presser. False Defect: answer message "Sent to the
  Insightzz Vision Team for Review".
- No authentication on this endpoint today.

### 3.3 Pending action (plant polls)
`GET /{product}/{location}/pendingRaiseAlarm`: oldest row of that plant with `is_alert_sync=0`
(ordered by action time) -> `{status: SUCCESS, productType, alertId, assetId, action,
action_sender_name, action_time}`; none -> `{status: NO_DATA}`. One action at a time.

### 3.4 ACK (plant) [CONFIRMED, F6 PR #13, D-017]
`POST /{location}/raiseAlarm`, body `{alertId, location, status, feedback}` (path location unused;
the alert is found by alertId).
- status SUCCESS: row -> ACTION_COMPLETED, completed time, feedback, `is_alert_sync=1`; sends
  "action completed" and "alert closed" to the presser; answer `{status: SUCCESS, productType,
  alertId, feedback}`. A repeat ACK for a completed alert answers SUCCESS again. This also applies to an
  ACTION_FAILED alert (the plant retried and it worked).
- any other status (D-008, F6): if the row is ACTION_RECEIVED -> ACTION_FAILED, completed time,
  `is_alert_sync=1`, feedback = the ACK's feedback, or the ACK status when feedback is empty (DPC only:
  conveyor_alert has no feedback column, so conveyor logs it). No message is sent. Answer
  `{status: FAILURE, productType}`. The action is no longer pending, so 3.3 returns the plant's next one.
  A row in any other status (DETECTED, ACTION_COMPLETED, ACTION_FAILED) is not changed.
- alertId or status missing/blank, or unknown alertId: answer FAILURE (productType omitted when the
  alertId is unknown), nothing changes, no error (before F6 an unknown alertId gave HTTP 500).
- Known, unchanged: a SUCCESS ACK for a DETECTED alert (no button pressed) completes it and sends both messages.

### 3.5 status / details / history
`GET /status|details|history?alertId=&assetId=`: used by the Zotoc bot; conveyor implemented (since F6 it
can report ACTION_FAILED), DPC returns null. Not needed once Zotoc is gone (Q9).

## 4. Data (Azure MySQL `rawan_db`, JPA `ddl-auto=update`) [CONFIRMED]
- `alert_master`: alert_id (unique), product, project_location, status, created_at, updated_at.
- `dpc_alert`: alert_id, asset_id, plant, defect_type, defect_side, wheel_count, defect_image_url,
  status (DETECTED | ACTION_RECEIVED | ACTION_COMPLETED | ACTION_FAILED), action, action_by, action_sender_name,
  action_sender_phone, action_time, completed_time, feedback, is_alert_sync, last_reminder_sent_at, created_at.
- `conveyor_alert`: same idea with defect_size, defect_reason, distance; same status values; no feedback column.
- `bot_configuration`: product, project_location, plant_name, channel_id, bot_code, active: which
  Zotoc channel/bot serves a product + site. **Recipients are not in our DB; Zotoc's channel decides
  who gets messages** (Q4).
- `zotok_token`: cached Zotoc login token.

## 5. Messages the alertService sends today (all through `ZoTokClient.sendMessage`) [CONFIRMED]
Zotoc request: `{channelId, sessionId?, bot: {code, prefilledVariables}}`; Zotoc renders the WhatsApp
message. The Meta replacement must cover every kind:
| Kind | When | To | Variables |
|---|---|---|---|
| NEW_ALERT | 3.1 | the site channel | assetId, plant, defectType, defectSide, wheelNo, time (HH:mm), defectImageUrl, alertId, PRODUCT_TYPE, skipDefect=false |
| RE_ALERT_AFTER_SKIP (DPC) | 3.1 when a "Skip Defect" on the same plant + defect type + side + wheel was pressed at least `alerts.dpc.skip-realert-after` ago (default 3d, F12); a newer skip has no effect (plain NEW_ALERT); nothing is suppressed; a skip is never used up | the site channel | as NEW_ALERT + skipDefect=true, previousAlertId, previousAction, skippedBy, skippedDate, reAlertTitle "Still detected after skip" |
| REMINDER (DPC) | every 4 h while status DETECTED (scheduler, runs every 60 s) | the site channel | as NEW_ALERT, same alertId, time "dd MMM h:mm a" |
| ACTION_ACK (Meta only, F15) | 3.2 Raise Alarm or False Defect tap accepted (not IGNORED) | the presser | action, actionSenderName, time |
| SKIP_CONFIRMED (DPC) | 3.2 Skip Defect | the presser (sessionId) | time, returnTime (+3 days, hardcoded; F13), actionSender {name, empId} |
| ACTION_COMPLETED | 3.4 SUCCESS | the presser | action, plant, defectType, time, wheelNo, alert_id, PRODUCT_TYPE, status "<action> Complete", actionSender, returnTime (skip) |
| ALERT_CLOSED | 3.4 SUCCESS | the presser | action, plant, assetId, defectType, time, alert_id, status "Alert Closed", actionSender |
Conveyor (`ConveyorAlertProcessor`, checked 2026-12-09) sends only NEW_ALERT, ACTION_COMPLETED and
ALERT_CLOSED: no REMINDER, no RE_ALERT_AFTER_SKIP, no SKIP_CONFIRMED. Its button labels are defined in
Zotoc's bot (Q11; assumed the same 3).

## 6. Inside the alertService: the two interfaces (D-010) [CONFIRMED, F3 PR #7]
Both in `whatsapp/api/`; plain Java, no Spring, Zotoc or Meta types in the signatures.
```java
// Implemented by the whatsapp module; the backend calls it where it calls ZoTokClient today.
public interface AlertNotifier {
    SendResult send(Notification n);            // never throws for Meta errors: the result says what happened
}
// Notification: kind (NEW_ALERT | RE_ALERT_AFTER_SKIP | REMINDER | SKIP_CONFIRMED | ACTION_COMPLETED | ALERT_CLOSED),
//   product (DPC|CONVEYOR), location, alertId,
//   toPhone (null = the site's recipient list; set = reply to the person who pressed),
//   variables (Map<String,Object>: the same keys as section 5)
// SendResult: ok, messageIds (wamid list), error (nullable)

// Implemented by the backend; called by the whatsapp module once per new button press.
public interface ButtonActionListener {
    void onButtonAction(ButtonAction a);       // backend calls AlertService.action(...) exactly as for Zotoc (3.2)
}
// ButtonAction: alertId, action ("Raise Alarm" | "Skip Defect" | "False Defect"), senderName, senderPhone
```
- As built (F3): `Notification`, `SendResult`, `ButtonAction` are Java records; product and location are
  Strings (`ProductType.name()`; location = the string used for the Zotoc bot lookup today).
  `SendResult.success(ids)` / `failure(error)`; partial failure = ok=false, messageIds = accepted ones.
  Bean name `metaAlertNotifier`. With no `whatsapp.*` config the app starts and send() answers
  ok=false "WhatsApp not configured".
- Alert kinds with toPhone set go only to that number; toPhone null = the site's recipient list.
  Phones reduced to digits; duplicates sent once. Missing variable -> "-". Alert without
  defectImageUrl or alertId -> ok=false, no request.
- The backend routes each send to `ZoTokClient` or `AlertNotifier` by product + location (D-007)
  [CONFIRMED, F5 PR #11]: `service/notify/AlertSender` at all 8 send sites. New alerts are routed by the
  request's `projectLocation`, reminders and follow-ups by the alert's `plant` (same strings as the
  bot_configuration lookups). META: same variables map; toPhone = null for alert kinds,
  `actionSenderPhone` for the follow-ups; SendResult logged (failure at ERROR); no Zotoc fallback; a
  failed Meta send never fails the API call. ZOTOC: same request as before. Since F18 (PR #32) a META site
  needs no bot_configuration row; a ZOTOC site still does (unchanged).
- `ButtonActionListener` = `service/notify/AlertButtonActionListener`: ButtonAction -> ActionRequest
  (sessionId = senderPhone, actionSender {name, empId = senderPhone}, assetId null) -> AlertService.action;
  failures logged, not thrown. Since F15 it also sends ACTION_ACK to the tapper after an accepted Raise Alarm / False Defect.
- Follow-ups to the presser (SKIP_CONFIRMED, ACTION_COMPLETED, ALERT_CLOSED) come right after a button
  press, inside WhatsApp's 24-hour reply window, so they are plain text messages, no template
  (D-015: if Meta refuses because the 24-hour window has closed, the result is ok=false and logged).

## 7. WhatsApp module -> Meta Cloud API [CONFIRMED, F3 PR #7]
`POST https://graph.facebook.com/<version>/<PHONE_NUMBER_ID>/messages`, bearer = system-user token.
Alerts (NEW_ALERT, RE_ALERT_AFTER_SKIP, REMINDER) = template messages, one request per recipient:
header image (link = defectImageUrl), body parameters in the template's order, 3 quick-reply buttons
with payload `<PRODUCT>|RAISE|<alertId>`, `<PRODUCT>|SKIP|<alertId>`, `<PRODUCT>|FALSE|<alertId>`.

## 8. Webhook (served by the module, same app and host) [CONFIRMED, F4 PR #9]
`/whatsapp/webhook`. GET: answer `hub.challenge` when `hub.verify_token` matches config. POST: check
`X-Hub-Signature-256` (HMAC-SHA256 of the raw body with the app secret), reject otherwise; answer 200
at once; drop a message id already seen; button tap -> payload -> `ButtonActionListener`
(RAISE -> "Raise Alarm", SKIP -> "Skip Defect", FALSE -> "False Defect"; sender phone from `from`,
name from `contacts[].profile.name`). Delivery statuses are logged, not passed on.
- As built (F4): secrets from env `WHATSAPP_VERIFY_TOKEN` (whatsapp.verify-token) and `WHATSAPP_APP_SECRET`
  (whatsapp.app-secret). Without them the app starts; GET answers 403, POST 401. A correctly signed body
  that is not a WhatsApp event answers 200 and is ignored. Accepts `button.payload` and
  `interactive.button_reply.id`. Events are processed after the 200 on the module's executor
  (`whatsapp-webhook-*` threads); a listener failure is logged, not retried (reminders cover it).
  Dedupe: last 10 000 message ids in memory (lost on restart; the backend's IGNORED guard covers it).
- The product prefix of the payload is logged, not passed on: the backend finds the alert by alertId
  alone (`AlertServiceImpl.action` routes by `alert_master.product`). Exactly one ButtonActionListener
  bean; with none (or two) the tap is logged and dropped. senderPhone = digits with country code.

## 9. Templates [PROPOSED; text fixed by F3, to submit in F2]
Category UTILITY, language `en`, header IMAGE (link = defectImageUrl, must be public HTTPS), buttons
QUICK_REPLY in this order: 0 "Raise Alarm", 1 "Skip 3 days", 2 "False Defect" (payloads by index, CONTRACTS 7).

`dpc_defect_alert` (NEW_ALERT and REMINDER; Zotoc's wording, D-018, F14)
```
*DPC DEFECT ALERT*

A defect has been detected by the DPC inspection system.

====================
*Plant Name:* {{1}}
*Defect Type:* {{2}}
*Defect Side:* {{3}}
*Wheel Number:* {{4}}
*Detection Time:* {{5}}
====================
Please select an action.
```
{{1}} plant; {{2}} defectType; {{3}} defectSide; {{4}} wheelNo; {{5}} time ("dd MMM h:mm a"). REMINDER looks the same as NEW_ALERT.

`dpc_defect_realert` (RE_ALERT_AFTER_SKIP; Zotoc's wording, D-018, F14)
```
*Attention Required: Previously Skipped Defect Detected Again*
========================
*Plant Name:* {{1}}
*Asset ID:* {{2}}
*Defect Type:* {{3}}
*Wheel Number:* {{4}}
*Defect Side:* {{5}}
========================
Defect previously skipped by *{{6}}* on *{{7}}* and needs re-inspection
```
{{1}} plant; {{2}} assetId; {{3}} defectType; {{4}} wheelNo; {{5}} defectSide; {{6}} skippedBy; {{7}} skippedDate.

`conveyor_defect_alert` (conveyor NEW_ALERT)
```
Conveyor defect alert: {{1}}
Plant: {{2}}
Asset ID: {{3}}
Defect: {{4}}, size {{5}}, {{6}} side
Reason: {{7}}
Detected at: {{8}}
Please choose an action below.
```
{{1}} title; {{2}} plant; {{3}} assetId; {{4}} defectType; {{5}} defectSize; {{6}} defectSide; {{7}} defectAlertReason; {{8}} time.

Plain texts on Meta, DPC (MetaMessages constants; a missing name or time is sent as "-"):
| Message | Text |
|---|---|
| ACTION_ACK, Raise Alarm (tap accepted) | `*Alarm raised by <name>*\n<time>` |
| ACTION_ACK, False Defect (tap accepted) | `*Alarm marked false by <name>*\n<time>\nSent to the Insightzz Vision Team for Review` |
| SKIP_CONFIRMED | `*Alarm Skip Action Performed  By <name>*\n<time>\nReturns - if still seen` |
| ACTION_COMPLETED after Raise Alarm | `*Alarm raised for 2 minutes*\nAction complete` |
| other ACTION_COMPLETED, ALERT_CLOSED, conveyor | unchanged F3 texts (conveyor later) |

## 10. Config keys (`application.properties`, owned by BACKEND) [PROPOSED]
- `alerts.dpc.skip-realert-after` = Duration (e.g. `3d`, `12h`), default 3 days [CONFIRMED, F12 PR #15].
- `alerts.provider.<product>.<location>` = `ZOTOC` | `META` (default ZOTOC; blank/unknown = ZOTOC with a
  warning; keys match ignoring case and punctuation) [CONFIRMED, F5 PR #11]. Example:
  `alerts.provider.dpc.UTCL-Baga=META`.
- As read by F3 (`WhatsAppProperties`): `whatsapp.graph-version` (e.g. v23.0), `whatsapp.phone-number-id`,
  `whatsapp.templates.<product>.<kind>` (kinds new-alert, reminder, re-alert-after-skip), e.g.
  `whatsapp.templates.dpc.new-alert=dpc_defect_alert`, `whatsapp.recipients.<product>.<location>` (comma
  list, e.g. `whatsapp.recipients.dpc.utcl-baga=...`; keys match ignoring case and punctuation), optional
  `whatsapp.template-language` (en), `whatsapp.connect-timeout` (5s), `whatsapp.read-timeout` (15s).
  `whatsapp.waba-id` is not used yet. Value of `whatsapp.phone-number-id`: `1458340350702465` (DEPLOYMENTS).
- Secrets only from environment variables on the server: `WHATSAPP_TOKEN`, `WHATSAPP_APP_SECRET`,
  `WHATSAPP_VERIFY_TOKEN`; the existing DB password and Zotoc keys move there too (F-S1).

## 11. Compatibility rules
- Columns and keys are append-only; removing one needs a D-entry and a migration plan.
- The plant-facing endpoints 3.3 and 3.4 and the create endpoint 3.1 keep their paths and bodies.
- With provider ZOTOC everything behaves exactly as today.

## 12. Plant side at Baga (facts from the plant-side chat, 2026-12-17; data_sync.py, plc_alarm.py, whatsapp_sync_config.xml)
- Alert creation: data_sync posts batches (max 10) to the MAIN SERVER, not to the alertService:
  `POST https://insightzz-analytics.com:8082/api/dpc/UTCL-Baga/syncAlertDataDPCTableHandler`, keys uppercase
  (ID = assetId, DEFECT_TYPE, DEFECT_SIDE, WHEEL_COUNT, IMAGE_PATH, CREATE_DATETIME "YYYY-MM-DD HH:MM:SS" IST).
  The main server then calls 3.1 (exact mapping not known on the plant side).
- Image: Azure Blob `insightzzblobstorage/insightzzwhatappcontainer/whatsapp_defects/<id>_<file>`, sent as a
  read-only SAS HTTPS link (public, direct file). The SAS link EXPIRES AFTER 7 DAYS.
- Poll (3.3): `GET https://insightzz-analytics.com:8082/api/alerts/DPC/UTCL-Baga/pendingRaiseAlarm` about every
  3 s, one action per poll; NO_DATA / errors / timeouts are ignored and retried next loop.
- Actions: Raise Alarm = PLC Modbus 192.168.1.5:502 register 4101 for 120 s (ACK sent after it ends, ~2 min
  after the press); Skip = defects_table.whatsapp_defect_status = now + 3 days; False = FALSE.
- ACK (3.4): `POST https://insightzz-analytics.com:8082/api/alerts/UTCL-Baga/raiseAlarm` for ALL three actions,
  status only SUCCESS or FAILURE (missing defect row = SUCCESS). A non-SUCCESS answer is retried every loop up
  to MAX_ACK_ATTEMPTS = 20; the counter resets while the backend keeps returning the action as pending.
  With F6 the action stops being pending after a FAILURE ACK, so the plant stops after at most 20 retries.
- Plant-side limits: max 3 alerts per 60 min per site (RATE_LIMIT_*); repeats (same type and side, +-2 wheels,
  last 24 h or inside a skip period) are filtered in the detection code before data_sync.
- No Zotoc dependency on the plant side.

## 13. Sites today (`bot_configuration`, read 2026-12-19)
| id | product | project_location = plant_name | Zotoc bot_code | provider key at switch-over |
|---|---|---|---|---|
| 3 | DPC | UTCL-Baga | BROD18 | `alerts.provider.dpc.UTCL-Baga=META` |
| 1 | CONVEYOR | UTCL-Dhar | BROD18 | `alerts.provider.conveyor.UTCL-Dhar=META` |
| 2 | CONVEYOR | UTCL-Dalla | BROD18 | `alerts.provider.conveyor.UTCL-Dalla=META` |
All sites share bot code BROD18 with their own channel_id. The rows stay as long as a site is on ZOTOC; a META site
does not need its row (F18). New sites need no row.

