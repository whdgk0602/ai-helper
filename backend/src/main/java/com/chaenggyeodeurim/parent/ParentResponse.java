package com.chaenggyeodeurim.parent;

public record ParentResponse(Long id, String name, String kakaoTestUserId, String phone) {

    public static ParentResponse from(Parent parent) {
        return new ParentResponse(parent.getId(), parent.getName(), parent.getKakaoTestUserId(), parent.getPhone());
    }
}
