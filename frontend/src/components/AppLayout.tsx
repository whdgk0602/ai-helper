import { Link, Outlet, useMatch } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { BrandMark } from './Icons';
import { MissedBand } from './MissedBand';
import { useIsDesktop } from './ui';

export function AppLayout() {
  const { user, logout } = useAuth();
  // 부모님 목록(B)은 본문에 큰 띠를 직접 그립니다. 나머지 화면은 모바일 얇은 띠, 데스크톱 헤더 버튼입니다.
  const onParentsList = useMatch('/parents') !== null;
  const isDesktop = useIsDesktop();

  return (
    <div className="app">
      <header className="app-header">
        <div className="app-header__inner">
          <Link to="/parents" className="brand">
            <BrandMark size={28} />
            챙겨드림
          </Link>
          <div className="app-header__right">
            {!onParentsList && isDesktop && <MissedBand variant="header" />}
            <span className="app-header__user">{user?.name} 님</span>
            <button type="button" className="link-button" onClick={logout}>
              로그아웃
            </button>
          </div>
        </div>
      </header>

      {!onParentsList && !isDesktop && (
        <div className="band-slot--slim">
          <MissedBand variant="slim" />
        </div>
      )}

      <main className="page">
        <Outlet />
      </main>
    </div>
  );
}
