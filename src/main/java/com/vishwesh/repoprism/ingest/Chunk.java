package com.vishwesh.repoprism.ingest;

import com.vishwesh.repoprism.common.Hashing;

public record Chunk(
    int ordinal, String headingPath, String content, int tokenCount, String contentHash) {

  public Chunk {
    if (contentHash == null || contentHash.isBlank()) {
      contentHash = computeHash(headingPath, content);
    }
  }

  public Chunk(int ordinal, String headingPath, String content, int tokenCount) {
    this(ordinal, headingPath, content, tokenCount, computeHash(headingPath, content));
  }

  private static String computeHash(String headingPath, String content) {
    String heading = headingPath == null ? "" : headingPath;
    return Hashing.sha256(heading + "\n" + content);
  }
}
