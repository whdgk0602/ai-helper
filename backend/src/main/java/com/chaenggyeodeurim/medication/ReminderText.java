package com.chaenggyeodeurim.medication;

import java.util.List;

/** 부모님이 받는 카카오톡 메시지 문구. */
final class ReminderText {

    /** 카카오 텍스트 템플릿의 최대 길이. */
    private static final int MAX_LENGTH = 200;
    /** 200자를 넘을 때만 적용하는 이름 길이 제한. */
    private static final int SHORT_NAME_LENGTH = 40;

    private ReminderText() {
    }

    static String compose(String childName, List<String> medNames) {
        boolean several = medNames.size() > 1;
        String text = build(childName, String.join(", ", medNames), several);
        if (text.length() <= MAX_LENGTH) {
            return text;
        }
        String shortened = shorten(medNames.get(0)) + (several ? " 외 " + (medNames.size() - 1) + "개" : "");
        return build(childName == null ? null : shorten(childName), shortened, several);
    }

    private static String build(String childName, String meds, boolean several) {
        String sender = childName == null || childName.isBlank() ? "" : childName + " 님이 부탁한 약 알림이에요.\n";
        return sender + meds + " 드실 시간이에요.\n약을 " + (several ? "모두 " : "")
                + "드신 다음, 아래 버튼을 한 번 눌러 주세요.";
    }

    private static String shorten(String name) {
        return name.length() <= SHORT_NAME_LENGTH ? name : name.substring(0, SHORT_NAME_LENGTH) + "…";
    }
}
