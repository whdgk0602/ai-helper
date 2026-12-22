import { useSearchParams } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { buildKakaoAuthorizeUrl, loginCallbackRedirectUri } from '../auth/kakao';
import { BrandMark, CheckMark, KakaoSymbol, PillIcon } from '../components/Icons';

const WEEK = [
  { day: '월', status: 'taken' },
  { day: '화', status: 'taken' },
  { day: '수', status: 'taken' },
  { day: '목', status: 'taken' },
  { day: '금', status: 'today' },
  { day: '토', status: 'none' },
  { day: '일', status: 'none' },
] as const;

export function LoginPage() {
  const [searchParams] = useSearchParams();
  const { sessionExpired } = useAuth();
  const expired = sessionExpired || searchParams.get('expired') === '1';

  const handleLogin = () => {
    window.location.href = buildKakaoAuthorizeUrl(loginCallbackRedirectUri());
  };

  return (
    <div className="login">
      <section className="login__hero">
        <span className="login__brand">
          <BrandMark size={26} inverted />
          챙겨드림
        </span>
        <h1 className="login__headline">
          오늘 부모님 약,
          <br />
          드셨나요?
        </h1>
        <p className="login__lead">
          약 드실 시간에 카카오톡을 보내고,
          <br />
          답하셨는지 바로 보여드려요.
        </p>
        <div className="login__week" aria-hidden="true">
          {WEEK.map(({ day, status }) => (
            <span key={day} className="login__day" data-status={status}>
              {day}
              {status === 'taken' && <CheckMark size={24} />}
              {status === 'today' && <PillIcon size={28} />}
              {status === 'none' && <span />}
            </span>
          ))}
        </div>
      </section>

      <section className="login__body">
        {expired ? (
          <div className="login__notice" role="status">
            <p className="login__notice-title">로그인이 만료되었어요</p>
            <p>안전을 위해 다시 로그인해 주세요.</p>
          </div>
        ) : (
          <div>
            <h2 className="login__note-title">부모님은 앱을 설치하지 않아도 됩니다</h2>
            <p className="text-muted">
              카카오톡으로 온 메시지의 버튼을
              <br />한 번 누르시면 끝이에요.
            </p>
          </div>
        )}
        <button type="button" className="btn btn--kakao btn--block" onClick={handleLogin}>
          <KakaoSymbol />
          카카오 로그인
        </button>
      </section>
    </div>
  );
}
