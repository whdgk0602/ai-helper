import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { getMissedSummary, LIVE_REFRESH, MissedSummary, resolveToday, TodayState } from '../api/logs';
import { useAuth } from '../auth/AuthContext';
import { ChevronRight, FailedIcon, MissedIcon, PendingIcon, TakenIcon } from './Icons';
import { AllClearPicture, EmptyPicture, MissedPicture } from './Illustrations';

export function useMissedSummary() {
  const { user } = useAuth();
  const userId = user!.id;
  return useQuery({
    queryKey: ['missedCount', userId],
    queryFn: () => getMissedSummary(userId),
    ...LIVE_REFRESH,
  });
}

/** 미응답 띠를 누르면 가장 최근 미응답이 있는 스케줄의 이력으로 갑니다(리디자인 스펙 2번). */
function targetOf(latestScheduleId: number | null): string {
  return latestScheduleId ? `/schedules/${latestScheduleId}/logs` : '/parents';
}

/** 미응답이 없을 때의 문구. 시안의 "모두 확인"은 오늘 약을 전부 드신 날에만 씁니다(리디자인 스펙 4번). */
function todayText(summary: MissedSummary, today: TodayState): { badge: string; title: [string, string] } {
  switch (today) {
    case 'failed':
      return { badge: `발송 실패 ${summary.todayFailed}건`, title: ['보내지 못한', '알림이 있어요'] };
    case 'none':
      return { badge: '오늘 예정된 복약 없음', title: ['오늘은 보낼', '알림이 없어요'] };
    case 'waiting':
      return {
        badge: `오늘 ${summary.todayTotal}번 중 ${summary.todayCompleted}번 완료`,
        title: ['아직 확인할', '약이 남아 있어요'],
      };
    default:
      return { badge: '오늘 예정된 복약 모두 확인', title: ['오늘 약은', '다 챙겨 드셨어요'] };
  }
}

function TodayIcon({ today, size }: { today: TodayState; size: number }) {
  if (today === 'done') return <TakenIcon size={size} />;
  if (today === 'failed') return <FailedIcon size={size} />;
  return <PendingIcon size={size} />;
}

type Variant = 'large' | 'slim' | 'header';

/**
 * 공통 헤더의 미응답 표시.
 * - 불러오는 동안: 회색 자리 표시
 * - 불러오기 실패: 숨김 ("모두 확인"을 확인 없이 보여주면 안 됩니다)
 * - 1건 이상: 옅은 주황 / 0건: 오늘 진행 상황 (모두 완료일 때만 초록 "모두 확인")
 */
export function MissedBand({ variant }: { variant: Variant }) {
  const { data, isLoading, isError } = useMissedSummary();

  if (isLoading) {
    if (variant === 'header') return null;
    return (
      <div className={`band-slot band-slot--${variant}`}>
        <span className="skeleton band-skeleton" role="status" aria-label="미응답 건수를 불러오고 있어요" />
      </div>
    );
  }
  if (isError || !data) return null;

  const missed = data.count > 0;
  // 프론트가 백엔드보다 먼저 배포되면 오늘 건수가 없습니다. 모르는 상태를 "모두 확인"으로 보여주지 않습니다.
  if (!missed && data.todayTotal === undefined) return null;
  const today = resolveToday(data);
  const text = todayText(data, today);
  const state = today === 'done' ? 'clear' : today;

  if (variant === 'header') {
    return missed ? (
      <Link className="header-alert" data-state="missed" to={targetOf(data.latestScheduleId)}>
        <MissedIcon />
        미응답 {data.count}건
        <ChevronRight />
      </Link>
    ) : (
      <span className="header-alert" data-state={state}>
        <TodayIcon today={today} size={20} />
        {today === 'done' ? '모두 확인' : text.badge}
      </span>
    );
  }

  if (variant === 'slim') {
    return (
      <div className="band-slot band-slot--slim">
        {missed ? (
          <Link className="notice" data-state="missed" to={targetOf(data.latestScheduleId)}>
            <MissedIcon size={22} />
            미응답 {data.count}건
            <span className="notice__action">확인하기</span>
            <ChevronRight />
          </Link>
        ) : (
          <div className="notice" data-state={state}>
            <TodayIcon today={today} size={22} />
            {text.badge}
          </div>
        )}
      </div>
    );
  }

  return (
    <div className="band-slot band-slot--large">
      {missed ? (
        <Link className="hero" data-state="missed" to={targetOf(data.latestScheduleId)}>
          <span className="hero__text">
            <span className="badge" data-status="missed">
              <MissedIcon size={18} onDark />
              미응답 {data.count}건
            </span>
            <span className="hero__title">
              답이 없는 약이
              <br />
              있어요
            </span>
            <span className="hero__action">
              확인하기
              <ChevronRight />
            </span>
          </span>
          <MissedPicture />
        </Link>
      ) : (
        <div className="hero hero--today" data-state={state}>
          <span className="badge hero__badge">
            <TodayIcon today={today} size={18} />
            {text.badge}
          </span>
          <span className="hero__row">
            <span className="hero__title">
              {text.title[0]}
              <br />
              {text.title[1]}
            </span>
            {today === 'done' ? <AllClearPicture /> : <EmptyPicture width={123} />}
          </span>
        </div>
      )}
    </div>
  );
}
