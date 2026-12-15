-- Match active positions using cosine distance (<=>).
-- The search query must include WHERE is_active = TRUE to use this partial index.
CREATE INDEX idx_positions_active_embedding_hnsw
    ON positions USING hnsw (embedding vector_cosine_ops)
    WHERE is_active = TRUE;
