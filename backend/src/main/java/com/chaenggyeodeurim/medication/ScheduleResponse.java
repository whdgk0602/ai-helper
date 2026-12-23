package com.chaenggyeodeurim.medication;

import java.time.DayOfWeek;
import java.time.format.DateTimeFormatter;
import java.util.List;

public record ScheduleResponse(Long id, String medName, String reminderTime, List<String> daysOfWeek, boolean active,
                               boolean ended) {

    public static ScheduleResponse from(MedicationSchedule schedule) {
        List<String> days = schedule.getDaysOfWeek().stream().map(DayOfWeek::name).toList();
        return new ScheduleResponse(
                schedule.getId(),
                schedule.getMedName(),
                schedule.getReminderTime().format(DateTimeFormatter.ofPattern("HH:mm")),
                days,
                schedule.isActive(),
                schedule.isEnded()
        );
    }
}
