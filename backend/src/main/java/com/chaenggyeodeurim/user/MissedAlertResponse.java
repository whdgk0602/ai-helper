package com.chaenggyeodeurim.user;

/** failed는 마지막 알림을 보내지 못했다는 뜻으로, 화면에서 다시 연결하도록 안내한다. */
public record MissedAlertResponse(boolean enabled, boolean failed) {

    static MissedAlertResponse from(User user) {
        return new MissedAlertResponse(user.isMissedAlertEnabled(), user.isMissedAlertFailed());
    }
}
