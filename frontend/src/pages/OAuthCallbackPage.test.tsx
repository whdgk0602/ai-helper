import { render, screen, waitFor } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AuthProvider } from '../auth/AuthContext';
import { OAuthCallbackPage } from './OAuthCallbackPage';

const server = setupServer(
  http.post('/api/auth/kakao/login', () =>
    HttpResponse.json({ id: 1, kakaoId: 'kakao-1', name: '김보호', email: null, token: 'test-token' })
  )
);

beforeAll(() => server.listen());
afterEach(() => server.resetHandlers());
afterAll(() => server.close());

function renderCallback(initialPath: string) {
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={[initialPath]}>
        <Routes>
          <Route path="/oauth/callback" element={<OAuthCallbackPage />} />
          <Route path="/parents" element={<div>부모님 목록</div>} />
        </Routes>
      </MemoryRouter>
    </AuthProvider>
  );
}

describe('OAuthCallbackPage', () => {
  it('logs in and redirects to /parents when a code is present', async () => {
    renderCallback('/oauth/callback?code=auth-code-123');

    await waitFor(() => expect(screen.getByText('부모님 목록')).toBeInTheDocument());
  });

  it('shows an error when no code is present', () => {
    renderCallback('/oauth/callback');

    expect(screen.getByText('카카오 인증 코드가 없습니다.')).toBeInTheDocument();
  });

  it('shows an error when the login request fails', async () => {
    server.use(http.post('/api/auth/kakao/login', () => new HttpResponse(null, { status: 502 })));

    renderCallback('/oauth/callback?code=bad-code');

    await waitFor(() =>
      expect(screen.getByText('카카오 로그인에 실패했습니다. 다시 시도해주세요.')).toBeInTheDocument()
    );
  });
});
