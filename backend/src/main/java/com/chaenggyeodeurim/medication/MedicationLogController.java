package com.chaenggyeodeurim.medication;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class MedicationLogController {

    private final MedicationLogService logService;

    public MedicationLogController(MedicationLogService logService) {
        this.logService = logService;
    }

    @GetMapping("/api/schedules/{scheduleId}/logs")
    public List<LogResponse> list(@PathVariable Long scheduleId) {
        return logService.listLogs(scheduleId).stream().map(LogResponse::from).toList();
    }

    @PostMapping("/api/logs/{logId}/complete")
    public void complete(@PathVariable Long logId) {
        logService.markCompleted(logId);
    }
}
