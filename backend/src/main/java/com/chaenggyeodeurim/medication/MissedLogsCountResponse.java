package com.chaenggyeodeurim.medication;

import java.util.List;

/**
 * 최근 7일 미응답 요약. latestScheduleId는 가장 최근 미응답 기록의 스케줄(없으면 null)로,
 * 대시보드의 미응답 띠가 이동할 이력 화면을 정한다.
 * today*는 오늘 진행 상황으로, 전부 완료된 날에만 "모두 확인"을 보여주는 데 쓴다.
 * todayTotal에는 아직 예정 시각이 안 돼 기록이 없는 스케줄도 포함한다.
 * parents는 같은 자료를 부모님별로 나눈 것으로, 오늘 예정이 있는 분만 들어 있다.
 */
public record MissedLogsCountResponse(
        long count, Long latestScheduleId, long todayTotal, long todayCompleted, long todayFailed,
        List<ParentTodayResponse> parents) {
}
