import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { renderRoute } from '../test/renderWithProviders';
import { SchedulesPage } from './SchedulesPage';

type S = { id: number; medName: string; reminderTime: string; daysOfWeek: string[]; active: boolean; ended?: boolean };
const ALL = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'];
const initial = (): S[] => [
  { id: 20, medName: '혈압약', reminderTime: '08:00', daysOfWeek: ALL, active: true },
  { id: 21, medName: '감기약', reminderTime: '19:00', daysOfWeek: ['MONDAY', 'WEDNESDAY', 'FRIDAY'], active: false },
];
let schedules = initial();
let nextId = 22;

const server = setupServer(
  http.get('/api/users/1/parents', () =>
    HttpResponse.json([{ id: 10, name: '김영숙', kakaoTestUserId: null, phone: null, kakaoLinked: true }])
  ),
  http.get('/api/parents/10/schedules', () => HttpResponse.json([...schedules])),
  http.post('/api/parents/10/schedules', async ({ request }) => {
    const body = (await request.json()) as Omit<S, 'id' | 'active'>;
    const created = { id: nextId++, ...body, active: true };
    schedules.push(created);
    return HttpResponse.json(created);
  }),
  http.patch('/api/schedules/:id/active', async ({ params, request }) => {
    const body = (await request.json()) as { active: boolean };
    schedules = schedules.map((s) => (s.id === Number(params.id) ? { ...s, active: body.active } : s));
    return new HttpResponse(null, { status: 200 });
  }),
  http.patch('/api/schedules/:id', async ({ params, request }) => {
    const body = (await request.json()) as Omit<S, 'id' | 'active'>;
    schedules = schedules.map((s) => (s.id === Number(params.id) ? { ...s, ...body } : s));
    return HttpResponse.json(schedules.find((s) => s.id === Number(params.id)));
  }),
  http.post('/api/schedules/:id/end', ({ params }) => {
    schedules = schedules.map((s) => (s.id === Number(params.id) ? { ...s, active: false, ended: true } : s));
    return new HttpResponse(null, { status: 204 });
  }),
  http.delete('/api/schedules/:id', ({ params }) => {
    schedules = schedules.filter((s) => s.id !== Number(params.id));
    return new HttpResponse(null, { status: 204 });
  }),
  http.get('/api/users/1/missed-logs-count', () => HttpResponse.json({ count: 0, latestScheduleId: null, todayTotal: 1, todayCompleted: 1, todayFailed: 0 }))
);

beforeAll(() => server.listen());
afterEach(() => {
  server.resetHandlers();
  schedules = initial();
  nextId = 22;
});
afterAll(() => server.close());

const renderPage = () =>
  renderRoute(<SchedulesPage />, { path: '/parents/:parentId/schedules', url: '/parents/10/schedules' });

describe('SchedulesPage', () => {
  beforeEach(() => localStorage.clear());

  it('lists schedules with time, days summary and on/off state', async () => {
    renderPage();

    const bp = await screen.findByRole('article', { name: '혈압약' });
    expect(within(bp).getByText('08:00')).toBeInTheDocument();
    expect(within(bp).getByText('매일')).toBeInTheDocument();
    expect(within(bp).getByRole('switch', { name: '혈압약 알림' })).toHaveAttribute('aria-checked', 'true');

    const cold = screen.getByRole('article', { name: '감기약' });
    expect(within(cold).getByText('월·수·금')).toBeInTheDocument();
    expect(within(cold).getByText('꺼짐')).toBeInTheDocument();
    expect(cold).toHaveClass('is-off');
    expect(within(cold).getByRole('link', { name: /복용 이력/ })).toHaveAttribute('href', '/schedules/21/logs');
  });

  it('shows the parent name in the breadcrumb with a back link to the list', async () => {
    renderPage();
    const nav = screen.getByRole('navigation', { name: '현재 위치' });
    expect(await within(nav).findByText('김영숙')).toHaveAttribute('aria-current', 'page');
    expect(within(nav).getByRole('link', { name: '뒤로 가기' })).toHaveAttribute('href', '/parents');
  });

  it('registers a schedule; register stays disabled until a day is picked', async () => {
    const user = userEvent.setup();
    renderPage();
    await screen.findByRole('article', { name: '혈압약' });

    await user.click(screen.getByRole('button', { name: '스케줄 등록' }));
    const sheet = screen.getByRole('dialog', { name: '언제 어떤 약을 드시나요?' });
    await user.type(within(sheet).getByLabelText('약 이름'), '관절 영양제');
    expect(within(sheet).getByText('요일을 하나 이상 골라 주세요')).toBeInTheDocument();
    expect(within(sheet).getByRole('button', { name: '등록하기' })).toBeDisabled();

    for (const day of ['월', '수', '금']) {
      await user.click(within(sheet).getByRole('button', { name: day }));
    }
    expect(within(sheet).getByRole('button', { name: '월' })).toHaveAttribute('aria-pressed', 'true');
    expect(within(sheet).getByText('월·수·금요일 08:00에 알려드려요')).toBeInTheDocument();

    await user.click(within(sheet).getByRole('button', { name: '등록하기' }));

    expect(await screen.findByRole('article', { name: '관절 영양제' })).toBeInTheDocument();
  });

  it('toggles a schedule off immediately', async () => {
    const user = userEvent.setup();
    renderPage();
    const toggle = await screen.findByRole('switch', { name: '혈압약 알림' });

    await user.click(toggle);

    expect(screen.getByRole('switch', { name: '혈압약 알림' })).toHaveAttribute('aria-checked', 'false');
    await waitFor(() => expect(schedules.find((s) => s.id === 20)?.active).toBe(false));
  });

  it('reverts the toggle when saving fails', async () => {
    server.use(http.patch('/api/schedules/:id/active', () => new HttpResponse(null, { status: 500 })));
    const user = userEvent.setup();
    renderPage();
    const toggle = await screen.findByRole('switch', { name: '혈압약 알림' });

    await user.click(toggle);

    await waitFor(() =>
      expect(screen.getByRole('switch', { name: '혈압약 알림' })).toHaveAttribute('aria-checked', 'true')
    );
  });

  it('shows a single day as "매주 토요일"', async () => {
    schedules = [{ id: 30, medName: '골다공증약', reminderTime: '07:30', daysOfWeek: ['SATURDAY'], active: true }];
    renderPage();
    const med = await screen.findByRole('article', { name: '골다공증약' });
    expect(within(med).getByText('매주 토요일')).toBeInTheDocument();
  });

  it('focuses "그대로 두기" when the delete sheet opens', async () => {
    // 실제 브라우저의 showModal()은 첫 번째 버튼(삭제하기)에 초점을 줍니다. 그 동작을 흉내 냅니다.
    const original = HTMLDialogElement.prototype.showModal;
    HTMLDialogElement.prototype.showModal = function showModal(this: HTMLDialogElement) {
      this.setAttribute('open', '');
      this.querySelector('button')?.focus();
    };
    try {
      const user = userEvent.setup();
      renderPage();
      await user.click(await screen.findByRole('button', { name: '혈압약 종료' }));
      expect(screen.getByRole('button', { name: '그대로 두기' })).toHaveFocus();
    } finally {
      HTMLDialogElement.prototype.showModal = original;
    }
  });

  it('edits a schedule with the current values filled in', async () => {
    const user = userEvent.setup();
    renderPage();
    await user.click(await screen.findByRole('button', { name: '감기약 수정' }));

    const sheet = screen.getByRole('dialog', { name: '감기약 수정' });
    const name = within(sheet).getByLabelText('약 이름');
    expect(name).toHaveValue('감기약');
    expect(within(sheet).getByLabelText('알림 시각')).toHaveValue('19:00');
    expect(within(sheet).getByRole('button', { name: '수' })).toHaveAttribute('aria-pressed', 'true');
    expect(within(sheet).queryByText(/내일부터/)).not.toBeInTheDocument();

    await user.clear(name);
    await user.type(name, '저녁 감기약');
    expect(within(sheet).getByText(/다른 약이라면 새로 등록해 주세요/)).toBeInTheDocument();
    await user.click(within(sheet).getByRole('button', { name: '수' }));
    expect(within(sheet).getByText(/내일부터 적용돼요/)).toBeInTheDocument();
    await user.click(within(sheet).getByRole('button', { name: '저장하기' }));

    const edited = await screen.findByRole('article', { name: '저녁 감기약' });
    expect(within(edited).getByText('월·금')).toBeInTheDocument();
    expect(screen.queryByRole('dialog', { name: '감기약 수정' })).not.toBeInTheDocument();
  });

  it('keeps the edit form open with a message when saving fails', async () => {
    server.use(http.patch('/api/schedules/:id', () => new HttpResponse(null, { status: 500 })));
    const user = userEvent.setup();
    renderPage();
    await user.click(await screen.findByRole('button', { name: '감기약 수정' }));
    await user.click(screen.getByRole('button', { name: '저장하기' }));
    expect(await screen.findByText(/저장하지 못했어요/)).toBeInTheDocument();
  });

  it('ends a schedule and keeps its history under "종료한 약"', async () => {
    const user = userEvent.setup();
    renderPage();
    await user.click(await screen.findByRole('button', { name: '혈압약 종료' }));
    const sheet = screen.getByRole('dialog', { name: '혈압약 알림을 종료할까요?' });
    await user.click(within(sheet).getByRole('button', { name: '종료하기' }));

    expect(await screen.findByText('종료한 약 1개')).toBeInTheDocument();
    expect(screen.queryByRole('article', { name: '혈압약' })).not.toBeInTheDocument();
    expect(screen.getByText('복약 스케줄 1개')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: '혈압약 복용 이력' })).toHaveAttribute('href', '/schedules/20/logs');
  });

  it('permanently deletes an ended schedule after confirmation', async () => {
    schedules = [{ ...initial()[0], active: false, ended: true }];
    const user = userEvent.setup();
    renderPage();
    expect(await screen.findByText('아직 등록한 약이 없어요')).toBeInTheDocument();

    await user.click(screen.getByText('종료한 약 1개'));
    await user.click(screen.getByRole('button', { name: '혈압약 삭제' }));
    const sheet = screen.getByRole('dialog', { name: '혈압약 이력을 삭제할까요?' });
    await user.click(within(sheet).getByRole('button', { name: '삭제하기' }));

    await waitFor(() => expect(screen.queryByText('종료한 약 1개')).not.toBeInTheDocument());
  });

  it('shows the empty state', async () => {
    schedules = [];
    renderPage();
    expect(await screen.findByText('아직 등록한 약이 없어요')).toBeInTheDocument();
  });

  it('shows the forbidden screen for another user’s parent', async () => {
    server.use(
      http.get('/api/parents/10/schedules', () => HttpResponse.json({ error: '접근 권한이 없습니다.' }, { status: 403 }))
    );
    renderPage();
    expect(await screen.findByText('이 화면을 볼 권한이 없어요')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: '내 부모님 목록으로' })).toHaveAttribute('href', '/parents');
  });
});
