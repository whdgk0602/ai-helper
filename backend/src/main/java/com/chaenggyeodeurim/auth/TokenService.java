package com.chaenggyeodeurim.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.Base64;

@Service
public class TokenService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final long TOKEN_TTL_SECONDS = 60L * 60 * 24 * 30; // 30일, 재발급 없음

    private final String secret;
    private final Clock clock;

    @Autowired
    public TokenService(@Value("${auth.token-secret}") String secret) {
        this(secret, Clock.systemUTC());
    }

    TokenService(String secret, Clock clock) {
        this.secret = secret;
        this.clock = clock;
    }

    public String issue(Long userId) {
        long expiresAt = clock.instant().getEpochSecond() + TOKEN_TTL_SECONDS;
        String payload = userId + ":" + expiresAt;
        return encode(payload) + "." + sign(payload);
    }

    public Long verify(String token) {
        if (token == null) {
            throw new InvalidTokenException("잘못된 토큰 형식입니다.");
        }
        String[] parts = token.split("\\.", 2);
        if (parts.length != 2) {
            throw new InvalidTokenException("잘못된 토큰 형식입니다.");
        }
        String payload = decode(parts[0]);
        if (!constantTimeSignatureEquals(sign(payload), parts[1])) {
            throw new InvalidTokenException("토큰 서명이 유효하지 않습니다.");
        }

        String[] payloadParts = payload.split(":", 2);
        if (payloadParts.length != 2) {
            throw new InvalidTokenException("잘못된 토큰 형식입니다.");
        }
        long userId;
        long expiresAt;
        try {
            userId = Long.parseLong(payloadParts[0]);
            expiresAt = Long.parseLong(payloadParts[1]);
        } catch (NumberFormatException e) {
            throw new InvalidTokenException("잘못된 토큰 형식입니다.");
        }
        if (clock.instant().getEpochSecond() > expiresAt) {
            throw new InvalidTokenException("만료된 토큰입니다.");
        }
        return userId;
    }

    private String sign(String payload) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            byte[] hash = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (Exception e) {
            throw new IllegalStateException("토큰 서명에 실패했습니다.", e);
        }
    }

    private String encode(String value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private String decode(String value) {
        try {
            return new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new InvalidTokenException("잘못된 토큰 형식입니다.");
        }
    }

    private boolean constantTimeSignatureEquals(String computed, String provided) {
        try {
            byte[] computedBytes = Base64.getUrlDecoder().decode(computed);
            byte[] providedBytes = Base64.getUrlDecoder().decode(provided);
            return MessageDigest.isEqual(computedBytes, providedBytes);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
