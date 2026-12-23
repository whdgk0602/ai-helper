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

import org.springframework.http.MediaType;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
        Parent parent = parentRepository.save(new Parent(user, "엄마", "010-0000-0000"));
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY)));
        MedicationLog log = logRepository.save(new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0)));
        String token = tokenService.issue(user.getId());

        mockMvc.perform(get("/api/schedules/" + schedule.getId() + "/logs")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PENDING"));

        mockMvc.perform(post("/api/logs/" + log.getId() + "/confirm").param("token", log.getConfirmToken()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(containsString("완료되었습니다")))
                .andExpect(content().string(containsString("이 화면은 닫으셔도 됩니다")));

        // 같은 링크를 다시 눌러도 성공 화면을 보여준다
        mockMvc.perform(get("/api/logs/" + log.getId() + "/confirm").param("token", log.getConfirmToken()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("완료되었습니다")));

        mockMvc.perform(get("/api/schedules/" + schedule.getId() + "/logs")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("COMPLETED"));
    }

    @Test
    void confirmWithWrongToken_returnsForbiddenAndDoesNotChangeStatus() throws Exception {
        User user = userRepository.save(new User("kakao-log-ctrl-2", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "010-0000-0000"));
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY)));
        MedicationLog log = logRepository.save(new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0)));
        String token = tokenService.issue(user.getId());

        mockMvc.perform(get("/api/logs/" + log.getId() + "/confirm").param("token", "wrong-token"))
                .andExpect(status().isForbidden())
                .andExpect(content().string(containsString("유효하지 않은 링크")));

        mockMvc.perform(get("/api/schedules/" + schedule.getId() + "/logs")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PENDING"));
    }

    @Test
    void missedLogsCount_returnsCountOfMissedLogsForUser() throws Exception {
        User user = userRepository.save(new User("kakao-log-ctrl-3", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "010-0000-0000"));
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY)));
        MedicationSchedule otherSchedule = scheduleRepository.save(
                new MedicationSchedule(parent, "당뇨약", LocalTime.of(9, 0), Set.of(DayOfWeek.MONDAY)));
        LocalDateTime today8 = LocalDate.now().atTime(8, 0);

        MedicationLog oldMissed = new MedicationLog(otherSchedule, today8.minusDays(10));
        oldMissed.markMissed();
        logRepository.save(oldMissed);
        MedicationLog earlierMissed = new MedicationLog(otherSchedule, today8.minusDays(3));
        earlierMissed.markNotificationSent(today8.minusDays(3));
        earlierMissed.markMissed();
        logRepository.save(earlierMissed);
        MedicationLog latestMissed = new MedicationLog(schedule, today8.minusDays(1));
        latestMissed.markNotificationSent(today8.minusDays(1));
        latestMissed.markMissed();
        logRepository.save(latestMissed);
        logRepository.save(new MedicationLog(schedule, today8));
        String token = tokenService.issue(user.getId());

        mockMvc.perform(get("/api/users/" + user.getId() + "/missed-logs-count")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(2))
                .andExpect(jsonPath("$.latestScheduleId").value(schedule.getId()));
    }

    @Test
    void missedLogsCount_withNoRecentMissed_returnsZeroAndNullSchedule() throws Exception {
        User user = userRepository.save(new User("kakao-log-ctrl-6", "자녀A", "a@example.com"));
        String token = tokenService.issue(user.getId());

        mockMvc.perform(get("/api/users/" + user.getId() + "/missed-logs-count")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(0))
                .andExpect(jsonPath("$.latestScheduleId").doesNotExist());
    }

    @Test
    void missedLogsCount_includesTodaysProgress() throws Exception {
        User user = userRepository.save(new User("kakao-log-ctrl-7", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "010-0000-0000"));
        MedicationSchedule taken = scheduleRepository.save(
                new MedicationSchedule(parent, "혈압약", LocalTime.of(0, 0), Set.of(DayOfWeek.values())));
        scheduleRepository.save(
                new MedicationSchedule(parent, "영양제", LocalTime.of(23, 59), Set.of(DayOfWeek.values())));
        MedicationLog log = new MedicationLog(taken, java.time.LocalDate.now().atStartOfDay());
        log.markCompleted(LocalDateTime.now());
        logRepository.save(log);

        mockMvc.perform(get("/api/users/" + user.getId() + "/missed-logs-count")
                        .header("Authorization", "Bearer " + tokenService.issue(user.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.todayTotal").value(2))
                .andExpect(jsonPath("$.todayCompleted").value(1))
                .andExpect(jsonPath("$.todayFailed").value(0));
    }

    @Test
    void confirmForUnknownLog_returnsNotFoundPage() throws Exception {
        mockMvc.perform(get("/api/logs/999999/confirm").param("token", "any"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("존재하지 않는 알림")));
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
        Parent parent = parentRepository.save(new Parent(user, "엄마", "010-0000-0000"));
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY)));
        String otherUsersToken = tokenService.issue(user.getId() + 999);

        mockMvc.perform(get("/api/schedules/" + schedule.getId() + "/logs")
                        .header("Authorization", "Bearer " + otherUsersToken))
                .andExpect(status().isForbidden());
    }

    private MedicationLog savedLog(String kakaoId) {
        User user = userRepository.save(new User(kakaoId, "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", null));
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY)));
        return logRepository.save(new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0)));
    }

    @Test
    void openingConfirmLink_doesNotCompleteTheLog() throws Exception {
        MedicationLog log = savedLog("kakao-log-ctrl-8");

        mockMvc.perform(get("/api/logs/" + log.getId() + "/confirm").param("token", log.getConfirmToken()))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().string(containsString("약 먹었어요")))
                .andExpect(content().string(containsString("method=\"post\"")));

        assertThat(logRepository.findById(log.getId()).orElseThrow().getStatus()).isEqualTo(MedicationLogStatus.PENDING);
    }

    @Test
    void confirmPost_isAcceptedFromTheBackendsOwnOrigin() throws Exception {
        MedicationLog log = savedLog("kakao-log-ctrl-9");

        // 프록시 뒤에서는 확인 화면의 폼 전송도 다른 출처로 보인다
        mockMvc.perform(post("/api/logs/" + log.getId() + "/confirm").param("token", log.getConfirmToken())
                        .header("Origin", "https://backend.example.com"))
                .andExpect(status().isOk());

        assertThat(logRepository.findById(log.getId()).orElseThrow().getStatus()).isEqualTo(MedicationLogStatus.COMPLETED);
    }

    @Test
    void confirmPost_withWrongToken_isForbidden() throws Exception {
        MedicationLog log = savedLog("kakao-log-ctrl-10");

        mockMvc.perform(post("/api/logs/" + log.getId() + "/confirm").param("token", "wrong-token"))
                .andExpect(status().isForbidden());

        assertThat(logRepository.findById(log.getId()).orElseThrow().getStatus()).isEqualTo(MedicationLogStatus.PENDING);
    }

    @Test
    void listLogs_explainsLogsClosedWithoutEverBeingSent() throws Exception {
        MedicationLog log = savedLog("kakao-log-ctrl-11");
        log.markMissed();
        logRepository.save(log);

        mockMvc.perform(get("/api/schedules/" + log.getSchedule().getId() + "/logs")
                        .header("Authorization", "Bearer " + tokenService.issue(log.getSchedule().getParent().getUser().getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].sendFailureReason").value("제시간에 알림을 보내지 못했어요"));
    }

    @Test
    void confirmPost_completesEveryMedSentInTheSameMessage() throws Exception {
        User user = userRepository.save(new User("kakao-log-ctrl-12", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", null));
        LocalDateTime eight = LocalDateTime.of(2026, 8, 24, 8, 0);
        LocalDateTime sentAt = eight.plusSeconds(1);
        MedicationLog first = sentLog(parent, "혈압약", eight, sentAt);
        MedicationLog sameMessage = sentLog(parent, "<b>당뇨약", eight, sentAt);
        MedicationLog otherMessage = sentLog(parent, "영양제", eight, sentAt.plusSeconds(1));
        Parent father = parentRepository.save(new Parent(user, "아빠", null));
        MedicationLog otherParent = sentLog(father, "관절약", eight, sentAt);

        mockMvc.perform(get("/api/logs/" + first.getId() + "/confirm").param("token", first.getConfirmToken()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("혈압약, &lt;b&gt;당뇨약")));

        mockMvc.perform(post("/api/logs/" + first.getId() + "/confirm").param("token", first.getConfirmToken()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("혈압약, &lt;b&gt;당뇨약")))
                .andExpect(content().string(containsString("8월 24일 오전 8시")));

        assertThat(statusOf(first)).isEqualTo(MedicationLogStatus.COMPLETED);
        assertThat(statusOf(sameMessage)).isEqualTo(MedicationLogStatus.COMPLETED);
        assertThat(statusOf(otherMessage)).isEqualTo(MedicationLogStatus.PENDING);
        assertThat(statusOf(otherParent)).isEqualTo(MedicationLogStatus.PENDING);
    }

    private MedicationLog sentLog(Parent parent, String medName, LocalDateTime at, LocalDateTime sentAt) {
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(parent, medName, at.toLocalTime(), Set.of(DayOfWeek.MONDAY)));
        MedicationLog log = new MedicationLog(schedule, at);
        log.markNotificationSent(sentAt);
        return logRepository.save(log);
    }

    private MedicationLogStatus statusOf(MedicationLog log) {
        return logRepository.findById(log.getId()).orElseThrow().getStatus();
    }

    @Test
    void responseRates_onlyForTheUserThemselves() throws Exception {
        User user = userRepository.save(new User("kakao-log-ctrl-rate", "자녀A", null));

        mockMvc.perform(get("/api/users/" + user.getId() + "/response-rates")
                        .header("Authorization", "Bearer " + tokenService.issue(user.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/users/" + user.getId() + "/response-rates")
                        .header("Authorization", "Bearer " + tokenService.issue(user.getId() + 999)))
                .andExpect(status().isForbidden());
    }
}
