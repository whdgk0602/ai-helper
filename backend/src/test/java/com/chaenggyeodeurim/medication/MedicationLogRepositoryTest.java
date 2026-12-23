package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.parent.ParentRepository;
import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class MedicationLogRepositoryTest {

    @Autowired
    private MedicationLogRepository logRepository;

    @Autowired
    private MedicationScheduleRepository scheduleRepository;

    @Autowired
    private ParentRepository parentRepository;

    @Autowired
    private UserRepository userRepository;

    private MedicationSchedule createSchedule() {
        User user = userRepository.save(new User("kakao-log-test", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-1", "010-0000-0000"));
        return scheduleRepository.save(new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY)));
    }

    @Test
    void findByScheduleId_returnsLogsForThatSchedule() {
        MedicationSchedule schedule = createSchedule();
        logRepository.save(new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0)));

        List<MedicationLog> result = logRepository.findByScheduleId(schedule.getId());

        assertThat(result).hasSize(1);
    }

    @Test
    void findByScheduleIdAndScheduledAt_findsExactMatch() {
        MedicationSchedule schedule = createSchedule();
        LocalDateTime scheduledAt = LocalDateTime.of(2026, 8, 24, 8, 0);
        logRepository.save(new MedicationLog(schedule, scheduledAt));

        Optional<MedicationLog> found = logRepository.findByScheduleIdAndScheduledAt(schedule.getId(), scheduledAt);

        assertThat(found).isPresent();
    }

    @Test
    void findByStatusAndScheduledAtBefore_returnsOnlyOverduePending() {
        MedicationSchedule schedule = createSchedule();
        MedicationLog overduePending = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        MedicationLog recentPending = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 23, 0));
        logRepository.save(overduePending);
        logRepository.save(recentPending);

        List<MedicationLog> result = logRepository.findByStatusAndScheduledAtBefore(
                MedicationLogStatus.PENDING, LocalDateTime.of(2026, 8, 24, 12, 0));

        assertThat(result).containsExactly(overduePending);
    }

    @Test
    void findByStatusAndNotifiedAtIsNull_returnsOnlyUnnotifiedPending() {
        MedicationSchedule schedule = createSchedule();
        MedicationLog unnotified = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        MedicationLog notified = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 9, 0));
        notified.markNotificationSent(LocalDateTime.of(2026, 8, 24, 9, 1));
        logRepository.save(unnotified);
        logRepository.save(notified);

        List<MedicationLog> result = logRepository.findByStatusAndNotifiedAtIsNullOrderById(MedicationLogStatus.PENDING);

        assertThat(result).containsExactly(unnotified);
    }

    @Test
    void findUnanswered_returnsOnlyMissedLogsForThatUser() {
        User owner = userRepository.save(new User("kakao-owner", "자녀A", "a@example.com"));
        Parent ownerParent = parentRepository.save(new Parent(owner, "엄마", "kakao-test-1", "010-0000-0000"));
        MedicationSchedule ownerSchedule = scheduleRepository.save(
                new MedicationSchedule(ownerParent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY)));

        MedicationLog missed = new MedicationLog(ownerSchedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        missed.markNotificationSent(LocalDateTime.of(2026, 8, 24, 8, 0));
        missed.markMissed();
        logRepository.save(missed);
        logRepository.save(new MedicationLog(ownerSchedule, LocalDateTime.of(2026, 8, 25, 8, 0)));

        User otherUser = userRepository.save(new User("kakao-other", "자녀B", "b@example.com"));
        Parent otherParent = parentRepository.save(new Parent(otherUser, "아빠", "kakao-test-2", "010-1111-1111"));
        MedicationSchedule otherSchedule = scheduleRepository.save(
                new MedicationSchedule(otherParent, "당뇨약", LocalTime.of(9, 0), Set.of(DayOfWeek.MONDAY)));
        MedicationLog otherMissed = new MedicationLog(otherSchedule, LocalDateTime.of(2026, 8, 24, 9, 0));
        otherMissed.markNotificationSent(LocalDateTime.of(2026, 8, 24, 9, 0));
        otherMissed.markMissed();
        logRepository.save(otherMissed);

        assertThat(logRepository.findUnanswered(owner.getId(), LocalDateTime.of(2026, 8, 1, 0, 0)))
                .containsExactly(missed);
    }

    @Test
    void findUnanswered_ignoresOldAndUndeliveredLogsAndReturnsLatestFirst() {
        User owner = userRepository.save(new User("kakao-owner-2", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(owner, "엄마", "kakao-test-3", "010-0000-0000"));
        MedicationSchedule morning = scheduleRepository.save(
                new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY)));
        MedicationSchedule evening = scheduleRepository.save(
                new MedicationSchedule(parent, "당뇨약", LocalTime.of(19, 0), Set.of(DayOfWeek.MONDAY)));

        MedicationLog tooOld = new MedicationLog(evening, LocalDateTime.of(2026, 12, 15, 19, 0));
        tooOld.markNotificationSent(tooOld.getScheduledAt());
        tooOld.markMissed();
        logRepository.save(tooOld);
        MedicationLog earlier = new MedicationLog(evening, LocalDateTime.of(2026, 12, 18, 19, 0));
        earlier.markNotificationSent(earlier.getScheduledAt());
        earlier.markMissed();
        logRepository.save(earlier);
        MedicationLog latest = new MedicationLog(morning, LocalDateTime.of(2026, 12, 21, 8, 0));
        latest.markNotificationSent(latest.getScheduledAt());
        latest.markMissed();
        MedicationLog neverSent = new MedicationLog(evening, LocalDateTime.of(2026, 12, 21, 19, 0));
        neverSent.markMissed();
        logRepository.save(neverSent);
        MedicationLog sendFailed = new MedicationLog(evening, LocalDateTime.of(2026, 12, 20, 19, 0));
        sendFailed.markNotificationFailed(sendFailed.getScheduledAt(), "발송 실패");
        sendFailed.markMissed();
        logRepository.save(sendFailed);
        logRepository.save(latest);

        LocalDateTime since = LocalDateTime.of(2026, 12, 16, 0, 0);

        assertThat(logRepository.findUnanswered(owner.getId(), since)).containsExactly(latest, earlier);
    }

    @Test
    void summaryQueries_leaveOutEndedSchedules() {
        MedicationSchedule schedule = createSchedule();
        MedicationLog missed = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        missed.markNotificationSent(missed.getScheduledAt());
        missed.markMissed();
        logRepository.save(missed);
        schedule.end(LocalDateTime.of(2026, 8, 24, 12, 0));
        scheduleRepository.saveAndFlush(schedule);

        Long userId = schedule.getParent().getUser().getId();
        LocalDateTime since = LocalDateTime.of(2026, 8, 24, 0, 0);
        assertThat(logRepository.findUnanswered(userId, since)).isEmpty();
        assertThat(logRepository.findBySchedule_Parent_User_IdAndSchedule_EndedAtIsNullAndScheduledAtGreaterThanEqual(
                userId, since)).isEmpty();
        assertThat(logRepository.findByScheduleId(schedule.getId())).hasSize(1);
    }
}
