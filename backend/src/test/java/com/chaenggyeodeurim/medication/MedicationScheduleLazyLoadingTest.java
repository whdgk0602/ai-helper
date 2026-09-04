package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.auth.TokenService;
import com.chaenggyeodeurim.parent.ParentRegisterRequest;
import com.chaenggyeodeurim.user.UserRegisterRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Proves MedicationSchedule.daysOfWeek is safely readable outside any test-managed
 * transaction (no @Transactional here on purpose) — the exact condition under which
 * LazyInitializationException occurred in production before daysOfWeek was made EAGER.
 */
@SpringBootTest
@AutoConfigureMockMvc
class MedicationScheduleLazyLoadingTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TokenService tokenService;

    @Test
    void getSchedules_doesNotThrowLazyInitializationExceptionOutsideTransaction() throws Exception {
        UserRegisterRequest userRequest = new UserRegisterRequest("kakao-lazy-test", "자녀A", "lazy@example.com");
        String userBody = mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(userRequest)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        Long userId = ((Number) objectMapper.readValue(userBody, Map.class).get("id")).longValue();
        String token = tokenService.issue(userId);

        ParentRegisterRequest parentRequest = new ParentRegisterRequest("엄마", "kakao-test-lazy", "010-0000-1111");
        String parentBody = mockMvc.perform(post("/api/users/" + userId + "/parents")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(parentRequest)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        Long parentId = ((Number) objectMapper.readValue(parentBody, Map.class).get("id")).longValue();

        ScheduleRegisterRequest scheduleRequest = new ScheduleRegisterRequest("혈압약", "08:00", List.of("MONDAY", "WEDNESDAY"));
        mockMvc.perform(post("/api/parents/" + parentId + "/schedules")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(scheduleRequest)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/parents/" + parentId + "/schedules")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].medName").value("혈압약"))
                .andExpect(jsonPath("$[0].daysOfWeek", org.hamcrest.Matchers.containsInAnyOrder("MONDAY", "WEDNESDAY")));
    }
}
