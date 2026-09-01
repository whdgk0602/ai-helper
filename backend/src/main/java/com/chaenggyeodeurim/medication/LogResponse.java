package com.chaenggyeodeurim.medication;

public record LogResponse(Long id, String scheduledAt, String respondedAt, String status, String sendFailureReason) {

    public static LogResponse from(MedicationLog log) {
        return new LogResponse(
                log.getId(),
                log.getScheduledAt().toString(),
                log.getRespondedAt() == null ? null : log.getRespondedAt().toString(),
                log.getStatus().name(),
                log.getSendFailureReason()
        );
    }
}
