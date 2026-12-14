package com.example.urlshortener.service;

import com.example.urlshortener.exception.InvalidAliasException;
import com.example.urlshortener.exception.InvalidExpirationException;
import com.example.urlshortener.exception.InvalidUrlException;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

@Component
public class UrlValidationService {

    private static final int MAX_URL_LENGTH = 2048;
    private static final Pattern ALIAS_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{3,30}$");

    private static final Set<String> RESERVED_ROUTES = Set.of(
            "api",
            "v3",
            "swagger-ui",
            "swagger-resources",
            "webjars",
            "h2-console",
            "actuator",
            "error",
            "health",
            "static",
            "assets",
            "public",
            "favicon",
            "index",
            "robots"
    );

    private final Clock clock;

    public UrlValidationService(Clock clock) {
        this.clock = clock;
    }

    public String validateAndNormalizeUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new InvalidUrlException("URL must not be blank");
        }
        String trimmed = rawUrl.trim();
        if (trimmed.length() > MAX_URL_LENGTH) {
            throw new InvalidUrlException("URL must not exceed " + MAX_URL_LENGTH + " characters");
        }

        URI uri;
        try {
            uri = new URI(trimmed);
        } catch (URISyntaxException ex) {
            throw new InvalidUrlException("Invalid URL syntax");
        }

        String scheme = uri.getScheme();
        if (scheme == null) {
            throw new InvalidUrlException("URL must include an http or https scheme");
        }
        String lowerScheme = scheme.toLowerCase(Locale.ROOT);
        if (!"http".equals(lowerScheme) && !"https".equals(lowerScheme)) {
            throw new InvalidUrlException("Only http and https URLs are supported");
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new InvalidUrlException("URL must include a valid host");
        }

        return trimmed;
    }

    public String validateCustomAlias(String customAlias) {
        if (!ALIAS_PATTERN.matcher(customAlias).matches()) {
            throw new InvalidAliasException(
                    "Custom alias must be 3-30 characters long and contain only letters, digits, '-' or '_'"
            );
        }
        if (RESERVED_ROUTES.contains(customAlias.toLowerCase(Locale.ROOT))) {
            throw new InvalidAliasException(
                    "Custom alias '" + customAlias + "' is reserved and cannot be used"
            );
        }
        return customAlias;
    }

    public void validateExpiresAt(Instant expiresAt) {
        if (expiresAt != null && !expiresAt.isAfter(Instant.now(clock))) {
            throw new InvalidExpirationException("expiresAt must be in the future");
        }
    }
}
