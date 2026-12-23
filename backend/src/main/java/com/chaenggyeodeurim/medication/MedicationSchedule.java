package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.parent.Parent;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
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

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "medication_schedules")
public class MedicationSchedule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parent_id", nullable = false)
    private Parent parent;

    @Column(nullable = false)
    private String medName;

    @Column(nullable = false)
    private LocalTime reminderTime;

    @ElementCollection(targetClass = DayOfWeek.class, fetch = FetchType.EAGER)
    @CollectionTable(name = "medication_schedule_days", joinColumns = @JoinColumn(name = "schedule_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "day_of_week", nullable = false)
    private Set<DayOfWeek> daysOfWeek = new HashSet<>();

    @Column(nullable = false)
    private boolean active = true;

    /** 등록하거나 다시 켠 시각(분 단위). 이보다 이른 예정은 보내지 않는다. 예전 스케줄은 null(제한 없음). */
    private LocalDateTime activeFrom;

    /** 더 이상 먹지 않아 종료한 시각. 이력은 남기고 알림만 보내지 않는다. 진행 중이면 null. */
    private LocalDateTime endedAt;

    protected MedicationSchedule() {
    }

    public MedicationSchedule(Parent parent, String medName, LocalTime reminderTime, Set<DayOfWeek> daysOfWeek) {
        this.parent = parent;
        this.medName = medName;
        this.reminderTime = reminderTime;
        this.daysOfWeek = new HashSet<>(daysOfWeek);
        this.active = true;
    }

    public Long getId() {
        return id;
    }

    public Parent getParent() {
        return parent;
    }

    public String getMedName() {
        return medName;
    }

    public LocalTime getReminderTime() {
        return reminderTime;
    }

    public Set<DayOfWeek> getDaysOfWeek() {
        return daysOfWeek;
    }

    public void startFrom(LocalDateTime from) {
        this.activeFrom = from.truncatedTo(ChronoUnit.MINUTES);
    }

    public void change(String medName, LocalTime reminderTime, Set<DayOfWeek> daysOfWeek) {
        this.medName = medName;
        this.reminderTime = reminderTime;
        this.daysOfWeek = new HashSet<>(daysOfWeek);
    }

    public void end(LocalDateTime endedAt) {
        this.active = false;
        this.endedAt = endedAt;
    }

    public boolean isEnded() {
        return endedAt != null;
    }

    public LocalDateTime getActiveFrom() {
        return activeFrom;
    }

    /** 그 날짜에 보낼 알림이 있는지 (요일이 맞고, 등록하거나 켜기 전에 지나간 시각이 아님). */
    public boolean isDueOn(LocalDate date) {
        return getDaysOfWeek().contains(date.getDayOfWeek())
                && (activeFrom == null || !date.atTime(reminderTime).isBefore(activeFrom));
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
