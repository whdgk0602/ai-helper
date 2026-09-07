import { useQuery } from '@tanstack/react-query';
import { Link, Outlet, useParams } from 'react-router-dom';
import { getMissedCount } from '../api/logs';
import { listParents } from '../api/parents';
import { useAuth } from '../auth/AuthContext';
import { Logo } from './Logo';

interface Crumb {
  label: string;
  to?: string;
}

function useBreadcrumb(userId: number): Crumb[] {
  const { parentId, scheduleId } = useParams<{ parentId?: string; scheduleId?: string }>();

  const parentsQuery = useQuery({
    queryKey: ['parents', userId],
    queryFn: () => listParents(userId),
    enabled: !!parentId,
  });

  const crumbs: Crumb[] = [{ label: '부모님', to: '/parents' }];

  if (parentId) {
    const parent = parentsQuery.data?.find((p) => p.id === Number(parentId));
    crumbs.push({ label: parent?.name ?? '스케줄', to: `/parents/${parentId}/schedules` });
  }
  if (scheduleId) {
    crumbs.push({ label: '복용 이력' });
  }

  return crumbs;
}

export function AppLayout() {
  const { user, logout } = useAuth();
  const userId = user!.id;

  const missedCountQuery = useQuery({
    queryKey: ['missedCount', userId],
    queryFn: () => getMissedCount(userId),
  });
  const missedCount = missedCountQuery.data?.count ?? 0;
  const crumbs = useBreadcrumb(userId);

  return (
    <div style={{ minHeight: '100%', display: 'flex', flexDirection: 'column' }}>
      <header
        style={{
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          background: 'var(--surface)',
          borderBottom: '1px solid var(--line)',
          padding: '0 20px',
          height: 56,
        }}
      >
        <Link to="/parents" style={{ display: 'flex', alignItems: 'center', gap: 9 }}>
          <Logo variant="tile" tileSize={26} size={15} />
          <span style={{ fontSize: 16, fontWeight: 600 }}>챙겨드림</span>
        </Link>
        <div style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
          <span style={{ fontSize: 13, color: 'var(--ink-soft)' }}>{user?.name}님</span>
          <button
            onClick={logout}
            style={{
              height: 32,
              padding: '0 14px',
              borderRadius: 'var(--radius-pill)',
              border: '1px solid var(--line-outer)',
              fontSize: 12.5,
              fontWeight: 500,
              color: 'var(--ink-soft)',
              background: 'var(--surface)',
            }}
          >
            로그아웃
          </button>
        </div>
      </header>

      <MissedBand count={missedCount} />

      {crumbs.length > 1 && (
        <nav aria-label="현재 위치">
          <div
            style={{
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              maxWidth: 480,
              width: '100%',
              margin: '0 auto',
              boxSizing: 'border-box',
              padding: '10px 20px 0',
            }}
          >
            <Link
              to={crumbs[crumbs.length - 2].to ?? '/parents'}
              aria-label="뒤로"
              style={{ display: 'flex', alignItems: 'center', gap: 4, fontSize: 15, fontWeight: 600, color: 'var(--ink-soft)' }}
            >
              <span style={{ fontSize: 22, lineHeight: 1 }}>‹</span> 뒤로
            </Link>
            <span style={{ fontSize: 15, fontWeight: 600, color: 'var(--ink-soft)' }}>
              {crumbs.map((c) => c.label).join(' ')} ›
            </span>
          </div>
        </nav>
      )}

      <main style={{ flex: 1, padding: '20px', maxWidth: 480, width: '100%', margin: '0 auto' }}>
        <Outlet />
      </main>
    </div>
  );
}

function MissedBand({ count }: { count: number }) {
  const isMissed = count > 0;
  return (
    <div style={{ maxWidth: 480, width: '100%', margin: '12px auto 0', boxSizing: 'border-box', padding: '0 20px' }}>
    <Link
      to="/parents"
      style={{
        display: 'flex',
        alignItems: 'center',
        gap: 12,
        padding: '12px 14px',
        borderRadius: 14,
        background: isMissed ? 'var(--missed-bg)' : 'var(--good-bg)',
      }}
    >
      <span
        style={{
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'center',
          width: 30,
          height: 30,
          borderRadius: '50%',
          flexShrink: 0,
          background: isMissed ? 'var(--missed-bar)' : 'var(--good-text)',
          color: '#fff',
          fontSize: 13,
          fontWeight: 600,
        }}
      >
        {isMissed ? count : '✓'}
      </span>
      <span style={{ flex: 1, minWidth: 0 }}>
        <span
          style={{
            display: 'block',
            fontSize: 14,
            fontWeight: 600,
            color: isMissed ? 'var(--missed-text)' : '#2f6b4f',
          }}
        >
          {isMissed ? `미응답 ${count}건` : '오늘 예정된 복약 모두 확인'}
        </span>
        <span style={{ display: 'block', fontSize: 12.5, color: 'var(--ink-faint)' }}>
          {isMissed ? '부모님 복약 여부를 확인해주세요' : '지금까지 응답이 모두 정상 처리됐어요'}
        </span>
      </span>
      <span style={{ fontSize: 13, color: isMissed ? 'var(--missed-text)' : '#2f6b4f', flexShrink: 0 }}>확인 ›</span>
    </Link>
    </div>
  );
}
