import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { getMissedSummary } from '../api/logs';
import { useAuth } from '../auth/AuthContext';
import { ChevronRight, MissedIcon, TakenIcon } from './Icons';

export function useMissedSummary() {
  const { user } = useAuth();
  const userId = user!.id;
  return useQuery({
    queryKey: ['missedCount', userId],
    queryFn: () => getMissedSummary(userId),
  });
}

/** 미응답 띠를 누르면 가장 최근 미응답이 있는 스케줄의 이력으로 갑니다(리디자인 스펙 2번). */
function targetOf(latestScheduleId: number | null): string {
  return latestScheduleId ? `/schedules/${latestScheduleId}/logs` : '/parents';
}

type Variant = 'large' | 'slim' | 'header';

/**
 * 공통 헤더의 미응답 표시.
 * - 불러오는 동안: 회색 자리 표시
 * - 불러오기 실패: 숨김 ("모두 확인"을 확인 없이 보여주면 안 됩니다)
 * - 1건 이상: 주황 띠 / 0건: 초록 "오늘 예정된 복약 모두 확인"
 */
export function MissedBand({ variant }: { variant: Variant }) {
  const { data, isLoading, isError } = useMissedSummary();

  if (isLoading) {
    if (variant === 'header') return null;
    return (
      <span
        className={`skeleton band-skeleton ${variant === 'large' ? 'band-large' : ''}`}
        role="status"
        aria-label="미응답 건수를 불러오고 있어요"
      />
    );
  }
  if (isError || !data) return null;

  const missed = data.count > 0;

  if (variant === 'header') {
    return missed ? (
      <Link className="header-alert" data-state="missed" to={targetOf(data.latestScheduleId)}>
        <MissedIcon size={20} onDark />
        미응답 {data.count}건
        <ChevronRight size={18} color="#FFFFFF" />
      </Link>
    ) : (
      <span className="header-alert" data-state="clear">
        <TakenIcon size={20} />
        모두 확인
      </span>
    );
  }

  if (variant === 'slim') {
    return missed ? (
      <Link className="alert-band" data-state="missed" to={targetOf(data.latestScheduleId)}>
        <MissedIcon size={22} onDark />
        미응답 {data.count}건
        <span className="alert-band__action">기록 보기</span>
        <ChevronRight size={20} color="#FFFFFF" />
      </Link>
    ) : (
      <div className="alert-band" data-state="clear">
        <TakenIcon size={22} />
        오늘 예정된 복약 모두 확인
      </div>
    );
  }

  return missed ? (
    <Link className="band-large" data-state="missed" to={targetOf(data.latestScheduleId)}>
      <MissedIcon size={44} onDark />
      <span className="band-large__text">
        <span className="band-large__title">미응답 {data.count}건</span>
        <span>답이 없었던 약이 있어요</span>
      </span>
      <ChevronRight size={24} color="#FFFFFF" />
    </Link>
  ) : (
    <div className="band-large" data-state="clear">
      <TakenIcon size={44} />
      <span className="band-large__text">
        <span className="band-large__title">오늘 예정된 복약 모두 확인</span>
      </span>
    </div>
  );
}
