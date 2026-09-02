import { apiRequest } from './client';

export interface MedicationLog {
  id: number;
  scheduledAt: string;
  respondedAt: string | null;
  status: 'PENDING' | 'COMPLETED' | 'MISSED';
  sendFailureReason: string | null;
}

export const STATUS_LABELS: Record<MedicationLog['status'], string> = {
  PENDING: '대기중',
  COMPLETED: '복용 완료',
  MISSED: '미응답',
};

export function listLogs(scheduleId: number): Promise<MedicationLog[]> {
  return apiRequest<MedicationLog[]>(`/schedules/${scheduleId}/logs`);
}

export function getMissedCount(userId: number): Promise<{ count: number }> {
  return apiRequest<{ count: number }>(`/users/${userId}/missed-logs-count`);
}
