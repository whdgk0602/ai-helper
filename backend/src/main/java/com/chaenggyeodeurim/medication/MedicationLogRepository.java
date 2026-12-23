package com.chaenggyeodeurim.medication;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface MedicationLogRepository extends JpaRepository<MedicationLog, Long> {
    List<MedicationLog> findByScheduleId(Long scheduleId);

    List<MedicationLog> findByStatusAndScheduledAtBefore(MedicationLogStatus status, LocalDateTime cutoff);

    Optional<MedicationLog> findByScheduleIdAndScheduledAt(Long scheduleId, LocalDateTime scheduledAt);

    /**
     * Callers (the reminder scheduler) consume these logs outside any transaction, so the
     * schedule and its parent must be initialized by the query itself — otherwise touching
     * them on the detached entity throws LazyInitializationException (open-in-view is off).
     */
    @EntityGraph(attributePaths = {"schedule", "schedule.parent"})
    List<MedicationLog> findByStatusAndNotifiedAtIsNull(MedicationLogStatus status);

    long countByStatusAndSchedule_Parent_User_IdAndScheduledAtGreaterThanEqual(
            MedicationLogStatus status, Long userId, LocalDateTime since);

    @EntityGraph(attributePaths = {"schedule"})
    Optional<MedicationLog> findFirstByStatusAndSchedule_Parent_User_IdAndScheduledAtGreaterThanEqualOrderByScheduledAtDesc(
            MedicationLogStatus status, Long userId, LocalDateTime since);

    @EntityGraph(attributePaths = {"schedule"})
    List<MedicationLog> findBySchedule_Parent_User_IdAndScheduledAtGreaterThanEqual(Long userId, LocalDateTime since);

    void deleteByScheduleId(Long scheduleId);
}
