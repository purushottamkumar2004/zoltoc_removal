# Database

The alert service has its own MySQL database (not shared with other projects' services). The old alert
service (8092, Zotoc) and the new one (8097, Meta) use the same database during the change-over.
Schema as read from MySQL on 2026-12-22. Sample rows are deliberately not copied here (image links carry
access signatures; rows carry operators' names and phone numbers).

## 1. Tables today

### 1.1 `dpc_alert` (one row per DPC alert sent to WhatsApp)
| Column | Type | Notes |
|---|---|---|
| id | bigint AI PK | |
| alert_id | varchar(255) | UUID, used in button payloads `DPC\|RAISE\|SKIP\|FALSE\|<alertId>` |
| asset_id | varchar(255) | wagon / belt id from the plant (e.g. 2880) |
| plant | varchar(255) | site name, e.g. `UTCL-Baga`; poll filter |
| defect_type | varchar(255) | e.g. `WheelMissing` |
| defect_side | varchar(255) | `Left` / `Right` |
| wheel_count | int | |
| defect_image_url | text | Azure Blob SAS link (7 days, D-019) |
| status | varchar(255) | e.g. `ACTION_COMPLETED`, `ACTION_FAILED` (F6) |
| action | varchar(255) | `Raise Alarm` / `Skip Defect` / `False Defect` |
| action_by | varchar(255) | Zotoc: `wa-session-<operator>-<business number>` |
| action_sender_name | varchar(255) | operator's WhatsApp name |
| action_sender_phone | varchar(255) | Zotoc rows hold a Zotoc user code (e.g. `DPC1101`); Meta rows the phone |
| action_time | datetime(6) | poll order |
| is_alert_sync | int | 0 = action waiting for the plant, 1 = delivered/closed; poll filter |
| completed_time | datetime(6) | |
| feedback | text | result text, e.g. "Defect 2880 marked as false" |
| last_reminder_sent_at | datetime(6) | 4-hour reminder |
| created_at, updated_at | datetime(6) | |

### 1.2 `conveyor_alert`
| Column | Type | Notes |
|---|---|---|
| id | bigint AI PK | |
| alert_id | varchar(255) | UUID |
| asset_id | varchar(255) | belt id |
| plant | varchar(255) | `UTCL-Dhar`, `UTCL-Dalla` |
| defect_type, defect_size, defect_side | varchar(255) | e.g. `Hole_Cut`, `88 x 98`, `Return` / `Carrying` |
| defect_reason | varchar(255) | e.g. size increase since last alert |
| distance | varchar(255) | |
| defect_image_url | text | |
| status | varchar(255) | `DETECTED`, `ACTION_RECEIVED`, ... |
| action, action_by, action_sender_name, action_sender_phone | varchar(255) | as in dpc_alert |
| is_alert_sync | int | |
| action_time, completed_time, created_at, updated_at | datetime | |

### 1.3 `bot_configuration` (Zotoc only; one row per Zotoc site)
| Column | Type |
|---|---|
| id | bigint AI PK |
| product | varchar(30) |
| project_location | varchar(255) |
| plant_name | varchar(255) |
| channel_id | varchar(255) |
| bot_code | varchar(255) |
| active | tinyint(1) |
| created_at, updated_at | timestamp |

Rows today: 1 CONVEYOR UTCL-Dhar, 2 CONVEYOR UTCL-Dalla, 3 DPC UTCL-Baga (all bot BROD18). See CONTRACTS 13.

### 1.4 Other tables of the service
- `alert_master`: id, alert_id (unique), product, project_location, status, created_at, updated_at.
- `zotok_token`: cached Zotoc login token (removed with Zotoc, F11).

### 1.5 Tables written by other services (not by the alert service)
The alert service code never reads or writes these two (checked 2026-12-22).
- `dpc_defect_alert_table`: id, belt_id, create_datetime, defect_side, defect_type, image_path,
  is_data_sync bit(1), is_image_sync bit(1), plant_location, update_datetime, wheel_count.
  Most likely written by the main server's DPC service when the plant posts its defects to
  `/api/dpc/<site>/syncAlertDataDPCTableHandler` (CONTRACTS 12); the main server then calls the alert
  service's create (3.1). To confirm with the main-server code.
- `alert_table`: alert_id varchar(36) PK, conveyor_belt_id, plant, defect_type, defect_size, defect_side,
  distance, defect_image_url, status, action, action_by, created_at, action_time, completed_time,
  closed_time, is_alert_sync tinyint, action_sender_name, action_sender_phone. Same shape as conveyor_alert
  plus closed_time: most likely the conveyor alert table of an earlier version or of the main server. To confirm.

### 1.5a Life of one DPC alert in the alert service (one row, updated in place)
| Step | Table and change |
|---|---|
| Create (3.1) | INSERT `alert_master` (alert_id, product, location, status) and INSERT `dpc_alert` (defect fields, status sent) |
| Operator taps a button | UPDATE the same `dpc_alert` row: action, action_by, sender name/phone, action_time, status ACTION_RECEIVED, is_alert_sync=0 |
| Plant poll (3.3) | reads that row (plant, is_alert_sync=0, oldest action_time) |
| Plant ACK (3.4) | UPDATE the same row: status ACTION_COMPLETED (or ACTION_FAILED), is_alert_sync=1, completed_time, feedback |
| Reminder | UPDATE last_reminder_sent_at |
There is no separate table for actions: the action is stored on the alert's own row.

### 1.6 Indexes needed (D-022)
`idx_dpc_alert_pending (plant, is_alert_sync, action_time)`, `idx_conveyor_alert_pending` (same columns).
`alert_id` should be unique-indexed in `dpc_alert` and `conveyor_alert` (looked up on every tap).

## 2. Site configuration in the database (F19, D-023): design

Goal: 300 sites across several products. Adding a site, or a person to a site, is a data change only:
no code change, no rebuild, no restart. Proposed tables (new; nothing in section 1 changes):

### 2.1 `alert_product`
| Column | Type | Notes |
|---|---|---|
| code | varchar(30) PK | `DPC`, `CONVEYOR` (matches ProductType) |
| display_name | varchar(100) | |
| reminder_interval_minutes | int | today 240 |
| realert_after_skip_days | int | today 3 (F12) |
| active | tinyint(1) | |
| created_at, updated_at | datetime(6) | |

### 2.2 `alert_site`
| Column | Type | Notes |
|---|---|---|
| id | bigint AI PK | |
| product_code | varchar(30) FK → alert_product | |
| site_code | varchar(100) | exactly what the plant sends as location/plant, e.g. `UTCL-Baga`, `Manighar` |
| display_name | varchar(150) | shown in messages if needed |
| provider | varchar(10) | `META` / `ZOTOC` (replaces `alerts.provider.*`) |
| whatsapp_account_id | bigint FK → whatsapp_account, null = default | lets sites move to a 2nd number (Meta tier) |
| status | varchar(20) | `ACTIVE` / `PAUSED` / `DISABLED` |
| last_poll_at | datetime(6) | written in batches by the service; "is this site's plant alive" |
| version | int | optimistic locking for admin edits |
| created_at, created_by, updated_at, updated_by | | audit |
Unique (product_code, site_code).

### 2.3 `alert_contact` and `alert_site_contact` (people, and which sites they serve)
`alert_contact`: id, phone_e164 varchar(20) unique (`919XXXXXXXXX`), name, active, created/updated.
`alert_site_contact`: id, site_id FK, contact_id FK, role (`OPERATOR` / `SUPERVISOR` / `ESCALATION`),
receives_alerts, receives_reminders, can_act (buttons allowed), active, created/updated.
Unique (site_id, contact_id). One person can serve many sites; one phone number is stored once.

### 2.4 `whatsapp_template`
id, product_code FK, kind (`NEW_ALERT` / `REMINDER` / `REALERT_AFTER_SKIP` / ...), template_name,
language (`en`), param_mapping JSON (which alert field fills {{1}}, {{2}}, ...), site_id FK null
(null = default for the product, set = override for one site), active.
Unique (product_code, kind, site_id).

### 2.5 `whatsapp_account`
id, phone_number_id, waba_id, display_phone, token_key (name of the property/secret holding the token,
never the token itself), is_default, active. Today one row (1458340350702465).

### 2.6 `config_audit`
id, entity, entity_id, action (CREATE/UPDATE/DISABLE), changed_by, changed_at, before_json, after_json.

### 2.6a Where the real tables differ from 2.1-2.6 (F19a, `db/migration/V2__site_config.sql`)
| Table | Difference | Why |
|---|---|---|
| `whatsapp_template` | extra generated column `site_scope` = `COALESCE(site_id, 0)`; the unique key is (product_code, kind, site_scope) | a MySQL unique key treats every NULL as different, so (product_code, kind, site_id) would accept two product defaults for the same kind |
| `alert_product` | `reminder_interval_minutes` and `realert_after_skip_days` may be NULL = the product does not have it | the code sends no reminder and no re-alert for CONVEYOR (CONTRACTS 5); its seed row has NULL in both |
| `whatsapp_account` | unique key on `phone_number_id` | one row per sending number |
| `config_audit` | `entity_id` is varchar(100); indexes (entity, entity_id, changed_at) and (changed_at) | `alert_product` is identified by its code, not by a number |

### 2.7 How the service uses it
- One `SiteConfigService` replaces the three lookups that read properties today
  (`AlertProviderProperties.providerFor`, `WhatsAppProperties.recipientsFor`, `.templateFor`).
- The whole configuration is one immutable snapshot in memory: read at startup, again every 60 s on a background
  thread, and at once after an admin API write. Requests never read it from the database (a second connection per
  request blocked the pool under simultaneous alerts, F19a VERIFY 1), so there is no Caffeine cache.
- Unknown or disabled site in `/internal/create`: alert is stored, nothing sent, logged as
  `SITE_NOT_CONFIGURED`, counted in a metric (a misconfigured site must be visible, not silent).
- Admin API (Swagger, `/api/admin/...`): products, sites, contacts, site contacts, templates;
  validation (E.164 phones, template exists); every write goes to `config_audit`.
- Schema changes managed by Flyway (baseline of section 1, then new versioned scripts);
  `ddl-auto` moves from `update` to `validate`.
- Migration: seed `alert_product` (DPC, CONVEYOR), `alert_site` from `bot_configuration` + the current
  properties, Baga's recipients and the DPC templates. The properties stay as fallback until switch-over.

### 2.8 Adding a site after F19
DPC site `Manighar`: `POST /api/admin/sites {product: DPC, siteCode: Manighar, provider: META}` and
`POST /api/admin/sites/{id}/contacts {...}`. Templates come from the DPC defaults. Outside the service:
the Manighar plant's `data_sync.py` sends `Manighar` as its location.
A new product (not DPC/CONVEYOR) still needs code: its alert table, processor and messages.
