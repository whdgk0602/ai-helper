import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { linkParentKakao } from '../api/parents';
import { buildKakaoAuthorizeUrl, parentLinkCallbackRedirectUri } from '../auth/kakao';
import { BrandMark, PersonIcon } from '../components/Icons';
import { BareScreen, Pillbox, StateView } from '../components/ui';

export function ParentKakaoCallbackPage() {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const [error, setError] = useState<string | null>(null);
  const parentId = searchParams.get('state');

  useEffect(() => {
    const code = searchParams.get('code');
    if (!code || !parentId) {
      setError('카카오 연동에 필요한 정보가 없습니다.');
      return;
    }

    linkParentKakao(Number(parentId), code, parentLinkCallbackRedirectUri())
      .then(() => navigate('/parents', { replace: true }))
      .catch(() => setError('카카오 계정 연동에 실패했습니다. 다시 시도해주세요.'));
  }, [searchParams, parentId, navigate]);

  if (error) {
    return (
      <BareScreen brand={false}>
        <StateView
          illustration={<Pillbox mark="no-signal" />}
          title="연동하지 못했어요"
          body={`${error}\n카카오 동의 화면이 중간에 닫혔거나 연결이 잠시 끊겼을 수 있어요.\n등록한 부모님 정보는 그대로 있어요.`}
        >
          {parentId && (
            <button
              type="button"
              className="btn btn--primary btn--block"
              onClick={() => (window.location.href = buildKakaoAuthorizeUrl(parentLinkCallbackRedirectUri(), parentId))}
            >
              다시 연동하기
            </button>
          )}
          <Link to="/parents" className="btn btn--ghost btn--block">
            부모님 목록으로
          </Link>
        </StateView>
      </BareScreen>
    );
  }

  return (
    <BareScreen brand={false}>
      <StateView
        live
        illustration={
          <div className="linking" aria-hidden="true">
            <span className="linking__tile">
              <BrandMark size={44} />
            </span>
            <span className="linking__dots">
              <span />
              <span />
              <span />
            </span>
            <span className="linking__tile linking__tile--light">
              <PersonIcon size={38} />
            </span>
          </div>
        }
        title={
          <>
            카카오 계정을
            <br />
            연동하고 있어요
          </>
        }
        body={'잠시만 기다려 주세요.\n끝나면 부모님 목록으로 이동해요.'}
      />
    </BareScreen>
  );
}
