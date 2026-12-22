import { Navigate, Outlet } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';

export function ProtectedRoute() {
  const { user, sessionExpired } = useAuth();
  if (!user) {
    return <Navigate to={sessionExpired ? '/login?expired=1' : '/login'} replace />;
  }
  return <Outlet />;
}
