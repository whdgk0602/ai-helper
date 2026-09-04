import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it } from 'vitest';
import { AuthProvider, useAuth } from './AuthContext';

function TestComponent() {
  const { user, login, logout } = useAuth();
  return (
    <div>
      <span>{user ? user.name : 'no-user'}</span>
      <button onClick={() => login({ id: 1, kakaoId: 'kakao-1', name: '김보호', email: null, token: 'token-1' })}>login</button>
      <button onClick={logout}>logout</button>
    </div>
  );
}

describe('AuthContext', () => {
  beforeEach(() => {
    localStorage.clear();
  });

  it('starts with no user and updates after login', async () => {
    const user = userEvent.setup();
    render(
      <AuthProvider>
        <TestComponent />
      </AuthProvider>
    );

    expect(screen.getByText('no-user')).toBeInTheDocument();

    await user.click(screen.getByText('login'));
    expect(screen.getByText('김보호')).toBeInTheDocument();
    expect(localStorage.getItem('chaenggyeodeurim.currentUser')).toContain('김보호');
  });

  it('persists the logged-in user across a fresh provider mount', () => {
    localStorage.setItem(
      'chaenggyeodeurim.currentUser',
      JSON.stringify({ id: 2, kakaoId: 'kakao-2', name: '이보호', email: null })
    );

    render(
      <AuthProvider>
        <TestComponent />
      </AuthProvider>
    );

    expect(screen.getByText('이보호')).toBeInTheDocument();
  });

  it('clears the user on logout', async () => {
    const user = userEvent.setup();
    localStorage.setItem(
      'chaenggyeodeurim.currentUser',
      JSON.stringify({ id: 3, kakaoId: 'kakao-3', name: '박보호', email: null })
    );

    render(
      <AuthProvider>
        <TestComponent />
      </AuthProvider>
    );

    await user.click(screen.getByText('logout'));
    expect(screen.getByText('no-user')).toBeInTheDocument();
    expect(localStorage.getItem('chaenggyeodeurim.currentUser')).toBeNull();
  });
});
