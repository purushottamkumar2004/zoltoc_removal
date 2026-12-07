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
- Conveyor payload: assetId, plant, defectType, defectSize, defectSide, defectReason, defectImageUrl,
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

### 3.4 ACK (plant)
`POST /{location}/raiseAlarm`, body `{alertId, location, status, feedback}` (path location unused;
the alert is found by alertId).
- status SUCCESS: row -> ACTION_COMPLETED, completed time, feedback, `is_alert_sync=1`; sends
  "action completed" and "alert closed" to the presser; answer `{status: SUCCESS, productType,
  alertId, feedback}`. A repeat ACK for a completed alert answers SUCCESS again.
- any other status: answer FAILURE and **change nothing**, so the action stays pending and blocks
  every later action of that plant (cause of the Nov 2026 blockage; fix D-008).

### 3.5 status / details / history
`GET /status|details|history?alertId=&assetId=`: used by the Zotoc bot; conveyor implemented, DPC
returns null. Not needed once Zotoc is gone (Q9).

## 4. Data (Azure MySQL `rawan_db`, JPA `ddl-auto=update`) [CONFIRMED]
- `alert_master`: alert_id (unique), product, project_location, status, created_at, updated_at.
- `dpc_alert`: alert_id, asset_id, plant, defect_type, defect_side, wheel_count, defect_image_url,
  status (DETECTED | ACTION_RECEIVED | ACTION_COMPLETED), action, action_by, action_sender_name,
  action_sender_phone, action_time, completed_time, feedback, is_alert_sync, last_reminder_sent_at, created_at.
- `conveyor_alert`: same idea with defect_size, defect_reason, distance.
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
| RE_ALERT_AFTER_SKIP (DPC) | 3.1 when the same type + side + wheel was skipped earlier | the site channel | as NEW_ALERT + skipDefect=true, previousAlertId, previousAction, skippedBy, skippedDate, reAlertTitle "Still detected after skip" |
| REMINDER (DPC) | every 4 h while status DETECTED (scheduler, runs every 60 s) | the site channel | as NEW_ALERT, same alertId, time "dd MMM h:mm a" |
| SKIP_CONFIRMED (DPC) | 3.2 Skip Defect | the presser (sessionId) | time, returnTime (+3 days), actionSender {name, empId} |
| ACTION_COMPLETED | 3.4 SUCCESS | the presser | action, plant, defectType, time, wheelNo, alert_id, PRODUCT_TYPE, status "<action> Complete", actionSender, returnTime (skip) |
| ALERT_CLOSED | 3.4 SUCCESS | the presser | action, plant, assetId, defectType, time, alert_id, status "Alert Closed", actionSender |
Conveyor sends its own NEW_ALERT and follow-ups from `ConveyorAlertProcessor` (same pattern).

## 6. Inside the alertService: the two interfaces (D-010) [PROPOSED]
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
- The backend routes each send to `ZoTokClient` or `AlertNotifier` by product + location (D-007).
- Follow-ups to the presser (SKIP_CONFIRMED, ACTION_COMPLETED, ALERT_CLOSED) come right after a button
  press, inside WhatsApp's 24-hour reply window, so they can be plain text messages, no template
  [PROPOSED, MASTER to confirm against Meta's current rules].

## 7. WhatsApp module -> Meta Cloud API [PROPOSED]
`POST https://graph.facebook.com/<version>/<PHONE_NUMBER_ID>/messages`, bearer = system-user token.
Alerts (NEW_ALERT, RE_ALERT_AFTER_SKIP, REMINDER) = template messages, one request per recipient:
header image (link = defectImageUrl), body parameters in the template's order, 3 quick-reply buttons
with payload `<PRODUCT>|RAISE|<alertId>`, `<PRODUCT>|SKIP|<alertId>`, `<PRODUCT>|FALSE|<alertId>`.

## 8. Webhook (served by the module, same app and host) [PROPOSED]
`/whatsapp/webhook`. GET: answer `hub.challenge` when `hub.verify_token` matches config. POST: check
`X-Hub-Signature-256` (HMAC-SHA256 of the raw body with the app secret), reject otherwise; answer 200
at once; drop a message id already seen; button tap -> payload -> `ButtonActionListener`
(RAISE -> "Raise Alarm", SKIP -> "Skip Defect", FALSE -> "False Defect"; sender phone from `from`,
name from `contacts[].profile.name`). Delivery statuses are logged, not passed on.

## 9. Templates [PROPOSED]
Category UTILITY, factual text: `dpc_defect_alert` (new alert and reminder), `dpc_defect_realert`
(still detected after skip), conveyor equivalents. Buttons: Raise Alarm, Skip 3 days, False Defect.

## 10. Config keys (`application.properties`, owned by BACKEND) [PROPOSED]
- `alerts.provider.<product>.<location>` = `ZOTOC` | `META` (default ZOTOC).
- `whatsapp.graph-version`, `whatsapp.phone-number-id`, `whatsapp.waba-id`,
  `whatsapp.templates.<product>.<kind>`, `whatsapp.recipients.<product>.<location>` (phone list).
- Secrets only from environment variables on the server: `WHATSAPP_TOKEN`, `WHATSAPP_APP_SECRET`,
  `WHATSAPP_VERIFY_TOKEN`; the existing DB password and Zotoc keys move there too (F-S1).

## 11. Compatibility rules
- Columns and keys are append-only; removing one needs a D-entry and a migration plan.
- The plant-facing endpoints 3.3 and 3.4 and the create endpoint 3.1 keep their paths and bodies.
- With provider ZOTOC everything behaves exactly as today.
