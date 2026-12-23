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

/** 발송 실패는 별도 상태값이 아니라, 완료되지 않았고 실패 사유가 남은 기록입니다. 부모님의 미응답과 구분합니다. */
export function resolveStatus(log: MedicationLog): LogStatus {
  if (log.status === 'COMPLETED') return 'taken';
  if (log.sendFailureReason) return 'failed';
  return log.status === 'MISSED' ? 'missed' : 'pending';
}

export interface MissedSummary {
  /** 최근 7일(오늘 포함) 미응답 건수 */
  count: number;
  /** 가장 최근 미응답이 있는 스케줄. 미응답 띠를 누르면 이 스케줄의 이력으로 갑니다 */
  latestScheduleId: number | null;
  /** 오늘 예정된 전체 건수. 아직 시각이 안 된 약도 포함합니다 */
  todayTotal: number;
  todayCompleted: number;
  todayFailed: number;
  /** 부모님별 오늘 현황. 오늘 예정이 있는 분만 들어 있고, 이전 버전 백엔드에는 없습니다 */
  parents?: ParentToday[];
}

export interface ParentToday {
  parentId: number;
  total: number;
  completed: number;
  missed: number;
  failed: number;
}

/** 화면이 보이는 동안 다시 불러오는 간격. 서버 스케줄러가 1분마다 상태를 바꿉니다. */
export const LIVE_REFRESH = { refetchInterval: 60_000, refetchOnWindowFocus: true } as const;

export type TodayState = 'done' | 'waiting' | 'failed' | 'none';

/** 미응답이 0건일 때의 오늘 상태. 'done'(모두 확인)은 오늘 예정이 전부 복용 완료일 때만입니다. */
export function resolveToday(summary: MissedSummary): TodayState {
  if (summary.todayFailed > 0) return 'failed';
  if (summary.todayTotal === 0) return 'none';
  return summary.todayCompleted === summary.todayTotal ? 'done' : 'waiting';
}

export function listLogs(scheduleId: number): Promise<MedicationLog[]> {
  return apiRequest<MedicationLog[]>(`/schedules/${scheduleId}/logs`);
}

export function getMissedSummary(userId: number): Promise<MissedSummary> {
  return apiRequest<MissedSummary>(`/users/${userId}/missed-logs-count`);
}

export interface ResponseRate {
  parentId: number;
  sent: number;
  answered: number;
}

/** 부모님별 최근 30일 응답률. 보낸 알림이 없는 부모님은 들어 있지 않습니다. */
export function getResponseRates(userId: number): Promise<ResponseRate[]> {
  return apiRequest<ResponseRate[]>(`/users/${userId}/response-rates`);
}
