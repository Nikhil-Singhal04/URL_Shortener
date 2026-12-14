package com.example.urlshortener.controller;

import com.example.urlshortener.dto.ShortUrlResponse;
import com.example.urlshortener.dto.ShortUrlStatsResponse;
import com.example.urlshortener.exception.AliasAlreadyExistsException;
import com.example.urlshortener.exception.InvalidUrlException;
import com.example.urlshortener.exception.ShortUrlExpiredException;
import com.example.urlshortener.exception.ShortUrlNotFoundException;
import com.example.urlshortener.service.ShortUrlService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({ShortUrlController.class, RedirectController.class})
class ShortUrlControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ShortUrlService shortUrlService;

    @Test
    void createShortUrlReturns201() throws Exception {
        ShortUrlResponse response = new ShortUrlResponse(
                "aB3x9Zp",
                "https://sho.rt/aB3x9Zp",
                "https://spring.io",
                Instant.parse("2026-12-14T18:00:00Z"),
                null
        );
        when(shortUrlService.createShortUrl(any())).thenReturn(response);

        mockMvc.perform(post("/api/urls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"url":"https://spring.io"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.shortCode").value("aB3x9Zp"))
                .andExpect(jsonPath("$.shortUrl").value("https://sho.rt/aB3x9Zp"))
                .andExpect(jsonPath("$.originalUrl").value("https://spring.io"));
    }

    @Test
    void createShortUrlReturns400OnValidationFailure() throws Exception {
        mockMvc.perform(post("/api/urls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"url":""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.url").exists());
    }

    @Test
    void createShortUrlReturns400OnInvalidUrl() throws Exception {
        when(shortUrlService.createShortUrl(any())).thenThrow(new InvalidUrlException("Only http and https URLs are supported"));

        mockMvc.perform(post("/api/urls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"url":"ftp://example.com"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Only http and https URLs are supported"));
    }

    @Test
    void createShortUrlReturns409OnDuplicateAlias() throws Exception {
        when(shortUrlService.createShortUrl(any())).thenThrow(new AliasAlreadyExistsException("taken-alias"));

        mockMvc.perform(post("/api/urls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"url":"https://example.com","customAlias":"taken-alias"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void redirectReturns302AndLocation() throws Exception {
        when(shortUrlService.resolveAndTrackClick("aB3x9Zp")).thenReturn("https://spring.io");

        mockMvc.perform(get("/aB3x9Zp"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "https://spring.io"));
    }

    @Test
    void redirectReturns404WhenUnknown() throws Exception {
        when(shortUrlService.resolveAndTrackClick("missing1")).thenThrow(new ShortUrlNotFoundException("missing1"));

        mockMvc.perform(get("/missing1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void redirectReturns410WhenExpired() throws Exception {
        when(shortUrlService.resolveAndTrackClick("oldCode")).thenThrow(new ShortUrlExpiredException("oldCode"));

        mockMvc.perform(get("/oldCode"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.status").value(410));
    }

    @Test
    void getStatsReturns200() throws Exception {
        ShortUrlStatsResponse stats = new ShortUrlStatsResponse(
                "aB3x9Zp",
                "https://sho.rt/aB3x9Zp",
                "https://spring.io",
                Instant.parse("2026-12-14T18:00:00Z"),
                null,
                42L,
                false
        );
        when(shortUrlService.getStats("aB3x9Zp")).thenReturn(stats);

        mockMvc.perform(get("/api/urls/aB3x9Zp"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clickCount").value(42))
                .andExpect(jsonPath("$.expired").value(false));
    }

    @Test
    void deleteShortUrlReturns204() throws Exception {
        doNothing().when(shortUrlService).deleteShortUrl("aB3x9Zp");

        mockMvc.perform(delete("/api/urls/aB3x9Zp"))
                .andExpect(status().isNoContent());
    }

    @Test
    void deleteUnknownReturns404() throws Exception {
        doThrow(new ShortUrlNotFoundException("missing1")).when(shortUrlService).deleteShortUrl("missing1");

        mockMvc.perform(delete("/api/urls/missing1"))
                .andExpect(status().isNotFound());
    }
}
