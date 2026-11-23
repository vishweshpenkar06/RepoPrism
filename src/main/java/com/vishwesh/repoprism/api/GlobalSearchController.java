package com.vishwesh.repoprism.api;

import com.vishwesh.repoprism.retrieve.SearchResult;
import com.vishwesh.repoprism.retrieve.SearchService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Cross-repository hybrid search. */
@RestController
@RequestMapping("/api/v1/search")
public class GlobalSearchController {

  private final SearchService searchService;

  public GlobalSearchController(SearchService searchService) {
    this.searchService = searchService;
  }

  @GetMapping
  public List<SearchResult> search(
      @RequestParam(name = "q", required = false) String query,
      @RequestParam(name = "k", defaultValue = "6") int limit,
      @RequestParam(name = "kind", required = false) String kind,
      @RequestParam(name = "pathPrefix", required = false) String pathPrefix) {
    return searchService.searchGlobal(query, limit, kind, pathPrefix);
  }
}
