# Architecture (short)

## Picture: today (Zotoc) and target (Meta direct)
```
 PLANT (per site)          MAIN SERVER BACKEND        ALERTSERVICE (this repo, one Spring app on Azure, Windows)
                           (separate, unchanged)       +----------------------------------+   +----------------------------+
 data_sync.py ──sync──>    /api/dpc/.../sync  ──────>  | /api/alerts/internal/create      |   | whatsapp/ (new, D-010)     |
                                                       | DPC/Conveyor processors          |   |                            |
                                                       | reminder scheduler (4 h)         |   |                            |
                                                       | send: ZoTokClient ---------------+---+-> Zotoc (today)            |
                                                       |       or AlertNotifier ----------+-->|  Meta sender ---> Meta ----+--> WhatsApp users
                                                       | /api/alerts/action <-- Zotoc bot |   |                            |
                                                       | ButtonActionListener <-----------+---|  webhook <--- Meta <-------+--- button tap
 data_sync.py <─poll── /api/alerts/{p}/{loc}/pendingRaiseAlarm                           |   |  signature, dedupe         |
 data_sync.py ──ACK──> /api/alerts/{loc}/raiseAlarm  (sends "completed" + "closed")      |   +----------------------------+
                                                       +----------------------------------+
                                                         Azure MySQL rawan_db
```
Plants, the main server backend and the plant-facing endpoints do not change. Inside the alertService
the existing code and the new `whatsapp/` folder meet only through two interfaces (CONTRACTS 6).

## Components
| Component | Folder | Runs as | Reads | Writes |
|---|---|---|---|---|
| alertService (existing) | `src/main/java/com/insightzz/alertService/` except `whatsapp/` | Windows service "AlertService" on the Azure server, deployed by GitHub Actions | create requests, button actions, plant polls and ACKs | `rawan_db`; messages via Zotoc or `AlertNotifier` |
| WhatsApp module (new) | `.../alertService/whatsapp/` + tests | inside the same app | notifications (interface), Meta webhook, `whatsapp.*` config | Meta messages; button actions (interface) |
| Main server backend | other repo | Azure | plant sync posts | calls `/api/alerts/internal/create` |
| Plant sync (DPC, conveyor) | not in git yet (Q6) | Python process per site | site DB | backend APIs, PLC |
| Meta account | Meta web | portfolio Insightzzaiml, WhatsApp account, app `insightzz_alerter` | | |

## Principles
- Plant-facing and create endpoints keep their paths and bodies (CONTRACTS 11).
- `whatsapp/` imports nothing from the rest of the app; the rest uses only its two interfaces (D-010).
- Zotoc and Meta run side by side per product/location, chosen by config (D-007); ZOTOC = today's behaviour.
- One Meta portfolio, one WhatsApp account, one app for the company.
- Config over code; secrets only in server environment variables, never in git (F-S1).
