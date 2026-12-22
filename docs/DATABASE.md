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

### 1.5 Plant-side / sync tables seen in the same dump (to confirm who writes them)
- `dpc_defect_alert_table`: id, belt_id, create_datetime, defect_side, defect_type, image_path,
  is_data_sync bit(1), is_image_sync bit(1), plant_location, update_datetime, wheel_count.
  Looks like the plant's DPC defect record with its upload flags.
- `alert_table`: alert_id varchar(36) PK, conveyor_belt_id, plant, defect_type, defect_size, defect_side,
  distance, defect_image_url, status, action, action_by, created_at, action_time, completed_time,
  closed_time, is_alert_sync tinyint, action_sender_name, action_sender_phone. Looks like the conveyor
  plant's copy of its alerts.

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

### 2.7 How the service uses it
- One `SiteConfigService` replaces the three lookups that read properties today
  (`AlertProviderProperties.providerFor`, `WhatsAppProperties.recipientsFor`, `.templateFor`).
- In-memory cache (Caffeine), refreshed every 60 s and evicted at once by admin API writes.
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
