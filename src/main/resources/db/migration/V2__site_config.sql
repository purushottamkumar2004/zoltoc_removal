-- F19a (D-023, docs/DATABASE.md section 2): site configuration tables. New tables only.
-- V1 is the baseline: the tables that already exist (DATABASE.md section 1). They are not touched here.
-- Runs on MySQL 8 and on H2 (MODE=MySQL, migration test). BOOLEAN is tinyint(1) in MySQL.

CREATE TABLE alert_product (
    code                      VARCHAR(30)  NOT NULL,
    display_name              VARCHAR(100) NOT NULL,
    reminder_interval_minutes INT          NULL,
    realert_after_skip_days   INT          NULL,
    active                    BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at                DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at                DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE whatsapp_account (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    phone_number_id VARCHAR(50)  NOT NULL,
    waba_id         VARCHAR(50)  NULL,
    display_phone   VARCHAR(30)  NULL,
    token_key       VARCHAR(100) NOT NULL,
    is_default      BOOLEAN      NOT NULL DEFAULT FALSE,
    active          BOOLEAN      NOT NULL DEFAULT TRUE,
    PRIMARY KEY (id),
    CONSTRAINT uk_whatsapp_account_phone UNIQUE (phone_number_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE alert_site (
    id                  BIGINT       NOT NULL AUTO_INCREMENT,
    product_code        VARCHAR(30)  NOT NULL,
    site_code           VARCHAR(100) NOT NULL,
    display_name        VARCHAR(150) NULL,
    provider            VARCHAR(10)  NOT NULL,
    whatsapp_account_id BIGINT       NULL,
    status              VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    last_poll_at        DATETIME(6)  NULL,
    version             INT          NOT NULL DEFAULT 0,
    created_at          DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    created_by          VARCHAR(100) NULL,
    updated_at          DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    updated_by          VARCHAR(100) NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_alert_site_product_site UNIQUE (product_code, site_code),
    CONSTRAINT fk_alert_site_product FOREIGN KEY (product_code) REFERENCES alert_product (code),
    CONSTRAINT fk_alert_site_account FOREIGN KEY (whatsapp_account_id) REFERENCES whatsapp_account (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE alert_contact (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    phone_e164 VARCHAR(20)  NOT NULL,
    name       VARCHAR(150) NULL,
    active     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uk_alert_contact_phone UNIQUE (phone_e164)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- The unique key also serves "contacts of a site"; MySQL adds the index for the contact_id foreign key.
CREATE TABLE alert_site_contact (
    id                 BIGINT      NOT NULL AUTO_INCREMENT,
    site_id            BIGINT      NOT NULL,
    contact_id         BIGINT      NOT NULL,
    role               VARCHAR(20) NOT NULL DEFAULT 'OPERATOR',
    receives_alerts    BOOLEAN     NOT NULL DEFAULT TRUE,
    receives_reminders BOOLEAN     NOT NULL DEFAULT TRUE,
    can_act            BOOLEAN     NOT NULL DEFAULT TRUE,
    active             BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at         DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at         DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uk_alert_site_contact UNIQUE (site_id, contact_id),
    CONSTRAINT fk_alert_site_contact_site FOREIGN KEY (site_id) REFERENCES alert_site (id),
    CONSTRAINT fk_alert_site_contact_contact FOREIGN KEY (contact_id) REFERENCES alert_contact (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- site_id NULL = the product's default. A unique key treats every NULL as different, so on site_id alone two
-- defaults for the same product and kind would be accepted; site_scope (0 for the default) closes that.
CREATE TABLE whatsapp_template (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    product_code  VARCHAR(30)  NOT NULL,
    kind          VARCHAR(40)  NOT NULL,
    template_name VARCHAR(512) NOT NULL,
    language      VARCHAR(15)  NOT NULL DEFAULT 'en',
    param_mapping JSON         NULL,
    site_id       BIGINT       NULL,
    site_scope    BIGINT       GENERATED ALWAYS AS (COALESCE(site_id, 0)),
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    PRIMARY KEY (id),
    CONSTRAINT uk_whatsapp_template UNIQUE (product_code, kind, site_scope),
    CONSTRAINT fk_whatsapp_template_product FOREIGN KEY (product_code) REFERENCES alert_product (code),
    CONSTRAINT fk_whatsapp_template_site FOREIGN KEY (site_id) REFERENCES alert_site (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- entity_id is text: alert_product's key is its code, the other tables have numeric ids.
CREATE TABLE config_audit (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    entity      VARCHAR(50)  NOT NULL,
    entity_id   VARCHAR(100) NOT NULL,
    action      VARCHAR(20)  NOT NULL,
    changed_by  VARCHAR(100) NULL,
    changed_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    before_json JSON         NULL,
    after_json  JSON         NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE INDEX idx_config_audit_entity ON config_audit (entity, entity_id, changed_at);
CREATE INDEX idx_config_audit_changed_at ON config_audit (changed_at);
