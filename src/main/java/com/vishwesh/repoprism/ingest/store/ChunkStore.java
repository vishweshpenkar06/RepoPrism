package com.vishwesh.repoprism.ingest.store;

import com.vishwesh.repoprism.ingest.Chunk;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class ChunkStore {

  private final JdbcClient jdbc;

  public ChunkStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public void deleteByDocument(long documentId) {
    jdbc.sql("DELETE FROM chunk WHERE document_id = ?").param(documentId).update();
  }

  public List<ExistingChunk> findExistingHashes(long documentId) {
    return jdbc.sql(
            "SELECT id, content_hash FROM chunk WHERE document_id = ? AND content_hash IS NOT NULL")
        .param(documentId)
        .query((rs, rowNum) -> new ExistingChunk(rs.getLong("id"), rs.getString("content_hash")))
        .list();
  }

  /** Deletes chunks whose content hash is not in {@code keep}; an empty set deletes all chunks. */
  public void deleteByDocumentExcept(long documentId, List<String> keep) {
    if (keep.isEmpty()) {
      deleteByDocument(documentId);
      return;
    }
    String array = "{" + String.join(",", keep) + "}";
    jdbc.sql(
            """
            DELETE FROM chunk
            WHERE document_id = ?
              AND (content_hash IS NULL OR content_hash <> ALL (?::text[]))
            """)
        .params(documentId, array)
        .update();
  }

  public void updatePosition(long chunkId, int ordinal, String headingPath) {
    jdbc.sql("UPDATE chunk SET ordinal = ?, heading_path = ? WHERE id = ?")
        .params(ordinal, headingPath, chunkId)
        .update();
  }

  public void insert(long documentId, long repositoryId, Chunk chunk, float[] embedding) {
    jdbc.sql(
            """
            INSERT INTO chunk (document_id, repository_id, ordinal, heading_path, content,
                               token_count, embedding, content_hash)
            VALUES (?, ?, ?, ?, ?, ?, ?::vector, ?)
            """)
        .params(
            documentId,
            repositoryId,
            chunk.ordinal(),
            chunk.headingPath(),
            chunk.content(),
            chunk.tokenCount(),
            toVectorLiteral(embedding),
            chunk.contentHash())
        .update();
  }

  public void insertAll(
      long documentId, long repositoryId, List<Chunk> chunks, List<float[]> embeddings) {
    if (chunks.size() != embeddings.size()) {
      throw new IllegalArgumentException("Chunk and embedding counts differ");
    }
    for (int i = 0; i < chunks.size(); i++) {
      insert(documentId, repositoryId, chunks.get(i), embeddings.get(i));
    }
  }

  public long countByRepository(long repositoryId) {
    return jdbc.sql("SELECT count(*) FROM chunk WHERE repository_id = ?")
        .param(repositoryId)
        .query(Long.class)
        .single();
  }

  public static String toVectorLiteral(float[] vector) {
    StringBuilder builder = new StringBuilder(vector.length * 8 + 2);
    builder.append('[');
    for (int i = 0; i < vector.length; i++) {
      if (i > 0) {
        builder.append(',');
      }
      builder.append(Float.toString(vector[i]));
    }
    builder.append(']');
    return builder.toString();
  }

  public record ExistingChunk(long id, String contentHash) {}
}
