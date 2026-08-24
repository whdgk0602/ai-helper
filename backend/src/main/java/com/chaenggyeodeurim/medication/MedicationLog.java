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

@Entity
@Table(name = "medication_logs", uniqueConstraints = @UniqueConstraint(columnNames = {"schedule_id", "scheduled_at"}))
public class MedicationLog {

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

    protected MedicationLog() {
    }

    public MedicationLog(MedicationSchedule schedule, LocalDateTime scheduledAt) {
        this.schedule = schedule;
        this.scheduledAt = scheduledAt;
        this.status = MedicationLogStatus.PENDING;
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
}
