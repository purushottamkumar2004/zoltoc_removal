-- F19a (D-023): seed the site configuration with exactly what the service does today.
-- No contacts here: people come in F19c; until then recipients fall back to whatsapp.recipients.*.

-- CONVEYOR: NULL because the code sends no reminder and no re-alert after skip for conveyors (CONTRACTS 5).
INSERT INTO alert_product (code, display_name, reminder_interval_minutes, realert_after_skip_days, active) VALUES
    ('DPC', 'DPC', 240, 3, TRUE),
    ('CONVEYOR', 'Conveyor', NULL, NULL, TRUE);

-- One default sending number. token_key is the NAME of the property that holds the token, never the token.
INSERT INTO whatsapp_account (phone_number_id, token_key, is_default, active) VALUES
    ('1458340350702465', 'whatsapp.token', TRUE, TRUE);

-- Every Zotoc site becomes a site row on ZOTOC. The product list is written out (no join), so the script does
-- not depend on bot_configuration's collation and an unexpected product cannot break the foreign key.
INSERT INTO alert_site (product_code, site_code, display_name, provider, status, created_by, updated_by)
SELECT product, TRIM(project_location), MIN(plant_name), 'ZOTOC', 'ACTIVE', 'flyway-V3', 'flyway-V3'
FROM bot_configuration
WHERE product IN ('DPC', 'CONVEYOR')
GROUP BY product, TRIM(project_location);

-- Baga is the one site on Meta today (alerts.provider.dpc.UTCL-Baga=META).
UPDATE alert_site SET provider = 'META' WHERE product_code = 'DPC' AND site_code = 'UTCL-Baga';

-- Product defaults (site_id NULL). param_mapping = the fields for {{1}}, {{2}}, ... in order, as MetaMessages
-- fills them today. JSON_ARRAY gives the same JSON array on MySQL and H2.
INSERT INTO whatsapp_template (product_code, kind, template_name, language, param_mapping, site_id, active) VALUES
    ('DPC', 'NEW_ALERT', 'dpc_defect_alert', 'en',
        JSON_ARRAY('plant', 'defectType', 'defectSide', 'wheelNo', 'time'), NULL, TRUE),
    ('DPC', 'REMINDER', 'dpc_defect_alert', 'en',
        JSON_ARRAY('plant', 'defectType', 'defectSide', 'wheelNo', 'time'), NULL, TRUE),
    ('DPC', 'REALERT_AFTER_SKIP', 'dpc_defect_realert', 'en',
        JSON_ARRAY('plant', 'assetId', 'defectType', 'wheelNo', 'defectSide', 'skippedBy', 'skippedDate'), NULL, TRUE);
