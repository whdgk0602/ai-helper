package com.chaenggyeodeurim.parent;

import com.chaenggyeodeurim.auth.TokenService;
import com.chaenggyeodeurim.kakao.KakaoApiException;
import com.chaenggyeodeurim.kakao.KakaoOAuthClient;
import com.chaenggyeodeurim.kakao.KakaoTokenResponse;
import com.chaenggyeodeurim.medication.MedicationLog;
import com.chaenggyeodeurim.medication.MedicationLogRepository;
import com.chaenggyeodeurim.medication.MedicationSchedule;
import com.chaenggyeodeurim.medication.MedicationScheduleRepository;
import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Set;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ParentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ParentRepository parentRepository;

    @Autowired
    private MedicationScheduleRepository scheduleRepository;

    @Autowired
    private MedicationLogRepository logRepository;

    @Autowired
    private TokenService tokenService;

    @MockBean
    private KakaoOAuthClient kakaoOAuthClient;

    @Test
    void registerListAndDeleteParent() throws Exception {
        User user = userRepository.save(new User("kakao-parent-test", "자녀A", "a@example.com"));
        String token = tokenService.issue(user.getId());
        ParentRegisterRequest request = new ParentRegisterRequest("엄마", "kakao-test-1", "010-1111-2222");

        String body = mockMvc.perform(post("/api/users/" + user.getId() + "/parents")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("엄마"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        ParentResponse created = objectMapper.readValue(body, ParentResponse.class);

        mockMvc.perform(get("/api/users/" + user.getId() + "/parents")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(created.id()));

        mockMvc.perform(delete("/api/parents/" + created.id())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/users/" + user.getId() + "/parents")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void deleteParent_withScheduleAndLogsCascadesInsteadOfThrowing() throws Exception {
        User user = userRepository.save(new User("kakao-parent-cascade-test", "자녀A", "a@example.com"));
        String token = tokenService.issue(user.getId());
        ParentRegisterRequest request = new ParentRegisterRequest("엄마", "kakao-test-cascade", "010-0000-0000");

        String body = mockMvc.perform(post("/api/users/" + user.getId() + "/parents")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        ParentResponse created = objectMapper.readValue(body, ParentResponse.class);

        Parent persistedParent = parentRepository.findById(created.id()).orElseThrow();
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(persistedParent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY)));
        logRepository.save(new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0)));

        mockMvc.perform(delete("/api/parents/" + created.id())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
    }

    @Test
    void linkKakaoAccount_exchangesCodeAndStoresTokens() throws Exception {
        User user = userRepository.save(new User("kakao-link-test", "자녀A", "a@example.com"));
        String token = tokenService.issue(user.getId());
        ParentRegisterRequest request = new ParentRegisterRequest("엄마", "kakao-test-link", "010-0000-0000");
        String body = mockMvc.perform(post("/api/users/" + user.getId() + "/parents")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        ParentResponse created = objectMapper.readValue(body, ParentResponse.class);

        when(kakaoOAuthClient.exchangeToken("auth-code", "http://localhost:3000/parent-cb"))
                .thenReturn(new KakaoTokenResponse("acc-1", "ref-1", 21599));

        KakaoLinkRequest linkRequest = new KakaoLinkRequest("auth-code", "http://localhost:3000/parent-cb");

        mockMvc.perform(post("/api/parents/" + created.id() + "/kakao-link")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(linkRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kakaoLinked").value(true));
    }

    @Test
    void linkKakaoAccount_withUnknownParentReturnsNotFound() throws Exception {
        User user = userRepository.save(new User("kakao-link-unknown-test", "자녀A", "a@example.com"));
        String token = tokenService.issue(user.getId());
        KakaoLinkRequest linkRequest = new KakaoLinkRequest("auth-code", "http://localhost:3000/parent-cb");

        mockMvc.perform(post("/api/parents/999999/kakao-link")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(linkRequest)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void linkKakaoAccount_whenKakaoCallFailsReturnsBadGateway() throws Exception {
        User user = userRepository.save(new User("kakao-link-fail-test", "자녀A", "a@example.com"));
        String token = tokenService.issue(user.getId());
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-link-fail", "010-0000-0000"));

        when(kakaoOAuthClient.exchangeToken("bad-code", "http://localhost:3000/parent-cb"))
                .thenThrow(new KakaoApiException("카카오 토큰 발급 실패"));

        KakaoLinkRequest linkRequest = new KakaoLinkRequest("bad-code", "http://localhost:3000/parent-cb");

        mockMvc.perform(post("/api/parents/" + parent.getId() + "/kakao-link")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(linkRequest)))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void listParents_asDifferentUser_returnsForbidden() throws Exception {
        User user = userRepository.save(new User("kakao-parent-forbidden", "자녀A", "a@example.com"));
        String otherUsersToken = tokenService.issue(user.getId() + 999);

        mockMvc.perform(get("/api/users/" + user.getId() + "/parents")
                        .header("Authorization", "Bearer " + otherUsersToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void deleteParent_asDifferentUser_returnsForbidden() throws Exception {
        User owner = userRepository.save(new User("kakao-parent-owner", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(owner, "엄마", "kakao-test-owner", "010-0000-0000"));
        String otherUsersToken = tokenService.issue(owner.getId() + 999);

        mockMvc.perform(delete("/api/parents/" + parent.getId())
                        .header("Authorization", "Bearer " + otherUsersToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void linkKakaoAccount_asDifferentUser_returnsForbidden() throws Exception {
        User owner = userRepository.save(new User("kakao-parent-owner-2", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(owner, "엄마", "kakao-test-owner-2", "010-0000-0000"));
        String otherUsersToken = tokenService.issue(owner.getId() + 999);
        KakaoLinkRequest linkRequest = new KakaoLinkRequest("auth-code", "http://localhost:3000/parent-cb");

        mockMvc.perform(post("/api/parents/" + parent.getId() + "/kakao-link")
                        .header("Authorization", "Bearer " + otherUsersToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(linkRequest)))
                .andExpect(status().isForbidden());
    }
}
