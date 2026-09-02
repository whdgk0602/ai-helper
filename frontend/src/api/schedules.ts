import { apiRequest } from './client';

export interface Schedule {
  id: number;
  medName: string;
  reminderTime: string;
  daysOfWeek: string[];
  active: boolean;
}

export interface ScheduleRegisterInput {
  medName: string;
  reminderTime: string;
  daysOfWeek: string[];
}

export const DAYS_OF_WEEK = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'] as const;

export const DAY_LABELS: Record<string, string> = {
  MONDAY: '월',
  TUESDAY: '화',
  WEDNESDAY: '수',
  THURSDAY: '목',
  FRIDAY: '금',
  SATURDAY: '토',
  SUNDAY: '일',
};

export function listSchedules(parentId: number): Promise<Schedule[]> {
  return apiRequest<Schedule[]>(`/parents/${parentId}/schedules`);
}

export function registerSchedule(parentId: number, input: ScheduleRegisterInput): Promise<Schedule> {
  return apiRequest<Schedule>(`/parents/${parentId}/schedules`, {
    method: 'POST',
    body: JSON.stringify(input),
  });
}

export function setScheduleActive(scheduleId: number, active: boolean): Promise<void> {
  return apiRequest<void>(`/schedules/${scheduleId}/active`, {
    method: 'PATCH',
    body: JSON.stringify({ active }),
  });
}

export function deleteSchedule(scheduleId: number): Promise<void> {
  return apiRequest<void>(`/schedules/${scheduleId}`, { method: 'DELETE' });
}
