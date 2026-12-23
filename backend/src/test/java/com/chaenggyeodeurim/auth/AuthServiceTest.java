package com.chaenggyeodeurim.auth;

import com.chaenggyeodeurim.kakao.KakaoOAuthClient;
import com.chaenggyeodeurim.kakao.KakaoProfileResponse;
import com.chaenggyeodeurim.kakao.KakaoTokenResponse;
import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private KakaoOAuthClient kakaoOAuthClient;

    @Mock
    private UserService userService;

    @InjectMocks
    private AuthService authService;

    @Test
    void loginWithKakao_exchangesCodeThenRegistersUserFromProfile() {
        KakaoTokenResponse token = new KakaoTokenResponse("acc-1", "ref-1", 21599);
        KakaoProfileResponse profile = new KakaoProfileResponse("kakao-999", "김보호", "guardian@example.com");
        User user = new User("kakao-999", "김보호", "guardian@example.com");
        when(kakaoOAuthClient.exchangeToken("auth-code", "http://localhost:3000/cb")).thenReturn(token);
        when(kakaoOAuthClient.getProfile("acc-1")).thenReturn(profile);
        when(userService.registerOrGetUser("kakao-999", "김보호", "guardian@example.com")).thenReturn(user);

        User result = authService.loginWithKakao("auth-code", "http://localhost:3000/cb");

        assertThat(result).isSameAs(user);
        org.mockito.Mockito.verify(userService).renewAlertTokens(user, token);
    }
}
