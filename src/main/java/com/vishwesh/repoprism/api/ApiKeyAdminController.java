package com.vishwesh.repoprism.api;

import com.vishwesh.repoprism.api.dto.CreateKeyRequest;
import com.vishwesh.repoprism.api.dto.KeyResponse;
import com.vishwesh.repoprism.security.ApiKeyRole;
import com.vishwesh.repoprism.security.ApiKeyService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin-only key management. The read-only authorization filter blocks these for READ_ONLY keys.
 */
@RestController
@RequestMapping("/api/v1/admin/keys")
public class ApiKeyAdminController {

  private final ApiKeyService apiKeyService;

  public ApiKeyAdminController(ApiKeyService apiKeyService) {
    this.apiKeyService = apiKeyService;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public KeyResponse create(@Valid @RequestBody CreateKeyRequest request) {
    ApiKeyRole role =
        request.role() == null || request.role().isBlank()
            ? ApiKeyRole.READ_ONLY
            : ApiKeyRole.from(request.role());
    return KeyResponse.created(apiKeyService.createKey(request.label(), role));
  }

  @GetMapping
  public List<KeyResponse> list() {
    return apiKeyService.listKeys().stream().map(KeyResponse::from).toList();
  }

  @PostMapping("/{id}/revoke")
  public KeyResponse revoke(@PathVariable long id) {
    return KeyResponse.from(apiKeyService.revoke(id));
  }
}
