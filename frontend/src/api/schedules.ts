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

export interface ScheduleDetail extends Schedule {
  parentId: number;
  parentName: string;
}

/** "매일", "월·수·금", 하루만이면 "매주 토요일"처럼 표시합니다. */
export function formatDays(daysOfWeek: string[]): string {
  if (daysOfWeek.length === DAYS_OF_WEEK.length) return '매일';
  if (daysOfWeek.length === 1) return `매주 ${DAY_LABELS[daysOfWeek[0]]}요일`;
  return joinDays(daysOfWeek);
}

/** 등록 폼 안내 문구용: "매일" 또는 "월·수·금요일" */
export function formatDaysSentence(daysOfWeek: string[]): string {
  return daysOfWeek.length === DAYS_OF_WEEK.length ? '매일' : `${joinDays(daysOfWeek)}요일`;
}

function joinDays(daysOfWeek: string[]): string {
  return DAYS_OF_WEEK.filter((d) => daysOfWeek.includes(d))
    .map((d) => DAY_LABELS[d])
    .join('·');
}

export function getSchedule(scheduleId: number): Promise<ScheduleDetail> {
  return apiRequest<ScheduleDetail>(`/schedules/${scheduleId}`);
}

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
