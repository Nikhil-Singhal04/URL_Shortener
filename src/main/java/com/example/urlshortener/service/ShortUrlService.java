package com.example.urlshortener.service;

import com.example.urlshortener.config.ShortenerProperties;
import com.example.urlshortener.dto.CreateShortUrlRequest;
import com.example.urlshortener.dto.ShortUrlResponse;
import com.example.urlshortener.dto.ShortUrlStatsResponse;
import com.example.urlshortener.entity.ShortUrl;
import com.example.urlshortener.exception.AliasAlreadyExistsException;
import com.example.urlshortener.exception.CodeGenerationException;
import com.example.urlshortener.exception.ShortUrlExpiredException;
import com.example.urlshortener.exception.ShortUrlNotFoundException;
import com.example.urlshortener.repository.ShortUrlRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;

@Service
public class ShortUrlService {

    private final ShortUrlRepository shortUrlRepository;
    private final ShortCodeGenerator shortCodeGenerator;
    private final UrlValidationService validationService;
    private final ShortenerProperties properties;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public ShortUrlService(
            ShortUrlRepository shortUrlRepository,
            ShortCodeGenerator shortCodeGenerator,
            UrlValidationService validationService,
            ShortenerProperties properties,
            TransactionTemplate transactionTemplate,
            Clock clock
    ) {
        this.shortUrlRepository = shortUrlRepository;
        this.shortCodeGenerator = shortCodeGenerator;
        this.validationService = validationService;
        this.properties = properties;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    public ShortUrlResponse createShortUrl(CreateShortUrlRequest request) {
        String originalUrl = validationService.validateAndNormalizeUrl(request.url());
        validationService.validateExpiresAt(request.expiresAt());

        ShortUrl saved;
        if (request.customAlias() != null) {
            String alias = validationService.validateCustomAlias(request.customAlias());
            saved = createWithCustomAlias(alias, originalUrl, request.expiresAt());
        } else {
            saved = createWithGeneratedCode(originalUrl, request.expiresAt());
        }

        return toCreateResponse(saved);
    }

    @Transactional
    public String resolveAndTrackClick(String shortCode) {
        ShortUrl shortUrl = shortUrlRepository.findByShortCode(shortCode)
                .orElseThrow(() -> new ShortUrlNotFoundException(shortCode));

        if (shortUrl.isExpired(Instant.now(clock))) {
            throw new ShortUrlExpiredException(shortCode);
        }

        shortUrlRepository.incrementClickCount(shortUrl.getId());
        return shortUrl.getOriginalUrl();
    }

    @Transactional(readOnly = true)
    public ShortUrlStatsResponse getStats(String shortCode) {
        ShortUrl shortUrl = shortUrlRepository.findByShortCode(shortCode)
                .orElseThrow(() -> new ShortUrlNotFoundException(shortCode));

        boolean expired = shortUrl.isExpired(Instant.now(clock));
        return new ShortUrlStatsResponse(
                shortUrl.getShortCode(),
                buildShortUrl(shortUrl.getShortCode()),
                shortUrl.getOriginalUrl(),
                shortUrl.getCreatedAt(),
                shortUrl.getExpiresAt(),
                shortUrl.getClickCount(),
                expired
        );
    }

    @Transactional
    public void deleteShortUrl(String shortCode) {
        ShortUrl shortUrl = shortUrlRepository.findByShortCode(shortCode)
                .orElseThrow(() -> new ShortUrlNotFoundException(shortCode));
        shortUrlRepository.delete(shortUrl);
    }

    private ShortUrl createWithCustomAlias(String alias, String originalUrl, Instant expiresAt) {
        if (shortUrlRepository.existsByShortCode(alias)) {
            throw new AliasAlreadyExistsException(alias);
        }
        try {
            return saveInTransaction(new ShortUrl(alias, originalUrl, Instant.now(clock), expiresAt, true));
        } catch (DataIntegrityViolationException ex) {
            throw new AliasAlreadyExistsException(alias);
        }
    }

    private ShortUrl createWithGeneratedCode(String originalUrl, Instant expiresAt) {
        int maxAttempts = properties.getMaxGenerationAttempts();
        int codeLength = properties.getCodeLength();

        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            String candidate = shortCodeGenerator.generate(codeLength);
            if (shortUrlRepository.existsByShortCode(candidate)) {
                continue;
            }
            try {
                return saveInTransaction(new ShortUrl(candidate, originalUrl, Instant.now(clock), expiresAt, false));
            } catch (DataIntegrityViolationException ex) {
                // Retry with a newly generated code if a concurrent request inserted the same code.
            }
        }
        throw new CodeGenerationException("Unable to generate a unique short code after " + maxAttempts + " attempts");
    }

    private ShortUrl saveInTransaction(ShortUrl entity) {
        return transactionTemplate.execute(status -> shortUrlRepository.saveAndFlush(entity));
    }

    private ShortUrlResponse toCreateResponse(ShortUrl entity) {
        return new ShortUrlResponse(
                entity.getShortCode(),
                buildShortUrl(entity.getShortCode()),
                entity.getOriginalUrl(),
                entity.getCreatedAt(),
                entity.getExpiresAt()
        );
    }

    private String buildShortUrl(String shortCode) {
        return properties.getNormalizedBaseUrl() + "/" + shortCode;
    }
}
