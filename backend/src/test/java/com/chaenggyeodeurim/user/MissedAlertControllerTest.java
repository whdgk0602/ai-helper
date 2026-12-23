package com.chaenggyeodeurim.user;

import com.chaenggyeodeurim.auth.TokenService;
import com.chaenggyeodeurim.kakao.KakaoOAuthClient;
import com.chaenggyeodeurim.kakao.KakaoProfileResponse;
import com.chaenggyeodeurim.kakao.KakaoTokenResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MissedAlertControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TokenService tokenService;

    @MockBean
    private KakaoOAuthClient kakaoOAuthClient;

    private MockHttpServletRequestBuilder as(User user, MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + tokenService.issue(user.getId()));
    }

    private MockHttpServletRequestBuilder enable(User user) {
        return as(user, post("/api/users/" + user.getId() + "/missed-alert"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"c\",\"redirectUri\":\"http://localhost/oauth/callback\"}");
    }

    private void kakaoAnswers(String kakaoId, String scope) {
        when(kakaoOAuthClient.exchangeToken(anyString(), anyString()))
                .thenReturn(new KakaoTokenResponse("acc", "ref", 3600, scope));
        when(kakaoOAuthClient.getProfile("acc")).thenReturn(new KakaoProfileResponse(kakaoId, "박지훈", null));
    }

    @Test
    void enableThenDisable() throws Exception {
        User user = userRepository.save(new User("alert-1", "박지훈", null));
        kakaoAnswers("alert-1", "profile_nickname talk_message");

        mockMvc.perform(as(user, get("/api/users/" + user.getId() + "/missed-alert")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false));
        mockMvc.perform(enable(user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true)).andExpect(jsonPath("$.failed").value(false));
        mockMvc.perform(as(user, delete("/api/users/" + user.getId() + "/missed-alert")))
                .andExpect(status().isNoContent());
        mockMvc.perform(as(user, get("/api/users/" + user.getId() + "/missed-alert")))
                .andExpect(jsonPath("$.enabled").value(false));
    }

    @Test
    void enable_withAnotherKakaoAccount_isRejected() throws Exception {
        User user = userRepository.save(new User("alert-2", "박지훈", null));
        kakaoAnswers("someone-else", "talk_message");

        mockMvc.perform(enable(user)).andExpect(status().isForbidden());
        mockMvc.perform(as(user, get("/api/users/" + user.getId() + "/missed-alert")))
                .andExpect(jsonPath("$.enabled").value(false));
    }

    @Test
    void enable_withoutMessageConsent_isRejected() throws Exception {
        User user = userRepository.save(new User("alert-3", "박지훈", null));
        kakaoAnswers("alert-3", "profile_nickname");

        mockMvc.perform(enable(user)).andExpect(status().isForbidden());
    }

    @Test
    void otherUsersSettings_areForbidden() throws Exception {
        User user = userRepository.save(new User("alert-4", "박지훈", null));
        User other = userRepository.save(new User("alert-5", "다른이", null));

        mockMvc.perform(as(other, get("/api/users/" + user.getId() + "/missed-alert"))).andExpect(status().isForbidden());
        mockMvc.perform(as(other, delete("/api/users/" + user.getId() + "/missed-alert"))).andExpect(status().isForbidden());
    }
}
