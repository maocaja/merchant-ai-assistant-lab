CREATE TABLE IF NOT EXISTS agent_traces (
    conversation_id VARCHAR(64) PRIMARY KEY,
    correlation_id VARCHAR(128),
    merchant_id VARCHAR(128) NOT NULL,
    intent VARCHAR(64) NOT NULL,
    source VARCHAR(32) NOT NULL,
    tools_called TEXT,
    rag_used BOOLEAN NOT NULL,
    source_documents TEXT,
    latency_ms BIGINT NOT NULL,
    status VARCHAR(32) NOT NULL,
    error_code VARCHAR(64),
    model_name VARCHAR(128),
    estimated_tokens INTEGER,
    created_at TIMESTAMPTZ NOT NULL
);
