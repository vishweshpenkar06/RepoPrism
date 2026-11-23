package com.vishwesh.repoprism.api.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateKeyRequest(
    @Size(max = 100) String label,
    @Pattern(regexp = "(?i)READ_ONLY|ADMIN", message = "role must be READ_ONLY or ADMIN")
        String role) {}
