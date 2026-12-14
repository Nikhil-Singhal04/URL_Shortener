package com.example.urlshortener.service;

import com.example.urlshortener.config.ShortenerProperties;
import com.example.urlshortener.dto.CreateShortUrlRequest;
import com.example.urlshortener.dto.ShortUrlResponse;
import com.example.urlshortener.entity.ShortUrl;
import com.example.urlshortener.exception.AliasAlreadyExistsException;
import com.example.urlshortener.exception.CodeGenerationException;
import com.example.urlshortener.exception.ShortUrlExpiredException;
import com.example.urlshortener.repository.ShortUrlRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ShortUrlServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-14T18:00:00Z");

    @Mock
    private ShortUrlRepository shortUrlRepository;

    @Mock
    private ShortCodeGenerator shortCodeGenerator;

    @Mock
    private PlatformTransactionManager transactionManager;

    private ShortUrlService shortUrlService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        ShortenerProperties properties = new ShortenerProperties();
        properties.setBaseUrl("https://sho.rt/");
        properties.setCodeLength(7);
        properties.setMaxGenerationAttempts(3);

        lenient().when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        shortUrlService = new ShortUrlService(
                shortUrlRepository,
                shortCodeGenerator,
                new UrlValidationService(clock),
                properties,
                transactionTemplate,
                clock
        );
    }

    @Test
    void retriesOnShortCodeCollision() {
        when(shortCodeGenerator.generate(7)).thenReturn("dupCode", "dupCode", "uniq123");
        when(shortUrlRepository.existsByShortCode("dupCode")).thenReturn(true);
        when(shortUrlRepository.existsByShortCode("uniq123")).thenReturn(false);
        when(shortUrlRepository.saveAndFlush(any(ShortUrl.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ShortUrlResponse response = shortUrlService.createShortUrl(
                new CreateShortUrlRequest("https://example.com", null, null)
        );

        assertThat(response.shortCode()).isEqualTo("uniq123");
        assertThat(response.shortUrl()).isEqualTo("https://sho.rt/uniq123");
        verify(shortCodeGenerator, times(3)).generate(7);
    }

    @Test
    void throwsWhenMaxGenerationAttemptsExhausted() {
        when(shortCodeGenerator.generate(7)).thenReturn("dupCode");
        when(shortUrlRepository.existsByShortCode("dupCode")).thenReturn(true);

        assertThatThrownBy(() -> shortUrlService.createShortUrl(
                new CreateShortUrlRequest("https://example.com", null, null)
        )).isInstanceOf(CodeGenerationException.class);
    }

    @Test
    void throwsConflictWhenCustomAliasAlreadyExists() {
        when(shortUrlRepository.existsByShortCode("my-alias")).thenReturn(true);

        assertThatThrownBy(() -> shortUrlService.createShortUrl(
                new CreateShortUrlRequest("https://example.com", "my-alias", null)
        )).isInstanceOf(AliasAlreadyExistsException.class);

        verify(shortUrlRepository, never()).saveAndFlush(any());
    }

    @Test
    void throwsGoneWhenResolvingExpiredShortUrlWithoutIncrementingClicks() {
        ShortUrl expired = new ShortUrl(
                "expired1",
                "https://example.com",
                FIXED_NOW.minusSeconds(120),
                FIXED_NOW.minusSeconds(10),
                false
        );
        when(shortUrlRepository.findByShortCode("expired1")).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> shortUrlService.resolveAndTrackClick("expired1"))
                .isInstanceOf(ShortUrlExpiredException.class);

        verify(shortUrlRepository, never()).incrementClickCount(any());
    }
}
