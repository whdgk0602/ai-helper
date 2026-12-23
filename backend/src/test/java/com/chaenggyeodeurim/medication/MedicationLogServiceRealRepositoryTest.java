package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.parent.ParentRepository;
import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Exercises MedicationLogService.generatePendingLogsForDueSchedules against REAL
 * repositories (no mocks) and with NO @Transactional on the test — this is exactly
 * the production code path where the scheduler previously threw
 * LazyInitializationException because MedicationSchedule.daysOfWeek was LAZY and
 * open-in-view is disabled.
 */
@SpringBootTest
class MedicationLogServiceRealRepositoryTest {

    @Autowired
    private MedicationLogService medicationLogService;

    @Autowired
    private MedicationScheduleRepository scheduleRepository;

    @Autowired
    private MedicationLogRepository logRepository;

    @Autowired
    private ParentRepository parentRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void generatePendingLogsForDueSchedules_worksAgainstRealRepositoriesOutsideTransaction() {
        LocalDateTime now = LocalDateTime.of(2026, 8, 24, 8, 0);

        User user = userRepository.save(new User("kakao-real-repo-test", "자녀A", "real@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "010-2222-3333"));
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(parent, "혈압약", now.toLocalTime(), Set.of(now.getDayOfWeek())));

        int created = medicationLogService.generatePendingLogsForDueSchedules(now);

        assertThat(created).isEqualTo(1);
        List<MedicationLog> logs = logRepository.findByScheduleId(schedule.getId());
        assertThat(logs).hasSize(1);
    }

    @Test
    void missedSummary_worksOutsideTransactionAndSeparatesParents() {
        LocalDateTime now = LocalDateTime.of(2026, 8, 24, 10, 0);
        User user = userRepository.save(new User("kakao-real-summary", "자녀A", null));
        Parent mother = parentRepository.save(new Parent(user, "엄마", null));
        Parent father = parentRepository.save(new Parent(user, "아빠", null));
        MedicationSchedule morning = scheduleRepository.save(
                new MedicationSchedule(mother, "혈압약", now.toLocalTime().minusHours(2), Set.of(now.getDayOfWeek())));
        scheduleRepository.save(
                new MedicationSchedule(father, "당뇨약", now.toLocalTime().plusHours(2), Set.of(now.getDayOfWeek())));
        MedicationLog missed = new MedicationLog(morning, now.minusHours(2));
        missed.markNotificationSent(now.minusHours(2));
        missed.markMissed();
        logRepository.save(missed);

        MissedLogsCountResponse summary = medicationLogService.missedSummary(user.getId(), now);

        assertThat(summary.parents()).containsExactlyInAnyOrder(
                new ParentTodayResponse(mother.getId(), 1, 0, 1, 0),
                new ParentTodayResponse(father.getId(), 1, 0, 0, 0));
    }

    @Test
    void responseRates_countsMessagesThatReachedTheParentAndAreSettled() {
        LocalDateTime now = LocalDateTime.of(2026, 8, 24, 10, 0);
        User user = userRepository.save(new User("kakao-real-rate", "자녀A", null));
        Parent mother = parentRepository.save(new Parent(user, "엄마", null));
        parentRepository.save(new Parent(user, "아빠", null)); // 보낸 적 없음: 결과에 없다
        MedicationSchedule pressure = scheduleRepository.save(
                new MedicationSchedule(mother, "혈압약", now.toLocalTime(), Set.of(now.getDayOfWeek())));
        MedicationSchedule diabetes = scheduleRepository.save(
                new MedicationSchedule(mother, "당뇨약", now.toLocalTime(), Set.of(now.getDayOfWeek())));

        // 한 메시지로 보낸 약 2개에 답함: 1번 중 1번
        LocalDateTime first = now.minusDays(1);
        logRepository.saveAll(List.of(sent(pressure, first, true), sent(diabetes, first, true)));
        // 답하지 않음
        MedicationLog missed = sent(pressure, now.minusDays(2), false);
        missed.markMissed();
        // 발송 실패, 답을 기다리는 중, 30일보다 오래된 기록은 세지 않는다
        MedicationLog failed = new MedicationLog(pressure, now.minusDays(3));
        failed.markNotificationFailed(now.minusDays(3), "카카오 연결 끊김");
        failed.markMissed();
        logRepository.saveAll(List.of(missed, failed,
                sent(pressure, now, false), sent(pressure, now.minusDays(30), true)));

        assertThat(medicationLogService.responseRates(user.getId(), now))
                .containsExactly(new ResponseRateResponse(mother.getId(), 2, 1));
    }

    private static MedicationLog sent(MedicationSchedule schedule, LocalDateTime at, boolean answered) {
        MedicationLog log = new MedicationLog(schedule, at);
        log.markNotificationSent(at);
        if (answered) {
            log.markCompleted(at.plusMinutes(5));
        }
        return log;
    }
}
