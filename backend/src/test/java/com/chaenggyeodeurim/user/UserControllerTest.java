package com.chaenggyeodeurim.user;

import com.chaenggyeodeurim.auth.TokenService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TokenService tokenService;

    @Test
    void registerUser_thenGetUser_roundTrips() throws Exception {
        UserRegisterRequest request = new UserRegisterRequest("kakao-abc", "박보호", "park@example.com");

        String responseBody = mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kakaoId").value("kakao-abc"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        UserResponse created = objectMapper.readValue(responseBody, UserResponse.class);
        String token = tokenService.issue(created.id());

        mockMvc.perform(get("/api/users/" + created.id())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("박보호"));
    }

    @Test
    void getUser_asDifferentUser_returnsForbidden() throws Exception {
        UserRegisterRequest request = new UserRegisterRequest("kakao-forbidden", "박보호", "park2@example.com");
        String responseBody = mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        UserResponse created = objectMapper.readValue(responseBody, UserResponse.class);
        String otherUsersToken = tokenService.issue(created.id() + 999);

        mockMvc.perform(get("/api/users/" + created.id())
                        .header("Authorization", "Bearer " + otherUsersToken))
                .andExpect(status().isForbidden());
    }
}
