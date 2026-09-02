import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AuthProvider } from './auth/AuthContext';
import { AppLayout } from './components/AppLayout';
import { ProtectedRoute } from './components/ProtectedRoute';
import { LoginPage } from './pages/LoginPage';
import { OAuthCallbackPage } from './pages/OAuthCallbackPage';
import { ParentKakaoCallbackPage } from './pages/ParentKakaoCallbackPage';
import { ParentsPage } from './pages/ParentsPage';
import { SchedulesPage } from './pages/SchedulesPage';
import { LogsPage } from './pages/LogsPage';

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
              <Route path="/parents/kakao-callback" element={<ParentKakaoCallbackPage />} />
              <Route element={<AppLayout />}>
                <Route path="/parents" element={<ParentsPage />} />
                <Route path="/parents/:parentId/schedules" element={<SchedulesPage />} />
                <Route path="/schedules/:scheduleId/logs" element={<LogsPage />} />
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
