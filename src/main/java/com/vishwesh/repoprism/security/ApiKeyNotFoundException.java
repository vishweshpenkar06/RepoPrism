package com.vishwesh.repoprism.security;

public class ApiKeyNotFoundException extends RuntimeException {

  public ApiKeyNotFoundException(long id) {
    super("API key " + id + " not found");
  }
}
