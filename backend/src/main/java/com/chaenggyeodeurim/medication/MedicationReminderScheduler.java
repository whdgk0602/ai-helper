package com.chaenggyeodeurim.medication;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;

@Component
public class MedicationReminderScheduler {

    private static final Duration MISSED_TIMEOUT = Duration.ofHours(1);

    private final MedicationLogService logService;
    private final ReminderMessageService reminderMessageService;

    public MedicationReminderScheduler(MedicationLogService logService, ReminderMessageService reminderMessageService) {
        this.logService = logService;
        this.reminderMessageService = reminderMessageService;
    }

    @Scheduled(cron = "0 * * * * *")
    public void tick() {
        LocalDateTime now = LocalDateTime.now();
        logService.generatePendingLogsForDueSchedules(now);
        logService.markMissedLogs(now, MISSED_TIMEOUT);
        logService.findPendingUnnotified().forEach(reminderMessageService::sendReminder);
    }
}
