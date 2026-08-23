package com.chaenggyeodeurim.parent;

import jakarta.validation.constraints.NotBlank;

public record ParentRegisterRequest(
        @NotBlank String name,
        String kakaoTestUserId,
        String phone
) {
}
