package com.vishwesh.repoprism.api.dto;

import java.util.List;

public record RepoPageResponse(List<RepositoryResponse> items, long total, int page, int size) {}
