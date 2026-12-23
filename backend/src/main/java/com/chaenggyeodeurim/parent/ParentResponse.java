package com.chaenggyeodeurim.parent;

public record ParentResponse(Long id, String name, String phone, boolean kakaoLinked) {

    public static ParentResponse from(Parent parent) {
        return new ParentResponse(parent.getId(), parent.getName(), parent.getPhone(),
                parent.isKakaoLinked());
    }
}
