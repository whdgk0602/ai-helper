import { apiRequest } from './client';

export interface MissedAlert {
  enabled: boolean;
  /** 마지막 알림을 보내지 못함. 다시 연결하도록 안내합니다 */
  failed: boolean;
}

export function getMissedAlert(userId: number): Promise<MissedAlert> {
  return apiRequest<MissedAlert>(`/users/${userId}/missed-alert`);
}

export function enableMissedAlert(userId: number, code: string, redirectUri: string): Promise<MissedAlert> {
  return apiRequest<MissedAlert>(`/users/${userId}/missed-alert`, {
    method: 'POST',
    body: JSON.stringify({ code, redirectUri }),
  });
}

export function disableMissedAlert(userId: number): Promise<void> {
  return apiRequest<void>(`/users/${userId}/missed-alert`, { method: 'DELETE' });
}
