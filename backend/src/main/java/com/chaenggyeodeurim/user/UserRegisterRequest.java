package com.chaenggyeodeurim.user;

import jakarta.validation.constraints.NotBlank;

public record UserRegisterRequest(
        @NotBlank String kakaoId,
        @NotBlank String name,
        String email
) {
}
