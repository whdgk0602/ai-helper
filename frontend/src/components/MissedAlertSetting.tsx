import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { disableMissedAlert, getMissedAlert } from '../api/alerts';
import { useAuth } from '../auth/AuthContext';
import { buildAlertConsentUrl } from '../auth/kakao';

/** 부모님이 답하지 않으면 자녀 본인 카카오톡으로 알려주는 설정. 상태를 불러오지 못하면 숨깁니다. */
export function MissedAlertSetting() {
  const { user } = useAuth();
  const userId = user!.id;
  const queryClient = useQueryClient();
  const queryKey = ['missedAlert', userId];
  const { data } = useQuery({ queryKey, queryFn: () => getMissedAlert(userId) });
  const turnOff = useMutation({
    mutationFn: () => disableMissedAlert(userId),
    onSuccess: () => queryClient.invalidateQueries({ queryKey }),
  });

  if (!data) return null;

  return (
    <section className="section alert-setting" aria-labelledby="alert-setting-title">
      <div className="item__text">
        <h2 id="alert-setting-title">미응답 알림 {data.enabled && <span>켜짐</span>}</h2>
        <p>
          {data.failed
            ? '마지막 알림을 보내지 못했어요. 카카오톡을 다시 연결해 주세요.'
            : '부모님이 1시간 동안 답하지 않으시면 내 카카오톡으로 알려드려요.'}
        </p>
        {turnOff.isError && <p className="field__error">끄지 못했어요. 잠시 후 다시 시도해 주세요.</p>}
      </div>
      <div className="alert-setting__actions">
        {(!data.enabled || data.failed) && (
          <a className="btn btn--soft" href={buildAlertConsentUrl()}>
            {data.failed ? '다시 연결하기' : '알림 받기'}
          </a>
        )}
        {data.enabled && (
          <button
            type="button"
            className="btn btn--gray"
            aria-label="미응답 알림 끄기"
            onClick={() => turnOff.mutate()}
            disabled={turnOff.isPending}
          >
            끄기
          </button>
        )}
      </div>
    </section>
  );
}
