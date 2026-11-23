package com.vishwesh.repoprism.retrieve;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.vishwesh.repoprism.api.RepositoryNotFoundException;
import com.vishwesh.repoprism.config.RepoPrismProperties;
import com.vishwesh.repoprism.ingest.DocumentKind;
import com.vishwesh.repoprism.ingest.store.RepositoryStore;
import java.time.Duration;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class SearchService {

  private final RepositoryStore repositories;
  private final Retriever retriever;
  private final RepoPrismProperties properties;
  private final Cache<Long, Boolean> knownRepositories =
      Caffeine.newBuilder().expireAfterWrite(Duration.ofMinutes(10)).maximumSize(10_000).build();

  public SearchService(
      RepositoryStore repositories, Retriever retriever, RepoPrismProperties properties) {
    this.repositories = repositories;
    this.retriever = retriever;
    this.properties = properties;
  }

  public List<SearchResult> search(long repositoryId, String query, int requestedLimit) {
    return search(repositoryId, query, requestedLimit, null, null);
  }

  public List<SearchResult> search(
      long repositoryId, String query, int requestedLimit, String kind, String pathPrefix) {
    if (knownRepositories.getIfPresent(repositoryId) == null) {
      if (repositories.findById(repositoryId).isEmpty()) {
        throw new RepositoryNotFoundException(repositoryId);
      }
      knownRepositories.put(repositoryId, true);
    }
    String trimmed = validateQuery(query);
    return retriever
        .retrieve(repositoryId, trimmed, requestedLimit, filter(kind, pathPrefix))
        .stream()
        .map(SearchResult::from)
        .toList();
  }

  public List<SearchResult> searchGlobal(
      String query, int requestedLimit, String kind, String pathPrefix) {
    String trimmed = validateQuery(query);
    return retriever.retrieveGlobal(trimmed, requestedLimit, filter(kind, pathPrefix)).stream()
        .map(SearchResult::from)
        .toList();
  }

  private String validateQuery(String query) {
    if (query == null || query.isBlank()) {
      throw new InvalidSearchQueryException("Query parameter q is required");
    }
    String trimmed = query.strip();
    if (trimmed.length() > properties.ask().maxQuestionLength()) {
      throw new InvalidSearchQueryException(
          "Query must be at most " + properties.ask().maxQuestionLength() + " characters");
    }
    return trimmed;
  }

  private static SearchFilter filter(String kind, String pathPrefix) {
    DocumentKind documentKind = null;
    if (kind != null && !kind.isBlank()) {
      try {
        documentKind = DocumentKind.valueOf(kind.strip().toUpperCase(java.util.Locale.ROOT));
      } catch (IllegalArgumentException e) {
        throw new InvalidSearchQueryException("kind must be one of README, DOC, ISSUE, DISCUSSION");
      }
    }
    String prefix = null;
    if (pathPrefix != null && !pathPrefix.isBlank()) {
      prefix = pathPrefix.strip();
      if (prefix.contains("%") || prefix.contains("_")) {
        throw new InvalidSearchQueryException("pathPrefix must not contain SQL wildcards");
      }
    }
    return new SearchFilter(documentKind, prefix);
  }
}
