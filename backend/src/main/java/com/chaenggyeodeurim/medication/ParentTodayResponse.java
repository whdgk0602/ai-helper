package com.chaenggyeodeurim.medication;

/** 부모님 한 분의 오늘 현황. missed는 답이 없는 건수, failed는 알림을 보내지 못한 건수. */
public record ParentTodayResponse(Long parentId, long total, long completed, long missed, long failed) {
}
