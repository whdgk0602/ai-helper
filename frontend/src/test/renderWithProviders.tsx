import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render } from '@testing-library/react';
import { ReactElement } from 'react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { AuthProvider } from '../auth/AuthContext';

export const TEST_USER = { id: 1, kakaoId: 'kakao-1', name: '김보호', email: null, token: 't' };

/** 로그인한 사용자로 path 경로에 element를 그립니다. */
export function renderRoute(element: ReactElement, { path, url }: { path: string; url: string }) {
  localStorage.setItem('chaenggyeodeurim.currentUser', JSON.stringify(TEST_USER));
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <MemoryRouter initialEntries={[url]}>
          <Routes>
            <Route path={path} element={element} />
            <Route path="*" element={<div>다른 화면</div>} />
          </Routes>
        </MemoryRouter>
      </AuthProvider>
    </QueryClientProvider>
  );
}
