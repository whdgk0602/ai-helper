// 디자인 원본(chaenggyeodream-handoff)의 SVG를 그대로 옮긴 아이콘입니다. 모두 장식용이라 aria-hidden입니다.
import type { LogStatus } from '../api/logs';

interface IconProps {
  size?: number;
  className?: string;
}

const base = (size: number, className?: string) => ({
  width: size,
  height: size,
  className,
  'aria-hidden': true as const,
  style: { flex: 'none' as const },
});

export function BrandMark({ size = 28, inverted = false }: { size?: number; inverted?: boolean }) {
  return (
    <svg width={size} height={size} viewBox="0 0 28 28" aria-hidden="true" style={{ flex: 'none' }}>
      <rect x="1" y="1" width="26" height="26" rx="8" fill={inverted ? '#FFFFFF' : '#6B3F5B'} />
      <path
        d="M8 14.5l4.2 4.2L20.5 10"
        fill="none"
        stroke={inverted ? '#6B3F5B' : '#FFFFFF'}
        strokeWidth="3.2"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </svg>
  );
}

export function TakenIcon({ size = 20, className }: IconProps) {
  return (
    <svg {...base(size, className)} viewBox="0 0 24 24">
      <circle cx="12" cy="12" r="11" fill="#1F6B4A" />
      <path d="M7 12.4l3.4 3.4L17 9" fill="none" stroke="#FFFFFF" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}

export function PendingIcon({ size = 20, className }: IconProps) {
  return (
    <svg {...base(size, className)} viewBox="0 0 24 24">
      <circle cx="12" cy="12" r="10" fill="#FFFFFF" stroke="#574A53" strokeWidth="2" />
      <path d="M12 6.8V12l3.6 2.2" fill="none" stroke="#574A53" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}

/** 세모 느낌표: 미응답 전용. onDark는 주황 배경 위(흰 세모)에 쓰는 버전입니다. */
export function MissedIcon({ size = 20, className, onDark = false }: IconProps & { onDark?: boolean }) {
  const fill = onDark ? '#FFFFFF' : '#A63D0C';
  const mark = onDark ? '#A63D0C' : '#FFFFFF';
  return (
    <svg {...base(size, className)} viewBox="0 0 24 24">
      <path d="M12 2.2L23 21.2H1z" fill={fill} stroke={fill} strokeWidth="2" strokeLinejoin="round" />
      <path d="M12 9v5.4M12 17.9v.1" fill="none" stroke={mark} strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}

export function FailedIcon({ size = 20, className }: IconProps) {
  return (
    <svg {...base(size, className)} viewBox="0 0 24 24">
      <rect x="2" y="2" width="20" height="20" rx="5" fill="#FFFFFF" stroke="#7D1F33" strokeWidth="2" />
      <path d="M8 8l8 8M16 8l-8 8" fill="none" stroke="#7D1F33" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}

/** 상태별 아이콘. onDark는 미응답 배지·약통처럼 주황 배경 위에 놓일 때 씁니다. */
export function StatusIcon({ status, size = 20, onDark = false }: { status: LogStatus; size?: number; onDark?: boolean }) {
  switch (status) {
    case 'taken':
      return <TakenIcon size={size} className="icon" />;
    case 'missed':
      return <MissedIcon size={size} className="icon" onDark={onDark} />;
    case 'failed':
      return <FailedIcon size={size} className="icon" />;
    default:
      return <PendingIcon size={size} className="icon" />;
  }
}

export function ChevronRight({ size = 18, color = '#6B3F5B' }: { size?: number; color?: string }) {
  return (
    <svg {...base(size)} viewBox="0 0 24 24">
      <path d="M9 5l7 7-7 7" fill="none" stroke={color} strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}

export function ChevronLeft({ size = 22 }: { size?: number }) {
  return (
    <svg {...base(size)} viewBox="0 0 24 24">
      <path d="M15 5l-7 7 7 7" fill="none" stroke="#2B1F28" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}

export function PlusIcon({ size = 18 }: { size?: number }) {
  return (
    <svg {...base(size)} viewBox="0 0 24 24">
      <path d="M12 5v14M5 12h14" fill="none" stroke="#FFFFFF" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}

export function UnlinkedIcon({ size = 20 }: { size?: number }) {
  return (
    <svg {...base(size)} viewBox="0 0 24 24">
      <circle cx="12" cy="12" r="10" fill="none" stroke="#675A63" strokeWidth="2" strokeDasharray="4 3.6" />
    </svg>
  );
}

export function PillIcon({ size = 28 }: { size?: number }) {
  return (
    <svg {...base(size)} viewBox="0 0 28 28">
      <g transform="rotate(-45 14 14)">
        <rect x="2" y="8.5" width="24" height="11" rx="5.5" fill="#FFFFFF" stroke="#6B3F5B" strokeWidth="2" />
        <path d="M14 8.5h6.5a5.5 5.5 0 0 1 0 11H14z" fill="#6B3F5B" />
      </g>
    </svg>
  );
}

export function NoSignalIcon({ size = 22 }: { size?: number }) {
  return (
    <svg {...base(size)} viewBox="0 0 24 24">
      <path
        d="M4 10a12 12 0 0 1 16 0M7.5 14a7 7 0 0 1 9 0M12 18.2v.1M4.5 3.5l15 17"
        fill="none"
        stroke="#2B1F28"
        strokeWidth="2.3"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </svg>
  );
}

export function LockIcon({ size = 22 }: { size?: number }) {
  return (
    <svg {...base(size)} viewBox="0 0 24 24">
      <rect x="4" y="10.5" width="16" height="11" rx="3" fill="#6B3F5B" />
      <path d="M7.5 10V7.5a4.5 4.5 0 0 1 9 0V10" fill="none" stroke="#6B3F5B" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}

export function PersonIcon({ size = 38 }: { size?: number }) {
  return (
    <svg {...base(size)} viewBox="0 0 24 24">
      <path
        d="M12 12.5a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM4.5 20.5c.6-3.6 3.6-5.5 7.5-5.5s6.9 1.9 7.5 5.5"
        fill="none"
        stroke="#6B3F5B"
        strokeWidth="2.2"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </svg>
  );
}

export function CheckMark({ size = 24, color = '#1F6B4A', strokeWidth = 3 }: { size?: number; color?: string; strokeWidth?: number }) {
  return (
    <svg {...base(size)} viewBox="0 0 24 24">
      <path d="M5 12.5l4.6 4.6L19 7.5" fill="none" stroke={color} strokeWidth={strokeWidth} strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}

/** 임시 말풍선. 카카오 디벨로퍼스 공식 심볼로 교체가 필요합니다(디자인 README 8-5). */
export function KakaoSymbol({ size = 20 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 20 20" aria-hidden="true">
      <path d="M4 2.5h12a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H9l-4 3.5v-3.5H4a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2z" fill="#000000" />
    </svg>
  );
}
