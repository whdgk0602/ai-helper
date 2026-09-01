package com.chaenggyeodeurim.kakao;

public record KakaoTokenResponse(String accessToken, String refreshToken, long expiresInSeconds) {
}
