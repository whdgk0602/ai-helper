package com.chaenggyeodeurim.medication;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "medication_logs", uniqueConstraints = @UniqueConstraint(columnNames = {"schedule_id", "scheduled_at"}))
public class MedicationLog {

    static final int SEND_FAILURE_REASON_MAX_LENGTH = 500;
    static final String NOT_SENT_IN_TIME_REASON = "제시간에 알림을 보내지 못했어요";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "schedule_id", nullable = false)
    private MedicationSchedule schedule;

    @Column(nullable = false)
    private LocalDateTime scheduledAt;

    private LocalDateTime respondedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MedicationLogStatus status;

    @Column(nullable = false, unique = true)
    private String confirmToken;

    private LocalDateTime notifiedAt;

    @Column(length = SEND_FAILURE_REASON_MAX_LENGTH)
    private String sendFailureReason;

    protected MedicationLog() {
    }

    public MedicationLog(MedicationSchedule schedule, LocalDateTime scheduledAt) {
        this.schedule = schedule;
        this.scheduledAt = scheduledAt;
        this.status = MedicationLogStatus.PENDING;
        this.confirmToken = UUID.randomUUID().toString();
    }

    public void markCompleted(LocalDateTime respondedAt) {
        if (this.status == MedicationLogStatus.COMPLETED) {
            return;
        }
        this.status = MedicationLogStatus.COMPLETED;
        this.respondedAt = respondedAt;
    }

    public void markMissed() {
        if (this.status == MedicationLogStatus.PENDING) {
            this.status = MedicationLogStatus.MISSED;
        }
    }

    /** 아직 보내지 못했지만 다음 분에 다시 시도할 기록. notifiedAt을 비워 두어 재시도 대상에 남긴다. */
    public void markNotSentYet(String reason) {
        this.sendFailureReason = truncateReason(reason);
    }

    /**
     * 부모님이 답하지 않은 것이 아니라 알림이 닿지 못한 기록인지.
     * DB 상태값을 늘리지 않으므로 예전 기록에도 같은 기준이 적용된다.
     */
    public boolean isUndelivered() {
        return status != MedicationLogStatus.COMPLETED && getSendFailureReason() != null;
    }

    /** 이미 드셨거나, 알림이 도착해 답을 기다리는 중인지. */
    public boolean isTakenOrAwaitingAnswer() {
        return status == MedicationLogStatus.COMPLETED
                || (status == MedicationLogStatus.PENDING && notifiedAt != null && !isUndelivered());
    }

    public void markNotificationSent(LocalDateTime notifiedAt) {
        this.notifiedAt = notifiedAt;
        this.sendFailureReason = null;
    }

    public void markNotificationFailed(LocalDateTime notifiedAt, String reason) {
        this.notifiedAt = notifiedAt;
        this.sendFailureReason = truncateReason(reason);
    }

    /**
     * Failure reasons come from upstream Kakao error messages and can be arbitrarily long;
     * truncate so persisting one never overflows the column and fails the save.
     */
    private static String truncateReason(String reason) {
        if (reason == null || reason.length() <= SEND_FAILURE_REASON_MAX_LENGTH) {
            return reason;
        }
        return reason.substring(0, SEND_FAILURE_REASON_MAX_LENGTH);
    }

    public Long getId() {
        return id;
    }

    public MedicationSchedule getSchedule() {
        return schedule;
    }

    public LocalDateTime getScheduledAt() {
        return scheduledAt;
    }

    public LocalDateTime getRespondedAt() {
        return respondedAt;
    }

    public MedicationLogStatus getStatus() {
        return status;
    }

    public String getConfirmToken() {
        return confirmToken;
    }

    public LocalDateTime getNotifiedAt() {
        return notifiedAt;
    }

    public String getSendFailureReason() {
        if (sendFailureReason == null && status == MedicationLogStatus.MISSED && notifiedAt == null) {
            return NOT_SENT_IN_TIME_REASON;
        }
        return sendFailureReason;
    }
}
