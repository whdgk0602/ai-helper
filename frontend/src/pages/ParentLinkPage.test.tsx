import { screen } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { renderRoute } from '../test/renderWithProviders';
import { ParentLinkPage } from './ParentLinkPage';

const server = setupServer(
  http.get('/api/parent-links/tok-1', () => HttpResponse.json({ parentName: '김영숙', childName: '박지훈' }))
);

beforeAll(() => server.listen());
afterEach(() => server.resetHandlers());
afterAll(() => server.close());

const renderPage = () => renderRoute(<ParentLinkPage />, { path: '/link/:token', url: '/link/tok-1' });

describe('ParentLinkPage', () => {
  it('tells the parent who sent the link and leads to Kakao consent', async () => {
    renderPage();

    expect(await screen.findByRole('heading', { name: /김영숙 님/ })).toBeInTheDocument();
    expect(screen.getByText(/박지훈 님이 보낸/)).toBeInTheDocument();
    const url = new URL(screen.getByRole('link', { name: '카카오톡으로 알림 받기' }).getAttribute('href')!);
    expect(url.host).toBe('kauth.kakao.com');
    expect(url.searchParams.get('state')).toBe('tok-1');
    expect(url.searchParams.get('redirect_uri')).toBe(`${window.location.origin}/parents/kakao-callback`);
  });

  it('explains a used or expired link', async () => {
    server.use(http.get('/api/parent-links/tok-1', () => HttpResponse.json({}, { status: 404 })));
    renderPage();

    expect(await screen.findByText('사용할 수 없는 링크예요')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: '카카오톡으로 알림 받기' })).not.toBeInTheDocument();
  });

  it('offers a retry when the server cannot be reached', async () => {
    server.use(http.get('/api/parent-links/tok-1', () => HttpResponse.error()));
    renderPage();

    expect(await screen.findByRole('button', { name: '다시 시도' })).toBeInTheDocument();
  });
});
