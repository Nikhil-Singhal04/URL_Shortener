package com.example.urlshortener.service;

import com.example.urlshortener.exception.InvalidAliasException;
import com.example.urlshortener.exception.InvalidExpirationException;
import com.example.urlshortener.exception.InvalidUrlException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UrlValidationServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-14T18:00:00Z");

    private UrlValidationService validationService;

    @BeforeEach
    void setUp() {
        validationService = new UrlValidationService(Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
    }

    @Test
    void acceptsValidHttpAndHttpsUrls() {
        assertThat(validationService.validateAndNormalizeUrl("  https://example.com/path?a=1#frag  "))
                .isEqualTo("https://example.com/path?a=1#frag");
        assertThat(validationService.validateAndNormalizeUrl("HTTP://localhost:8080/test"))
                .isEqualTo("HTTP://localhost:8080/test");
    }

    @Test
    void rejectsNonHttpOrMalformedUrls() {
        assertThatThrownBy(() -> validationService.validateAndNormalizeUrl("   "))
                .isInstanceOf(InvalidUrlException.class);
        assertThatThrownBy(() -> validationService.validateAndNormalizeUrl("ftp://example.com/file"))
                .isInstanceOf(InvalidUrlException.class);
        assertThatThrownBy(() -> validationService.validateAndNormalizeUrl("javascript:alert(1)"))
                .isInstanceOf(InvalidUrlException.class);
        assertThatThrownBy(() -> validationService.validateAndNormalizeUrl("https:///missing-host"))
                .isInstanceOf(InvalidUrlException.class);
        assertThatThrownBy(() -> validationService.validateAndNormalizeUrl("not a valid url"))
                .isInstanceOf(InvalidUrlException.class);
    }

    @Test
    void acceptsValidCustomAliases() {
        assertThat(validationService.validateCustomAlias("abc")).isEqualTo("abc");
        assertThat(validationService.validateCustomAlias("my_Custom-Alias_123")).isEqualTo("my_Custom-Alias_123");
        assertThat(validationService.validateCustomAlias("a".repeat(30))).hasSize(30);
    }

    @Test
    void rejectsInvalidOrReservedCustomAliases() {
        assertThatThrownBy(() -> validationService.validateCustomAlias("ab"))
                .isInstanceOf(InvalidAliasException.class);
        assertThatThrownBy(() -> validationService.validateCustomAlias("a".repeat(31)))
                .isInstanceOf(InvalidAliasException.class);
        assertThatThrownBy(() -> validationService.validateCustomAlias("bad.alias"))
                .isInstanceOf(InvalidAliasException.class);
        assertThatThrownBy(() -> validationService.validateCustomAlias("bad/alias"))
                .isInstanceOf(InvalidAliasException.class);
        assertThatThrownBy(() -> validationService.validateCustomAlias("api"))
                .isInstanceOf(InvalidAliasException.class);
        assertThatThrownBy(() -> validationService.validateCustomAlias("API"))
                .isInstanceOf(InvalidAliasException.class);
        assertThatThrownBy(() -> validationService.validateCustomAlias("swagger-ui"))
                .isInstanceOf(InvalidAliasException.class);
        assertThatThrownBy(() -> validationService.validateCustomAlias("error"))
                .isInstanceOf(InvalidAliasException.class);
    }

    @Test
    void validatesExpirationInFuture() {
        validationService.validateExpiresAt(null);
        validationService.validateExpiresAt(FIXED_NOW.plusSeconds(1));

        assertThatThrownBy(() -> validationService.validateExpiresAt(FIXED_NOW))
                .isInstanceOf(InvalidExpirationException.class);
        assertThatThrownBy(() -> validationService.validateExpiresAt(FIXED_NOW.minusSeconds(60)))
                .isInstanceOf(InvalidExpirationException.class);
    }
}
