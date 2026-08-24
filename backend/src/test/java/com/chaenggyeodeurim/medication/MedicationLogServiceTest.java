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
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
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
        MedicationLog log = new MedicationLog(schedule(), LocalDateTime.of(2026, 8, 24, 8, 0));
        when(logRepository.findByScheduleId(1L)).thenReturn(List.of(log));

        List<MedicationLog> result = logService.listLogs(1L);

        assertThat(result).containsExactly(log);
    }

    @Test
    void markCompleted_setsStatusAndSaves() {
        MedicationLog log = new MedicationLog(schedule(), LocalDateTime.of(2026, 8, 24, 8, 0));
        when(logRepository.findById(1L)).thenReturn(Optional.of(log));

        logService.markCompleted(1L);

        ArgumentCaptor<MedicationLog> captor = ArgumentCaptor.forClass(MedicationLog.class);
        verify(logRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(MedicationLogStatus.COMPLETED);
    }
}
