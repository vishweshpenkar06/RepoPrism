package com.vishwesh.repoprism.security;

public enum ApiKeyRole {
  READ_ONLY,
  ADMIN;

  public static ApiKeyRole from(String value) {
    for (ApiKeyRole role : values()) {
      if (role.name().equalsIgnoreCase(value == null ? "" : value.strip())) {
        return role;
      }
    }
    throw new IllegalArgumentException("Unknown API key role: " + value);
  }
}
