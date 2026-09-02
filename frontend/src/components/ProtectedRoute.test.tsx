import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it } from 'vitest';
import { AuthProvider } from '../auth/AuthContext';
import { ProtectedRoute } from './ProtectedRoute';

function renderWithRoute(initialPath: string) {
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={[initialPath]}>
        <Routes>
          <Route path="/login" element={<div>로그인 페이지</div>} />
          <Route element={<ProtectedRoute />}>
            <Route path="/parents" element={<div>부모님 목록</div>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </AuthProvider>
  );
}

describe('ProtectedRoute', () => {
  beforeEach(() => {
    localStorage.clear();
  });

  it('redirects to /login when no user is logged in', () => {
    renderWithRoute('/parents');
    expect(screen.getByText('로그인 페이지')).toBeInTheDocument();
  });

  it('renders the protected content when a user is logged in', () => {
    localStorage.setItem(
      'chaenggyeodeurim.currentUser',
      JSON.stringify({ id: 1, kakaoId: 'kakao-1', name: '김보호', email: null })
    );
    renderWithRoute('/parents');
    expect(screen.getByText('부모님 목록')).toBeInTheDocument();
  });
});
