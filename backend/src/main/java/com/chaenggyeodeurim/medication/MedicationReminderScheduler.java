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
    private final MissedAlertService missedAlertService;

    public MedicationReminderScheduler(MedicationLogService logService, ReminderMessageService reminderMessageService,
                                       MissedAlertService missedAlertService) {
        this.logService = logService;
        this.reminderMessageService = reminderMessageService;
        this.missedAlertService = missedAlertService;
    }

    @Scheduled(cron = "0 * * * * *")
    public void tick() {
        LocalDateTime now = LocalDateTime.now();
        logService.generatePendingLogsForDueSchedules(now);
        List<MedicationLog> closed = logService.markMissedLogs(now, MISSED_TIMEOUT);
        for (List<MedicationLog> sameMessage : groupByParentAndTime(logService.findPendingUnnotified())) {
            try {
                reminderMessageService.sendReminder(sameMessage);
            } catch (Exception e) {
                log.error("Failed to send reminder for logs {}: {}",
                        sameMessage.stream().map(MedicationLog::getId).toList(), e.getMessage(), e);
            }
        }
        alertChildren(closed);
    }

    /** 부모님이 실제로 받고도 답하지 않은 것만 알린다. 보내지 못한 알림은 미응답이 아니다. */
    private void alertChildren(List<MedicationLog> closed) {
        List<MedicationLog> unanswered = closed.stream()
                .filter(entry -> !entry.isUndelivered() && !entry.getSchedule().isEnded())
                .toList();
        for (List<MedicationLog> sameMessage : groupByParentAndTime(unanswered)) {
            try {
                missedAlertService.alert(sameMessage);
            } catch (Exception e) {
                log.error("Failed to alert child for logs {}: {}",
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
