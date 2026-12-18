ALTER TABLE products ADD COLUMN source_product_id VARCHAR(1000);
ALTER TABLE products ADD COLUMN offers_updated_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE offers ADD COLUMN retailer_icon_url VARCHAR(1000);
