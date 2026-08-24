package com.chaenggyeodeurim.medication;

import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;

@Service
public class MedicationLogService {

    private final MedicationLogRepository logRepository;
    private final MedicationScheduleRepository scheduleRepository;

    public MedicationLogService(MedicationLogRepository logRepository, MedicationScheduleRepository scheduleRepository) {
        this.logRepository = logRepository;
        this.scheduleRepository = scheduleRepository;
    }

    public List<MedicationLog> listLogs(Long scheduleId) {
        return logRepository.findByScheduleId(scheduleId);
    }

    public void markCompleted(Long logId) {
        MedicationLog log = logRepository.findById(logId)
                .orElseThrow(() -> new NoSuchElementException("Log not found: " + logId));
        log.markCompleted(LocalDateTime.now());
        logRepository.save(log);
    }

    public int generatePendingLogsForDueSchedules(LocalDateTime now) {
        LocalDateTime scheduledAt = now.withSecond(0).withNano(0);
        int created = 0;
        for (MedicationSchedule schedule : scheduleRepository.findByActiveTrue()) {
            boolean isDueNow = schedule.getDaysOfWeek().contains(now.getDayOfWeek())
                    && schedule.getReminderTime().equals(scheduledAt.toLocalTime());
            if (!isDueNow) {
                continue;
            }
            boolean alreadyExists = logRepository
                    .findByScheduleIdAndScheduledAt(schedule.getId(), scheduledAt)
                    .isPresent();
            if (!alreadyExists) {
                logRepository.save(new MedicationLog(schedule, scheduledAt));
                created++;
            }
        }
        return created;
    }

    public int markMissedLogs(LocalDateTime now, Duration timeout) {
        LocalDateTime cutoff = now.minus(timeout);
        List<MedicationLog> overdue = logRepository.findByStatusAndScheduledAtBefore(MedicationLogStatus.PENDING, cutoff);
        overdue.forEach(MedicationLog::markMissed);
        logRepository.saveAll(overdue);
        return overdue.size();
    }
}
