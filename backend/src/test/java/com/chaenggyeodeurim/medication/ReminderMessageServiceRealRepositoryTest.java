package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.parent.ParentRepository;
import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

/**
 * Exercises ReminderMessageService.sendReminder against REAL repositories with NO
 * @Transactional on the test — exactly the production path the scheduler takes.
 *
 * The logs come back from MedicationLogRepository.findByStatusAndNotifiedAtIsNull as
 * DETACHED entities (open-in-view is off and MedicationReminderScheduler.tick() runs no
 * transaction), so MedicationLog.schedule (LAZY) and MedicationSchedule.parent (LAZY) must
 * already be initialized by the query's @EntityGraph. Without it, sendReminder throws
 * LazyInitializationException on log.getSchedule().getParent().
 */
@SpringBootTest
class ReminderMessageServiceRealRepositoryTest {

    @Autowired
    private MedicationLogService medicationLogService;

    @Autowired
    private ReminderMessageService reminderMessageService;

    @Autowired
    private MedicationLogRepository logRepository;

    @Autowired
    private MedicationScheduleRepository scheduleRepository;

    @Autowired
    private ParentRepository parentRepository;

    @Autowired
    private UserRepository userRepository;

    @MockBean
    private com.chaenggyeodeurim.kakao.KakaoMessageClient kakaoMessageClient;

    @Test
    void sendReminder_worksOnDetachedLogFromFindPendingUnnotified() {
        LocalDateTime scheduledAt = LocalDateTime.of(2026, 8, 24, 8, 0);

        User user = userRepository.save(new User("kakao-reminder-real", "자녀A", "reminder@example.com"));
        Parent parent = new Parent(user, "엄마", "kakao-test-reminder", "010-4444-5555");
        parent.updateKakaoTokens("acc-real-1", "ref-real-1", LocalDateTime.now().plusYears(1));
        parent = parentRepository.save(parent);
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY)));
        MedicationLog saved = logRepository.save(new MedicationLog(schedule, scheduledAt));

        // Same call the scheduler makes — entities are detached the moment this returns.
        List<MedicationLog> pending = medicationLogService.findPendingUnnotified();
        MedicationLog log = pending.stream()
                .filter(candidate -> candidate.getId().equals(saved.getId()))
                .findFirst()
                .orElseThrow();

        reminderMessageService.sendReminder(List.of(log));

        // Reaching the client at all proves getSchedule()/getParent()/getMedName() resolved.
        verify(kakaoMessageClient).sendReminder(eq("acc-real-1"), eq(ReminderText.compose("자녀A", List.of("혈압약"))), anyString());

        MedicationLog reloaded = logRepository.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.getNotifiedAt()).isNotNull();
        assertThat(reloaded.getSendFailureReason()).isNull();
    }
}
