package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.common.OwnershipGuard;
import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.parent.ParentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;

@Service
public class MedicationScheduleService {

    private final MedicationScheduleRepository scheduleRepository;
    private final ParentRepository parentRepository;
    private final MedicationLogRepository logRepository;

    public MedicationScheduleService(MedicationScheduleRepository scheduleRepository, ParentRepository parentRepository,
                                      MedicationLogRepository logRepository) {
        this.scheduleRepository = scheduleRepository;
        this.parentRepository = parentRepository;
        this.logRepository = logRepository;
    }

    @Transactional
    public MedicationSchedule createSchedule(Long parentId, String medName, LocalTime reminderTime,
                                              Set<DayOfWeek> daysOfWeek, Long authenticatedUserId) {
        Parent parent = parentRepository.findById(parentId)
                .orElseThrow(() -> new NoSuchElementException("Parent not found: " + parentId));
        OwnershipGuard.requireOwner(parent.getUser().getId(), authenticatedUserId);
        MedicationSchedule schedule = new MedicationSchedule(parent, medName, reminderTime, daysOfWeek);
        schedule.startFrom(LocalDateTime.now());
        return scheduleRepository.save(schedule);
    }

    @Transactional
    public List<MedicationSchedule> listSchedules(Long parentId, Long authenticatedUserId) {
        Parent parent = parentRepository.findById(parentId)
                .orElseThrow(() -> new NoSuchElementException("Parent not found: " + parentId));
        OwnershipGuard.requireOwner(parent.getUser().getId(), authenticatedUserId);
        return scheduleRepository.findByParentId(parentId);
    }

    @Transactional
    public ScheduleDetailResponse getSchedule(Long scheduleId, Long authenticatedUserId) {
        MedicationSchedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new NoSuchElementException("Schedule not found: " + scheduleId));
        OwnershipGuard.requireOwner(schedule.getParent().getUser().getId(), authenticatedUserId);
        return ScheduleDetailResponse.from(schedule);
    }

    @Transactional
    public void setActive(Long scheduleId, boolean active, Long authenticatedUserId) {
        MedicationSchedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new NoSuchElementException("Schedule not found: " + scheduleId));
        OwnershipGuard.requireOwner(schedule.getParent().getUser().getId(), authenticatedUserId);
        if (active && !schedule.isActive()) {
            schedule.startFrom(LocalDateTime.now());
        }
        schedule.setActive(active);
        scheduleRepository.save(schedule);
    }

    @Transactional
    public void deleteSchedule(Long scheduleId, Long authenticatedUserId) {
        MedicationSchedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new NoSuchElementException("Schedule not found: " + scheduleId));
        OwnershipGuard.requireOwner(schedule.getParent().getUser().getId(), authenticatedUserId);
        logRepository.deleteByScheduleId(scheduleId);
        scheduleRepository.deleteById(scheduleId);
    }
}
