package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.auth.TokenService;
import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.parent.ParentRepository;
import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Set;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MedicationLogControllerTest {

    @Autowired
    private MockMvc mockMvc;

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

    @Test
    void listLogs_thenConfirmWithValidToken_updatesStatus() throws Exception {
        User user = userRepository.save(new User("kakao-log-ctrl", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-1", "010-0000-0000"));
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY)));
        MedicationLog log = logRepository.save(new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0)));
        String token = tokenService.issue(user.getId());

        mockMvc.perform(get("/api/schedules/" + schedule.getId() + "/logs")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PENDING"));

        mockMvc.perform(get("/api/logs/" + log.getId() + "/confirm").param("token", log.getConfirmToken()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/schedules/" + schedule.getId() + "/logs")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("COMPLETED"));
    }

    @Test
    void confirmWithWrongToken_returnsForbiddenAndDoesNotChangeStatus() throws Exception {
        User user = userRepository.save(new User("kakao-log-ctrl-2", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-2", "010-0000-0000"));
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY)));
        MedicationLog log = logRepository.save(new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0)));
        String token = tokenService.issue(user.getId());

        mockMvc.perform(get("/api/logs/" + log.getId() + "/confirm").param("token", "wrong-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/schedules/" + schedule.getId() + "/logs")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PENDING"));
    }

    @Test
    void missedLogsCount_returnsCountOfMissedLogsForUser() throws Exception {
        User user = userRepository.save(new User("kakao-log-ctrl-3", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-3", "010-0000-0000"));
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY)));
        MedicationLog missed = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        missed.markMissed();
        logRepository.save(missed);
        logRepository.save(new MedicationLog(schedule, LocalDateTime.of(2026, 8, 25, 8, 0)));
        String token = tokenService.issue(user.getId());

        mockMvc.perform(get("/api/users/" + user.getId() + "/missed-logs-count")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));
    }

    @Test
    void missedLogsCount_asDifferentUser_returnsForbidden() throws Exception {
        User user = userRepository.save(new User("kakao-log-ctrl-4", "자녀A", "a@example.com"));
        String otherUsersToken = tokenService.issue(user.getId() + 999);

        mockMvc.perform(get("/api/users/" + user.getId() + "/missed-logs-count")
                        .header("Authorization", "Bearer " + otherUsersToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void listLogs_asDifferentUser_returnsForbidden() throws Exception {
        User user = userRepository.save(new User("kakao-log-ctrl-5", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-5", "010-0000-0000"));
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY)));
        String otherUsersToken = tokenService.issue(user.getId() + 999);

        mockMvc.perform(get("/api/schedules/" + schedule.getId() + "/logs")
                        .header("Authorization", "Bearer " + otherUsersToken))
                .andExpect(status().isForbidden());
    }
}
