package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.parent.ParentRepository;
import com.chaenggyeodeurim.user.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MedicationScheduleServiceTest {

    @Mock
    private MedicationScheduleRepository scheduleRepository;

    @Mock
    private ParentRepository parentRepository;

    @Mock
    private MedicationLogRepository logRepository;

    @InjectMocks
    private MedicationScheduleService scheduleService;

    @Test
    void createSchedule_savesScheduleLinkedToParent() {
        User user = mock(User.class);
        when(user.getId()).thenReturn(1L);
        Parent parent = new Parent(user, "엄마", "kakao-test-1", "010-0000-0000");
        when(parentRepository.findById(1L)).thenReturn(Optional.of(parent));
        when(scheduleRepository.save(any(MedicationSchedule.class))).thenAnswer(invocation -> invocation.getArgument(0));

        MedicationSchedule result = scheduleService.createSchedule(1L, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY), 1L);

        assertThat(result.getMedName()).isEqualTo("혈압약");
        assertThat(result.getParent()).isSameAs(parent);
    }

    @Test
    void listSchedules_delegatesToRepository() {
        User user = mock(User.class);
        when(user.getId()).thenReturn(1L);
        Parent parent = new Parent(user, "엄마", "kakao-test-1", "010-0000-0000");
        MedicationSchedule schedule = new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY));
        when(parentRepository.findById(1L)).thenReturn(Optional.of(parent));
        when(scheduleRepository.findByParentId(1L)).thenReturn(List.of(schedule));

        List<MedicationSchedule> result = scheduleService.listSchedules(1L, 1L);

        assertThat(result).containsExactly(schedule);
    }

    @Test
    void setActive_updatesAndSavesSchedule() {
        User user = mock(User.class);
        when(user.getId()).thenReturn(1L);
        Parent parent = new Parent(user, "엄마", "kakao-test-1", "010-0000-0000");
        MedicationSchedule schedule = new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY));
        when(scheduleRepository.findById(1L)).thenReturn(Optional.of(schedule));

        scheduleService.setActive(1L, false, 1L);

        assertThat(schedule.isActive()).isFalse();
        verify(scheduleRepository).save(schedule);
    }

    @Test
    void deleteSchedule_delegatesToRepository() {
        User user = mock(User.class);
        when(user.getId()).thenReturn(1L);
        Parent parent = new Parent(user, "엄마", "kakao-test-1", "010-0000-0000");
        MedicationSchedule schedule = new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY));
        when(scheduleRepository.findById(9L)).thenReturn(Optional.of(schedule));

        scheduleService.deleteSchedule(9L, 1L);

        InOrder inOrder = Mockito.inOrder(logRepository, scheduleRepository);
        inOrder.verify(logRepository).deleteByScheduleId(9L);
        inOrder.verify(scheduleRepository).deleteById(9L);
    }

    @Test
    void createSchedule_startsFromNow() {
        User user = mock(User.class);
        when(user.getId()).thenReturn(1L);
        when(parentRepository.findById(1L)).thenReturn(Optional.of(new Parent(user, "엄마", null, null)));
        when(scheduleRepository.save(any(MedicationSchedule.class))).thenAnswer(invocation -> invocation.getArgument(0));

        MedicationSchedule result = scheduleService.createSchedule(1L, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY), 1L);

        assertThat(result.getActiveFrom()).isNotNull();
    }

    @Test
    void setActive_restartsFromNowOnlyWhenTurnedBackOn() {
        User user = mock(User.class);
        when(user.getId()).thenReturn(1L);
        MedicationSchedule schedule = new MedicationSchedule(
                new Parent(user, "엄마", null, null), "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY));
        when(scheduleRepository.findById(1L)).thenReturn(Optional.of(schedule));

        scheduleService.setActive(1L, true, 1L);
        assertThat(schedule.getActiveFrom()).isNull();

        scheduleService.setActive(1L, false, 1L);
        scheduleService.setActive(1L, true, 1L);
        assertThat(schedule.getActiveFrom()).isNotNull();
    }

    private MedicationSchedule ownedSchedule() {
        User user = mock(User.class);
        when(user.getId()).thenReturn(1L);
        MedicationSchedule schedule = new MedicationSchedule(
                new Parent(user, "엄마", null, null), "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY));
        when(scheduleRepository.findById(1L)).thenReturn(Optional.of(schedule));
        return schedule;
    }

    private void todaysLogIs(MedicationLog log) {
        when(logRepository.findByScheduleIdAndScheduledAtGreaterThanEqual(1L, LocalDate.now().atStartOfDay()))
                .thenReturn(List.of(log));
    }

    @Test
    void updateSchedule_nameOnly_doesNotRestartReminders() {
        MedicationSchedule schedule = ownedSchedule();

        scheduleService.updateSchedule(1L, "아침 혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY), 1L);

        assertThat(schedule.getMedName()).isEqualTo("아침 혈압약");
        assertThat(schedule.getActiveFrom()).isNull();
    }

    @Test
    void updateSchedule_newTime_startsTomorrowWhenAlreadyTakenToday() {
        MedicationSchedule schedule = ownedSchedule();
        MedicationLog taken = new MedicationLog(schedule, LocalDate.now().atTime(8, 0));
        taken.markCompleted(LocalDate.now().atTime(8, 5));
        todaysLogIs(taken);

        scheduleService.updateSchedule(1L, "혈압약", LocalTime.of(20, 0), Set.of(DayOfWeek.MONDAY), 1L);

        assertThat(schedule.getActiveFrom()).isEqualTo(LocalDate.now().plusDays(1).atStartOfDay());
    }

    @Test
    void updateSchedule_newTime_startsTomorrowWhileWaitingForAnAnswer() {
        MedicationSchedule schedule = ownedSchedule();
        MedicationLog waiting = new MedicationLog(schedule, LocalDate.now().atTime(8, 0));
        waiting.markNotificationSent(LocalDate.now().atTime(8, 0));
        todaysLogIs(waiting);

        scheduleService.updateSchedule(1L, "혈압약", LocalTime.of(20, 0), Set.of(DayOfWeek.MONDAY), 1L);

        assertThat(schedule.getActiveFrom()).isEqualTo(LocalDate.now().plusDays(1).atStartOfDay());
    }

    @Test
    void updateSchedule_newTime_canStillBeSentTodayWhenTheEarlierOneWasMissed() {
        MedicationSchedule schedule = ownedSchedule();
        MedicationLog missed = new MedicationLog(schedule, LocalDate.now().atTime(8, 0));
        missed.markNotificationSent(LocalDate.now().atTime(8, 0));
        missed.markMissed();
        todaysLogIs(missed);

        scheduleService.updateSchedule(1L, "혈압약", LocalTime.of(20, 0), Set.of(DayOfWeek.MONDAY), 1L);

        assertThat(schedule.getActiveFrom()).isBefore(LocalDate.now().plusDays(1).atStartOfDay());
    }
}
