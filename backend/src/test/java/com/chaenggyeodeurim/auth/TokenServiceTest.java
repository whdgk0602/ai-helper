package com.chaenggyeodeurim.auth;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokenServiceTest {

    private final TokenService tokenService = new TokenService("test-secret", Clock.systemUTC());

    @Test
    void issueThenVerify_returnsSameUserId() {
        String token = tokenService.issue(42L);

        Long userId = tokenService.verify(token);

        assertThat(userId).isEqualTo(42L);
    }

    @Test
    void verify_withTamperedSignature_throws() {
        String token = tokenService.issue(42L);
        String tampered = token.substring(0, token.length() - 1) + (token.endsWith("A") ? "B" : "A");

        assertThatThrownBy(() -> tokenService.verify(tampered))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void verify_withDifferentSecret_throws() {
        String token = tokenService.issue(42L);
        TokenService otherService = new TokenService("different-secret", Clock.systemUTC());

        assertThatThrownBy(() -> otherService.verify(token))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void verify_withMalformedToken_throws() {
        assertThatThrownBy(() -> tokenService.verify("not-a-real-token"))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void verify_withNullToken_throws() {
        assertThatThrownBy(() -> tokenService.verify(null))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void verify_withExpiredToken_throws() {
        Clock issuedAt = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        TokenService issuingService = new TokenService("test-secret", issuedAt);
        String token = issuingService.issue(1L);

        Clock later = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z").plus(Duration.ofDays(31)), ZoneOffset.UTC);
        TokenService verifyingService = new TokenService("test-secret", later);

        assertThatThrownBy(() -> verifyingService.verify(token))
                .isInstanceOf(InvalidTokenException.class);
    }
}
