import { render, screen, waitFor } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import App from './App';

const server = setupServer(
  http.get('/api/users/1/parents', () =>
    HttpResponse.json([{ id: 10, name: '엄마', kakaoTestUserId: null, phone: null, kakaoLinked: true }])
  ),
  http.get('/api/parents/10/schedules', () => HttpResponse.json([])),
  http.get('/api/users/1/missed-logs-count', () => HttpResponse.json({ count: 0 }))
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

    await waitFor(() => expect(screen.getByText('엄마')).toBeInTheDocument());
    expect(screen.getByText('부모님 목록')).toBeInTheDocument();
    expect(screen.getByText(/김보호님/)).toBeInTheDocument();
  });

  it('shows the login page for an unauthenticated visitor at /', () => {
    render(<App />);
    expect(screen.getByText('카카오로 시작하기')).toBeInTheDocument();
  });
});
