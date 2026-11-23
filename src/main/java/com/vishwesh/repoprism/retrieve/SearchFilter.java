package com.vishwesh.repoprism.retrieve;

import com.vishwesh.repoprism.ingest.DocumentKind;

/** Optional metadata filters applied by both retrievers. */
public record SearchFilter(DocumentKind kind, String pathPrefix) {

  public static SearchFilter none() {
    return new SearchFilter(null, null);
  }

  public boolean isEmpty() {
    return kind == null && (pathPrefix == null || pathPrefix.isBlank());
  }
}
