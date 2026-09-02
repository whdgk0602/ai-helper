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
