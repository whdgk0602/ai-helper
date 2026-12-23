package com.chaenggyeodeurim.medication;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** 부모님이 받는 카카오톡 메시지 문구와, 메시지·확인 화면이 함께 쓰는 표기. */
final class ReminderText {

    /** 카카오 텍스트 템플릿의 최대 길이. */
    static final int MAX_LENGTH = 200;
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
        return build(childName == null ? null : shorten(childName), summarize(medNames), several);
    }

    private static String build(String childName, String meds, boolean several) {
        String sender = childName == null || childName.isBlank() ? "" : childName + " 님이 부탁한 약 알림이에요.\n";
        return sender + meds + " 드실 시간이에요.\n약을 " + (several ? "모두 " : "")
                + "드신 다음, 아래 버튼을 한 번 눌러 주세요.";
    }

    /** "혈압약 외 2개" */
    static String summarize(List<String> medNames) {
        return shorten(medNames.get(0)) + (medNames.size() > 1 ? " 외 " + (medNames.size() - 1) + "개" : "");
    }

    /** "12월 23일 오전 8시" */
    static String formatTime(LocalDateTime time) {
        String pattern = time.getMinute() == 0 ? "M월 d일 a h시" : "M월 d일 a h시 m분";
        return time.format(DateTimeFormatter.ofPattern(pattern, Locale.KOREAN));
    }

    static String shorten(String name) {
        return name.length() <= SHORT_NAME_LENGTH ? name : name.substring(0, SHORT_NAME_LENGTH) + "…";
    }
}
