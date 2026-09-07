import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { SchedulesPage } from './SchedulesPage';

let schedules = [{ id: 20, medName: '혈압약', reminderTime: '08:00', daysOfWeek: ['MONDAY'], active: true }];
let nextId = 21;

const server = setupServer(
  http.get('/api/parents/10/schedules', () => HttpResponse.json([...schedules])),
  http.post('/api/parents/10/schedules', async ({ request }) => {
    const body = (await request.json()) as { medName: string; reminderTime: string; daysOfWeek: string[] };
    const newSchedule = { id: nextId++, ...body, active: true };
    schedules.push(newSchedule);
    return HttpResponse.json(newSchedule);
  }),
  http.patch('/api/schedules/:id/active', async ({ params, request }) => {
    const id = parseInt(params.id as string);
    const body = (await request.json()) as { active: boolean };
    schedules = schedules.map((s) => (s.id === id ? { ...s, active: body.active } : s));
    return new HttpResponse(null, { status: 200 });
  }),
  http.delete('/api/schedules/:id', ({ params }) => {
    const id = parseInt(params.id as string);
    schedules = schedules.filter((s) => s.id !== id);
    return new HttpResponse(null, { status: 204 });
  })
);

beforeAll(() => server.listen());
afterEach(() => {
  server.resetHandlers();
  schedules = [{ id: 20, medName: '혈압약', reminderTime: '08:00', daysOfWeek: ['MONDAY'], active: true }];
  nextId = 21;
});
afterAll(() => server.close());

function renderPage() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={['/parents/10/schedules']}>
        <Routes>
          <Route path="/parents/:parentId/schedules" element={<SchedulesPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>
  );
}

describe('SchedulesPage', () => {
  it('lists existing schedules', async () => {
    renderPage();
    await waitFor(() => expect(screen.getByText(/혈압약/)).toBeInTheDocument());
  });

  it('registers a new schedule', async () => {
    const user = userEvent.setup();
    renderPage();
    await waitFor(() => expect(screen.getByText(/혈압약/)).toBeInTheDocument());

    await user.type(screen.getByPlaceholderText('약 이름'), '영양제');
    // "월" also appears as the existing schedule's day summary, so target the day-toggle
    // button specifically (it's an actual button; the summary text is not).
    await user.click(screen.getByRole('button', { name: '월' }));
    await user.click(screen.getByText('스케줄 등록'));

    await waitFor(() => expect(screen.getByText(/영양제/)).toBeInTheDocument());
  });

  it('toggles a schedule active state', async () => {
    const user = userEvent.setup();
    renderPage();
    await waitFor(() => expect(screen.getByText(/혈압약/)).toBeInTheDocument());

    await user.click(screen.getByText('비활성화'));

    await waitFor(() => expect(screen.getByText('활성화')).toBeInTheDocument());
  });

  it('deletes a schedule', async () => {
    const user = userEvent.setup();
    renderPage();
    await waitFor(() => expect(screen.getByText(/혈압약/)).toBeInTheDocument());

    await user.click(screen.getByText('삭제'));

    await waitFor(() => expect(screen.queryByText(/혈압약/)).not.toBeInTheDocument());
  });
});
