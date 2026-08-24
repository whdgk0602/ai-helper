package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.parent.ParentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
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

    public MedicationSchedule createSchedule(Long parentId, String medName, LocalTime reminderTime, Set<DayOfWeek> daysOfWeek) {
        Parent parent = parentRepository.findById(parentId)
                .orElseThrow(() -> new NoSuchElementException("Parent not found: " + parentId));
        return scheduleRepository.save(new MedicationSchedule(parent, medName, reminderTime, daysOfWeek));
    }

    public List<MedicationSchedule> listSchedules(Long parentId) {
        return scheduleRepository.findByParentId(parentId);
    }

    public void setActive(Long scheduleId, boolean active) {
        MedicationSchedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new NoSuchElementException("Schedule not found: " + scheduleId));
        schedule.setActive(active);
        scheduleRepository.save(schedule);
    }

    @Transactional
    public void deleteSchedule(Long scheduleId) {
        logRepository.deleteByScheduleId(scheduleId);
        scheduleRepository.deleteById(scheduleId);
    }
}
