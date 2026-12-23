package com.chaenggyeodeurim.medication;

import java.time.LocalDateTime;
import java.util.List;

/** 부모님 확인 화면에 보여줄 내용. 한 메시지로 보낸 약을 모두 담는다. */
public record ConfirmationView(boolean completed, List<String> medNames, LocalDateTime scheduledAt) {

    static ConfirmationView from(List<MedicationLog> logs) {
        return new ConfirmationView(
                logs.stream().allMatch(log -> log.getStatus() == MedicationLogStatus.COMPLETED),
                logs.stream().map(log -> log.getSchedule().getMedName()).toList(),
                logs.get(0).getScheduledAt());
    }
}
