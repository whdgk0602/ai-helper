package com.chaenggyeodeurim.auth;

import com.chaenggyeodeurim.kakao.KakaoOAuthClient;
import com.chaenggyeodeurim.kakao.KakaoProfileResponse;
import com.chaenggyeodeurim.kakao.KakaoTokenResponse;
import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserService;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final KakaoOAuthClient kakaoOAuthClient;
    private final UserService userService;

    public AuthService(KakaoOAuthClient kakaoOAuthClient, UserService userService) {
        this.kakaoOAuthClient = kakaoOAuthClient;
        this.userService = userService;
    }

    public User loginWithKakao(String code, String redirectUri) {
        KakaoTokenResponse token = kakaoOAuthClient.exchangeToken(code, redirectUri);
        KakaoProfileResponse profile = kakaoOAuthClient.getProfile(token.accessToken());
        User user = userService.registerOrGetUser(profile.kakaoId(), profile.nickname(), profile.email());
        userService.renewAlertTokens(user, token);
        return user;
    }
}
