import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { renderRoute } from '../test/renderWithProviders';
import { ParentsPage } from './ParentsPage';

type P = { id: number; name: string; phone: string | null; kakaoLinked: boolean };
const initial = (): P[] => [
  { id: 10, name: '김영숙', phone: '010-1234-5678', kakaoLinked: true },
  { id: 11, name: '박정호', phone: null, kakaoLinked: false },
];
let parents = initial();
let nextId = 12;
const noMissed = () => ({
  count: 0, latestScheduleId: null as number | null, todayTotal: 1, todayCompleted: 1, todayFailed: 0,
  parents: undefined as object[] | undefined,
});
let missed = noMissed();

const server = setupServer(
  http.get('/api/users/1/parents', () => HttpResponse.json([...parents])),
  http.post('/api/users/1/parents', async ({ request }) => {
    const body = (await request.json()) as { name: string; phone?: string };
    const created = { id: nextId++, name: body.name, phone: body.phone ?? null, kakaoLinked: false };
    parents.push(created);
    return HttpResponse.json(created);
  }),
  http.delete('/api/parents/:id', ({ params }) => {
    parents = parents.filter((p) => p.id !== Number(params.id));
    return new HttpResponse(null, { status: 204 });
  }),
  http.get('/api/parents/10/schedules', () =>
    HttpResponse.json([
      { id: 1, medName: '혈압약', reminderTime: '08:00', daysOfWeek: ['MONDAY'], active: true },
      { id: 2, medName: '영양제', reminderTime: '13:00', daysOfWeek: ['MONDAY'], active: true },
    ])
  ),
  http.get('/api/parents/:id/schedules', () => HttpResponse.json([])),
  http.get('/api/users/1/missed-logs-count', () => HttpResponse.json(missed))
);

beforeAll(() => server.listen());
afterEach(() => {
  server.resetHandlers();
  parents = initial();
  nextId = 12;
  missed = noMissed();
});
afterAll(() => server.close());

const renderPage = () => renderRoute(<ParentsPage />, { path: '/parents', url: '/parents' });

describe('ParentsPage', () => {
  beforeEach(() => localStorage.clear());

  it('lists parents with phone, Kakao link status and schedule count', async () => {
    renderPage();

    const kim = await screen.findByRole('article', { name: '김영숙' });
    expect(within(kim).getByText('010-1234-5678')).toBeInTheDocument();
    expect(within(kim).getByText('카카오 연동됨')).toBeInTheDocument();
    expect(await within(kim).findByRole('link', { name: '복약 스케줄 2개' })).toBeInTheDocument();

    const park = screen.getByRole('article', { name: '박정호' });
    expect(within(park).getByText('전화번호 없음')).toBeInTheDocument();
    expect(within(park).getByText('카카오 미연동')).toBeInTheDocument();
    expect(within(park).getByRole('button', { name: '박정호 님께 연동 링크 보내기' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: '부모님 2' })).toBeInTheDocument();
  });

  it('gives parents rotating icons in registration order', async () => {
    renderPage();
    const kim = await screen.findByRole('article', { name: '김영숙' });
    const park = screen.getByRole('article', { name: '박정호' });
    const src = (el: HTMLElement) => el.querySelector('img')!.getAttribute('src');
    expect(src(kim)).toBeTruthy();
    expect(src(kim)).not.toBe(src(park));
  });

  it('shows the large missed band linking to the latest missed schedule', async () => {
    missed = { ...noMissed(), count: 1, latestScheduleId: 7 };
    renderPage();

    const band = await screen.findByRole('link', { name: /미응답 1건/ });
    expect(band).toHaveAttribute('href', '/schedules/7/logs');
  });

  it('shows the all-clear band when there is nothing missed', async () => {
    renderPage();
    expect(await screen.findByText('오늘 예정된 복약 모두 확인')).toBeInTheDocument();
  });

  it.each([
    ['남은 약이 있을 때', { todayTotal: 3, todayCompleted: 1 }, '오늘 3번 중 1번 완료'],
    ['발송에 실패했을 때', { todayTotal: 2, todayCompleted: 1, todayFailed: 1 }, '발송 실패 1건'],
    ['예정이 없을 때', { todayTotal: 0, todayCompleted: 0 }, '오늘 예정된 복약 없음'],
  ])('does not claim everything was taken: %s', async (_name, today, expected) => {
    missed = { ...noMissed(), ...today };
    renderPage();
    expect(await screen.findByText(expected)).toBeInTheDocument();
    expect(screen.queryByText(/다 챙겨 드셨어요/)).not.toBeInTheDocument();
    expect(screen.queryByText('오늘 예정된 복약 모두 확인')).not.toBeInTheDocument();
  });

  it('hides the band when an older backend does not send today\'s progress', async () => {
    server.use(http.get('/api/users/1/missed-logs-count', () => HttpResponse.json({ count: 0, latestScheduleId: null })));
    renderPage();

    await screen.findByRole('article', { name: '김영숙' });
    await waitFor(() => expect(screen.queryByRole('status', { name: /미응답 건수/ })).not.toBeInTheDocument());
    expect(screen.queryByText(/다 챙겨 드셨어요/)).not.toBeInTheDocument();
  });

  it('hides the band instead of claiming all-clear when the count fails to load', async () => {
    server.use(http.get('/api/users/1/missed-logs-count', () => new HttpResponse(null, { status: 500 })));
    renderPage();

    await screen.findByRole('article', { name: '김영숙' });
    await waitFor(() => expect(screen.queryByRole('status', { name: /미응답 건수/ })).not.toBeInTheDocument());
    expect(screen.queryByText('오늘 예정된 복약 모두 확인')).not.toBeInTheDocument();
  });

  it('registers a parent from the sheet and requires a name', async () => {
    const user = userEvent.setup();
    renderPage();
    await screen.findByRole('article', { name: '김영숙' });

    await user.click(screen.getByRole('button', { name: '부모님 등록' }));
    const sheet = screen.getByRole('dialog', { name: '어떤 분을 챙겨드릴까요?' });
    await user.click(within(sheet).getByRole('button', { name: '등록하기' }));
    expect(within(sheet).getByText('이름을 입력해 주세요')).toBeInTheDocument();
    expect(within(sheet).getByLabelText(/이름/)).toHaveAttribute('aria-invalid', 'true');

    await user.type(within(sheet).getByLabelText(/이름/), '이순자');
    await user.type(within(sheet).getByLabelText(/전화번호/), '010-2222-3333');
    await user.click(within(sheet).getByRole('button', { name: '등록하기' }));

    expect(await screen.findByRole('article', { name: '이순자' })).toBeInTheDocument();
    expect(screen.getByText('010-2222-3333')).toBeInTheDocument();
  });

  it('asks for confirmation with the real schedule count before deleting', async () => {
    const user = userEvent.setup();
    renderPage();
    const kim = await screen.findByRole('article', { name: '김영숙' });
    await within(kim).findByRole('link', { name: '복약 스케줄 2개' });

    await user.click(within(kim).getByRole('button', { name: '김영숙 삭제' }));
    const sheet = screen.getByRole('dialog', { name: '김영숙 님을 삭제할까요?' });
    expect(within(sheet).getByText(/복약 스케줄 2개와 복용 이력이/)).toBeInTheDocument();
    expect(within(sheet).getByRole('button', { name: '그대로 두기' })).toHaveFocus();

    await user.click(within(sheet).getByRole('button', { name: '삭제하기' }));

    await waitFor(() => expect(screen.queryByRole('article', { name: '김영숙' })).not.toBeInTheDocument());
  });

  it('keeps the parent when the deletion is cancelled', async () => {
    const user = userEvent.setup();
    renderPage();
    const park = await screen.findByRole('article', { name: '박정호' });

    await user.click(within(park).getByRole('button', { name: '박정호 삭제' }));
    await user.click(screen.getByRole('button', { name: '그대로 두기' }));

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(screen.getByRole('article', { name: '박정호' })).toBeInTheDocument();
  });

  it('shows the empty state when no parents are registered', async () => {
    parents = [];
    renderPage();
    expect(await screen.findByRole('heading', { name: '어떤 분을 챙겨드릴까요?' })).toBeInTheDocument();
  });

  it('shows a retryable error when the list fails to load', async () => {
    server.use(http.get('/api/users/1/parents', () => new HttpResponse(null, { status: 500 })));
    renderPage();

    expect(await screen.findByText(/불러오지 못했어요/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '다시 불러오기' })).toBeInTheDocument();
  });

  it('shows the network screen when the server cannot be reached', async () => {
    server.use(http.get('/api/users/1/parents', () => HttpResponse.error()));
    renderPage();

    expect(await screen.findByText(/인터넷 연결이/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '다시 시도' })).toBeInTheDocument();
  });

  describe('today per parent', () => {
    const today = (total: number, completed: number, missedToday: number, failed: number, parentId = 10) => ({
      parentId, total, completed, missed: missedToday, failed,
    });

    it.each([
      ['미응답이 먼저', today(3, 1, 1, 1), '오늘 미응답 1건'],
      ['발송 실패', today(2, 1, 0, 1), '오늘 발송 실패 1건'],
      ['모두 완료', today(2, 2, 0, 0), '오늘 약을 다 드셨어요'],
      ['남은 약', today(3, 1, 0, 0), '오늘 3번 중 1번 완료'],
    ])('shows %s', async (_name, entry, expected) => {
      missed = { ...noMissed(), parents: [entry] };
      renderPage();
      const kim = await screen.findByRole('article', { name: '김영숙' });
      expect(await within(kim).findByText(expected)).toBeInTheDocument();
      const park = screen.getByRole('article', { name: '박정호' });
      expect(within(park).getByText('오늘 예정된 약이 없어요')).toBeInTheDocument();
    });

    it('offers a call button only when a dose was missed and a number is known', async () => {
      missed = { ...noMissed(), parents: [today(1, 0, 1, 0), today(1, 0, 1, 0, 11)] };
      renderPage();
      const kim = await screen.findByRole('article', { name: '김영숙' });
      expect(await within(kim).findByRole('link', { name: '김영숙 님께 전화하기' })).toHaveAttribute(
        'href',
        'tel:01012345678'
      );
      const park = screen.getByRole('article', { name: '박정호' });
      expect(within(park).queryByRole('link', { name: /전화하기/ })).not.toBeInTheDocument();
    });

    it('says nothing about today when the summary fails to load', async () => {
      server.use(http.get('/api/users/1/missed-logs-count', () => new HttpResponse(null, { status: 500 })));
      renderPage();
      const kim = await screen.findByRole('article', { name: '김영숙' });
      await within(kim).findByText('카카오 연동됨');
      expect(within(kim).queryByText(/^오늘/)).not.toBeInTheDocument();
    });
  });

  describe('response rate', () => {
    it('shows how often the parent answered, never rounding up to 100%', async () => {
      server.use(
        http.get('/api/users/1/response-rates', () => HttpResponse.json([{ parentId: 10, sent: 250, answered: 249 }]))
      );
      renderPage();
      const kim = await screen.findByRole('article', { name: '김영숙' });
      expect(await within(kim).findByText('최근 30일 알림 250번 중 249번 답하셨어요 (99%)')).toBeInTheDocument();
      const park = screen.getByRole('article', { name: '박정호' });
      expect(within(park).queryByText(/최근 30일/)).not.toBeInTheDocument();
    });

    it('is hidden when it cannot be loaded', async () => {
      server.use(http.get('/api/users/1/response-rates', () => new HttpResponse(null, { status: 500 })));
      renderPage();
      await screen.findByRole('article', { name: '김영숙' });
      expect(screen.queryByText(/최근 30일/)).not.toBeInTheDocument();
    });
  });

  describe('link invite', () => {
    const linkUrl = `${window.location.origin}/link/tok-1`;
    beforeEach(() => {
      server.use(
        http.post('/api/parents/:id/link-invite', () =>
          HttpResponse.json({ token: 'tok-1', expiresAt: '2026-12-30T10:00:00' })
        )
      );
    });
    afterEach(() => {
      Reflect.deleteProperty(navigator, 'share');
    });

    it('creates a link the child can copy', async () => {
      const user = userEvent.setup();
      renderPage();
      await user.click(await screen.findByRole('button', { name: '박정호 님께 연동 링크 보내기' }));

      expect(await screen.findByLabelText('연동 링크')).toHaveValue(linkUrl);
      expect(screen.queryByRole('button', { name: '공유하기' })).not.toBeInTheDocument();
      await user.click(screen.getByRole('button', { name: '복사하기' }));
      expect(await screen.findByText('복사했어요. 부모님께 보내 주세요.')).toBeInTheDocument();
      expect(await navigator.clipboard.readText()).toContain(linkUrl);
    });

    it('shares through the phone when it can', async () => {
      const share = vi.fn().mockResolvedValue(undefined);
      Object.defineProperty(navigator, 'share', { value: share, configurable: true });
      const user = userEvent.setup();
      renderPage();
      await user.click(await screen.findByRole('button', { name: '박정호 님께 연동 링크 보내기' }));
      await user.click(await screen.findByRole('button', { name: '공유하기' }));

      expect(share).toHaveBeenCalledWith({ text: expect.stringContaining('박정호 님'), url: linkUrl });
    });

    it('says so when the link cannot be created', async () => {
      server.use(http.post('/api/parents/:id/link-invite', () => new HttpResponse(null, { status: 500 })));
      const user = userEvent.setup();
      renderPage();
      await user.click(await screen.findByRole('button', { name: '박정호 님께 연동 링크 보내기' }));

      expect(await screen.findByText(/링크를 만들지 못했어요/)).toBeInTheDocument();
    });

    it('offers a linked parent a new link only after a failed send', async () => {
      missed = { ...noMissed(), parents: [{ parentId: 10, total: 1, completed: 0, missed: 0, failed: 1 }] };
      renderPage();
      expect(await screen.findByRole('button', { name: '김영숙 님께 연동 링크 다시 보내기' })).toBeInTheDocument();
    });
  });

  describe('missed alert', () => {
    const answer = (body: object) =>
      server.use(http.get('/api/users/1/missed-alert', () => HttpResponse.json(body)));

    it('offers to turn alerts on through Kakao consent', async () => {
      answer({ enabled: false, failed: false });
      renderPage();
      const href = (await screen.findByRole('link', { name: '알림 받기' })).getAttribute('href')!;
      const params = new URL(href).searchParams;
      expect(params.get('scope')).toBe('talk_message');
      expect(params.get('state')).toBe('alerts');
      expect(params.get('redirect_uri')).toMatch(/\/oauth\/callback$/);
    });

    it('turns alerts off', async () => {
      let enabled = true;
      server.use(
        http.get('/api/users/1/missed-alert', () => HttpResponse.json({ enabled, failed: false })),
        http.delete('/api/users/1/missed-alert', () => {
          enabled = false;
          return new HttpResponse(null, { status: 204 });
        })
      );
      const user = userEvent.setup();
      renderPage();
      await user.click(await screen.findByRole('button', { name: '미응답 알림 끄기' }));
      expect(await screen.findByRole('link', { name: '알림 받기' })).toBeInTheDocument();
    });

    it('asks to reconnect after a failed alert', async () => {
      answer({ enabled: true, failed: true });
      renderPage();
      expect(await screen.findByText(/마지막 알림을 보내지 못했어요/)).toBeInTheDocument();
      expect(screen.getByRole('link', { name: '다시 연결하기' })).toBeInTheDocument();
    });
  });
});
