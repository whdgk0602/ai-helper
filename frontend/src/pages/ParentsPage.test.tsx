import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { MemoryRouter } from 'react-router-dom';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { AuthProvider } from '../auth/AuthContext';
import { ParentsPage } from './ParentsPage';

// State management for MSW handlers
let parents = [{ id: 10, name: '엄마', kakaoTestUserId: null, phone: null, kakaoLinked: false }];
let nextId = 11;

const server = setupServer(
  http.get('/api/users/1/parents', () => HttpResponse.json([...parents])),
  http.post('/api/users/1/parents', async ({ request }) => {
    const body = (await request.json()) as { name: string };
    const newParent = { id: nextId++, name: body.name, kakaoTestUserId: null, phone: null, kakaoLinked: false };
    parents.push(newParent);
    return HttpResponse.json(newParent);
  }),
  http.delete('/api/parents/:id', ({ params }) => {
    const id = parseInt(params.id as string);
    parents = parents.filter((p) => p.id !== id);
    return new HttpResponse(null, { status: 204 });
  }),
  http.get('/api/parents/:id/schedules', () => HttpResponse.json([]))
);

beforeAll(() => server.listen());
afterEach(() => {
  server.resetHandlers();
  parents = [{ id: 10, name: '엄마', kakaoTestUserId: null, phone: null, kakaoLinked: false }];
  nextId = 11;
});
afterAll(() => server.close());

function renderPage() {
  localStorage.setItem(
    'chaenggyeodeurim.currentUser',
    JSON.stringify({ id: 1, kakaoId: 'kakao-1', name: '김보호', email: null })
  );
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <MemoryRouter>
          <ParentsPage />
        </MemoryRouter>
      </AuthProvider>
    </QueryClientProvider>
  );
}

describe('ParentsPage', () => {
  beforeEach(() => localStorage.clear());

  it('lists existing parents', async () => {
    renderPage();
    await waitFor(() => expect(screen.getByText('엄마')).toBeInTheDocument());
    expect(screen.getByText('미연동')).toBeInTheDocument();
  });

  it('registers a new parent and shows it in the list', async () => {
    const user = userEvent.setup();
    renderPage();
    await waitFor(() => expect(screen.getByText('엄마')).toBeInTheDocument());

    await user.click(screen.getByText('＋ 부모님 추가'));
    await user.type(screen.getByPlaceholderText('이름'), '아빠');
    await user.click(screen.getByText('등록하기'));

    await waitFor(() => expect(screen.getByText('아빠')).toBeInTheDocument());
  });

  it('deletes a parent', async () => {
    const user = userEvent.setup();
    renderPage();
    await waitFor(() => expect(screen.getByText('엄마')).toBeInTheDocument());

    await user.click(screen.getByText('삭제'));

    await waitFor(() => expect(screen.queryByText('엄마')).not.toBeInTheDocument());
  });

  it('shows a link button only for unlinked parents', async () => {
    renderPage();
    await waitFor(() => expect(screen.getByText('엄마')).toBeInTheDocument());
    expect(screen.getByText('카카오 계정 연동하기')).toBeInTheDocument();
  });
});
