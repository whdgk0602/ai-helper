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
