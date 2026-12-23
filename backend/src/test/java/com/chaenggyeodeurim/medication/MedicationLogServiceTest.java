package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.user.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MedicationLogServiceTest {

    @Mock
    private MedicationLogRepository logRepository;

    @Mock
    private MedicationScheduleRepository scheduleRepository;

    @InjectMocks
    private MedicationLogService logService;

    private MedicationSchedule schedule() {
        Parent parent = new Parent(new User("kakao-1", "자녀A", "a@example.com"), "엄마", "kakao-test-1", "010-0000-0000");
        return new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY));
    }

    @Test
    void listLogs_delegatesToRepository() {
        User user = mock(User.class);
        when(user.getId()).thenReturn(1L);
        Parent parent = new Parent(user, "엄마", "kakao-test-1", "010-0000-0000");
        MedicationSchedule schedule = new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY));
        MedicationLog log = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        when(scheduleRepository.findById(1L)).thenReturn(Optional.of(schedule));
        when(logRepository.findByScheduleId(1L)).thenReturn(List.of(log));

        List<MedicationLog> result = logService.listLogs(1L, 1L);

        assertThat(result).containsExactly(log);
    }

    @Test
    void markCompleted_withCorrectToken_setsStatusAndSaves() {
        MedicationLog log = new MedicationLog(schedule(), LocalDateTime.of(2026, 8, 24, 8, 0));
        when(logRepository.findById(1L)).thenReturn(Optional.of(log));

        logService.markCompleted(1L, log.getConfirmToken());

        ArgumentCaptor<MedicationLog> captor = ArgumentCaptor.forClass(MedicationLog.class);
        verify(logRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(MedicationLogStatus.COMPLETED);
    }

    @Test
    void markCompleted_withWrongToken_throwsAndDoesNotSave() {
        MedicationLog log = new MedicationLog(schedule(), LocalDateTime.of(2026, 8, 24, 8, 0));
        when(logRepository.findById(1L)).thenReturn(Optional.of(log));

        assertThatThrownBy(() -> logService.markCompleted(1L, "wrong-token"))
                .isInstanceOf(InvalidConfirmTokenException.class);

        verify(logRepository, never()).save(any(MedicationLog.class));
    }

    private MedicationSchedule scheduleDueAt(LocalDateTime now) {
        Parent parent = new Parent(new User("kakao-1", "자녀A", "a@example.com"), "엄마", "kakao-test-1", "010-0000-0000");
        return new MedicationSchedule(parent, "혈압약", now.toLocalTime(), Set.of(now.getDayOfWeek()));
    }

    @Test
    void generatePendingLogsForDueSchedules_createsLogForDueScheduleWithNoExistingLog() {
        LocalDateTime now = LocalDateTime.of(2026, 8, 24, 8, 0);
        LocalDateTime scheduledAt = now.withSecond(0).withNano(0);
        MedicationSchedule dueSchedule = scheduleDueAt(now);
        when(scheduleRepository.findByActiveTrue()).thenReturn(List.of(dueSchedule));
        when(logRepository.findByScheduleIdAndScheduledAt(dueSchedule.getId(), scheduledAt)).thenReturn(Optional.empty());
        when(logRepository.save(any(MedicationLog.class))).thenAnswer(invocation -> invocation.getArgument(0));

        int created = logService.generatePendingLogsForDueSchedules(now);

        assertThat(created).isEqualTo(1);
        verify(logRepository).save(any(MedicationLog.class));
    }

    @Test
    void generatePendingLogsForDueSchedules_skipsScheduleNotDueToday() {
        LocalDateTime now = LocalDateTime.of(2026, 8, 24, 8, 0);
        DayOfWeek otherDay = now.getDayOfWeek().plus(1);
        Parent parent = new Parent(new User("kakao-2", "자녀B", "b@example.com"), "아빠", "kakao-test-2", "010-0000-0000");
        MedicationSchedule notDueSchedule = new MedicationSchedule(parent, "약", now.toLocalTime(), Set.of(otherDay));
        when(scheduleRepository.findByActiveTrue()).thenReturn(List.of(notDueSchedule));

        int created = logService.generatePendingLogsForDueSchedules(now);

        assertThat(created).isEqualTo(0);
        verify(logRepository, never()).save(any(MedicationLog.class));
    }

    @Test
    void generatePendingLogsForDueSchedules_skipsScheduleWithExistingLog() {
        LocalDateTime now = LocalDateTime.of(2026, 8, 24, 8, 0);
        LocalDateTime scheduledAt = now.withSecond(0).withNano(0);
        MedicationSchedule dueSchedule = scheduleDueAt(now);
        MedicationLog existing = new MedicationLog(dueSchedule, scheduledAt);
        when(scheduleRepository.findByActiveTrue()).thenReturn(List.of(dueSchedule));
        when(logRepository.findByScheduleIdAndScheduledAt(dueSchedule.getId(), scheduledAt)).thenReturn(Optional.of(existing));

        int created = logService.generatePendingLogsForDueSchedules(now);

        assertThat(created).isEqualTo(0);
        verify(logRepository, never()).save(any(MedicationLog.class));
    }

    @Test
    void generatePendingLogsForDueSchedules_catchesUpAfterMissedTick() {
        LocalDateTime now = LocalDateTime.of(2026, 8, 24, 8, 5);
        LocalDateTime scheduledAtToday = LocalDateTime.of(2026, 8, 24, 8, 0);
        Parent parent = new Parent(new User("kakao-1", "자녀A", "a@example.com"), "엄마", "kakao-test-1", "010-0000-0000");
        MedicationSchedule dueSchedule = new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(now.getDayOfWeek()));
        when(scheduleRepository.findByActiveTrue()).thenReturn(List.of(dueSchedule));
        when(logRepository.findByScheduleIdAndScheduledAt(dueSchedule.getId(), scheduledAtToday)).thenReturn(Optional.empty());
        when(logRepository.save(any(MedicationLog.class))).thenAnswer(invocation -> invocation.getArgument(0));

        int created = logService.generatePendingLogsForDueSchedules(now);

        assertThat(created).isEqualTo(1);
        ArgumentCaptor<MedicationLog> captor = ArgumentCaptor.forClass(MedicationLog.class);
        verify(logRepository).save(captor.capture());
        assertThat(captor.getValue().getScheduledAt()).isEqualTo(scheduledAtToday);
    }

    @Test
    void generatePendingLogsForDueSchedules_doesNotCreateForFutureReminderTimeToday() {
        LocalDateTime now = LocalDateTime.of(2026, 8, 24, 7, 55);
        Parent parent = new Parent(new User("kakao-1", "자녀A", "a@example.com"), "엄마", "kakao-test-1", "010-0000-0000");
        MedicationSchedule dueSchedule = new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(now.getDayOfWeek()));
        when(scheduleRepository.findByActiveTrue()).thenReturn(List.of(dueSchedule));

        int created = logService.generatePendingLogsForDueSchedules(now);

        assertThat(created).isEqualTo(0);
        verify(logRepository, never()).save(any(MedicationLog.class));
    }

    @Test
    void markMissedLogs_marksOverduePendingLogsAndReturnsThem() {
        LocalDateTime now = LocalDateTime.of(2026, 8, 24, 12, 0);
        Duration timeout = Duration.ofHours(1);
        MedicationLog overdue = new MedicationLog(schedule(), LocalDateTime.of(2026, 8, 24, 8, 0));
        when(logRepository.findByStatusAndScheduledAtBefore(MedicationLogStatus.PENDING, now.minus(timeout)))
                .thenReturn(List.of(overdue));

        assertThat(logService.markMissedLogs(now, timeout)).containsExactly(overdue);
        assertThat(overdue.getStatus()).isEqualTo(MedicationLogStatus.MISSED);
        verify(logRepository).saveAll(List.of(overdue));
    }

    @Test
    void findPendingUnnotified_delegatesToRepository() {
        MedicationLog log = new MedicationLog(schedule(), LocalDateTime.of(2026, 8, 24, 8, 0));
        when(logRepository.findByStatusAndNotifiedAtIsNullOrderById(MedicationLogStatus.PENDING)).thenReturn(List.of(log));

        List<MedicationLog> result = logService.findPendingUnnotified();

        assertThat(result).containsExactly(log);
    }

    @Test
    void missedSummary_countsLastSevenCalendarDaysAndPointsAtLatestMissedSchedule() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 22, 9, 30);
        LocalDateTime since = LocalDateTime.of(2026, 12, 16, 0, 0);
        MedicationSchedule latestSchedule = mock(MedicationSchedule.class);
        when(latestSchedule.getId()).thenReturn(42L);
        MedicationLog latest = new MedicationLog(latestSchedule, LocalDateTime.of(2026, 12, 21, 8, 0));
        MedicationLog earlier = new MedicationLog(mock(MedicationSchedule.class), LocalDateTime.of(2026, 12, 20, 8, 0));
        when(logRepository.findUnanswered(1L, since)).thenReturn(List.of(latest, earlier));

        MissedLogsCountResponse summary = logService.missedSummary(1L, now);

        assertThat(summary.count()).isEqualTo(2L);
        assertThat(summary.latestScheduleId()).isEqualTo(42L);
    }

    @Test
    void missedSummary_withNoMissedLogs_hasNoLatestSchedule() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 22, 9, 30);
        LocalDateTime since = LocalDateTime.of(2026, 12, 16, 0, 0);
        when(logRepository.findUnanswered(1L, since)).thenReturn(List.of());

        MissedLogsCountResponse summary = logService.missedSummary(1L, now);

        assertThat(summary.count()).isZero();
        assertThat(summary.latestScheduleId()).isNull();
    }

    @Test
    void missedSummary_countsTodaysDosesIncludingSchedulesNotYetDue() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 22, 9, 30); // 화요일
        MedicationSchedule morning = scheduleWithId(1L);
        MedicationSchedule cold = scheduleWithId(2L);
        MedicationSchedule evening = scheduleWithId(3L);
        when(evening.isDueOn(now.toLocalDate())).thenReturn(true);
        when(morning.isDueOn(now.toLocalDate())).thenReturn(true);
        MedicationSchedule otherDay = mock(MedicationSchedule.class);
        when(otherDay.isDueOn(now.toLocalDate())).thenReturn(false);
        Parent mother = mock(Parent.class);
        when(mother.getId()).thenReturn(10L);
        Parent father = mock(Parent.class);
        when(father.getId()).thenReturn(11L);
        when(morning.getParent()).thenReturn(mother);
        when(evening.getParent()).thenReturn(mother);
        when(cold.getParent()).thenReturn(father);

        MedicationLog taken = new MedicationLog(morning, LocalDateTime.of(2026, 12, 22, 8, 0));
        taken.markCompleted(LocalDateTime.of(2026, 12, 22, 8, 5));
        // 오늘 발송에 실패한 뒤 꺼진 스케줄: 기록은 남아 있으므로 그대로 센다
        MedicationLog failed = new MedicationLog(cold, LocalDateTime.of(2026, 12, 22, 9, 0));
        failed.markNotificationFailed(LocalDateTime.of(2026, 12, 22, 9, 0), "카카오 연결 끊김");
        failed.markMissed(); // 1시간이 지나 마감돼도 발송 실패로 센다
        when(logRepository.findBySchedule_Parent_User_IdAndSchedule_EndedAtIsNullAndScheduledAtGreaterThanEqual(
                1L, LocalDateTime.of(2026, 12, 22, 0, 0))).thenReturn(List.of(taken, failed));
        when(scheduleRepository.findByActiveTrueAndParent_User_Id(1L)).thenReturn(List.of(morning, evening, otherDay));

        MissedLogsCountResponse summary = logService.missedSummary(1L, now);

        assertThat(summary.todayTotal()).isEqualTo(3L);
        assertThat(summary.todayCompleted()).isEqualTo(1L);
        assertThat(summary.todayFailed()).isEqualTo(1L);
        assertThat(summary.parents()).containsExactlyInAnyOrder(
                new ParentTodayResponse(10L, 2, 1, 0, 0),
                new ParentTodayResponse(11L, 1, 0, 0, 1));
    }

    private MedicationSchedule scheduleWithId(Long id) {
        MedicationSchedule schedule = mock(MedicationSchedule.class);
        when(schedule.getId()).thenReturn(id);
        return schedule;
    }

    @Test
    void markMissedLogs_givesAFullHourAfterALateSend() {
        LocalDateTime now = LocalDateTime.of(2026, 8, 24, 9, 1);
        MedicationLog sentLate = new MedicationLog(schedule(), LocalDateTime.of(2026, 8, 24, 8, 0));
        sentLate.markNotificationSent(LocalDateTime.of(2026, 8, 24, 8, 50));
        when(logRepository.findByStatusAndScheduledAtBefore(MedicationLogStatus.PENDING, now.minusHours(1)))
                .thenReturn(List.of(sentLate));

        assertThat(logService.markMissedLogs(now, Duration.ofHours(1))).isEmpty();
        assertThat(sentLate.getStatus()).isEqualTo(MedicationLogStatus.PENDING);
    }

    @Test
    void generatePendingLogsForDueSchedules_skipsTimesBeforeTheScheduleWasTurnedOn() {
        LocalDateTime now = LocalDateTime.of(2026, 8, 24, 10, 0);
        MedicationSchedule registeredLate = schedule();
        registeredLate.startFrom(LocalDateTime.of(2026, 8, 24, 9, 59, 30));
        when(scheduleRepository.findByActiveTrue()).thenReturn(List.of(registeredLate));

        assertThat(logService.generatePendingLogsForDueSchedules(now)).isZero();
        verify(logRepository, never()).save(any(MedicationLog.class));
    }

    @Test
    void generatePendingLogsForDueSchedules_sendsWhenRegisteredWithinTheSameMinute() {
        MedicationSchedule justInTime = schedule();
        justInTime.startFrom(LocalDateTime.of(2026, 8, 24, 8, 0, 30));
        when(scheduleRepository.findByActiveTrue()).thenReturn(List.of(justInTime));

        assertThat(logService.generatePendingLogsForDueSchedules(LocalDateTime.of(2026, 8, 24, 8, 1))).isEqualTo(1);
    }

    @Test
    void missedSummary_doesNotCountTodaysTimeThatPassedBeforeRegistration() {
        LocalDateTime now = LocalDateTime.of(2026, 8, 24, 10, 0);
        MedicationSchedule registeredLate = schedule();
        registeredLate.startFrom(now);
        when(scheduleRepository.findByActiveTrueAndParent_User_Id(1L)).thenReturn(List.of(registeredLate));

        assertThat(logService.missedSummary(1L, now).todayTotal()).isZero();
    }
}
