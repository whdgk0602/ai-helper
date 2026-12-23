package com.chaenggyeodeurim.kakao;

import java.time.LocalDateTime;

/** 메시지를 보낼 때 쓰는 저장된 카카오 토큰. */
public record KakaoTokens(String accessToken, String refreshToken, LocalDateTime expiresAt) {

    private static final long EXPIRY_MARGIN_SECONDS = 60;

    /** 쓸 수 있으면 자기 자신을, 만료됐거나 곧 만료되면 갱신한 새 토큰을 돌려준다. */
    public KakaoTokens refreshIfExpiring(KakaoOAuthClient client, LocalDateTime now) {
        // Refresh a little early: a token that expires seconds from now would die mid-call.
        if (expiresAt != null && now.plusSeconds(EXPIRY_MARGIN_SECONDS).isBefore(expiresAt)) {
            return this;
        }
        KakaoTokenResponse refreshed = client.refreshToken(refreshToken);
        // Kakao omits refresh_token unless the existing one is close to expiring; keep the
        // stored one in that case instead of overwriting it with null.
        return new KakaoTokens(
                refreshed.accessToken(),
                refreshed.refreshToken() != null ? refreshed.refreshToken() : refreshToken,
                now.plusSeconds(refreshed.expiresInSeconds()));
    }
}
