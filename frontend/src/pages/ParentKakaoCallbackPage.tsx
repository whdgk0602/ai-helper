import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { ApiError } from '../api/client';
import { linkParentKakao } from '../api/parents';
import { buildParentLinkUrl, parentLinkCallbackRedirectUri } from '../auth/kakao';
import { HappyMandarin, WorriedMandarin } from '../components/Illustrations';
import { BareScreen, StateView } from '../components/ui';
import { UnusableLink } from './ParentLinkPage';

type Result =
  | { step: 'linking' | 'done' | 'unusable' }
  /** refused: 서버가 거절한 이유. 카카오 동의를 다시 받아야 합니다 */
  | { step: 'failed'; refused?: string };

/** 부모님이 카카오 동의를 마치고 돌아오는 화면. 부모님은 로그인하지 않습니다. */
export function ParentKakaoCallbackPage() {
  const [searchParams] = useSearchParams();
  const token = searchParams.get('state');
  const code = searchParams.get('code');
  const [result, setResult] = useState<Result>({ step: 'linking' });

  useEffect(() => {
    if (!token || !code) {
      setResult({ step: token ? 'failed' : 'unusable' });
      return;
    }
    linkParentKakao(token, code, parentLinkCallbackRedirectUri())
      .then(() => setResult({ step: 'done' }))
      .catch((e) => {
        const status = e instanceof ApiError ? e.status : undefined;
        if (status === 404) setResult({ step: 'unusable' });
        else setResult({ step: 'failed', refused: status === 403 ? e.message : undefined });
      });
  }, [token, code]);

  if (result.step === 'unusable') return <UnusableLink />;

  if (result.step === 'failed') {
    return (
      <BareScreen>
        <div className="for-parent">
          <StateView
            illustration={<WorriedMandarin />}
            title="연동하지 못했어요"
            body={result.refused ?? '카카오 동의 화면이 닫혔거나 연결이 잠시 끊겼을 수 있어요.'}
          >
            <a
              href={buildParentLinkUrl(token!, result.refused ? 'talk_message' : undefined)}
              className="btn btn--primary btn--block"
            >
              다시 시도하기
            </a>
          </StateView>
        </div>
      </BareScreen>
    );
  }

  if (result.step === 'done') {
    return (
      <BareScreen>
        <div className="for-parent">
          <StateView
            live
            illustration={<HappyMandarin />}
            title="알림 받을 준비가 끝났어요"
            body={'약 드실 시간에 카카오톡을 보내드릴게요.\n이 화면은 닫으셔도 돼요.'}
          />
        </div>
      </BareScreen>
    );
  }

  return (
    <BareScreen>
      <div className="for-parent">
        <StateView
          live
          illustration={
            <div className="linking" aria-hidden="true">
              <HappyMandarin />
              <span className="linking__dots">
                <span />
                <span />
                <span />
              </span>
            </div>
          }
          title="연동하고 있어요"
          body="잠시만 기다려 주세요."
        />
      </div>
    </BareScreen>
  );
}
