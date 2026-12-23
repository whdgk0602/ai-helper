package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.auth.TokenService;
import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.parent.ParentRepository;
import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MedicationScheduleControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ParentRepository parentRepository;

    @Autowired
    private MedicationLogRepository logRepository;

    @Autowired
    private MedicationScheduleRepository scheduleRepository;

    @Autowired
    private TokenService tokenService;

    @Test
    void createListToggleAndDeleteSchedule() throws Exception {
        User user = userRepository.save(new User("kakao-sched-test", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-1", "010-0000-0000"));
        String token = tokenService.issue(user.getId());

        ScheduleRegisterRequest request = new ScheduleRegisterRequest("혈압약", "08:00", List.of("MONDAY", "WEDNESDAY"));

        String body = mockMvc.perform(post("/api/parents/" + parent.getId() + "/schedules")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.medName").value("혈압약"))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn()
                .getResponse()
                .getContentAsString();

        ScheduleResponse created = objectMapper.readValue(body, ScheduleResponse.class);

        mockMvc.perform(get("/api/parents/" + parent.getId() + "/schedules")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(created.id()));

        mockMvc.perform(patch("/api/schedules/" + created.id() + "/active")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ScheduleActiveRequest(false))))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/schedules/" + created.id())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
    }

    @Test
    void setActive_withEmptyBodyReturnsBadRequest() throws Exception {
        User user = userRepository.save(new User("kakao-sched-badbody-test", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-badbody", "010-0000-0000"));
        String token = tokenService.issue(user.getId());

        ScheduleRegisterRequest request = new ScheduleRegisterRequest("혈압약", "08:00", List.of("MONDAY"));
        String body = mockMvc.perform(post("/api/parents/" + parent.getId() + "/schedules")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        ScheduleResponse created = objectMapper.readValue(body, ScheduleResponse.class);

        mockMvc.perform(patch("/api/schedules/" + created.id() + "/active")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deleteSchedule_withExistingLogsCascadesInsteadOfThrowing() throws Exception {
        User user = userRepository.save(new User("kakao-sched-cascade-test", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-cascade", "010-0000-0000"));
        String token = tokenService.issue(user.getId());

        ScheduleRegisterRequest request = new ScheduleRegisterRequest("혈압약", "08:00", List.of("MONDAY"));

        String body = mockMvc.perform(post("/api/parents/" + parent.getId() + "/schedules")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        ScheduleResponse created = objectMapper.readValue(body, ScheduleResponse.class);

        MedicationSchedule persistedSchedule = scheduleRepository.findById(created.id()).orElseThrow();
        logRepository.save(new MedicationLog(persistedSchedule, java.time.LocalDateTime.of(2026, 8, 24, 8, 0)));

        mockMvc.perform(delete("/api/schedules/" + created.id())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
    }

    @Test
    void createSchedule_asDifferentUser_returnsForbidden() throws Exception {
        User owner = userRepository.save(new User("kakao-sched-owner", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(owner, "엄마", "kakao-test-sched-owner", "010-0000-0000"));
        String otherUsersToken = tokenService.issue(owner.getId() + 999);

        ScheduleRegisterRequest request = new ScheduleRegisterRequest("혈압약", "08:00", List.of("MONDAY"));

        mockMvc.perform(post("/api/parents/" + parent.getId() + "/schedules")
                        .header("Authorization", "Bearer " + otherUsersToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    void listSchedules_asDifferentUser_returnsForbidden() throws Exception {
        User owner = userRepository.save(new User("kakao-sched-owner-2", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(owner, "엄마", "kakao-test-sched-owner-2", "010-0000-0000"));
        String otherUsersToken = tokenService.issue(owner.getId() + 999);

        mockMvc.perform(get("/api/parents/" + parent.getId() + "/schedules")
                        .header("Authorization", "Bearer " + otherUsersToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void setActive_asDifferentUser_returnsForbidden() throws Exception {
        User owner = userRepository.save(new User("kakao-sched-owner-3", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(owner, "엄마", "kakao-test-sched-owner-3", "010-0000-0000"));
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(parent, "혈압약", java.time.LocalTime.of(8, 0), Set.of(java.time.DayOfWeek.MONDAY)));
        String otherUsersToken = tokenService.issue(owner.getId() + 999);

        mockMvc.perform(patch("/api/schedules/" + schedule.getId() + "/active")
                        .header("Authorization", "Bearer " + otherUsersToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ScheduleActiveRequest(false))))
                .andExpect(status().isForbidden());
    }

    @Test
    void deleteSchedule_asDifferentUser_returnsForbidden() throws Exception {
        User owner = userRepository.save(new User("kakao-sched-owner-4", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(owner, "엄마", "kakao-test-sched-owner-4", "010-0000-0000"));
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(parent, "혈압약", java.time.LocalTime.of(8, 0), Set.of(java.time.DayOfWeek.MONDAY)));
        String otherUsersToken = tokenService.issue(owner.getId() + 999);

        mockMvc.perform(delete("/api/schedules/" + schedule.getId())
                        .header("Authorization", "Bearer " + otherUsersToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void getSchedule_returnsScheduleWithParentName() throws Exception {
        User user = userRepository.save(new User("kakao-sched-get", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "김영숙", "kakao-test-get", "010-0000-0000"));
        MedicationSchedule schedule = scheduleRepository.save(new MedicationSchedule(
                parent, "혈압약", java.time.LocalTime.of(8, 0), Set.of(java.time.DayOfWeek.MONDAY)));
        String token = tokenService.issue(user.getId());

        mockMvc.perform(get("/api/schedules/" + schedule.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(schedule.getId()))
                .andExpect(jsonPath("$.medName").value("혈압약"))
                .andExpect(jsonPath("$.reminderTime").value("08:00"))
                .andExpect(jsonPath("$.daysOfWeek[0]").value("MONDAY"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.parentId").value(parent.getId()))
                .andExpect(jsonPath("$.parentName").value("김영숙"));
    }

    @Test
    void getSchedule_asDifferentUser_returnsForbidden() throws Exception {
        User owner = userRepository.save(new User("kakao-sched-get-owner", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(owner, "엄마", "kakao-test-get-2", "010-0000-0000"));
        MedicationSchedule schedule = scheduleRepository.save(new MedicationSchedule(
                parent, "혈압약", java.time.LocalTime.of(8, 0), Set.of(java.time.DayOfWeek.MONDAY)));
        String otherUsersToken = tokenService.issue(owner.getId() + 999);

        mockMvc.perform(get("/api/schedules/" + schedule.getId())
                        .header("Authorization", "Bearer " + otherUsersToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void getSchedule_unknownId_returnsNotFound() throws Exception {
        User user = userRepository.save(new User("kakao-sched-get-404", "자녀A", "a@example.com"));
        String token = tokenService.issue(user.getId());

        mockMvc.perform(get("/api/schedules/999999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    private MedicationSchedule saved(String kakaoId) {
        User owner = userRepository.save(new User(kakaoId, "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(owner, "엄마", null, null));
        return scheduleRepository.save(new MedicationSchedule(
                parent, "혈압약", java.time.LocalTime.of(8, 0), Set.of(java.time.DayOfWeek.MONDAY)));
    }

    private String ownerToken(MedicationSchedule schedule) {
        return "Bearer " + tokenService.issue(schedule.getParent().getUser().getId());
    }

    @Test
    void updateSchedule_changesValuesAndKeepsLogs() throws Exception {
        MedicationSchedule schedule = saved("kakao-sched-edit");
        logRepository.save(new MedicationLog(schedule, java.time.LocalDateTime.of(2026, 8, 24, 8, 0)));

        mockMvc.perform(patch("/api/schedules/" + schedule.getId())
                        .header("Authorization", ownerToken(schedule))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ScheduleRegisterRequest("아침 혈압약", "09:30", List.of("TUESDAY", "FRIDAY")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.medName").value("아침 혈압약"))
                .andExpect(jsonPath("$.reminderTime").value("09:30"))
                .andExpect(jsonPath("$.daysOfWeek.length()").value(2));

        org.assertj.core.api.Assertions.assertThat(logRepository.findByScheduleId(schedule.getId())).hasSize(1);
    }

    @Test
    void updateSchedule_rejectsOtherUsersAndInvalidInput() throws Exception {
        MedicationSchedule schedule = saved("kakao-sched-edit-2");
        String body = objectMapper.writeValueAsString(new ScheduleRegisterRequest("약", "09:30", List.of("TUESDAY")));

        mockMvc.perform(patch("/api/schedules/" + schedule.getId())
                        .header("Authorization", "Bearer " + tokenService.issue(schedule.getParent().getUser().getId() + 999))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/schedules/" + schedule.getId())
                        .header("Authorization", ownerToken(schedule))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ScheduleRegisterRequest(" ", "09:30", List.of()))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void endSchedule_keepsLogsAndStopsFurtherChanges() throws Exception {
        MedicationSchedule schedule = saved("kakao-sched-end");
        logRepository.save(new MedicationLog(schedule, java.time.LocalDateTime.of(2026, 8, 24, 8, 0)));
        String token = ownerToken(schedule);

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/schedules/" + schedule.getId() + "/end").header("Authorization", token))
                    .andExpect(status().isNoContent());
        }

        mockMvc.perform(get("/api/schedules/" + schedule.getId()).header("Authorization", token))
                .andExpect(jsonPath("$.ended").value(true))
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(get("/api/parents/" + schedule.getParent().getId() + "/schedules").header("Authorization", token))
                .andExpect(jsonPath("$[0].ended").value(true));
        mockMvc.perform(get("/api/schedules/" + schedule.getId() + "/logs").header("Authorization", token))
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(patch("/api/schedules/" + schedule.getId() + "/active").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ScheduleActiveRequest(true))))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/schedules/" + schedule.getId()).header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ScheduleRegisterRequest("약", "09:30", List.of("TUESDAY")))))
                .andExpect(status().isNotFound());
    }

    @Test
    void endSchedule_asDifferentUser_returnsForbidden() throws Exception {
        MedicationSchedule schedule = saved("kakao-sched-end-2");

        mockMvc.perform(post("/api/schedules/" + schedule.getId() + "/end")
                        .header("Authorization", "Bearer " + tokenService.issue(schedule.getParent().getUser().getId() + 999)))
                .andExpect(status().isForbidden());
    }
}
