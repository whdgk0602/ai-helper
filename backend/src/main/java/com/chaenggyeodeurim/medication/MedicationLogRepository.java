package com.chaenggyeodeurim.medication;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface MedicationLogRepository extends JpaRepository<MedicationLog, Long> {
    List<MedicationLog> findByScheduleId(Long scheduleId);

    /** 미응답이 된 기록은 트랜잭션 밖에서 자녀 알림에 쓰이므로 함께 읽어 둔다. */
    @EntityGraph(attributePaths = {"schedule", "schedule.parent", "schedule.parent.user"})
    List<MedicationLog> findByStatusAndScheduledAtBefore(MedicationLogStatus status, LocalDateTime cutoff);

    Optional<MedicationLog> findByScheduleIdAndScheduledAt(Long scheduleId, LocalDateTime scheduledAt);

    /**
     * Callers (the reminder scheduler) consume these logs outside any transaction, so the
     * schedule, its parent and the child must be initialized by the query itself — otherwise touching
     * them on the detached entity throws LazyInitializationException (open-in-view is off).
     */
    @EntityGraph(attributePaths = {"schedule", "schedule.parent", "schedule.parent.user"})
    List<MedicationLog> findByStatusAndNotifiedAtIsNullOrderById(MedicationLogStatus status);

    /** 알림이 실제로 나갔는데 답이 없는 기록만, 최근 것부터. 보내지 못한 기록은 미응답이 아니다. */
    @Query("""
            select l from MedicationLog l join fetch l.schedule s
            where l.status = com.chaenggyeodeurim.medication.MedicationLogStatus.MISSED
              and l.notifiedAt is not null and l.sendFailureReason is null
              and s.endedAt is null and s.parent.user.id = :userId and l.scheduledAt >= :since
            order by l.scheduledAt desc
            """)
    List<MedicationLog> findUnanswered(@Param("userId") Long userId, @Param("since") LocalDateTime since);

    @EntityGraph(attributePaths = {"schedule"})
    List<MedicationLog> findBySchedule_Parent_User_IdAndSchedule_EndedAtIsNullAndScheduledAtGreaterThanEqual(
            Long userId, LocalDateTime since);

    /** 부모님께 실제로 갔고 결과(완료·미응답)가 정해진 기록. 종료한 약도 포함한다. */
    @Query("""
            select l from MedicationLog l join fetch l.schedule s
            where s.parent.user.id = :userId and l.scheduledAt >= :since and l.notifiedAt is not null
              and (l.status = com.chaenggyeodeurim.medication.MedicationLogStatus.COMPLETED
                or (l.status = com.chaenggyeodeurim.medication.MedicationLogStatus.MISSED
                    and l.sendFailureReason is null))
            """)
    List<MedicationLog> findDeliveredAndSettled(@Param("userId") Long userId, @Param("since") LocalDateTime since);

    List<MedicationLog> findByScheduleIdAndScheduledAtGreaterThanEqual(Long scheduleId, LocalDateTime since);

    /** 한 메시지로 함께 보낸 기록들. 묶음은 발송 시각(notifiedAt)까지 같다. */
    @EntityGraph(attributePaths = {"schedule"})
    List<MedicationLog> findBySchedule_Parent_IdAndScheduledAtAndNotifiedAtOrderById(
            Long parentId, LocalDateTime scheduledAt, LocalDateTime notifiedAt);

    void deleteByScheduleId(Long scheduleId);
}
