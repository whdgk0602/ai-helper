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
        MedicationSchedule schedule = findOngoing(scheduleId, authenticatedUserId);
        if (active && !schedule.isActive()) {
            restart(schedule, scheduleId);
        }
        schedule.setActive(active);
        scheduleRepository.save(schedule);
    }

    @Transactional
    public MedicationSchedule updateSchedule(Long scheduleId, String medName, LocalTime reminderTime,
                                             Set<DayOfWeek> daysOfWeek, Long authenticatedUserId) {
        MedicationSchedule schedule = findOngoing(scheduleId, authenticatedUserId);
        boolean timingChanged = !schedule.getReminderTime().equals(reminderTime)
                || !schedule.getDaysOfWeek().equals(daysOfWeek);
        schedule.change(medName, reminderTime, daysOfWeek);
        if (timingChanged) {
            restart(schedule, scheduleId);
        }
        scheduleRepository.save(schedule);
        return schedule;
    }

    /** 이력은 남기고 알림만 끝낸다. 이미 종료했으면 처음 종료한 시각을 그대로 둔다. */
    @Transactional
    public void endSchedule(Long scheduleId, Long authenticatedUserId) {
        MedicationSchedule schedule = findOwned(scheduleId, authenticatedUserId);
        if (!schedule.isEnded()) {
            schedule.end(LocalDateTime.now());
            scheduleRepository.save(schedule);
        }
    }

    /**
     * 바뀐 알림을 언제부터 보낼지 정한다. 오늘 이미 드셨거나 답을 기다리는 중이면 내일부터 보낸다 —
     * 같은 날 알림이 또 가면 약을 두 번 드실 수 있다.
     */
    private void restart(MedicationSchedule schedule, Long scheduleId) {
        LocalDateTime now = LocalDateTime.now();
        boolean handledToday = logRepository
                .findByScheduleIdAndScheduledAtGreaterThanEqual(scheduleId, now.toLocalDate().atStartOfDay()).stream()
                .anyMatch(MedicationLog::isTakenOrAwaitingAnswer);
        schedule.startFrom(handledToday ? now.toLocalDate().plusDays(1).atStartOfDay() : now);
    }

    private MedicationSchedule findOwned(Long scheduleId, Long authenticatedUserId) {
        MedicationSchedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new NoSuchElementException("Schedule not found: " + scheduleId));
        OwnershipGuard.requireOwner(schedule.getParent().getUser().getId(), authenticatedUserId);
        return schedule;
    }

    private MedicationSchedule findOngoing(Long scheduleId, Long authenticatedUserId) {
        MedicationSchedule schedule = findOwned(scheduleId, authenticatedUserId);
        if (schedule.isEnded()) {
            throw new NoSuchElementException("Schedule already ended: " + scheduleId);
        }
        return schedule;
    }

    /** 이력까지 완전히 지운다. */
    @Transactional
    public void deleteSchedule(Long scheduleId, Long authenticatedUserId) {
        MedicationSchedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new NoSuchElementException("Schedule not found: " + scheduleId));
        OwnershipGuard.requireOwner(schedule.getParent().getUser().getId(), authenticatedUserId);
        logRepository.deleteByScheduleId(scheduleId);
        scheduleRepository.deleteById(scheduleId);
    }
}
