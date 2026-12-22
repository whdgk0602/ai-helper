import { render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it } from 'vitest';
import App from './App';

describe('App', () => {
  beforeEach(() => {
    localStorage.clear();
  });

  it('redirects unauthenticated users to the login page', () => {
    render(<App />);
    expect(screen.getByRole('button', { name: '카카오 로그인' })).toBeInTheDocument();
  });
});
