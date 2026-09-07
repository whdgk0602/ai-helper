import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { LogsPage } from './LogsPage';

const server = setupServer(
  http.get('/api/schedules/20/logs', () =>
    HttpResponse.json([
      { id: 1, scheduledAt: '2026-09-02T08:00:00', respondedAt: '2026-09-02T08:05:00', status: 'COMPLETED', sendFailureReason: null },
      { id: 2, scheduledAt: '2026-09-01T08:00:00', respondedAt: null, status: 'MISSED', sendFailureReason: null },
      { id: 3, scheduledAt: '2026-08-31T08:00:00', respondedAt: null, status: 'PENDING', sendFailureReason: '카카오 계정 미연동' },
      { id: 4, scheduledAt: '2026-08-30T08:00:00', respondedAt: null, status: 'PENDING', sendFailureReason: null },
    ])
  ),
  http.get('/api/schedules/99/logs', () => HttpResponse.json([]))
);

beforeAll(() => server.listen());
afterEach(() => server.resetHandlers());
afterAll(() => server.close());

function renderPage(scheduleId: number) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={[`/schedules/${scheduleId}/logs`]}>
        <Routes>
          <Route path="/schedules/:scheduleId/logs" element={<LogsPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>
  );
}

describe('LogsPage', () => {
  it('shows each log with its status label', async () => {
    renderPage(20);
    await waitFor(() => expect(screen.getByText(/복용 완료/)).toBeInTheDocument());
    // "미응답" also appears in the "최근 7일" summary line, so more than one match is expected here.
    expect(screen.getAllByText(/미응답/).length).toBeGreaterThan(0);
    expect(screen.getByText(/대기중/)).toBeInTheDocument();
    // A PENDING log with a send-failure reason is shown as its own "발송 실패" state,
    // distinct from a plain "대기중" (still-waiting) log — see design spec section 2.
    expect(screen.getByText(/발송 실패/)).toBeInTheDocument();
    expect(screen.getByText(/카카오 계정 미연동/)).toBeInTheDocument();
  });

  it('shows an empty-state message when there are no logs', async () => {
    renderPage(99);
    await waitFor(() => expect(screen.getByText('기록이 없습니다.')).toBeInTheDocument());
  });
});
