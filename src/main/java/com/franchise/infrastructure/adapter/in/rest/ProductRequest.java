package com.franchise.infrastructure.adapter.in.rest;

import jakarta.validation.constraints.*;

public record ProductRequest(
        @NotBlank @Size(max = 120) String name,
        @NotNull @PositiveOrZero Integer stock
) {}
