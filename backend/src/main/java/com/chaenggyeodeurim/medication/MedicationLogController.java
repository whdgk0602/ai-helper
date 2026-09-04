package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.auth.AuthInterceptor;
import com.chaenggyeodeurim.common.OwnershipGuard;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.NoSuchElementException;

@RestController
public class MedicationLogController {

    private final MedicationLogService logService;

    public MedicationLogController(MedicationLogService logService) {
        this.logService = logService;
    }

    @GetMapping("/api/schedules/{scheduleId}/logs")
    public List<LogResponse> list(@PathVariable Long scheduleId, HttpServletRequest request) {
        return logService.listLogs(scheduleId, AuthInterceptor.currentUserId(request)).stream().map(LogResponse::from).toList();
    }

    @GetMapping("/api/users/{userId}/missed-logs-count")
    public MissedLogsCountResponse missedLogsCount(@PathVariable Long userId, HttpServletRequest request) {
        OwnershipGuard.requireOwner(userId, AuthInterceptor.currentUserId(request));
        return new MissedLogsCountResponse(logService.countMissedLogs(userId));
    }

    @GetMapping(value = "/api/logs/{logId}/confirm", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> confirm(@PathVariable Long logId, @RequestParam String token) {
        logService.markCompleted(logId, token);
        return ResponseEntity.ok(htmlPage("복용 확인 완료", "복용 확인이 완료되었습니다. 감사합니다!"));
    }

    @ExceptionHandler(InvalidConfirmTokenException.class)
    public ResponseEntity<String> handleInvalidToken() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .contentType(MediaType.TEXT_HTML)
                .body(htmlPage("확인 실패", "유효하지 않은 링크입니다."));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<String> handleNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .contentType(MediaType.TEXT_HTML)
                .body(htmlPage("확인 실패", "존재하지 않는 알림입니다."));
    }

    private String htmlPage(String title, String message) {
        return "<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><title>" + title
                + "</title></head><body><h1>" + title + "</h1><p>" + message + "</p></body></html>";
    }
}
