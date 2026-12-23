import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { AuthProvider } from '../auth/AuthContext';
import { AppLayout } from './AppLayout';

let missedCount = 0;

const server = setupServer(
  http.get('/api/users/1/missed-logs-count', () => HttpResponse.json({ count: missedCount, latestScheduleId: null, todayTotal: 1, todayCompleted: 1, todayFailed: 0 }))
);

beforeAll(() => server.listen());
afterEach(() => {
  server.resetHandlers();
  missedCount = 0;
});
afterAll(() => server.close());

function renderLayout() {
  localStorage.setItem(
    'chaenggyeodeurim.currentUser',
    JSON.stringify({ id: 1, kakaoId: 'kakao-1', name: '김보호', email: null })
  );
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <MemoryRouter initialEntries={['/']}>
          <Routes>
            <Route element={<AppLayout />}>
              <Route path="/" element={<div>페이지 내용</div>} />
            </Route>
          </Routes>
        </MemoryRouter>
      </AuthProvider>
    </QueryClientProvider>
  );
}

describe('AppLayout', () => {
  beforeEach(() => localStorage.clear());

  it('shows a missed-dose badge when the user has missed logs', async () => {
    missedCount = 2;
    renderLayout();

    await waitFor(() => expect(screen.getByText('미응답 2건')).toBeInTheDocument());
  });

  it('shows no badge when there are no missed logs', async () => {
    missedCount = 0;
    renderLayout();

    await waitFor(() => expect(screen.getByText('페이지 내용')).toBeInTheDocument());
    expect(screen.queryByText(/미응답/)).not.toBeInTheDocument();
  });
});
