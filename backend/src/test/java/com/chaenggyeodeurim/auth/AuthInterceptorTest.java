package com.chaenggyeodeurim.auth;

import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthInterceptorTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TokenService tokenService;

    @Test
    void protectedEndpoint_withoutToken_returnsUnauthorized() throws Exception {
        User user = userRepository.save(new User("kakao-interceptor-1", "자녀A", "a@example.com"));

        mockMvc.perform(get("/api/users/" + user.getId()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpoint_withGarbageToken_returnsUnauthorized() throws Exception {
        User user = userRepository.save(new User("kakao-interceptor-2", "자녀A", "a@example.com"));

        mockMvc.perform(get("/api/users/" + user.getId())
                        .header("Authorization", "Bearer not-a-real-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpoint_withValidToken_isAllowedThrough() throws Exception {
        User user = userRepository.save(new User("kakao-interceptor-3", "자녀A", "a@example.com"));
        String token = tokenService.issue(user.getId());

        mockMvc.perform(get("/api/users/" + user.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void publicConfirmEndpoint_isReachableWithoutToken() throws Exception {
        mockMvc.perform(get("/api/logs/999999/confirm").param("token", "irrelevant"))
                .andExpect(status().isNotFound());
    }
}
