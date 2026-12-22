import { render, screen, waitFor } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { ParentKakaoCallbackPage } from './ParentKakaoCallbackPage';

const server = setupServer(
  http.post('/api/parents/10/kakao-link', () =>
    HttpResponse.json({ id: 10, name: '엄마', kakaoTestUserId: null, phone: null, kakaoLinked: true })
  )
);

beforeAll(() => server.listen());
afterEach(() => server.resetHandlers());
afterAll(() => server.close());

function renderCallback(initialPath: string) {
  return render(
    <MemoryRouter initialEntries={[initialPath]}>
      <Routes>
        <Route path="/parents/kakao-callback" element={<ParentKakaoCallbackPage />} />
        <Route path="/parents" element={<div>부모님 목록</div>} />
      </Routes>
    </MemoryRouter>
  );
}

describe('ParentKakaoCallbackPage', () => {
  it('links the parent and redirects to /parents', async () => {
    renderCallback('/parents/kakao-callback?code=auth-code&state=10');

    await waitFor(() => expect(screen.getByText('부모님 목록')).toBeInTheDocument());
  });

  it('shows an error when code or state is missing', () => {
    renderCallback('/parents/kakao-callback?code=auth-code');

    expect(screen.getByText('연동하지 못했어요')).toBeInTheDocument();
    expect(screen.getByText(/카카오 연동에 필요한 정보가 없습니다\./)).toBeInTheDocument();
    // state(부모님 id)가 없으면 다시 연동할 대상을 알 수 없으므로 목록으로만 보냅니다
    expect(screen.queryByRole('button', { name: '다시 연동하기' })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: '부모님 목록으로' })).toHaveAttribute('href', '/parents');
  });

  it('shows an error when the link request fails', async () => {
    server.use(http.post('/api/parents/10/kakao-link', () => new HttpResponse(null, { status: 502 })));

    renderCallback('/parents/kakao-callback?code=bad-code&state=10');

    await waitFor(() => expect(screen.getByText('연동하지 못했어요')).toBeInTheDocument());
    expect(screen.getByText(/등록한 부모님 정보는 그대로 있어요/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '다시 연동하기' })).toBeInTheDocument();
  });
});
