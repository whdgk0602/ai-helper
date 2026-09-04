import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { apiRequest } from './client';

let receivedAuthHeader: string | null = null;

const server = setupServer(
  http.get('/api/ping', ({ request }) => {
    receivedAuthHeader = request.headers.get('Authorization');
    return HttpResponse.json({ ok: true });
  })
);

beforeAll(() => server.listen());
afterEach(() => {
  server.resetHandlers();
  receivedAuthHeader = null;
});
afterAll(() => server.close());

describe('apiRequest', () => {
  beforeEach(() => localStorage.clear());

  it('attaches the stored token as a Bearer Authorization header', async () => {
    localStorage.setItem(
      'chaenggyeodeurim.currentUser',
      JSON.stringify({ id: 1, kakaoId: 'kakao-1', name: '김보호', email: null, token: 'abc123' })
    );

    await apiRequest('/ping');

    expect(receivedAuthHeader).toBe('Bearer abc123');
  });

  it('sends no Authorization header when not logged in', async () => {
    await apiRequest('/ping');

    expect(receivedAuthHeader).toBeNull();
  });

  it('clears the stored session on a 401 response', async () => {
    server.use(http.get('/api/ping', () => new HttpResponse(null, { status: 401 })));
    localStorage.setItem(
      'chaenggyeodeurim.currentUser',
      JSON.stringify({ id: 1, kakaoId: 'kakao-1', name: '김보호', email: null, token: 'expired-token' })
    );

    await expect(apiRequest('/ping')).rejects.toThrow();

    expect(localStorage.getItem('chaenggyeodeurim.currentUser')).toBeNull();
  });
});
