import { delay, http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { ApiError, apiRequest, configureApi, NetworkError, resetServerStatus, subscribeServerStatus, UNAUTHORIZED_EVENT } from './client';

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
  configureApi({ coldStartMs: 3000, timeoutMs: 60000 });
  resetServerStatus();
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

  it('notifies listeners that the session expired on a 401 response', async () => {
    server.use(http.get('/api/ping', () => new HttpResponse(null, { status: 401 })));
    let notified = false;
    const onExpired = () => (notified = true);
    window.addEventListener(UNAUTHORIZED_EVENT, onExpired);

    await expect(apiRequest('/ping')).rejects.toBeInstanceOf(ApiError);

    window.removeEventListener(UNAUTHORIZED_EVENT, onExpired);
    expect(notified).toBe(true);
  });

  it('keeps the HTTP status on ApiError so screens can tell 403 from other failures', async () => {
    server.use(http.get('/api/ping', () => HttpResponse.json({ error: '접근 권한이 없습니다.' }, { status: 403 })));

    await expect(apiRequest('/ping')).rejects.toMatchObject({ status: 403 });
  });

  it('reports the server as waking when the first request is slow, then ready', async () => {
    configureApi({ coldStartMs: 20, timeoutMs: 1000 });
    server.use(
      http.get('/api/ping', async () => {
        await delay(80);
        return HttpResponse.json({ ok: true });
      })
    );
    const seen: string[] = [];
    const unsubscribe = subscribeServerStatus((status) => seen.push(status));

    await apiRequest('/ping');

    unsubscribe();
    expect(seen).toContain('waking');
    expect(seen[seen.length - 1]).toBe('ready');
  });

  it('does not report waking once the server has answered quickly', async () => {
    configureApi({ coldStartMs: 20, timeoutMs: 1000 });
    await apiRequest('/ping');
    server.use(
      http.get('/api/ping', async () => {
        await delay(80);
        return HttpResponse.json({ ok: true });
      })
    );
    const seen: string[] = [];
    const unsubscribe = subscribeServerStatus((status) => seen.push(status));

    await apiRequest('/ping');

    unsubscribe();
    expect(seen).not.toContain('waking');
  });

  it('fails with NetworkError when the request exceeds the time limit', async () => {
    configureApi({ coldStartMs: 1000, timeoutMs: 30 });
    server.use(
      http.get('/api/ping', async () => {
        await delay(200);
        return HttpResponse.json({ ok: true });
      })
    );

    await expect(apiRequest('/ping')).rejects.toBeInstanceOf(NetworkError);
  });

  it('fails with NetworkError when the network is unreachable', async () => {
    server.use(http.get('/api/ping', () => HttpResponse.error()));

    await expect(apiRequest('/ping')).rejects.toBeInstanceOf(NetworkError);
  });
});
