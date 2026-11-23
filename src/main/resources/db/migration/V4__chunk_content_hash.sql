-- Allows re-indexing a changed document to reuse embeddings for unchanged chunks.
ALTER TABLE chunk ADD COLUMN content_hash TEXT;
