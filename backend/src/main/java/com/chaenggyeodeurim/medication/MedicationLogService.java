package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.common.OwnershipGuard;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.stream.Collectors;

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

    /** 미응답 집계 기간: 오늘을 포함한 최근 7개 날짜 (이력 화면의 "최근 7일"과 같은 기준). */
    static final int MISSED_SUMMARY_DAYS = 7;

    public MissedLogsCountResponse missedSummary(Long userId, LocalDateTime now) {
        LocalDateTime since = now.toLocalDate().minusDays(MISSED_SUMMARY_DAYS - 1L).atStartOfDay();
        long count = logRepository.countByStatusAndSchedule_Parent_User_IdAndScheduledAtGreaterThanEqual(
                MedicationLogStatus.MISSED, userId, since);
        Long latestScheduleId = logRepository
                .findFirstByStatusAndSchedule_Parent_User_IdAndScheduledAtGreaterThanEqualOrderByScheduledAtDesc(
                        MedicationLogStatus.MISSED, userId, since)
                .map(log -> log.getSchedule().getId())
                .orElse(null);

        List<MedicationLog> todayLogs = logRepository.findBySchedule_Parent_User_IdAndScheduledAtGreaterThanEqual(
                userId, now.toLocalDate().atStartOfDay());
        Set<Long> loggedScheduleIds = todayLogs.stream()
                .map(log -> log.getSchedule().getId())
                .collect(Collectors.toSet());
        long notYetLogged = scheduleRepository.findByActiveTrueAndParent_User_Id(userId).stream()
                .filter(schedule -> schedule.getDaysOfWeek().contains(now.getDayOfWeek()))
                .filter(schedule -> !loggedScheduleIds.contains(schedule.getId()))
                .count();
        long completed = todayLogs.stream()
                .filter(log -> log.getStatus() == MedicationLogStatus.COMPLETED)
                .count();
        long failed = todayLogs.stream()
                .filter(log -> log.getStatus() == MedicationLogStatus.PENDING && log.getSendFailureReason() != null)
                .count();
        return new MissedLogsCountResponse(
                count, latestScheduleId, todayLogs.size() + notYetLogged, completed, failed);
    }

    public int markMissedLogs(LocalDateTime now, Duration timeout) {
        LocalDateTime cutoff = now.minus(timeout);
        List<MedicationLog> overdue = logRepository.findByStatusAndScheduledAtBefore(MedicationLogStatus.PENDING, cutoff);
        overdue.forEach(MedicationLog::markMissed);
        logRepository.saveAll(overdue);
        return overdue.size();
    }
}
