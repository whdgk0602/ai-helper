package com.chaenggyeodeurim.medication;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;

@Component
public class MedicationReminderScheduler {

    private static final Logger log = LoggerFactory.getLogger(MedicationReminderScheduler.class);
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
        for (MedicationLog pendingLog : logService.findPendingUnnotified()) {
            try {
                reminderMessageService.sendReminder(pendingLog);
            } catch (Exception e) {
                log.error("Failed to send reminder for log {}: {}", pendingLog.getId(), e.getMessage(), e);
            }
        }
    }
}
