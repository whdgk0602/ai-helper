package com.chaenggyeodeurim.kakao;

import java.util.Arrays;

/** scope는 사용자가 실제로 동의한 항목들(공백으로 구분)이며, 갱신 응답에는 없을 수 있다. */
public record KakaoTokenResponse(String accessToken, String refreshToken, long expiresInSeconds, String scope) {

    public KakaoTokenResponse(String accessToken, String refreshToken, long expiresInSeconds) {
        this(accessToken, refreshToken, expiresInSeconds, null);
    }

    /** 카카오톡 메시지를 보낼 수 있는 토큰인지. */
    public boolean canSendMessage() {
        return scope != null && Arrays.asList(scope.split(" ")).contains("talk_message");
    }
}
