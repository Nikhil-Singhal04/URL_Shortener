package com.example.urlshortener.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

public record ShortUrlStatsResponse(
        @Schema(example = "aB3x9Zp")
        String shortCode,
        @Schema(example = "http://localhost:7080/aB3x9Zp")
        String shortUrl,
        @Schema(example = "https://spring.io/projects/spring-boot")
        String originalUrl,
        Instant createdAt,
        Instant expiresAt,
        long clickCount,
        boolean expired
) {
}
