import { act, render, screen, waitFor } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import App from './App';

const server = setupServer(
  http.get('/api/users/1/parents', () =>
    HttpResponse.json([{ id: 10, name: '엄마', kakaoTestUserId: null, phone: null, kakaoLinked: true }])
  ),
  http.get('/api/parents/10/schedules', () => HttpResponse.json([])),
  http.get('/api/users/1/missed-logs-count', () => HttpResponse.json({ count: 0, latestScheduleId: null, todayTotal: 1, todayCompleted: 1, todayFailed: 0 }))
);

beforeAll(() => server.listen());
afterEach(() => server.resetHandlers());
afterAll(() => server.close());

describe('App integration', () => {
  beforeEach(() => {
    localStorage.clear();
    window.history.pushState({}, '', '/');
  });

  it('redirects a logged-in user from / to /parents and loads real parent data', async () => {
    localStorage.setItem(
      'chaenggyeodeurim.currentUser',
      JSON.stringify({ id: 1, kakaoId: 'kakao-1', name: '김보호', email: null })
    );

    render(<App />);

    await waitFor(() => expect(screen.getByRole('article', { name: '엄마' })).toBeInTheDocument());
    expect(screen.getByRole('heading', { name: '부모님 1' })).toBeInTheDocument();
    expect(screen.getByText('김보호 님')).toBeInTheDocument();
  });

  it('shows the login page for an unauthenticated visitor at /', () => {
    render(<App />);
    expect(screen.getByRole('button', { name: '카카오 로그인' })).toBeInTheDocument();
    expect(screen.queryByText('로그인이 만료되었어요')).not.toBeInTheDocument();
  });

  it('sends the user back to login with an expiry notice when the session is rejected', async () => {
    server.use(http.get('/api/users/1/parents', () => new HttpResponse(null, { status: 401 })));
    localStorage.setItem(
      'chaenggyeodeurim.currentUser',
      JSON.stringify({ id: 1, kakaoId: 'kakao-1', name: '김보호', email: null, token: 'old' })
    );

    render(<App />);

    expect(await screen.findByText('로그인이 만료되었어요')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '카카오 로그인' })).toBeInTheDocument();
    expect(localStorage.getItem('chaenggyeodeurim.currentUser')).toBeNull();
    await act(async () => {});
  });
});
