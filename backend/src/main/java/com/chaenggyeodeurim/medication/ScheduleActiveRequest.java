package com.chaenggyeodeurim.medication;

import jakarta.validation.constraints.NotNull;

public record ScheduleActiveRequest(@NotNull Boolean active) {
}
