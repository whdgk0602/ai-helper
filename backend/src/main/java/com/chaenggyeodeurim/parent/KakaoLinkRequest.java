package com.chaenggyeodeurim.parent;

import jakarta.validation.constraints.NotBlank;

public record KakaoLinkRequest(
        @NotBlank String code,
        @NotBlank String redirectUri
) {
}
