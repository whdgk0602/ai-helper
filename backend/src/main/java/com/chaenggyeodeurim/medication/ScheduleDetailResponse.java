package com.chaenggyeodeurim.medication;

import java.time.DayOfWeek;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** 이력 화면의 제목과 브레드크럼에 필요한 스케줄 + 부모님 이름. */
public record ScheduleDetailResponse(Long id, String medName, String reminderTime, List<String> daysOfWeek,
                                     boolean active, boolean ended, Long parentId, String parentName) {

    public static ScheduleDetailResponse from(MedicationSchedule schedule) {
        List<String> days = schedule.getDaysOfWeek().stream().sorted().map(DayOfWeek::name).toList();
        return new ScheduleDetailResponse(
                schedule.getId(),
                schedule.getMedName(),
                schedule.getReminderTime().format(DateTimeFormatter.ofPattern("HH:mm")),
                days,
                schedule.isActive(),
                schedule.isEnded(),
                schedule.getParent().getId(),
                schedule.getParent().getName()
        );
    }
}
