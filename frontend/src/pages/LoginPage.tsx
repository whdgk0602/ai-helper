import { buildKakaoAuthorizeUrl, loginCallbackRedirectUri } from '../auth/kakao';
import { Logo } from '../components/Logo';

export function LoginPage() {
  const handleLogin = () => {
    window.location.href = buildKakaoAuthorizeUrl(loginCallbackRedirectUri());
  };

  return (
    <div
      style={{
        minHeight: '100%',
        background: 'var(--paper)',
        display: 'flex',
        flexDirection: 'column',
        justifyContent: 'space-between',
        alignItems: 'center',
        padding: '0 24px',
      }}
    >
      <div />

      <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', gap: 16, textAlign: 'center' }}>
        <Logo size={44} />
        <h1 style={{ fontSize: 30, fontWeight: 600, letterSpacing: '-0.02em' }}>챙겨드림</h1>
        <p style={{ fontSize: 15.5, color: 'var(--ink-soft)', lineHeight: 1.65 }}>
          부모님의 복약 여부를,
          <br />
          카카오톡 버튼 한 번으로 확인하세요
        </p>
      </div>

      <div style={{ width: '100%', maxWidth: 360, paddingBottom: 24, display: 'flex', flexDirection: 'column', gap: 12 }}>
        <button
          onClick={handleLogin}
          style={{
            width: '100%',
            height: 54,
            borderRadius: 'var(--radius-pill)',
            background: 'var(--kakao-bg)',
            color: 'var(--kakao-text)',
            fontSize: 16,
            fontWeight: 600,
          }}
        >
          카카오로 시작하기
        </button>
        <p style={{ fontSize: 12.5, color: 'var(--ink-faint)', textAlign: 'center', lineHeight: 1.6 }}>
          부모님은 앱을 설치하지 않아도 돼요.
          <br />
          카카오톡으로 온 메시지의 버튼만 누르시면 됩니다.
        </p>
      </div>
    </div>
  );
}
