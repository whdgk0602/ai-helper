package com.chaenggyeodeurim.parent;

import java.time.LocalDateTime;

public record LinkInviteResponse(String token, LocalDateTime expiresAt) {
}
