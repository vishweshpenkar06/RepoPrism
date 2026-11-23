package com.vishwesh.repoprism.retrieve;

import com.vishwesh.repoprism.ingest.DocumentKind;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Full-text search over the generated {@code chunk.fts} column using {@code websearch_to_tsquery}.
 */
@Repository
public class KeywordSearch {

  private final JdbcClient jdbc;

  public KeywordSearch(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public List<ScoredChunk> search(long repositoryId, String query, int limit) {
    return search(Long.valueOf(repositoryId), query, limit, SearchFilter.none());
  }

  public List<ScoredChunk> search(Long repositoryId, String query, int limit, SearchFilter filter) {
    if (limit <= 0 || query == null || query.isBlank()) {
      return List.of();
    }
    StringBuilder sql =
        new StringBuilder(
            """
            SELECT c.id AS chunk_id, c.document_id, d.kind, d.path_or_ref, d.url, d.title,
                   c.heading_path, c.content,
                   ts_rank_cd(c.fts, websearch_to_tsquery('english', :query)) AS score
            FROM chunk c
            JOIN document d ON d.id = c.document_id
            WHERE c.fts @@ websearch_to_tsquery('english', :query)
            """);
    Map<String, Object> params = new HashMap<>();
    params.put("query", query);
    params.put("limit", limit);
    if (repositoryId != null) {
      sql.append(" AND c.repository_id = :repositoryId");
      params.put("repositoryId", repositoryId);
    }
    if (filter != null) {
      if (filter.kind() != null) {
        sql.append(" AND d.kind = :kind");
        params.put("kind", filter.kind().name());
      }
      if (filter.pathPrefix() != null && !filter.pathPrefix().isBlank()) {
        sql.append(" AND d.path_or_ref LIKE :pathPrefix");
        params.put("pathPrefix", filter.pathPrefix().strip() + "%");
      }
    }
    sql.append(" ORDER BY score DESC, c.id ASC LIMIT :limit");

    return jdbc.sql(sql.toString())
        .params(params)
        .query((rs, rowNum) ->
            new ScoredChunk(
                rs.getLong("chunk_id"),
                rs.getLong("document_id"),
                DocumentKind.valueOf(rs.getString("kind")),
                rs.getString("path_or_ref"),
                rs.getString("url"),
                rs.getString("title"),
                rs.getString("heading_path"),
                rs.getString("content"),
                rs.getDouble("score")))
        .list();
  }
}
