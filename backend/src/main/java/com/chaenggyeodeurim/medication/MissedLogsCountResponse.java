package com.chaenggyeodeurim.medication;

/**
 * 최근 7일 미응답 요약. latestScheduleId는 가장 최근 미응답 기록의 스케줄(없으면 null)로,
 * 대시보드의 미응답 띠가 이동할 이력 화면을 정한다.
 */
public record MissedLogsCountResponse(long count, Long latestScheduleId) {
}
