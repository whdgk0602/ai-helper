package com.chaenggyeodeurim.medication;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record ScheduleRegisterRequest(
        @NotBlank String medName,
        @NotBlank String reminderTime,
        @NotEmpty List<String> daysOfWeek
) {
}
