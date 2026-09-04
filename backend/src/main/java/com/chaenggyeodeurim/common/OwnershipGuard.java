package com.chaenggyeodeurim.common;

public final class OwnershipGuard {

    private OwnershipGuard() {
    }

    public static void requireOwner(Long resourceOwnerUserId, Long authenticatedUserId) {
        if (!resourceOwnerUserId.equals(authenticatedUserId)) {
            throw new ForbiddenException("접근 권한이 없습니다.");
        }
    }
}
