import { render, screen } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import App from '../App';

let body: unknown;
const server = setupServer(
  http.post('/api/parent-links/tok-1', async ({ request }) => {
    body = await request.json();
    return new HttpResponse(null, { status: 204 });
  })
);

beforeAll(() => server.listen());
beforeEach(() => localStorage.clear());
afterEach(() => server.resetHandlers());
afterAll(() => server.close());

/** 부모님은 로그인하지 않으므로 앱 전체 경로 설정으로 확인합니다. */
function openCallback(query: string) {
  window.history.pushState({}, '', `/parents/kakao-callback?${query}`);
  render(<App />);
}

const retryUrl = () => new URL(screen.getByRole('link', { name: '다시 시도하기' }).getAttribute('href')!);

describe('ParentKakaoCallbackPage', () => {
  it('links without a login and tells the parent it is done', async () => {
    openCallback('code=auth-code&state=tok-1');

    expect(await screen.findByText('알림 받을 준비가 끝났어요')).toBeInTheDocument();
    expect(body).toEqual({ code: 'auth-code', redirectUri: `${window.location.origin}/parents/kakao-callback` });
  });

  it('shows why the account was refused and asks for message consent again', async () => {
    server.use(
      http.post('/api/parent-links/tok-1', () => HttpResponse.json({ error: '동의가 필요해요.' }, { status: 403 }))
    );
    openCallback('code=auth-code&state=tok-1');

    expect(await screen.findByText('동의가 필요해요.')).toBeInTheDocument();
    expect(retryUrl().searchParams.get('scope')).toBe('talk_message');
    expect(retryUrl().searchParams.get('state')).toBe('tok-1');
  });

  it('lets the parent try again after closing the consent screen', () => {
    openCallback('error=access_denied&state=tok-1');

    expect(screen.getByText('연동하지 못했어요')).toBeInTheDocument();
    expect(retryUrl().searchParams.get('scope')).toBeNull();
  });

  it('lets the parent try again after a server failure', async () => {
    server.use(http.post('/api/parent-links/tok-1', () => new HttpResponse(null, { status: 502 })));
    openCallback('code=auth-code&state=tok-1');

    expect(await screen.findByText('연동하지 못했어요')).toBeInTheDocument();
    expect(retryUrl().searchParams.get('state')).toBe('tok-1');
  });

  it('does not offer a retry for a used or expired link', async () => {
    server.use(http.post('/api/parent-links/tok-1', () => HttpResponse.json({}, { status: 404 })));
    openCallback('code=auth-code&state=tok-1');

    expect(await screen.findByText('사용할 수 없는 링크예요')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: '다시 시도하기' })).not.toBeInTheDocument();
  });
});
