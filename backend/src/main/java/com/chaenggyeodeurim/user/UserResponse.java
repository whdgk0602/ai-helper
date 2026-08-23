package com.chaenggyeodeurim.user;

public record UserResponse(Long id, String kakaoId, String name, String email) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getKakaoId(), user.getName(), user.getEmail());
    }
}
