import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { enableMissedAlert } from '../api/alerts';
import { loginWithKakao } from '../api/auth';
import { useAuth } from '../auth/AuthContext';
import { ALERT_STATE, buildAlertConsentUrl, loginCallbackRedirectUri } from '../auth/kakao';
import { HappyMandarin, WorriedMandarin } from '../components/Illustrations';
import { BareScreen, StateView } from '../components/ui';

/** 카카오에 등록한 콜백 주소 하나를 로그인과 미응답 알림 켜기가 함께 씁니다. */
export function OAuthCallbackPage() {
  const [searchParams] = useSearchParams();
  return searchParams.get('state') === ALERT_STATE ? <AlertCallback /> : <LoginCallback />;
}

function AlertCallback() {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const { user } = useAuth();
  const userId = user?.id;
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    const code = searchParams.get('code');
    if (!code || userId === undefined) {
      setFailed(true);
      return;
    }
    enableMissedAlert(userId, code, loginCallbackRedirectUri())
      .then(() => navigate('/parents', { replace: true }))
      .catch(() => setFailed(true));
  }, [searchParams, userId, navigate]);

  if (failed) {
    return (
      <BareScreen>
        <StateView
          illustration={<WorriedMandarin />}
          title="알림을 켜지 못했어요"
          body={'로그인한 카카오 계정으로\n카카오톡 메시지 전송에 동의해 주세요.'}
        >
          <a href={buildAlertConsentUrl()} className="btn btn--primary btn--block">
            다시 시도하기
          </a>
          <Link to="/parents" className="btn btn--text btn--block">
            부모님 목록으로
          </Link>
        </StateView>
      </BareScreen>
    );
  }

  return (
    <BareScreen>
      <StateView live illustration={<HappyMandarin />} title="알림을 켜고 있어요" body="잠시만 기다려 주세요." />
    </BareScreen>
  );
}

function LoginCallback() {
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
