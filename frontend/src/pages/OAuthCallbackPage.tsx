import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { loginWithKakao } from '../api/auth';
import { useAuth } from '../auth/AuthContext';
import { loginCallbackRedirectUri } from '../auth/kakao';
import { HappyMandarin, WorriedMandarin } from '../components/Illustrations';
import { BareScreen, StateView } from '../components/ui';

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
    return (
      <BareScreen>
        <StateView illustration={<WorriedMandarin />} title="로그인하지 못했어요" body={error}>
          <Link to="/login" className="btn btn--primary btn--block">
            로그인 화면으로
          </Link>
        </StateView>
      </BareScreen>
    );
  }

  return (
    <BareScreen>
      <StateView live illustration={<HappyMandarin />} title="로그인하고 있어요" body="잠시만 기다려 주세요." />
    </BareScreen>
  );
}
