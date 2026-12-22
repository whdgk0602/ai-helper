import { apiRequest } from './client';

export interface MedicationLog {
  id: number;
  scheduledAt: string;
  respondedAt: string | null;
  status: 'PENDING' | 'COMPLETED' | 'MISSED';
  sendFailureReason: string | null;
}

/** 화면의 상태 4가지 (디자인 README 4번의 data-status 값). */
export type LogStatus = 'pending' | 'taken' | 'missed' | 'failed';

export const STATUS_LABELS: Record<LogStatus, string> = {
  pending: '대기중',
  taken: '복용 완료',
  missed: '미응답',
  failed: '발송 실패',
};

/** 발송 실패는 별도 상태값이 아니라, 아직 PENDING인데 실패 사유가 남은 기록입니다. */
export function resolveStatus(log: MedicationLog): LogStatus {
  if (log.status === 'COMPLETED') return 'taken';
  if (log.status === 'MISSED') return 'missed';
  return log.sendFailureReason ? 'failed' : 'pending';
}

export interface MissedSummary {
  /** 최근 7일(오늘 포함) 미응답 건수 */
  count: number;
  /** 가장 최근 미응답이 있는 스케줄. 미응답 띠를 누르면 이 스케줄의 이력으로 갑니다 */
  latestScheduleId: number | null;
}

export function listLogs(scheduleId: number): Promise<MedicationLog[]> {
  return apiRequest<MedicationLog[]>(`/schedules/${scheduleId}/logs`);
}

export function getMissedSummary(userId: number): Promise<MissedSummary> {
  return apiRequest<MissedSummary>(`/users/${userId}/missed-logs-count`);
}
