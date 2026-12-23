import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { renderRoute } from '../test/renderWithProviders';
import { LogsPage } from './LogsPage';

function dayKey(offset: number) {
  const d = new Date();
  d.setDate(d.getDate() + offset);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}
const at = (offset: number, time: string) => `${dayKey(offset)}T${time}:00`;

const ALL = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'];
const schedule = {
  id: 20, medName: '혈압약', reminderTime: '08:00', daysOfWeek: ALL, active: true, parentId: 10, parentName: '김영숙',
};
const recentLogs = [
  { id: 1, scheduledAt: at(0, '08:00'), respondedAt: null, status: 'PENDING', sendFailureReason: null },
  { id: 2, scheduledAt: at(-1, '08:00'), respondedAt: null, status: 'MISSED', sendFailureReason: null },
  { id: 3, scheduledAt: at(-2, '08:00'), respondedAt: null, status: 'MISSED', sendFailureReason: '카카오 연결이 끊겨 보내지 못했어요' },
  { id: 4, scheduledAt: at(-3, '08:00'), respondedAt: at(-3, '08:12'), status: 'COMPLETED', sendFailureReason: null },
];
let logs: unknown[] = recentLogs;

const server = setupServer(
  http.get('/api/schedules/20', () => HttpResponse.json(schedule)),
  http.get('/api/schedules/20/logs', () => HttpResponse.json(logs)),
  http.get('/api/users/1/missed-logs-count', () => HttpResponse.json({ count: 1, latestScheduleId: 20, todayTotal: 1, todayCompleted: 1, todayFailed: 0 }))
);

beforeAll(() => server.listen());
afterEach(() => {
  server.resetHandlers();
  logs = recentLogs;
});
afterAll(() => server.close());

const renderPage = () => renderRoute(<LogsPage />, { path: '/schedules/:scheduleId/logs', url: '/schedules/20/logs' });

describe('LogsPage', () => {
  beforeEach(() => localStorage.clear());

  it('shows the schedule title, breadcrumb and every status with icon text', async () => {
    renderPage();

    expect(await screen.findByRole('heading', { name: '혈압약' })).toBeInTheDocument();
    expect(screen.getByText('매일 08:00')).toBeInTheDocument();
    const nav = screen.getByRole('navigation', { name: '현재 위치' });
    expect(within(nav).getByRole('link', { name: '김영숙' })).toHaveAttribute('href', '/parents/10/schedules');

    const timeline = screen.getByRole('list', { name: /복용 기록/ });
    expect(within(timeline).getByText('대기중')).toBeInTheDocument();
    expect(within(timeline).getByText('답을 기다리고 있어요')).toBeInTheDocument();
    expect(within(timeline).getByText('미응답')).toBeInTheDocument();
    expect(within(timeline).getByText('1시간 동안 답이 없었어요')).toBeInTheDocument();
    expect(within(timeline).getByText('발송 실패')).toBeInTheDocument();
    expect(within(timeline).getByText('카카오 연결이 끊겨 보내지 못했어요')).toBeInTheDocument();
    expect(within(timeline).getByText('복용 완료')).toBeInTheDocument();
    expect(within(timeline).getByText('08:12')).toBeInTheDocument();
    expect(within(timeline).getByText(/^오늘 \d+월/)).toBeInTheDocument();
    expect(within(timeline).getByText(/^어제 \d+월/)).toBeInTheDocument();
  });

  it('summarizes the last 7 days without counting pending', async () => {
    renderPage();
    const week = await screen.findByRole('region', { name: '최근 7일' });

    const value = (label: string) => within(week).getByText(label, { selector: 'dt' }).closest('div')!.querySelector('dd')!.textContent;
    expect(value('미응답')).toBe('1건');
    expect(value('실패')).toBe('1건');
    expect(value('완료')).toBe('1건');
    expect(within(week).getByRole('img').getAttribute('aria-label')).toMatch(/알림 없음.*오늘 대기중$/);
  });

  it('pages older records with "이전 기록 더 보기"', async () => {
    logs = Array.from({ length: 9 }, (_, i) => ({
      id: 100 + i, scheduledAt: at(-i, '08:00'), respondedAt: at(-i, '08:05'), status: 'COMPLETED', sendFailureReason: null,
    }));
    const user = userEvent.setup();
    renderPage();

    const timeline = await screen.findByRole('list', { name: /복용 기록/ });
    expect(within(timeline).getAllByRole('listitem')).toHaveLength(7);

    await user.click(screen.getByRole('button', { name: '이전 기록 더 보기' }));

    expect(within(timeline).getAllByRole('listitem')).toHaveLength(9);
    expect(screen.queryByRole('button', { name: '이전 기록 더 보기' })).not.toBeInTheDocument();
  });

  it('shows the empty state with the next reminder time', async () => {
    logs = [];
    renderPage();
    expect(await screen.findByText('아직 기록이 없어요')).toBeInTheDocument();
    expect(screen.getByText(/첫 알림은 (오늘|내일) 08:00에 보내요/)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: '스케줄 보기' })).toHaveAttribute('href', '/parents/10/schedules');
  });

  it('reassures the user when the history fails to load', async () => {
    server.use(http.get('/api/schedules/20/logs', () => new HttpResponse(null, { status: 500 })));
    renderPage();
    expect(await screen.findByText(/약을 안 드셨다는 뜻은 아니에요/)).toBeInTheDocument();
  });

  it('refreshes the history every minute and keeps it when a refresh fails', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    try {
      renderPage();
      expect(await screen.findByText('답을 기다리고 있어요')).toBeInTheDocument();

      logs = [{ ...recentLogs[0], status: 'COMPLETED', respondedAt: at(0, '08:03') }];
      await vi.advanceTimersByTimeAsync(60_000);
      expect(await screen.findByText('08:03')).toBeInTheDocument();

      let failed = false;
      server.use(
        http.get('/api/schedules/20/logs', () => {
          failed = true;
          return new HttpResponse(null, { status: 500 });
        })
      );
      await vi.advanceTimersByTimeAsync(60_000);
      await waitFor(() => expect(failed).toBe(true));
      await vi.advanceTimersByTimeAsync(500);
      expect(screen.getByText('08:03')).toBeInTheDocument();
    } finally {
      vi.useRealTimers();
    }
  });
});
