CREATE TABLE assistant_conversations (
    id BIGSERIAL PRIMARY KEY,
    session_key VARCHAR(80) NOT NULL UNIQUE,
    owner_username VARCHAR(320),
    title VARCHAR(160) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_assistant_conversation_owner ON assistant_conversations (owner_username, updated_at);

CREATE TABLE assistant_messages (
    id BIGSERIAL PRIMARY KEY,
    conversation_id BIGINT NOT NULL REFERENCES assistant_conversations(id) ON DELETE CASCADE,
    role VARCHAR(20) NOT NULL,
    content TEXT NOT NULL,
    sources_json TEXT,
    product_id BIGINT REFERENCES products(id) ON DELETE SET NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_assistant_message_conversation ON assistant_messages (conversation_id, created_at);

CREATE TABLE shopping_preferences (
    owner_username VARCHAR(320) PRIMARY KEY,
    max_budget NUMERIC(12,2),
    preferred_retailers VARCHAR(1000),
    avoided_retailers VARCHAR(1000),
    free_shipping_only BOOLEAN NOT NULL DEFAULT FALSE,
    max_delivery_days INTEGER,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
