-- A separate index avoids mixing OpenAI vectors with existing Gemini vectors.
-- The old vector_store table is preserved; rebuild via POST /api/ai/index.
CREATE EXTENSION IF NOT EXISTS vector;
CREATE TABLE vector_store_openai (
    id UUID PRIMARY KEY,
    content TEXT,
    metadata JSON,
    embedding vector(768)
);
CREATE INDEX vector_store_openai_embedding_idx ON vector_store_openai USING hnsw (embedding vector_cosine_ops);
