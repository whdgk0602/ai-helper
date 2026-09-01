package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.user.User;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class MedicationLogTest {

    private MedicationSchedule createSchedule() {
        User user = new User("kakao-1", "자녀A", "a@example.com");
        Parent parent = new Parent(user, "엄마", "kakao-test-1", "010-0000-0000");
        return new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY));
    }

    @Test
    void markCompleted_fromPending_setsCompletedAndRespondedAt() {
        MedicationSchedule schedule = createSchedule();
        MedicationLog log = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        LocalDateTime respondedAt = LocalDateTime.of(2026, 8, 24, 8, 15);

        log.markCompleted(respondedAt);

        assertThat(log.getStatus()).isEqualTo(MedicationLogStatus.COMPLETED);
        assertThat(log.getRespondedAt()).isEqualTo(respondedAt);
    }

    @Test
    void markCompleted_isIdempotent_secondCallDoesNotChangeRespondedAt() {
        MedicationSchedule schedule = createSchedule();
        MedicationLog log = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        LocalDateTime respondedAt1 = LocalDateTime.of(2026, 8, 24, 8, 15);
        LocalDateTime respondedAt2 = LocalDateTime.of(2026, 8, 24, 8, 30);

        log.markCompleted(respondedAt1);
        log.markCompleted(respondedAt2);

        assertThat(log.getStatus()).isEqualTo(MedicationLogStatus.COMPLETED);
        assertThat(log.getRespondedAt()).isEqualTo(respondedAt1);
    }

    @Test
    void markCompleted_fromMissed_stillTransitionsToCompleted() {
        MedicationSchedule schedule = createSchedule();
        MedicationLog log = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        LocalDateTime respondedAt = LocalDateTime.of(2026, 8, 24, 9, 30);

        log.markMissed();
        log.markCompleted(respondedAt);

        assertThat(log.getStatus()).isEqualTo(MedicationLogStatus.COMPLETED);
        assertThat(log.getRespondedAt()).isEqualTo(respondedAt);
    }

    @Test
    void markMissed_fromPending_setsMissed() {
        MedicationSchedule schedule = createSchedule();
        MedicationLog log = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));

        log.markMissed();

        assertThat(log.getStatus()).isEqualTo(MedicationLogStatus.MISSED);
    }

    @Test
    void markMissed_doesNotDowngradeCompleted() {
        MedicationSchedule schedule = createSchedule();
        MedicationLog log = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        LocalDateTime respondedAt = LocalDateTime.of(2026, 8, 24, 8, 15);

        log.markCompleted(respondedAt);
        log.markMissed();

        assertThat(log.getStatus()).isEqualTo(MedicationLogStatus.COMPLETED);
        assertThat(log.getRespondedAt()).isEqualTo(respondedAt);
    }

    @Test
    void constructor_generatesNonBlankUniqueConfirmToken() {
        MedicationSchedule schedule = createSchedule();
        MedicationLog log1 = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        MedicationLog log2 = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 25, 8, 0));

        assertThat(log1.getConfirmToken()).isNotBlank();
        assertThat(log1.getConfirmToken()).isNotEqualTo(log2.getConfirmToken());
    }

    @Test
    void markNotificationSent_setsNotifiedAtAndClearsFailureReason() {
        MedicationSchedule schedule = createSchedule();
        MedicationLog log = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        LocalDateTime notifiedAt = LocalDateTime.of(2026, 8, 24, 8, 1);

        log.markNotificationFailed(notifiedAt.minusMinutes(1), "이전 실패");
        log.markNotificationSent(notifiedAt);

        assertThat(log.getNotifiedAt()).isEqualTo(notifiedAt);
        assertThat(log.getSendFailureReason()).isNull();
    }

    @Test
    void markNotificationFailed_setsNotifiedAtAndFailureReason() {
        MedicationSchedule schedule = createSchedule();
        MedicationLog log = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        LocalDateTime notifiedAt = LocalDateTime.of(2026, 8, 24, 8, 1);

        log.markNotificationFailed(notifiedAt, "카카오 서버 오류");

        assertThat(log.getNotifiedAt()).isEqualTo(notifiedAt);
        assertThat(log.getSendFailureReason()).isEqualTo("카카오 서버 오류");
    }
}
