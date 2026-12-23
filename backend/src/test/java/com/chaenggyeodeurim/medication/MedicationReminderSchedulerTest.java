package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.user.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MedicationReminderSchedulerTest {

    @Mock
    private MedicationLogService logService;

    @Mock
    private ReminderMessageService reminderMessageService;

    @InjectMocks
    private MedicationReminderScheduler scheduler;

    @Test
    void tick_generatesPendingLogsAndMarksMissedWithOneHourTimeout() {
        when(logService.findPendingUnnotified()).thenReturn(List.of());

        scheduler.tick();

        verify(logService).generatePendingLogsForDueSchedules(any(LocalDateTime.class));
        verify(logService).markMissedLogs(any(LocalDateTime.class), eq(Duration.ofHours(1)));
    }

    @Test
    void tick_sendsReminderForEveryUnnotifiedPendingLog() {
        Parent parent = new Parent(new User("kakao-1", "자녀A", "a@example.com"), "엄마", "kakao-test-1", "010-0000-0000");
        MedicationSchedule schedule = new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY));
        MedicationLog log = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        when(logService.findPendingUnnotified()).thenReturn(List.of(log));

        scheduler.tick();

        verify(reminderMessageService).sendReminder(List.of(log));
    }

    @Test
    void tick_continuesSendingRemindersEvenIfOneFails() {
        Parent parent = new Parent(new User("kakao-1", "자녀A", "a@example.com"), "엄마", "kakao-test-1", "010-0000-0000");
        MedicationSchedule schedule = new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY));
        MedicationLog log1 = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        MedicationLog log2 = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 25, 8, 0));
        when(logService.findPendingUnnotified()).thenReturn(List.of(log1, log2));
        doThrow(new RuntimeException("boom")).when(reminderMessageService).sendReminder(List.of(log1));

        scheduler.tick();

        verify(reminderMessageService).sendReminder(List.of(log1));
        verify(reminderMessageService).sendReminder(List.of(log2));
    }

    @Test
    void tick_groupsMedsOfTheSameParentAndTimeOnly() {
        Parent mother = org.mockito.Mockito.mock(Parent.class);
        when(mother.getId()).thenReturn(1L);
        Parent father = org.mockito.Mockito.mock(Parent.class);
        when(father.getId()).thenReturn(2L);
        LocalDateTime eight = LocalDateTime.of(2026, 8, 24, 8, 0);
        MedicationLog pressure = logFor(mother, "혈압약", eight);
        MedicationLog fathers = logFor(father, "혈압약", eight);
        MedicationLog diabetes = logFor(mother, "당뇨약", eight);
        MedicationLog later = logFor(mother, "영양제", eight.plusHours(1));
        when(logService.findPendingUnnotified()).thenReturn(List.of(pressure, fathers, diabetes, later));

        scheduler.tick();

        verify(reminderMessageService).sendReminder(List.of(pressure, diabetes));
        verify(reminderMessageService).sendReminder(List.of(fathers));
        verify(reminderMessageService).sendReminder(List.of(later));
    }

    private MedicationLog logFor(Parent parent, String medName, LocalDateTime at) {
        return new MedicationLog(new MedicationSchedule(parent, medName, at.toLocalTime(), Set.of(DayOfWeek.MONDAY)), at);
    }
}
