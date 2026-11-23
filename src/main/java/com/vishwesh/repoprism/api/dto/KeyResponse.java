package com.vishwesh.repoprism.api.dto;

import com.vishwesh.repoprism.security.ApiKeyService;
import java.time.Instant;

/** {@code key} is present only in the creation response; it is never stored or returned again. */
public record KeyResponse(
    long id, String label, String role, Instant createdAt, boolean revoked, String key) {

  public static KeyResponse from(ApiKeyService.KeyRow row) {
    return new KeyResponse(row.id(), row.label(), row.role(), row.createdAt(), row.revoked(), null);
  }

  public static KeyResponse created(ApiKeyService.CreatedKey created) {
    return new KeyResponse(
        created.id(),
        created.label(),
        created.role().name(),
        Instant.now(),
        false,
        created.rawKey());
  }
}
