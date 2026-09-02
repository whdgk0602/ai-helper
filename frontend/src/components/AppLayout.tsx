import { useQuery } from '@tanstack/react-query';
import { Outlet } from 'react-router-dom';
import { getMissedCount } from '../api/logs';
import { useAuth } from '../auth/AuthContext';

export function AppLayout() {
  const { user, logout } = useAuth();

  const missedCountQuery = useQuery({
    queryKey: ['missedCount', user?.id],
    queryFn: () => getMissedCount(user!.id),
    enabled: !!user,
  });
  const missedCount = missedCountQuery.data?.count ?? 0;

  return (
    <div>
      <header>
        <span>챙겨드림</span>
        {user && (
          <span>
            {user.name}님 {missedCount > 0 && <span>미응답 {missedCount}건</span>}{' '}
            <button onClick={logout}>로그아웃</button>
          </span>
        )}
      </header>
      <main>
        <Outlet />
      </main>
    </div>
  );
}
