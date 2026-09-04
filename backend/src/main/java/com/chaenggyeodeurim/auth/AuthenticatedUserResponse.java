package com.chaenggyeodeurim.auth;

import com.chaenggyeodeurim.user.User;

public record AuthenticatedUserResponse(Long id, String kakaoId, String name, String email, String token) {
    public static AuthenticatedUserResponse from(User user, String token) {
        return new AuthenticatedUserResponse(user.getId(), user.getKakaoId(), user.getName(), user.getEmail(), token);
    }
}
