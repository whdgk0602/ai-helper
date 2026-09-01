package com.chaenggyeodeurim.medication;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface MedicationLogRepository extends JpaRepository<MedicationLog, Long> {
    List<MedicationLog> findByScheduleId(Long scheduleId);

    List<MedicationLog> findByStatusAndScheduledAtBefore(MedicationLogStatus status, LocalDateTime cutoff);

    Optional<MedicationLog> findByScheduleIdAndScheduledAt(Long scheduleId, LocalDateTime scheduledAt);

    List<MedicationLog> findByStatusAndNotifiedAtIsNull(MedicationLogStatus status);

    void deleteByScheduleId(Long scheduleId);
}
