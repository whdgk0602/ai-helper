package com.chaenggyeodeurim.medication;

/** 최근 30일 동안 부모님께 실제로 보낸 메시지 수와, 그중 답하신 수. */
public record ResponseRateResponse(Long parentId, long sent, long answered) {
}
