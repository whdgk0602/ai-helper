package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.auth.AuthInterceptor;
import com.chaenggyeodeurim.common.OwnershipGuard;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.core.io.ClassPathResource;
import org.springframework.web.util.HtmlUtils;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;

@RestController
public class MedicationLogController {

    private static final String CONFIRM_PAGE = loadPage("confirm.html");
    private static final String SUCCESS_PAGE = loadPage("success.html");
    private static final String INVALID_LINK_PAGE = loadPage("invalid-link.html");
    private static final String NOT_FOUND_PAGE = loadPage("not-found.html");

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
        return logService.missedSummary(userId, LocalDateTime.now());
    }

    @GetMapping("/api/users/{userId}/response-rates")
    public List<ResponseRateResponse> responseRates(@PathVariable Long userId, HttpServletRequest request) {
        OwnershipGuard.requireOwner(userId, AuthInterceptor.currentUserId(request));
        return logService.responseRates(userId, LocalDateTime.now());
    }

    /** 링크 미리보기 등으로 열리기만 해도 완료되지 않도록, 여는 것(GET)은 기록을 바꾸지 않는다. */
    @GetMapping(value = "/api/logs/{logId}/confirm", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> confirm(@PathVariable Long logId, @RequestParam String token) {
        ConfirmationView view = logService.viewConfirmation(logId, token);
        return htmlResponse(HttpStatus.OK, render(view.completed() ? SUCCESS_PAGE : CONFIRM_PAGE, view));
    }

    @PostMapping(value = "/api/logs/{logId}/confirm", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> complete(@PathVariable Long logId, @RequestParam String token) {
        return htmlResponse(HttpStatus.OK, render(SUCCESS_PAGE, logService.markCompleted(logId, token)));
    }

    @ExceptionHandler(InvalidConfirmTokenException.class)
    public ResponseEntity<String> handleInvalidToken() {
        return htmlResponse(HttpStatus.FORBIDDEN, INVALID_LINK_PAGE);
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<String> handleNotFound() {
        return htmlResponse(HttpStatus.NOT_FOUND, NOT_FOUND_PAGE);
    }

    private static String render(String page, ConfirmationView view) {
        return page
                .replace("{{time}}", ReminderText.formatTime(view.scheduledAt()))
                .replace("{{meds}}", HtmlUtils.htmlEscape(String.join(", ", view.medNames())));
    }

    private static ResponseEntity<String> htmlResponse(HttpStatus status, String body) {
        return ResponseEntity.status(status)
                .cacheControl(CacheControl.noStore())
                .contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8))
                .body(body);
    }

    /**
     * 부모님이 카카오톡 버튼을 누른 뒤 보는 화면. 외부 파일이 없는 단일 HTML이라
     * 기동 시 한 번 읽어 두고 약 이름과 시각만 채워 응답한다 (디자인 원본: chaenggyeodream-handoff/parent-confirm).
     */
    private static String loadPage(String name) {
        try (InputStream in = new ClassPathResource("confirm-pages/" + name).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("확인 화면을 읽지 못했습니다: " + name, e);
        }
    }
}
