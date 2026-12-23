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
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-real", "010-2222-3333"));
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
        Parent mother = parentRepository.save(new Parent(user, "엄마", null, null));
        Parent father = parentRepository.save(new Parent(user, "아빠", null, null));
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
}
