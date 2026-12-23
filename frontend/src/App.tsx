import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AuthProvider } from './auth/AuthContext';
import { AppLayout } from './components/AppLayout';
import { ProtectedRoute } from './components/ProtectedRoute';
import { LoginPage } from './pages/LoginPage';
import { OAuthCallbackPage } from './pages/OAuthCallbackPage';
import { ParentKakaoCallbackPage } from './pages/ParentKakaoCallbackPage';
import { ParentLinkPage } from './pages/ParentLinkPage';
import { ParentsPage } from './pages/ParentsPage';
import { SchedulesPage } from './pages/SchedulesPage';
import { LogsPage } from './pages/LogsPage';
import { ServerStatusGate } from './components/ServerStatusGate';

const queryClient = new QueryClient({
  defaultOptions: {
    // 연결 끊김·403처럼 다시 해도 같은 결과인 실패를 반복하지 않도록 재시도는 한 번만 합니다.
    queries: { retry: 1, refetchOnWindowFocus: false },
  },
});

function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <BrowserRouter>
          <ServerStatusGate>
          <Routes>
            <Route path="/login" element={<LoginPage />} />
            <Route path="/oauth/callback" element={<OAuthCallbackPage />} />
            {/* 부모님이 여는 화면: 로그인하지 않습니다 */}
            <Route path="/link/:token" element={<ParentLinkPage />} />
            <Route path="/parents/kakao-callback" element={<ParentKakaoCallbackPage />} />
            <Route element={<ProtectedRoute />}>
              <Route element={<AppLayout />}>
                <Route path="/parents" element={<ParentsPage />} />
                <Route path="/parents/:parentId/schedules" element={<SchedulesPage />} />
                <Route path="/schedules/:scheduleId/logs" element={<LogsPage />} />
                <Route path="/" element={<Navigate to="/parents" replace />} />
              </Route>
            </Route>
          </Routes>
          </ServerStatusGate>
        </BrowserRouter>
      </AuthProvider>
    </QueryClientProvider>
  );
}

export default App;
