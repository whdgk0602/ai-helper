import { useQuery } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import { ApiError } from '../api/client';
import { getParentLink } from '../api/parents';
import { buildParentLinkUrl } from '../auth/kakao';
import { KakaoSymbol } from '../components/Icons';
import { HappyMandarin, WorriedMandarin } from '../components/Illustrations';
import { BareScreen, NetworkErrorView, StateView } from '../components/ui';

/** 부모님이 자녀에게 받은 링크로 여는 화면. 로그인 없이 버튼 하나만 보여줍니다. */
export function ParentLinkPage() {
  const token = useParams().token!;
  const { data, error, refetch } = useQuery({
    queryKey: ['parentLink', token],
    queryFn: () => getParentLink(token),
  });

  if (error instanceof ApiError && error.status === 404) return <UnusableLink />;
  if (error) {
    return (
      <BareScreen>
        <NetworkErrorView onRetry={() => refetch()} />
      </BareScreen>
    );
  }
  if (!data) {
    return (
      <BareScreen>
        <StateView live illustration={<HappyMandarin />} title="링크를 열고 있어요" body="잠시만 기다려 주세요." />
      </BareScreen>
    );
  }

  return (
    <BareScreen>
      <div className="for-parent">
        <StateView
          illustration={<HappyMandarin />}
          title={
            <>
              {data.parentName} 님,
              <br />약 드실 시간을 알려드릴게요
            </>
          }
          body={`${data.childName ?? '자녀분'}${data.childName ? ' 님이' : '이'} 보낸 링크예요.\n아래 버튼을 누르고 '카카오톡 메시지 전송'에 동의해 주세요.\n처음 한 번만 하시면 돼요.`}
        >
          <a href={buildParentLinkUrl(token)} className="btn btn--kakao btn--block">
            <KakaoSymbol />
            카카오톡으로 알림 받기
          </a>
        </StateView>
      </div>
    </BareScreen>
  );
}

export function UnusableLink() {
  return (
    <BareScreen>
      <div className="for-parent">
        <StateView
          illustration={<WorriedMandarin />}
          title="사용할 수 없는 링크예요"
          body={'이미 연동을 마쳤거나 기간이 지난 링크예요.\n알림이 오지 않으면 자녀분께 링크를 다시 보내 달라고 해 주세요.'}
        />
      </div>
    </BareScreen>
  );
}
