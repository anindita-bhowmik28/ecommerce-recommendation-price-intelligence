DELETE FROM notification_outbox;
DELETE FROM price_alerts;
DELETE FROM price_snapshots;
DELETE FROM offers;
DELETE FROM products;

ALTER TABLE products ADD COLUMN gtin VARCHAR(32);
ALTER TABLE products ADD COLUMN manufacturer_part_number VARCHAR(120);
ALTER TABLE products ADD COLUMN identity_key VARCHAR(300) NOT NULL DEFAULT '';
ALTER TABLE products ADD COLUMN image_url VARCHAR(1000);
ALTER TABLE products ADD COLUMN updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP;
CREATE UNIQUE INDEX uk_product_gtin ON products (gtin) WHERE gtin IS NOT NULL;
CREATE UNIQUE INDEX uk_product_identity_key ON products (identity_key);

ALTER TABLE offers ADD COLUMN source_updated_at TIMESTAMP WITH TIME ZONE;
CREATE INDEX idx_offer_retailer_available ON offers (retailer_name, availability);

CREATE TABLE user_accounts (
    id BIGSERIAL PRIMARY KEY,
    email VARCHAR(320) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    roles VARCHAR(200) NOT NULL DEFAULT 'ROLE_USER',
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_user_email UNIQUE (email)
);
