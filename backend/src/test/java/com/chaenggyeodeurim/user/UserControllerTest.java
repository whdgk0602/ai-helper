package com.chaenggyeodeurim.user;

import com.chaenggyeodeurim.auth.TokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TokenService tokenService;

    @Test
    void getUser_returnsUser() throws Exception {
        User user = userRepository.save(new User("kakao-abc", "박보호", "park@example.com"));
        String token = tokenService.issue(user.getId());

        mockMvc.perform(get("/api/users/" + user.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("박보호"));
    }

    @Test
    void getUser_asDifferentUser_returnsForbidden() throws Exception {
        User user = userRepository.save(new User("kakao-forbidden", "박보호", "park2@example.com"));
        String otherUsersToken = tokenService.issue(user.getId() + 999);

        mockMvc.perform(get("/api/users/" + user.getId())
                        .header("Authorization", "Bearer " + otherUsersToken))
                .andExpect(status().isForbidden());
    }
}
