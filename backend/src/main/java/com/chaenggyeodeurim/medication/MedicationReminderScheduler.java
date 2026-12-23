package com.chaenggyeodeurim.medication;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;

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
        for (List<MedicationLog> sameMessage : groupByParentAndTime(logService.findPendingUnnotified())) {
            try {
                reminderMessageService.sendReminder(sameMessage);
            } catch (Exception e) {
                log.error("Failed to send reminder for logs {}: {}",
                        sameMessage.stream().map(MedicationLog::getId).toList(), e.getMessage(), e);
            }
        }
    }

    private record MessageKey(Long parentId, LocalDateTime scheduledAt) {
    }

    private static Collection<List<MedicationLog>> groupByParentAndTime(List<MedicationLog> logs) {
        return logs.stream().collect(Collectors.groupingBy(
                pending -> new MessageKey(pending.getSchedule().getParent().getId(), pending.getScheduledAt()),
                LinkedHashMap::new, Collectors.toList())).values();
    }
}
