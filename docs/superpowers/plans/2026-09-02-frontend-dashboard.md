# 프론트엔드 자녀 대시보드 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 자녀가 카카오 로그인 후 부모님을 등록하고, 부모님의 카카오 계정을 연동하고,
복약 스케줄을 관리하고, 복용 이력을 확인할 수 있는 React 대시보드를 구현한다.
백엔드는 이미 완성되어 `master`에 병합되어 있으며, 이 계획은 그 REST API를
그대로 소비한다. 부모님은 이 프론트엔드를 전혀 사용하지 않는다 — 카카오톡
메시지의 버튼 클릭만으로 상호작용한다 (설계문서 3절).

**Architecture:** Vite + React + TypeScript SPA. `src/api/`는 백엔드 엔드포인트별
타입이 지정된 fetch 래퍼, `src/auth/`는 로그인 상태 관리(로컬스토리지 기반) +
카카오 인가 URL 생성, `src/pages/`는 라우트별 화면, `src/components/`는
레이아웃/가드 같은 공용 컴포넌트. 데이터 패칭/캐싱은 React Query, 라우팅은
React Router. 개발 서버는 Vite의 `server.proxy`로 `/api/*` 요청을
`http://localhost:8080`으로 전달해 CORS 설정 없이 백엔드와 통신한다(프로덕션
배포 시 CORS/리버스 프록시 설정은 별도 배포 계획의 과제).

**Tech Stack:** React 18, TypeScript, Vite, React Router 6, TanStack React
Query 5, Vitest, React Testing Library, MSW(Mock Service Worker)

**Spec:** `docs/superpowers/specs/2026-08-23-remote-eldercare-medication-design.md`
(3절: 자녀 대시보드 역할), `docs/PRD.md`, 백엔드 실제 소스
(`backend/src/main/java/com/chaenggyeodeurim/`) — 아래 각 태스크의 API 계약은
2026-09-01 카카오 연동 계획의 최종 리뷰/수정을 반영한 현재 `master`의 실제
코드를 기준으로 작성했다.

## Global Constraints

- Vite + TypeScript + React Router 6 + TanStack React Query 5 + Vitest +
  React Testing Library + MSW 사용. 이 목록 밖의 상태관리/폼 라이브러리를
  임의로 추가하지 않는다.
- **알려진 MVP 제약**: `POST /api/auth/kakao/login`은 세션 토큰/JWT를 전혀
  발급하지 않고 `{id, kakaoId, name, email}`만 반환한다 (백엔드 계획에서
  의도적으로 미룬 항목). 프론트엔드는 이 응답을 그대로
  `localStorage`에 저장하고 이후 API 호출 시 `userId`를 직접 사용한다.
  가짜 인증 토큰을 만들어내지 않는다 — 실제 인가(authorization)는 아직
  없다는 사실을 그대로 반영한다.
- 카카오 REST API 키는 `import.meta.env.VITE_KAKAO_REST_API_KEY` 환경변수로
  주입하며 코드에 하드코딩하지 않는다.
- 이 계획에서 백엔드 코드는 수정하지 않는다. 개발 환경 CORS는 Vite dev
  서버 프록시로 해결한다.
- 부모님 측 UX(카카오톡 버튼 클릭)는 이 계획의 범위가 아니다 — 이 대시보드는
  100% 자녀용이다.
- PRD의 Out-of-scope 항목(알림톡/친구톡, 안부확인, 커뮤니케이션, 다자녀 협업,
  결제) 관련 UI를 구현하지 않는다.

---

## Task 1: 프로젝트 스캐폴딩 + 공통 API 클라이언트

**Files:**
- Create: `frontend/package.json`
- Create: `frontend/tsconfig.json`
- Create: `frontend/vite.config.ts`
- Create: `frontend/index.html`
- Create: `frontend/.gitignore`
- Create: `frontend/.env.example`
- Create: `frontend/src/vite-env.d.ts`
- Create: `frontend/src/main.tsx`
- Create: `frontend/src/App.tsx`
- Create: `frontend/src/api/client.ts`
- Create: `frontend/src/test/setup.ts`
- Test: `frontend/src/App.test.tsx`

**Interfaces:**
- Produces: `apiRequest<T>(path: string, options?: RequestInit): Promise<T>`,
  `class ApiError extends Error { status: number }` — 이후 모든 `src/api/*.ts`
  파일이 사용

- [ ] **Step 1: 프로젝트 설정 파일 생성**

`frontend/package.json`:
```json
{
  "name": "chaenggyeodeurim-frontend",
  "private": true,
  "version": "0.0.1",
  "type": "module",
  "scripts": {
    "dev": "vite",
    "build": "vite build",
    "test": "vitest run"
  },
  "dependencies": {
    "@tanstack/react-query": "^5.51.23",
    "react": "^18.3.1",
    "react-dom": "^18.3.1",
    "react-router-dom": "^6.26.0"
  },
  "devDependencies": {
    "@testing-library/jest-dom": "^6.4.8",
    "@testing-library/react": "^16.0.0",
    "@testing-library/user-event": "^14.5.2",
    "@types/react": "^18.3.3",
    "@types/react-dom": "^18.3.0",
    "@vitejs/plugin-react": "^4.3.1",
    "jsdom": "^24.1.1",
    "msw": "^2.3.5",
    "typescript": "^5.5.4",
    "vite": "^5.4.0",
    "vitest": "^2.0.5"
  }
}
```

`frontend/tsconfig.json`:
```json
{
  "compilerOptions": {
    "target": "ES2020",
    "useDefineForClassFields": true,
    "lib": ["ES2020", "DOM", "DOM.Iterable"],
    "module": "ESNext",
    "skipLibCheck": true,
    "moduleResolution": "bundler",
    "resolveJsonModule": true,
    "isolatedModules": true,
    "noEmit": true,
    "jsx": "react-jsx",
    "strict": true,
    "types": ["vitest/globals", "@testing-library/jest-dom"]
  },
  "include": ["src"]
}
```

`frontend/vite.config.ts`:
```ts
/// <reference types="vitest" />
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
  test: {
    environment: 'jsdom',
    setupFiles: './src/test/setup.ts',
    globals: true,
  },
});
```

`frontend/index.html`:
```html
<!doctype html>
<html lang="ko">
  <head>
    <meta charset="UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0" />
    <title>챙겨드림</title>
  </head>
  <body>
    <div id="root"></div>
    <script type="module" src="/src/main.tsx"></script>
  </body>
</html>
```

`frontend/.gitignore`:
```
node_modules
dist
.env
```

`frontend/.env.example`:
```
VITE_KAKAO_REST_API_KEY=your-kakao-rest-api-key
```

`frontend/src/vite-env.d.ts`:
```ts
/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_KAKAO_REST_API_KEY: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
```

`frontend/src/test/setup.ts`:
```ts
import '@testing-library/jest-dom/vitest';
```

- [ ] **Step 2: 실패하는 테스트 작성**

`frontend/src/App.test.tsx`:
```tsx
import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import App from './App';

describe('App', () => {
  it('renders the app title', () => {
    render(<App />);
    expect(screen.getByText('챙겨드림')).toBeInTheDocument();
  });
});
```

- [ ] **Step 3: 의존성 설치 및 테스트가 실패하는지 확인**

Run: `cd frontend && npm install`
Run: `cd frontend && npm test`
Expected: FAIL (컴파일 실패 — `./App`이 없음)

- [ ] **Step 4: 최소 구현 작성**

`frontend/src/api/client.ts`:
```ts
const API_BASE_URL = '/api';

export class ApiError extends Error {
  constructor(public status: number, message: string) {
    super(message);
  }
}

export async function apiRequest<T>(path: string, options: RequestInit = {}): Promise<T> {
  const response = await fetch(`${API_BASE_URL}${path}`, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      ...options.headers,
    },
  });

  if (!response.ok) {
    const body = await response.json().catch(() => ({ error: response.statusText }));
    throw new ApiError(response.status, body.error ?? '요청 처리 중 오류가 발생했습니다.');
  }

  if (response.status === 204) {
    return undefined as T;
  }

  return response.json() as Promise<T>;
}
```

`frontend/src/App.tsx`:
```tsx
function App() {
  return <div>챙겨드림</div>;
}

export default App;
```

`frontend/src/main.tsx`:
```tsx
import React from 'react';
import ReactDOM from 'react-dom/client';
import App from './App';

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>
    <App />
  </React.StrictMode>
);
```

- [ ] **Step 5: 테스트 통과 확인**

Run: `cd frontend && npm test`
Expected: PASS

- [ ] **Step 6: 커밋**

```bash
git add frontend/
git commit -m "chore: scaffold Vite+TypeScript frontend with API client"
```

---

## Task 2: 자녀 카카오 로그인 흐름

**Files:**
- Create: `frontend/src/api/auth.ts`
- Create: `frontend/src/auth/kakao.ts`
- Create: `frontend/src/auth/AuthContext.tsx`
- Create: `frontend/src/pages/LoginPage.tsx`
- Create: `frontend/src/pages/OAuthCallbackPage.tsx`
- Test: `frontend/src/auth/AuthContext.test.tsx`
- Test: `frontend/src/pages/OAuthCallbackPage.test.tsx`

**Interfaces:**
- Consumes: `apiRequest` (Task 1)
- Produces: `CurrentUser {id, kakaoId, name, email}`,
  `loginWithKakao(code, redirectUri): Promise<CurrentUser>`,
  `buildKakaoAuthorizeUrl(redirectUri, state?): string`,
  `loginCallbackRedirectUri(): string`,
  `AuthProvider`, `useAuth(): {user: CurrentUser | null, login(user), logout()}`

- [ ] **Step 1: AuthContext 실패하는 테스트 작성**

`frontend/src/auth/AuthContext.test.tsx`:
```tsx
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it } from 'vitest';
import { AuthProvider, useAuth } from './AuthContext';

function TestComponent() {
  const { user, login, logout } = useAuth();
  return (
    <div>
      <span>{user ? user.name : 'no-user'}</span>
      <button onClick={() => login({ id: 1, kakaoId: 'kakao-1', name: '김보호', email: null })}>login</button>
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
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd frontend && npm test -- AuthContext`
Expected: FAIL (컴파일 실패 — `./AuthContext`가 없음)

- [ ] **Step 3: AuthContext 최소 구현 작성**

`frontend/src/api/auth.ts`:
```ts
import { apiRequest } from './client';

export interface CurrentUser {
  id: number;
  kakaoId: string;
  name: string;
  email: string | null;
}

export function loginWithKakao(code: string, redirectUri: string): Promise<CurrentUser> {
  return apiRequest<CurrentUser>('/auth/kakao/login', {
    method: 'POST',
    body: JSON.stringify({ code, redirectUri }),
  });
}
```

`frontend/src/auth/AuthContext.tsx`:
```tsx
import { createContext, ReactNode, useContext, useMemo, useState } from 'react';
import type { CurrentUser } from '../api/auth';

const STORAGE_KEY = 'chaenggyeodeurim.currentUser';

interface AuthContextValue {
  user: CurrentUser | null;
  login: (user: CurrentUser) => void;
  logout: () => void;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

function readStoredUser(): CurrentUser | null {
  const raw = localStorage.getItem(STORAGE_KEY);
  if (!raw) return null;
  try {
    return JSON.parse(raw) as CurrentUser;
  } catch {
    return null;
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<CurrentUser | null>(() => readStoredUser());

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      login: (loggedInUser: CurrentUser) => {
        localStorage.setItem(STORAGE_KEY, JSON.stringify(loggedInUser));
        setUser(loggedInUser);
      },
      logout: () => {
        localStorage.removeItem(STORAGE_KEY);
        setUser(null);
      },
    }),
    [user]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
}
```

- [ ] **Step 4: AuthContext 테스트 통과 확인**

Run: `cd frontend && npm test -- AuthContext`
Expected: PASS

- [ ] **Step 5: 로그인 콜백 실패하는 테스트 작성**

`frontend/src/auth/kakao.ts`:
```ts
export function buildKakaoAuthorizeUrl(redirectUri: string, state?: string): string {
  const params = new URLSearchParams({
    client_id: import.meta.env.VITE_KAKAO_REST_API_KEY,
    redirect_uri: redirectUri,
    response_type: 'code',
  });
  if (state) {
    params.set('state', state);
  }
  return `https://kauth.kakao.com/oauth/authorize?${params.toString()}`;
}

export function loginCallbackRedirectUri(): string {
  return `${window.location.origin}/oauth/callback`;
}

export function parentLinkCallbackRedirectUri(): string {
  return `${window.location.origin}/parents/kakao-callback`;
}
```

`frontend/src/pages/OAuthCallbackPage.test.tsx`:
```tsx
import { render, screen, waitFor } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { AuthProvider } from '../auth/AuthContext';
import { OAuthCallbackPage } from './OAuthCallbackPage';

const server = setupServer(
  http.post('/api/auth/kakao/login', () =>
    HttpResponse.json({ id: 1, kakaoId: 'kakao-1', name: '김보호', email: null })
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
```

- [ ] **Step 6: 테스트가 실패하는지 확인**

Run: `cd frontend && npm test -- OAuthCallbackPage`
Expected: FAIL (컴파일 실패 — `./OAuthCallbackPage`가 없음)

- [ ] **Step 7: 로그인 페이지 + 콜백 페이지 최소 구현 작성**

`frontend/src/pages/LoginPage.tsx`:
```tsx
import { buildKakaoAuthorizeUrl, loginCallbackRedirectUri } from '../auth/kakao';

export function LoginPage() {
  const handleLogin = () => {
    window.location.href = buildKakaoAuthorizeUrl(loginCallbackRedirectUri());
  };

  return (
    <div>
      <h1>챙겨드림</h1>
      <p>부모님의 복약 여부를 카카오톡으로 확인하세요</p>
      <button onClick={handleLogin}>카카오로 시작하기</button>
    </div>
  );
}
```

`frontend/src/pages/OAuthCallbackPage.tsx`:
```tsx
import { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { loginWithKakao } from '../api/auth';
import { useAuth } from '../auth/AuthContext';
import { loginCallbackRedirectUri } from '../auth/kakao';

export function OAuthCallbackPage() {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const { login } = useAuth();
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const code = searchParams.get('code');
    if (!code) {
      setError('카카오 인증 코드가 없습니다.');
      return;
    }

    loginWithKakao(code, loginCallbackRedirectUri())
      .then((user) => {
        login(user);
        navigate('/parents', { replace: true });
      })
      .catch(() => {
        setError('카카오 로그인에 실패했습니다. 다시 시도해주세요.');
      });
  }, [searchParams, login, navigate]);

  if (error) {
    return <p>{error}</p>;
  }

  return <p>로그인 처리 중입니다...</p>;
}
```

- [ ] **Step 8: 테스트 통과 확인**

Run: `cd frontend && npm test -- OAuthCallbackPage`
Expected: PASS

- [ ] **Step 9: 커밋**

```bash
git add frontend/src/api/auth.ts frontend/src/auth/ frontend/src/pages/LoginPage.tsx frontend/src/pages/OAuthCallbackPage.tsx frontend/src/pages/OAuthCallbackPage.test.tsx
git commit -m "feat: add Kakao login flow for children (자녀)"
```

---

## Task 3: 인증 가드 + 레이아웃 + 라우터

**Files:**
- Modify: `frontend/src/App.tsx`
- Modify: `frontend/src/App.test.tsx`
- Create: `frontend/src/components/ProtectedRoute.tsx`
- Create: `frontend/src/components/AppLayout.tsx`
- Create: `frontend/src/pages/ParentsPage.tsx` (placeholder — Task 4에서 확장)
- Test: `frontend/src/components/ProtectedRoute.test.tsx`

**Interfaces:**
- Consumes: `AuthProvider`, `useAuth`, `LoginPage`, `OAuthCallbackPage` (Task 2)
- Produces: 라우트 `/login`, `/oauth/callback`, `/parents`(보호됨), `ProtectedRoute`,
  `AppLayout`

- [ ] **Step 1: ProtectedRoute 실패하는 테스트 작성**

`frontend/src/components/ProtectedRoute.test.tsx`:
```tsx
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
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd frontend && npm test -- ProtectedRoute`
Expected: FAIL (컴파일 실패 — `./ProtectedRoute`가 없음)

- [ ] **Step 3: 최소 구현 작성**

`frontend/src/components/ProtectedRoute.tsx`:
```tsx
import { Navigate, Outlet } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';

export function ProtectedRoute() {
  const { user } = useAuth();
  if (!user) {
    return <Navigate to="/login" replace />;
  }
  return <Outlet />;
}
```

`frontend/src/components/AppLayout.tsx`:
```tsx
import { Outlet } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';

export function AppLayout() {
  const { user, logout } = useAuth();

  return (
    <div>
      <header>
        <span>챙겨드림</span>
        {user && (
          <span>
            {user.name}님 <button onClick={logout}>로그아웃</button>
          </span>
        )}
      </header>
      <main>
        <Outlet />
      </main>
    </div>
  );
}
```

`frontend/src/pages/ParentsPage.tsx`:
```tsx
export function ParentsPage() {
  return <h2>부모님 목록</h2>;
}
```

`frontend/src/App.tsx` (전체 내용):
```tsx
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AuthProvider } from './auth/AuthContext';
import { AppLayout } from './components/AppLayout';
import { ProtectedRoute } from './components/ProtectedRoute';
import { LoginPage } from './pages/LoginPage';
import { OAuthCallbackPage } from './pages/OAuthCallbackPage';
import { ParentsPage } from './pages/ParentsPage';

const queryClient = new QueryClient();

function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <BrowserRouter>
          <Routes>
            <Route path="/login" element={<LoginPage />} />
            <Route path="/oauth/callback" element={<OAuthCallbackPage />} />
            <Route element={<ProtectedRoute />}>
              <Route element={<AppLayout />}>
                <Route path="/parents" element={<ParentsPage />} />
                <Route path="/" element={<Navigate to="/parents" replace />} />
              </Route>
            </Route>
          </Routes>
        </BrowserRouter>
      </AuthProvider>
    </QueryClientProvider>
  );
}

export default App;
```

`frontend/src/App.test.tsx` (전체 내용 교체):
```tsx
import { render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it } from 'vitest';
import App from './App';

describe('App', () => {
  beforeEach(() => {
    localStorage.clear();
  });

  it('redirects unauthenticated users to the login page', () => {
    render(<App />);
    expect(screen.getByText('카카오로 시작하기')).toBeInTheDocument();
  });
});
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `cd frontend && npm test`
Expected: PASS (모든 테스트)

- [ ] **Step 5: 커밋**

```bash
git add frontend/src/App.tsx frontend/src/App.test.tsx frontend/src/components/ frontend/src/pages/ParentsPage.tsx
git commit -m "feat: add auth guard, layout, and routing skeleton"
```

---

## Task 4: 부모님 목록/등록/삭제

**Files:**
- Create: `frontend/src/api/parents.ts`
- Modify: `frontend/src/pages/ParentsPage.tsx`
- Test: `frontend/src/pages/ParentsPage.test.tsx`

**Interfaces:**
- Consumes: `apiRequest` (Task 1), `useAuth` (Task 2)
- Produces: `Parent {id, name, kakaoTestUserId, phone, kakaoLinked}`,
  `listParents(userId): Promise<Parent[]>`,
  `registerParent(userId, input): Promise<Parent>`,
  `deleteParent(parentId): Promise<void>`

- [ ] **Step 1: 실패하는 테스트 작성**

`frontend/src/api/parents.ts`:
```ts
import { apiRequest } from './client';

export interface Parent {
  id: number;
  name: string;
  kakaoTestUserId: string | null;
  phone: string | null;
  kakaoLinked: boolean;
}

export interface ParentRegisterInput {
  name: string;
  kakaoTestUserId?: string;
  phone?: string;
}

export function listParents(userId: number): Promise<Parent[]> {
  return apiRequest<Parent[]>(`/users/${userId}/parents`);
}

export function registerParent(userId: number, input: ParentRegisterInput): Promise<Parent> {
  return apiRequest<Parent>(`/users/${userId}/parents`, {
    method: 'POST',
    body: JSON.stringify(input),
  });
}

export function deleteParent(parentId: number): Promise<void> {
  return apiRequest<void>(`/parents/${parentId}`, { method: 'DELETE' });
}
```

`frontend/src/pages/ParentsPage.test.tsx`:
```tsx
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { MemoryRouter } from 'react-router-dom';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { AuthProvider } from '../auth/AuthContext';
import { ParentsPage } from './ParentsPage';

const server = setupServer(
  http.get('/api/users/1/parents', () =>
    HttpResponse.json([{ id: 10, name: '엄마', kakaoTestUserId: null, phone: null, kakaoLinked: false }])
  ),
  http.post('/api/users/1/parents', async ({ request }) => {
    const body = (await request.json()) as { name: string };
    return HttpResponse.json({ id: 11, name: body.name, kakaoTestUserId: null, phone: null, kakaoLinked: false });
  }),
  http.delete('/api/parents/10', () => new HttpResponse(null, { status: 204 }))
);

beforeAll(() => server.listen());
afterEach(() => server.resetHandlers());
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
    expect(screen.getByText('(카카오 미연동)')).toBeInTheDocument();
  });

  it('registers a new parent and shows it in the list', async () => {
    const user = userEvent.setup();
    renderPage();
    await waitFor(() => expect(screen.getByText('엄마')).toBeInTheDocument());

    await user.type(screen.getByPlaceholderText('이름'), '아빠');
    await user.click(screen.getByText('부모님 등록'));

    await waitFor(() => expect(screen.getByText('아빠')).toBeInTheDocument());
  });

  it('deletes a parent', async () => {
    const user = userEvent.setup();
    renderPage();
    await waitFor(() => expect(screen.getByText('엄마')).toBeInTheDocument());

    await user.click(screen.getByText('삭제'));

    await waitFor(() => expect(screen.queryByText('엄마')).not.toBeInTheDocument());
  });
});
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd frontend && npm test -- ParentsPage`
Expected: FAIL (`부모님 등록` 폼/목록이 아직 없음)

- [ ] **Step 3: 최소 구현 작성**

`frontend/src/pages/ParentsPage.tsx` (전체 내용):
```tsx
import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { deleteParent, listParents, registerParent } from '../api/parents';
import { useAuth } from '../auth/AuthContext';

export function ParentsPage() {
  const { user } = useAuth();
  const userId = user!.id;
  const queryClient = useQueryClient();
  const [name, setName] = useState('');
  const [phone, setPhone] = useState('');

  const parentsQuery = useQuery({
    queryKey: ['parents', userId],
    queryFn: () => listParents(userId),
  });

  const registerMutation = useMutation({
    mutationFn: () => registerParent(userId, { name, phone: phone || undefined }),
    onSuccess: () => {
      setName('');
      setPhone('');
      queryClient.invalidateQueries({ queryKey: ['parents', userId] });
    },
  });

  const deleteMutation = useMutation({
    mutationFn: (parentId: number) => deleteParent(parentId),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['parents', userId] }),
  });

  return (
    <div>
      <h2>부모님 목록</h2>

      <form
        onSubmit={(e) => {
          e.preventDefault();
          registerMutation.mutate();
        }}
      >
        <input placeholder="이름" value={name} onChange={(e) => setName(e.target.value)} required />
        <input placeholder="전화번호" value={phone} onChange={(e) => setPhone(e.target.value)} />
        <button type="submit" disabled={registerMutation.isPending}>
          부모님 등록
        </button>
      </form>

      {parentsQuery.isLoading && <p>불러오는 중...</p>}

      <ul>
        {parentsQuery.data?.map((parent) => (
          <li key={parent.id}>
            <Link to={`/parents/${parent.id}/schedules`}>{parent.name}</Link>
            {parent.kakaoLinked ? ' (카카오 연동됨)' : ' (카카오 미연동)'}
            <button onClick={() => deleteMutation.mutate(parent.id)}>삭제</button>
          </li>
        ))}
      </ul>
    </div>
  );
}
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `cd frontend && npm test -- ParentsPage`
Expected: PASS

- [ ] **Step 5: 커밋**

```bash
git add frontend/src/api/parents.ts frontend/src/pages/ParentsPage.tsx frontend/src/pages/ParentsPage.test.tsx
git commit -m "feat: add parent list/register/delete UI"
```

---

## Task 5: 부모님 카카오 계정 연동

**Files:**
- Modify: `frontend/src/api/parents.ts`
- Modify: `frontend/src/pages/ParentsPage.tsx`
- Modify: `frontend/src/pages/ParentsPage.test.tsx`
- Create: `frontend/src/pages/ParentKakaoCallbackPage.tsx`
- Modify: `frontend/src/App.tsx`
- Test: `frontend/src/pages/ParentKakaoCallbackPage.test.tsx`

**Interfaces:**
- Consumes: `apiRequest` (Task 1), `buildKakaoAuthorizeUrl`,
  `parentLinkCallbackRedirectUri` (Task 2), `Parent` (Task 4)
- Produces: `linkParentKakao(parentId, code, redirectUri): Promise<Parent>`,
  라우트 `/parents/kakao-callback` (부모님 id는 카카오 인가 요청의 `state`
  파라미터로 왕복시킨다 — 콜백 리다이렉트 URI 하나만 카카오 개발자 콘솔에
  등록하면 되도록 하기 위함)

- [ ] **Step 1: 콜백 페이지 실패하는 테스트 작성**

`frontend/src/pages/ParentKakaoCallbackPage.test.tsx`:
```tsx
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

    expect(screen.getByText('카카오 연동에 필요한 정보가 없습니다.')).toBeInTheDocument();
  });

  it('shows an error when the link request fails', async () => {
    server.use(http.post('/api/parents/10/kakao-link', () => new HttpResponse(null, { status: 502 })));

    renderCallback('/parents/kakao-callback?code=bad-code&state=10');

    await waitFor(() =>
      expect(screen.getByText('카카오 계정 연동에 실패했습니다. 다시 시도해주세요.')).toBeInTheDocument()
    );
  });
});
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd frontend && npm test -- ParentKakaoCallbackPage`
Expected: FAIL (컴파일 실패 — `./ParentKakaoCallbackPage`가 없음)

- [ ] **Step 3: 최소 구현 작성**

`frontend/src/api/parents.ts`에 아래 함수 추가 (파일 마지막에):
```ts
export function linkParentKakao(parentId: number, code: string, redirectUri: string): Promise<Parent> {
  return apiRequest<Parent>(`/parents/${parentId}/kakao-link`, {
    method: 'POST',
    body: JSON.stringify({ code, redirectUri }),
  });
}
```

`frontend/src/pages/ParentKakaoCallbackPage.tsx`:
```tsx
import { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { linkParentKakao } from '../api/parents';
import { parentLinkCallbackRedirectUri } from '../auth/kakao';

export function ParentKakaoCallbackPage() {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const code = searchParams.get('code');
    const parentId = searchParams.get('state');
    if (!code || !parentId) {
      setError('카카오 연동에 필요한 정보가 없습니다.');
      return;
    }

    linkParentKakao(Number(parentId), code, parentLinkCallbackRedirectUri())
      .then(() => navigate('/parents', { replace: true }))
      .catch(() => setError('카카오 계정 연동에 실패했습니다. 다시 시도해주세요.'));
  }, [searchParams, navigate]);

  if (error) {
    return <p>{error}</p>;
  }

  return <p>카카오 계정 연동 처리 중입니다...</p>;
}
```

`frontend/src/App.tsx`의 `<Route element={<ProtectedRoute />}>` 블록 안,
`<Route element={<AppLayout />}>` 바로 앞에 아래 라우트를 추가:
```tsx
<Route path="/parents/kakao-callback" element={<ParentKakaoCallbackPage />} />
```
그리고 파일 상단에 `import { ParentKakaoCallbackPage } from './pages/ParentKakaoCallbackPage';` 추가.

`frontend/src/pages/ParentsPage.tsx`의 `import` 목록에
`import { buildKakaoAuthorizeUrl, parentLinkCallbackRedirectUri } from '../auth/kakao';`
를 추가하고, `linkParentKakao`를 쓰지 않더라도(연동 시작은 리다이렉트만 하므로)
`li` 안의 삭제 버튼 다음에 아래를 추가:
```tsx
{!parent.kakaoLinked && (
  <button
    onClick={() =>
      (window.location.href = buildKakaoAuthorizeUrl(parentLinkCallbackRedirectUri(), String(parent.id)))
    }
  >
    카카오 계정 연동하기
  </button>
)}
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `cd frontend && npm test -- ParentKakaoCallbackPage`
Expected: PASS

- [ ] **Step 5: ParentsPage에 연동 버튼 테스트 추가**

`frontend/src/pages/ParentsPage.test.tsx`의 `describe('ParentsPage', ...)` 블록
마지막(닫는 `}` 직전)에 추가:
```tsx
  it('shows a link button only for unlinked parents', async () => {
    renderPage();
    await waitFor(() => expect(screen.getByText('엄마')).toBeInTheDocument());
    expect(screen.getByText('카카오 계정 연동하기')).toBeInTheDocument();
  });
```

- [ ] **Step 6: 전체 테스트 통과 확인**

Run: `cd frontend && npm test`
Expected: PASS (모든 테스트)

- [ ] **Step 7: 커밋**

```bash
git add frontend/src/api/parents.ts frontend/src/pages/ParentsPage.tsx frontend/src/pages/ParentsPage.test.tsx frontend/src/pages/ParentKakaoCallbackPage.tsx frontend/src/pages/ParentKakaoCallbackPage.test.tsx frontend/src/App.tsx
git commit -m "feat: add parent Kakao account linking flow"
```

---

## Task 6: 복약 스케줄 관리

**Files:**
- Create: `frontend/src/api/schedules.ts`
- Create: `frontend/src/pages/SchedulesPage.tsx`
- Modify: `frontend/src/App.tsx`
- Test: `frontend/src/pages/SchedulesPage.test.tsx`

**Interfaces:**
- Consumes: `apiRequest` (Task 1)
- Produces: `Schedule {id, medName, reminderTime, daysOfWeek, active}`,
  `DAYS_OF_WEEK: readonly string[]`, `DAY_LABELS: Record<string,string>`,
  `listSchedules(parentId): Promise<Schedule[]>`,
  `registerSchedule(parentId, input): Promise<Schedule>`,
  `setScheduleActive(scheduleId, active): Promise<void>`,
  `deleteSchedule(scheduleId): Promise<void>`, 라우트
  `/parents/:parentId/schedules`

- [ ] **Step 1: 실패하는 테스트 작성**

`frontend/src/api/schedules.ts`:
```ts
import { apiRequest } from './client';

export interface Schedule {
  id: number;
  medName: string;
  reminderTime: string;
  daysOfWeek: string[];
  active: boolean;
}

export interface ScheduleRegisterInput {
  medName: string;
  reminderTime: string;
  daysOfWeek: string[];
}

export const DAYS_OF_WEEK = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'] as const;

export const DAY_LABELS: Record<string, string> = {
  MONDAY: '월',
  TUESDAY: '화',
  WEDNESDAY: '수',
  THURSDAY: '목',
  FRIDAY: '금',
  SATURDAY: '토',
  SUNDAY: '일',
};

export function listSchedules(parentId: number): Promise<Schedule[]> {
  return apiRequest<Schedule[]>(`/parents/${parentId}/schedules`);
}

export function registerSchedule(parentId: number, input: ScheduleRegisterInput): Promise<Schedule> {
  return apiRequest<Schedule>(`/parents/${parentId}/schedules`, {
    method: 'POST',
    body: JSON.stringify(input),
  });
}

export function setScheduleActive(scheduleId: number, active: boolean): Promise<void> {
  return apiRequest<void>(`/schedules/${scheduleId}/active`, {
    method: 'PATCH',
    body: JSON.stringify({ active }),
  });
}

export function deleteSchedule(scheduleId: number): Promise<void> {
  return apiRequest<void>(`/schedules/${scheduleId}`, { method: 'DELETE' });
}
```

`frontend/src/pages/SchedulesPage.test.tsx`:
```tsx
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { SchedulesPage } from './SchedulesPage';

let schedules = [{ id: 20, medName: '혈압약', reminderTime: '08:00', daysOfWeek: ['MONDAY'], active: true }];
let nextId = 21;

const server = setupServer(
  http.get('/api/parents/10/schedules', () => HttpResponse.json([...schedules])),
  http.post('/api/parents/10/schedules', async ({ request }) => {
    const body = (await request.json()) as { medName: string; reminderTime: string; daysOfWeek: string[] };
    const newSchedule = { id: nextId++, ...body, active: true };
    schedules.push(newSchedule);
    return HttpResponse.json(newSchedule);
  }),
  http.patch('/api/schedules/:id/active', async ({ params, request }) => {
    const id = parseInt(params.id as string);
    const body = (await request.json()) as { active: boolean };
    schedules = schedules.map((s) => (s.id === id ? { ...s, active: body.active } : s));
    return new HttpResponse(null, { status: 200 });
  }),
  http.delete('/api/schedules/:id', ({ params }) => {
    const id = parseInt(params.id as string);
    schedules = schedules.filter((s) => s.id !== id);
    return new HttpResponse(null, { status: 204 });
  })
);

beforeAll(() => server.listen());
afterEach(() => {
  server.resetHandlers();
  schedules = [{ id: 20, medName: '혈압약', reminderTime: '08:00', daysOfWeek: ['MONDAY'], active: true }];
  nextId = 21;
});
afterAll(() => server.close());

function renderPage() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={['/parents/10/schedules']}>
        <Routes>
          <Route path="/parents/:parentId/schedules" element={<SchedulesPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>
  );
}

describe('SchedulesPage', () => {
  it('lists existing schedules', async () => {
    renderPage();
    await waitFor(() => expect(screen.getByText(/혈압약/)).toBeInTheDocument());
  });

  it('registers a new schedule', async () => {
    const user = userEvent.setup();
    renderPage();
    await waitFor(() => expect(screen.getByText(/혈압약/)).toBeInTheDocument());

    await user.type(screen.getByPlaceholderText('약 이름'), '영양제');
    await user.click(screen.getByText('월'));
    await user.click(screen.getByText('스케줄 등록'));

    await waitFor(() => expect(screen.getByText(/영양제/)).toBeInTheDocument());
  });

  it('toggles a schedule active state', async () => {
    const user = userEvent.setup();
    renderPage();
    await waitFor(() => expect(screen.getByText(/혈압약/)).toBeInTheDocument());

    await user.click(screen.getByText('비활성화'));

    await waitFor(() => expect(screen.getByText('활성화')).toBeInTheDocument());
  });

  it('deletes a schedule', async () => {
    const user = userEvent.setup();
    renderPage();
    await waitFor(() => expect(screen.getByText(/혈압약/)).toBeInTheDocument());

    await user.click(screen.getByText('삭제'));

    await waitFor(() => expect(screen.queryByText(/혈압약/)).not.toBeInTheDocument());
  });
});
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd frontend && npm test -- SchedulesPage`
Expected: FAIL (컴파일 실패 — `./SchedulesPage`가 없음)

- [ ] **Step 3: 최소 구현 작성**

`frontend/src/pages/SchedulesPage.tsx`:
```tsx
import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import {
  DAYS_OF_WEEK,
  DAY_LABELS,
  deleteSchedule,
  listSchedules,
  registerSchedule,
  setScheduleActive,
} from '../api/schedules';

export function SchedulesPage() {
  const { parentId } = useParams<{ parentId: string }>();
  const parentIdNum = Number(parentId);
  const queryClient = useQueryClient();

  const [medName, setMedName] = useState('');
  const [reminderTime, setReminderTime] = useState('08:00');
  const [selectedDays, setSelectedDays] = useState<string[]>([]);

  const schedulesQuery = useQuery({
    queryKey: ['schedules', parentIdNum],
    queryFn: () => listSchedules(parentIdNum),
  });

  const invalidate = () => queryClient.invalidateQueries({ queryKey: ['schedules', parentIdNum] });

  const registerMutation = useMutation({
    mutationFn: () => registerSchedule(parentIdNum, { medName, reminderTime, daysOfWeek: selectedDays }),
    onSuccess: () => {
      setMedName('');
      setSelectedDays([]);
      invalidate();
    },
  });

  const toggleActiveMutation = useMutation({
    mutationFn: ({ id, active }: { id: number; active: boolean }) => setScheduleActive(id, active),
    onSuccess: invalidate,
  });

  const deleteMutation = useMutation({
    mutationFn: (id: number) => deleteSchedule(id),
    onSuccess: invalidate,
  });

  const toggleDay = (day: string) => {
    setSelectedDays((prev) => (prev.includes(day) ? prev.filter((d) => d !== day) : [...prev, day]));
  };

  return (
    <div>
      <h2>복약 스케줄</h2>

      <form
        onSubmit={(e) => {
          e.preventDefault();
          registerMutation.mutate();
        }}
      >
        <input placeholder="약 이름" value={medName} onChange={(e) => setMedName(e.target.value)} required />
        <input type="time" value={reminderTime} onChange={(e) => setReminderTime(e.target.value)} required />
        {DAYS_OF_WEEK.map((day) => (
          <label key={day}>
            <input type="checkbox" checked={selectedDays.includes(day)} onChange={() => toggleDay(day)} />
            {DAY_LABELS[day]}
          </label>
        ))}
        <button type="submit" disabled={registerMutation.isPending || selectedDays.length === 0}>
          스케줄 등록
        </button>
      </form>

      {schedulesQuery.isLoading && <p>불러오는 중...</p>}

      <ul>
        {schedulesQuery.data?.map((schedule) => (
          <li key={schedule.id}>
            <Link to={`/schedules/${schedule.id}/logs`}>
              {schedule.medName} ({schedule.reminderTime}, {schedule.daysOfWeek.map((d) => DAY_LABELS[d]).join('/')})
            </Link>
            {' - '}
            {schedule.active ? '활성' : '비활성'}
            <button onClick={() => toggleActiveMutation.mutate({ id: schedule.id, active: !schedule.active })}>
              {schedule.active ? '비활성화' : '활성화'}
            </button>
            <button onClick={() => deleteMutation.mutate(schedule.id)}>삭제</button>
          </li>
        ))}
      </ul>
    </div>
  );
}
```

`frontend/src/App.tsx`의 `<Route element={<AppLayout />}>` 블록 안,
`<Route path="/parents" .../>` 다음 줄에 추가:
```tsx
<Route path="/parents/:parentId/schedules" element={<SchedulesPage />} />
```
파일 상단에 `import { SchedulesPage } from './pages/SchedulesPage';` 추가.

- [ ] **Step 4: 테스트 통과 확인**

Run: `cd frontend && npm test -- SchedulesPage`
Expected: PASS

- [ ] **Step 5: 커밋**

```bash
git add frontend/src/api/schedules.ts frontend/src/pages/SchedulesPage.tsx frontend/src/pages/SchedulesPage.test.tsx frontend/src/App.tsx
git commit -m "feat: add medication schedule list/register/toggle/delete UI"
```

---

## Task 7: 복용 이력 조회

**Files:**
- Create: `frontend/src/api/logs.ts`
- Create: `frontend/src/pages/LogsPage.tsx`
- Modify: `frontend/src/App.tsx`
- Test: `frontend/src/pages/LogsPage.test.tsx`

**Interfaces:**
- Consumes: `apiRequest` (Task 1)
- Produces: `MedicationLog {id, scheduledAt, respondedAt, status, sendFailureReason}`,
  `STATUS_LABELS: Record<status,string>`, `listLogs(scheduleId): Promise<MedicationLog[]>`,
  라우트 `/schedules/:scheduleId/logs`

- [ ] **Step 1: 실패하는 테스트 작성**

`frontend/src/api/logs.ts`:
```ts
import { apiRequest } from './client';

export interface MedicationLog {
  id: number;
  scheduledAt: string;
  respondedAt: string | null;
  status: 'PENDING' | 'COMPLETED' | 'MISSED';
  sendFailureReason: string | null;
}

export const STATUS_LABELS: Record<MedicationLog['status'], string> = {
  PENDING: '대기중',
  COMPLETED: '복용 완료',
  MISSED: '미응답',
};

export function listLogs(scheduleId: number): Promise<MedicationLog[]> {
  return apiRequest<MedicationLog[]>(`/schedules/${scheduleId}/logs`);
}
```

`frontend/src/pages/LogsPage.test.tsx`:
```tsx
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest';
import { LogsPage } from './LogsPage';

const server = setupServer(
  http.get('/api/schedules/20/logs', () =>
    HttpResponse.json([
      { id: 1, scheduledAt: '2026-09-02T08:00:00', respondedAt: '2026-09-02T08:05:00', status: 'COMPLETED', sendFailureReason: null },
      { id: 2, scheduledAt: '2026-09-01T08:00:00', respondedAt: null, status: 'MISSED', sendFailureReason: null },
      { id: 3, scheduledAt: '2026-08-31T08:00:00', respondedAt: null, status: 'PENDING', sendFailureReason: '카카오 계정 미연동' },
    ])
  ),
  http.get('/api/schedules/99/logs', () => HttpResponse.json([]))
);

beforeAll(() => server.listen());
afterEach(() => server.resetHandlers());
afterAll(() => server.close());

function renderPage(scheduleId: number) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={[`/schedules/${scheduleId}/logs`]}>
        <Routes>
          <Route path="/schedules/:scheduleId/logs" element={<LogsPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>
  );
}

describe('LogsPage', () => {
  it('shows each log with its status label', async () => {
    renderPage(20);
    await waitFor(() => expect(screen.getByText(/복용 완료/)).toBeInTheDocument());
    expect(screen.getByText(/미응답/)).toBeInTheDocument();
    expect(screen.getByText(/대기중/)).toBeInTheDocument();
    expect(screen.getByText(/카카오 계정 미연동/)).toBeInTheDocument();
  });

  it('shows an empty-state message when there are no logs', async () => {
    renderPage(99);
    await waitFor(() => expect(screen.getByText('기록이 없습니다.')).toBeInTheDocument());
  });
});
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd frontend && npm test -- LogsPage`
Expected: FAIL (컴파일 실패 — `./LogsPage`가 없음)

- [ ] **Step 3: 최소 구현 작성**

`frontend/src/pages/LogsPage.tsx`:
```tsx
import { useQuery } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import { listLogs, STATUS_LABELS } from '../api/logs';

export function LogsPage() {
  const { scheduleId } = useParams<{ scheduleId: string }>();
  const scheduleIdNum = Number(scheduleId);

  const logsQuery = useQuery({
    queryKey: ['logs', scheduleIdNum],
    queryFn: () => listLogs(scheduleIdNum),
  });

  return (
    <div>
      <h2>복용 이력</h2>

      {logsQuery.isLoading && <p>불러오는 중...</p>}

      {logsQuery.data?.length === 0 && <p>기록이 없습니다.</p>}

      <ul>
        {logsQuery.data?.map((log) => (
          <li key={log.id}>
            {log.scheduledAt} — {STATUS_LABELS[log.status]}
            {log.respondedAt && ` (응답: ${log.respondedAt})`}
            {log.sendFailureReason && ` - 발송 실패: ${log.sendFailureReason}`}
          </li>
        ))}
      </ul>
    </div>
  );
}
```

`frontend/src/App.tsx`의 `<Route element={<AppLayout />}>` 블록 안,
`<Route path="/parents/:parentId/schedules" .../>` 다음 줄에 추가:
```tsx
<Route path="/schedules/:scheduleId/logs" element={<LogsPage />} />
```
파일 상단에 `import { LogsPage } from './pages/LogsPage';` 추가.

- [ ] **Step 4: 테스트 통과 확인**

Run: `cd frontend && npm test -- LogsPage`
Expected: PASS

- [ ] **Step 5: 커밋**

```bash
git add frontend/src/api/logs.ts frontend/src/pages/LogsPage.tsx frontend/src/pages/LogsPage.test.tsx frontend/src/App.tsx
git commit -m "feat: add medication log history view"
```

---

## Task 8: 전체 흐름 통합 스모크 테스트

**Files:**
- Test: `frontend/src/App.integration.test.tsx`

**Interfaces:**
- Consumes: 전체 `App` 트리 (Task 1-7의 모든 산출물)
- Produces: 없음 (검증 전용 태스크)

이 태스크는 각 페이지의 상세 동작이 아니라 `AuthProvider` + `QueryClientProvider`
+ `BrowserRouter` + `ProtectedRoute` + `AppLayout`이 실제로 함께 올바르게
동작하는지(=배선이 맞는지)만 검증한다. 개별 페이지의 상세 시나리오는
Task 2, 4에서 이미 충분히 검증했다.

- [ ] **Step 1: 실패하는 테스트 작성**

`frontend/src/App.integration.test.tsx`:
```tsx
import { render, screen, waitFor } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import App from './App';

const server = setupServer(
  http.get('/api/users/1/parents', () =>
    HttpResponse.json([{ id: 10, name: '엄마', kakaoTestUserId: null, phone: null, kakaoLinked: true }])
  )
);

beforeAll(() => server.listen());
afterEach(() => server.resetHandlers());
afterAll(() => server.close());

describe('App integration', () => {
  beforeEach(() => {
    localStorage.clear();
    window.history.pushState({}, '', '/');
  });

  it('redirects a logged-in user from / to /parents and loads real parent data', async () => {
    localStorage.setItem(
      'chaenggyeodeurim.currentUser',
      JSON.stringify({ id: 1, kakaoId: 'kakao-1', name: '김보호', email: null })
    );

    render(<App />);

    await waitFor(() => expect(screen.getByText('엄마')).toBeInTheDocument());
    expect(screen.getByText('부모님 목록')).toBeInTheDocument();
    expect(screen.getByText(/김보호님/)).toBeInTheDocument();
  });

  it('shows the login page for an unauthenticated visitor at /', () => {
    render(<App />);
    expect(screen.getByText('카카오로 시작하기')).toBeInTheDocument();
  });
});
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd frontend && npm test -- App.integration`
Expected: 이미 대부분 구현되어 있으므로 PASS할 수도 있음 — 만약 FAIL한다면
`App.tsx`의 라우팅/프로바이더 배선 문제이므로 원인을 파악해 고친다.

- [ ] **Step 3: (필요시) 배선 문제 수정**

Step 2에서 실패했다면 `App.tsx`의 provider 중첩 순서, 라우트 경로, 또는
`ParentsPage`가 `useAuth()`의 `user`를 올바르게 읽는지 확인하고 고친다 —
이 태스크는 새 프로덕션 코드를 추가하지 않고 기존 배선의 결함만 드러내고
고치는 것이 목적이다.

- [ ] **Step 4: 전체 테스트 스위트 통과 확인**

Run: `cd frontend && npm test`
Expected: PASS (모든 테스트)

- [ ] **Step 5: 커밋**

```bash
git add frontend/src/App.integration.test.tsx
git commit -m "test: add App-level integration smoke test"
```
