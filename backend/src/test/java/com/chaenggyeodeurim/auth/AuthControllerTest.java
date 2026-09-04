package com.chaenggyeodeurim.auth;

import com.chaenggyeodeurim.kakao.KakaoApiException;
import com.chaenggyeodeurim.kakao.KakaoOAuthClient;
import com.chaenggyeodeurim.kakao.KakaoProfileResponse;
import com.chaenggyeodeurim.kakao.KakaoTokenResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private KakaoOAuthClient kakaoOAuthClient;

    @Test
    void login_exchangesCodeAndReturnsRegisteredUser() throws Exception {
        when(kakaoOAuthClient.exchangeToken("auth-code", "http://localhost:3000/cb"))
                .thenReturn(new KakaoTokenResponse("acc-1", "ref-1", 21599));
        when(kakaoOAuthClient.getProfile("acc-1"))
                .thenReturn(new KakaoProfileResponse("kakao-login-test", "박보호", "park@example.com"));

        KakaoLoginRequest request = new KakaoLoginRequest("auth-code", "http://localhost:3000/cb");

        mockMvc.perform(post("/api/auth/kakao/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kakaoId").value("kakao-login-test"))
                .andExpect(jsonPath("$.name").value("박보호"))
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void login_whenKakaoCallFails_returnsBadGateway() throws Exception {
        when(kakaoOAuthClient.exchangeToken("bad-code", "http://localhost:3000/cb"))
                .thenThrow(new KakaoApiException("카카오 토큰 발급 실패"));

        KakaoLoginRequest request = new KakaoLoginRequest("bad-code", "http://localhost:3000/cb");

        mockMvc.perform(post("/api/auth/kakao/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error").exists());
    }
}
