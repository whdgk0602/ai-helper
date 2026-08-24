package com.chaenggyeodeurim.medication;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class MedicationReminderSchedulerTest {

    @Mock
    private MedicationLogService logService;

    @InjectMocks
    private MedicationReminderScheduler scheduler;

    @Test
    void tick_generatesPendingLogsAndMarksMissedWithOneHourTimeout() {
        scheduler.tick();

        verify(logService).generatePendingLogsForDueSchedules(any(LocalDateTime.class));
        verify(logService).markMissedLogs(any(LocalDateTime.class), eq(Duration.ofHours(1)));
    }
}
