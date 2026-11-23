package com.vishwesh.repoprism.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.vishwesh.repoprism.common.Hashing;
import com.vishwesh.repoprism.config.SecurityProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * API keys are stored as SHA-256 hashes, are revocable, and carry a role ({@code READ_ONLY} or
 * {@code ADMIN}). The secret itself is returned exactly once at creation time.
 */
@Service
public class ApiKeyService {

  private static final int MAX_KEY_LENGTH = 512;
  private static final SecureRandom SECURE_RANDOM = new SecureRandom();

  private final JdbcClient jdbc;
  private final SecurityProperties properties;
  private final Cache<String, Optional<KeyInfo>> cache;

  public ApiKeyService(JdbcClient jdbc, SecurityProperties properties) {
    this.jdbc = jdbc;
    this.properties = properties;
    this.cache =
        Caffeine.newBuilder()
            .expireAfterWrite(properties.apiKeyCacheTtl())
            .maximumSize(10_000)
            .build();
  }

  public Optional<KeyInfo> authenticate(String rawKey) {
    if (rawKey == null || rawKey.isBlank() || rawKey.length() > MAX_KEY_LENGTH) {
      return Optional.empty();
    }
    String presented = hash(rawKey.strip());
    boolean caching = !properties.apiKeyCacheTtl().isZero();
    if (caching) {
      Optional<KeyInfo> cached = cache.getIfPresent(presented);
      if (cached != null) {
        return cached;
      }
    }
    Optional<KeyInfo> authenticated = lookup(presented);
    if (caching) {
      cache.put(presented, authenticated);
    }
    return authenticated;
  }

  private Optional<KeyInfo> lookup(String presented) {
    List<KeyHash> matches =
        jdbc.sql("SELECT id, key_hash, role FROM api_key WHERE key_hash = ? AND revoked = false")
            .param(presented)
            .query((rs, rowNum) ->
                new KeyHash(rs.getLong("id"), rs.getString("key_hash"), rs.getString("role")))
            .list();
    return matches.stream()
        .filter(match ->
            MessageDigest.isEqual(
                match.hash().getBytes(StandardCharsets.UTF_8),
                presented.getBytes(StandardCharsets.UTF_8)))
        .map(match -> new KeyInfo(match.id(), match.role()))
        .findFirst();
  }

  /** Creates a key and returns the raw secret exactly once. */
  public CreatedKey createKey(String label, ApiKeyRole role) {
    String rawKey = randomKey();
    long id =
        jdbc.sql("INSERT INTO api_key (key_hash, label, role) VALUES (?, ?, ?) RETURNING id")
            .params(hash(rawKey), normalizedLabel(label), role.name())
            .query(Long.class)
            .single();
    return new CreatedKey(id, rawKey, normalizedLabel(label), role);
  }

  public List<KeyRow> listKeys() {
    return jdbc.sql(
            """
            SELECT id, label, role, created_at, revoked FROM api_key ORDER BY id
            """)
        .query((rs, rowNum) ->
            new KeyRow(
                rs.getLong("id"),
                rs.getString("label"),
                rs.getString("role"),
                rs.getObject("created_at", java.time.OffsetDateTime.class).toInstant(),
                rs.getBoolean("revoked")))
        .list();
  }

  public KeyRow revoke(long id) {
    int updated = jdbc.sql("UPDATE api_key SET revoked = true WHERE id = ?").param(id).update();
    if (updated == 0) {
      throw new ApiKeyNotFoundException(id);
    }
    return jdbc.sql("SELECT id, label, role, created_at, revoked FROM api_key WHERE id = ?")
        .param(id)
        .query((rs, rowNum) ->
            new KeyRow(
                rs.getLong("id"),
                rs.getString("label"),
                rs.getString("role"),
                rs.getObject("created_at", java.time.OffsetDateTime.class).toInstant(),
                rs.getBoolean("revoked")))
        .single();
  }

  public void bootstrap(String rawKey, String label, ApiKeyRole role) {
    if (rawKey == null || rawKey.isBlank()) {
      return;
    }
    jdbc.sql(
            """
            INSERT INTO api_key (key_hash, label, role)
            VALUES (?, ?, ?)
            ON CONFLICT (key_hash) DO NOTHING
            """)
        .params(hash(rawKey.strip()), normalizedLabel(label), role.name())
        .update();
    cache.invalidate(hash(rawKey.strip()));
  }

  public static String hash(String rawKey) {
    return Hashing.sha256(rawKey);
  }

  private static String randomKey() {
    byte[] bytes = new byte[32];
    SECURE_RANDOM.nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  private static String normalizedLabel(String label) {
    if (label == null || label.isBlank()) {
      return "unnamed";
    }
    return label.strip();
  }

  public record KeyInfo(long id, String role) {}

  public record CreatedKey(long id, String rawKey, String label, ApiKeyRole role) {}

  public record KeyRow(long id, String label, String role, Instant createdAt, boolean revoked) {}

  private record KeyHash(long id, String hash, String role) {}
}
