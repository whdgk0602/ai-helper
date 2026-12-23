import { useSearchParams } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { buildKakaoAuthorizeUrl, loginCallbackRedirectUri } from '../auth/kakao';
import { BrandMark, KakaoSymbol } from '../components/Icons';
import { LoginScene } from '../components/Illustrations';

export function LoginPage() {
  const [searchParams] = useSearchParams();
  const { sessionExpired } = useAuth();
  const expired = sessionExpired || searchParams.get('expired') === '1';

  const handleLogin = () => {
    window.location.href = buildKakaoAuthorizeUrl(loginCallbackRedirectUri());
  };

  return (
    <main className="login">
      <span className="brand brand--large">
        <BrandMark />
        챙겨드림
      </span>
      <h1 className="login__headline">
        부모님 약 드셨는지
        <br />
        멀리서도 알 수 있어요
      </h1>
      <p className="login__lead">
        약 드실 시간에 카카오톡을 보내고
        <br />
        답하셨는지 바로 보여드려요.
      </p>
      <div className="login__scene">
        <LoginScene />
      </div>
      <div className="login__actions">
        {expired ? (
          <div className="login__notice" role="status">
            <strong>로그인이 만료되었어요</strong>
            <p>다시 로그인해 주세요.</p>
          </div>
        ) : (
          <p className="login__note">부모님은 앱을 설치하지 않아도 됩니다</p>
        )}
        <button type="button" className="btn btn--kakao btn--block" onClick={handleLogin}>
          <KakaoSymbol />
          카카오 로그인
        </button>
      </div>
    </main>
  );
}
