package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.common.OwnershipGuard;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    @Transactional
    public List<MedicationLog> listLogs(Long scheduleId, Long authenticatedUserId) {
        MedicationSchedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new NoSuchElementException("Schedule not found: " + scheduleId));
        OwnershipGuard.requireOwner(schedule.getParent().getUser().getId(), authenticatedUserId);
        return logRepository.findByScheduleId(scheduleId);
    }

    public void markCompleted(Long logId, String confirmToken) {
        MedicationLog log = logRepository.findById(logId)
                .orElseThrow(() -> new NoSuchElementException("Log not found: " + logId));
        if (!log.getConfirmToken().equals(confirmToken)) {
            throw new InvalidConfirmTokenException("Confirm token mismatch for log: " + logId);
        }
        log.markCompleted(LocalDateTime.now());
        logRepository.save(log);
    }

    public List<MedicationLog> findPendingUnnotified() {
        return logRepository.findByStatusAndNotifiedAtIsNull(MedicationLogStatus.PENDING);
    }

    public int generatePendingLogsForDueSchedules(LocalDateTime now) {
        int created = 0;
        for (MedicationSchedule schedule : scheduleRepository.findByActiveTrue()) {
            if (!schedule.getDaysOfWeek().contains(now.getDayOfWeek())) {
                continue;
            }
            LocalDateTime scheduledAtToday = LocalDateTime.of(now.toLocalDate(), schedule.getReminderTime());
            if (scheduledAtToday.isAfter(now)) {
                continue;
            }
            boolean alreadyExists = logRepository
                    .findByScheduleIdAndScheduledAt(schedule.getId(), scheduledAtToday)
                    .isPresent();
            if (!alreadyExists) {
                logRepository.save(new MedicationLog(schedule, scheduledAtToday));
                created++;
            }
        }
        return created;
    }

    public long countMissedLogs(Long userId) {
        return logRepository.countByStatusAndSchedule_Parent_User_Id(MedicationLogStatus.MISSED, userId);
    }

    public int markMissedLogs(LocalDateTime now, Duration timeout) {
        LocalDateTime cutoff = now.minus(timeout);
        List<MedicationLog> overdue = logRepository.findByStatusAndScheduledAtBefore(MedicationLogStatus.PENDING, cutoff);
        overdue.forEach(MedicationLog::markMissed);
        logRepository.saveAll(overdue);
        return overdue.size();
    }
}
