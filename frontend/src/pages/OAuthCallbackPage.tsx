import { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { loginWithKakao } from '../api/auth';
import { useAuth } from '../auth/AuthContext';
import { loginCallbackRedirectUri } from '../auth/kakao';

export function OAuthCallbackPage() {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const { login } = useAuth();
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const code = searchParams.get('code');
    if (!code) {
      setError('카카오 인증 코드가 없습니다.');
      return;
    }

    loginWithKakao(code, loginCallbackRedirectUri())
      .then((user) => {
        login(user);
        navigate('/parents', { replace: true });
      })
      .catch(() => {
        setError('카카오 로그인에 실패했습니다. 다시 시도해주세요.');
      });
  }, [searchParams, login, navigate]);

  if (error) {
    return <p>{error}</p>;
  }

  return <p>로그인 처리 중입니다...</p>;
}
