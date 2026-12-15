-- Local profile only (F17): read through spring.sql.init.data-locations in application-local.properties.
-- The bot_configuration row DPC UTCL-Baga needs; channel and bot code are dummies (Zotoc is never called).
INSERT INTO bot_configuration (product, project_location, plant_name, channel_id, bot_code, active, created_at, updated_at)
VALUES ('DPC', 'UTCL-Baga', 'UTCL-Baga', 'local-dummy-channel', 'local-dummy-bot', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);
