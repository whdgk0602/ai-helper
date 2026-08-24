package com.chaenggyeodeurim.medication;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
public class MedicationScheduleController {

    private final MedicationScheduleService scheduleService;

    public MedicationScheduleController(MedicationScheduleService scheduleService) {
        this.scheduleService = scheduleService;
    }

    @PostMapping("/api/parents/{parentId}/schedules")
    public ScheduleResponse create(@PathVariable Long parentId, @Valid @RequestBody ScheduleRegisterRequest request) {
        Set<DayOfWeek> days = request.daysOfWeek().stream().map(DayOfWeek::valueOf).collect(Collectors.toSet());
        LocalTime reminderTime = LocalTime.parse(request.reminderTime());
        MedicationSchedule schedule = scheduleService.createSchedule(parentId, request.medName(), reminderTime, days);
        return ScheduleResponse.from(schedule);
    }

    @GetMapping("/api/parents/{parentId}/schedules")
    public List<ScheduleResponse> list(@PathVariable Long parentId) {
        return scheduleService.listSchedules(parentId).stream().map(ScheduleResponse::from).toList();
    }

    @PatchMapping("/api/schedules/{id}/active")
    public ResponseEntity<Void> setActive(@PathVariable Long id, @Valid @RequestBody ScheduleActiveRequest request) {
        scheduleService.setActive(id, request.active());
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/api/schedules/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        scheduleService.deleteSchedule(id);
        return ResponseEntity.noContent().build();
    }
}
