package com.vishwesh.repoprism.api;

import com.vishwesh.repoprism.api.dto.CreateRepoRequest;
import com.vishwesh.repoprism.api.dto.CreateRepoResponse;
import com.vishwesh.repoprism.api.dto.RepoPageResponse;
import com.vishwesh.repoprism.api.dto.RepositoryResponse;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/repos")
public class RepoController {

  private final RepoService repoService;

  public RepoController(RepoService repoService) {
    this.repoService = repoService;
  }

  @PostMapping
  public ResponseEntity<CreateRepoResponse> create(@Valid @RequestBody CreateRepoRequest request) {
    RepoService.CreatedRepo created = repoService.create(request.url());
    return ResponseEntity.accepted()
        .location(URI.create("/api/v1/repos/" + created.repoId()))
        .body(new CreateRepoResponse(created.repoId(), created.jobId(), "PENDING"));
  }

  @GetMapping
  public RepoPageResponse list(
      @RequestParam(name = "page", defaultValue = "1") int page,
      @RequestParam(name = "size", defaultValue = "50") int size) {
    return repoService.listPage(page, size);
  }

  @GetMapping("/{id}")
  public RepositoryResponse get(@PathVariable long id) {
    return repoService.find(id);
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> delete(@PathVariable long id) {
    repoService.delete(id);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/{id}/reindex")
  public ResponseEntity<CreateRepoResponse> reindex(@PathVariable long id) {
    RepoService.CreatedRepo created = repoService.reindex(id);
    return ResponseEntity.accepted()
        .location(URI.create("/api/v1/repos/" + id))
        .body(new CreateRepoResponse(created.repoId(), created.jobId(), "PENDING"));
  }
}
