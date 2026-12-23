package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.auth.AuthInterceptor;
import jakarta.servlet.http.HttpServletRequest;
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
    public ScheduleResponse create(@PathVariable Long parentId, @Valid @RequestBody ScheduleRegisterRequest request,
                                    HttpServletRequest httpRequest) {
        Set<DayOfWeek> days = request.daysOfWeek().stream().map(DayOfWeek::valueOf).collect(Collectors.toSet());
        LocalTime reminderTime = LocalTime.parse(request.reminderTime());
        MedicationSchedule schedule = scheduleService.createSchedule(
                parentId, request.medName(), reminderTime, days, AuthInterceptor.currentUserId(httpRequest));
        return ScheduleResponse.from(schedule);
    }

    @GetMapping("/api/parents/{parentId}/schedules")
    public List<ScheduleResponse> list(@PathVariable Long parentId, HttpServletRequest httpRequest) {
        return scheduleService.listSchedules(parentId, AuthInterceptor.currentUserId(httpRequest))
                .stream().map(ScheduleResponse::from).toList();
    }

    @GetMapping("/api/schedules/{id}")
    public ScheduleDetailResponse get(@PathVariable Long id, HttpServletRequest httpRequest) {
        return scheduleService.getSchedule(id, AuthInterceptor.currentUserId(httpRequest));
    }

    @PatchMapping("/api/schedules/{id}")
    public ScheduleResponse update(@PathVariable Long id, @Valid @RequestBody ScheduleRegisterRequest request,
                                   HttpServletRequest httpRequest) {
        Set<DayOfWeek> days = request.daysOfWeek().stream().map(DayOfWeek::valueOf).collect(Collectors.toSet());
        return ScheduleResponse.from(scheduleService.updateSchedule(id, request.medName(),
                LocalTime.parse(request.reminderTime()), days, AuthInterceptor.currentUserId(httpRequest)));
    }

    @PostMapping("/api/schedules/{id}/end")
    public ResponseEntity<Void> end(@PathVariable Long id, HttpServletRequest httpRequest) {
        scheduleService.endSchedule(id, AuthInterceptor.currentUserId(httpRequest));
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/api/schedules/{id}/active")
    public ResponseEntity<Void> setActive(@PathVariable Long id, @Valid @RequestBody ScheduleActiveRequest request,
                                           HttpServletRequest httpRequest) {
        scheduleService.setActive(id, request.active(), AuthInterceptor.currentUserId(httpRequest));
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/api/schedules/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id, HttpServletRequest httpRequest) {
        scheduleService.deleteSchedule(id, AuthInterceptor.currentUserId(httpRequest));
        return ResponseEntity.noContent().build();
    }
}
