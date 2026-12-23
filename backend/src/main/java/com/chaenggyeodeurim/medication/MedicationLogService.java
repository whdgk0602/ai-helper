package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.common.OwnershipGuard;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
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

    /** 확인 링크를 열었을 때 쓴다. 토큰만 확인하고 기록은 바꾸지 않는다. */
    @Transactional(readOnly = true)
    public ConfirmationView viewConfirmation(Long logId, String confirmToken) {
        return ConfirmationView.from(findSameMessage(findByToken(logId, confirmToken)));
    }

    /** 한 메시지로 보낸 약을 모두 완료한다. 부모님은 버튼을 한 번만 누른다. */
    @Transactional
    public ConfirmationView markCompleted(Long logId, String confirmToken) {
        List<MedicationLog> logs = findSameMessage(findByToken(logId, confirmToken));
        LocalDateTime respondedAt = LocalDateTime.now();
        for (MedicationLog log : logs) {
            log.markCompleted(respondedAt);
            logRepository.save(log);
        }
        return ConfirmationView.from(logs);
    }

    private List<MedicationLog> findSameMessage(MedicationLog log) {
        if (log.getNotifiedAt() == null) {
            return List.of(log);
        }
        return logRepository.findBySchedule_Parent_IdAndScheduledAtAndNotifiedAtOrderById(
                log.getSchedule().getParent().getId(), log.getScheduledAt(), log.getNotifiedAt());
    }

    private MedicationLog findByToken(Long logId, String confirmToken) {
        MedicationLog log = logRepository.findById(logId)
                .orElseThrow(() -> new NoSuchElementException("Log not found: " + logId));
        if (!log.getConfirmToken().equals(confirmToken)) {
            throw new InvalidConfirmTokenException("Confirm token mismatch for log: " + logId);
        }
        return log;
    }

    public List<MedicationLog> findPendingUnnotified() {
        return logRepository.findByStatusAndNotifiedAtIsNullOrderById(MedicationLogStatus.PENDING);
    }

    public int generatePendingLogsForDueSchedules(LocalDateTime now) {
        int created = 0;
        for (MedicationSchedule schedule : scheduleRepository.findByActiveTrue()) {
            if (!schedule.isDueOn(now.toLocalDate())) {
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
        List<MedicationLog> unanswered = logRepository.findUnanswered(userId, since);
        Long latestScheduleId = unanswered.isEmpty() ? null : unanswered.get(0).getSchedule().getId();

        List<MedicationLog> todayLogs = logRepository
                .findBySchedule_Parent_User_IdAndSchedule_EndedAtIsNullAndScheduledAtGreaterThanEqual(
                        userId, now.toLocalDate().atStartOfDay());
        Set<Long> loggedScheduleIds = todayLogs.stream()
                .map(log -> log.getSchedule().getId())
                .collect(Collectors.toSet());
        Map<Long, List<MedicationLog>> logsByParent = todayLogs.stream()
                .collect(Collectors.groupingBy(log -> log.getSchedule().getParent().getId()));
        // 아직 예정 시각이 안 돼 기록이 없는 스케줄
        Map<Long, Long> upcomingByParent = scheduleRepository.findByActiveTrueAndParent_User_Id(userId).stream()
                .filter(schedule -> schedule.isDueOn(now.toLocalDate()))
                .filter(schedule -> !loggedScheduleIds.contains(schedule.getId()))
                .collect(Collectors.groupingBy(schedule -> schedule.getParent().getId(), Collectors.counting()));

        Set<Long> parentIds = new TreeSet<>(logsByParent.keySet());
        parentIds.addAll(upcomingByParent.keySet());
        List<ParentTodayResponse> parents = parentIds.stream()
                .map(id -> summarizeToday(id, logsByParent.getOrDefault(id, List.of()), upcomingByParent.getOrDefault(id, 0L)))
                .toList();

        return new MissedLogsCountResponse(
                unanswered.size(), latestScheduleId,
                parents.stream().mapToLong(ParentTodayResponse::total).sum(),
                parents.stream().mapToLong(ParentTodayResponse::completed).sum(),
                parents.stream().mapToLong(ParentTodayResponse::failed).sum(),
                parents);
    }

    private static ParentTodayResponse summarizeToday(Long parentId, List<MedicationLog> logs, long upcoming) {
        long completed = logs.stream().filter(log -> log.getStatus() == MedicationLogStatus.COMPLETED).count();
        long failed = logs.stream().filter(MedicationLog::isUndelivered).count();
        long missed = logs.stream()
                .filter(log -> log.getStatus() == MedicationLogStatus.MISSED && !log.isUndelivered())
                .count();
        return new ParentTodayResponse(parentId, logs.size() + upcoming, completed, missed, failed);
    }

    static final int RESPONSE_RATE_DAYS = 30;

    private record MessageKey(Long parentId, LocalDateTime scheduledAt, LocalDateTime notifiedAt) {
        static MessageKey of(MedicationLog log) {
            return new MessageKey(log.getSchedule().getParent().getId(), log.getScheduledAt(), log.getNotifiedAt());
        }
    }

    /** 부모님별 응답률. 약 여러 개를 묶어 보낸 메시지는 한 번으로 센다. */
    public List<ResponseRateResponse> responseRates(Long userId, LocalDateTime now) {
        LocalDateTime since = now.toLocalDate().minusDays(RESPONSE_RATE_DAYS - 1L).atStartOfDay();
        Map<MessageKey, Boolean> answeredByMessage = logRepository.findDeliveredAndSettled(userId, since).stream()
                .collect(Collectors.toMap(MessageKey::of,
                        log -> log.getStatus() == MedicationLogStatus.COMPLETED, Boolean::logicalOr));
        Map<Long, List<Boolean>> byParent = answeredByMessage.entrySet().stream()
                .collect(Collectors.groupingBy(entry -> entry.getKey().parentId(), TreeMap::new,
                        Collectors.mapping(Map.Entry::getValue, Collectors.toList())));
        return byParent.entrySet().stream()
                .map(entry -> new ResponseRateResponse(entry.getKey(), entry.getValue().size(),
                        entry.getValue().stream().filter(answered -> answered).count()))
                .toList();
    }

    /** 새로 마감한 기록을 돌려준다. 보내지 못한 채 마감된 기록도 들어 있다. */
    public List<MedicationLog> markMissedLogs(LocalDateTime now, Duration timeout) {
        LocalDateTime cutoff = now.minus(timeout);
        // 서버가 늦게 깨어나 늦게 보낸 알림도 답할 시간을 온전히 준다
        List<MedicationLog> overdue = logRepository
                .findByStatusAndScheduledAtBefore(MedicationLogStatus.PENDING, cutoff).stream()
                .filter(log -> log.getNotifiedAt() == null || log.getNotifiedAt().isBefore(cutoff))
                .toList();
        overdue.forEach(MedicationLog::markMissed);
        logRepository.saveAll(overdue);
        return overdue;
    }
}
