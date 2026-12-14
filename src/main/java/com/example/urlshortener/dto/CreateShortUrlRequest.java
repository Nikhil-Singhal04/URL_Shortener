package com.example.urlshortener.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record CreateShortUrlRequest(
        @Schema(description = "Destination HTTP or HTTPS URL", example = "https://spring.io/projects/spring-boot")
        @NotBlank(message = "url must not be blank")
        @Size(max = 2048, message = "url must not exceed 2048 characters")
        String url,

        @Schema(description = "Optional custom alias (3-30 chars: letters, digits, '-' and '_')", example = "spring-boot")
        String customAlias,

        @Schema(description = "Optional ISO-8601 expiration timestamp in the future", example = "2027-01-01T00:00:00Z")
        Instant expiresAt
) {
}
