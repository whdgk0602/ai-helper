// 디자인 원본(chaenggyeodream-handoff-v2)의 SVG를 그대로 옮긴 아이콘입니다. 모두 장식용이라 aria-hidden입니다.
// 여러 색을 쓰는 큰 그림은 Illustrations.tsx에 있습니다.
import type { LogStatus } from '../api/logs';

interface IconProps {
  size?: number;
  className?: string;
}

const base = (size: number, className?: string) => ({
  width: size,
  height: size,
  className,
  viewBox: '0 0 24 24',
  'aria-hidden': true as const,
  style: { flex: 'none' as const },
});

const line = { fill: 'none', strokeLinecap: 'round' as const, strokeLinejoin: 'round' as const };

/** 답장 말풍선 + "드셨어요" 체크. 파비콘과 같은 모양입니다. */
export function BrandMark({ size = 26 }: { size?: number }) {
  return (
    <svg {...base(size)} viewBox="0 0 28 28">
      <path
        d="M14 2.5c7 0 12 4.4 12 10.3S21 23 14 23c-1.2 0-2.3-.1-3.4-.4L5.5 25.5l.8-4.9C3.6 18.8 2 16 2 12.8 2 6.9 7 2.5 14 2.5z"
        fill="#1D7F50"
      />
      <path d="M9 13l3.5 3.5L19.2 9.5" {...line} stroke="#FFFFFF" strokeWidth="2.9" />
    </svg>
  );
}

export function TakenIcon({ size = 20, className }: IconProps) {
  return (
    <svg {...base(size, className)}>
      <circle cx="12" cy="12" r="12" fill="#1D7F50" />
      <path d="M7 12.5l3.3 3.2L17 9" {...line} stroke="#FFFFFF" strokeWidth="2.7" />
    </svg>
  );
}

export function PendingIcon({ size = 20, className }: IconProps) {
  return (
    <svg {...base(size, className)}>
      <circle cx="12" cy="12" r="12" fill="#D9DFDC" />
      <path d="M12 7v5.3l3.3 2" {...line} stroke="#5A6361" strokeWidth="2.3" />
    </svg>
  );
}

/** 원 안 느낌표: 미응답 전용. onDark는 주황 배지 위(흰 원)에 쓰는 버전입니다. */
export function MissedIcon({ size = 20, className, onDark = false }: IconProps & { onDark?: boolean }) {
  return (
    <svg {...base(size, className)}>
      <circle cx="12" cy="12" r="12" fill={onDark ? '#FFFFFF' : '#C24A0A'} />
      <path d="M12 6.5v6.5M12 17.2v.1" {...line} stroke={onDark ? '#C24A0A' : '#FFFFFF'} strokeWidth="2.9" />
    </svg>
  );
}

export function FailedIcon({ size = 20, className }: IconProps) {
  return (
    <svg {...base(size, className)}>
      <circle cx="12" cy="12" r="10.8" fill="#FFFFFF" stroke="#B02A45" strokeWidth="2.2" />
      <path d="M8.7 8.7l6.6 6.6M15.3 8.7l-6.6 6.6" {...line} stroke="#B02A45" strokeWidth="2.4" />
    </svg>
  );
}

export function StatusIcon({ status, size = 20 }: { status: LogStatus; size?: number }) {
  switch (status) {
    case 'taken':
      return <TakenIcon size={size} />;
    case 'missed':
      return <MissedIcon size={size} />;
    case 'failed':
      return <FailedIcon size={size} />;
    default:
      return <PendingIcon size={size} />;
  }
}

export function ChevronRight({ size = 16 }: { size?: number }) {
  return (
    <svg {...base(size)}>
      <path d="M9.5 6l6 6-6 6" {...line} stroke="currentColor" strokeWidth="2.2" />
    </svg>
  );
}

export function ChevronLeft({ size = 24 }: { size?: number }) {
  return (
    <svg {...base(size)}>
      <path d="M14.5 5.5L8 12l6.5 6.5" {...line} stroke="currentColor" strokeWidth="2.4" />
    </svg>
  );
}

export function PlusIcon({ size = 18 }: { size?: number }) {
  return (
    <svg {...base(size)}>
      <path d="M12 5.5v13M5.5 12h13" {...line} stroke="currentColor" strokeWidth="2.8" />
    </svg>
  );
}

export function UnlinkedIcon({ size = 16 }: { size?: number }) {
  return (
    <svg {...base(size)}>
      <circle cx="12" cy="12" r="10" fill="none" stroke="#626B69" strokeWidth="2.4" strokeDasharray="4 3.8" />
    </svg>
  );
}

export function LockIcon({ size = 48 }: { size?: number }) {
  return (
    <svg {...base(size)} viewBox="0 0 48 48">
      <circle cx="24" cy="24" r="24" fill="#FFFFFF" />
      <rect x="13" y="22" width="22" height="16" rx="5" fill="#1D7F50" />
      <path d="M17.5 21.5v-4a6.5 6.5 0 0 1 13 0v4" {...line} stroke="#1D7F50" strokeWidth="3.2" />
    </svg>
  );
}

/** 임시 말풍선. 카카오 디벨로퍼스 공식 심볼로 교체가 필요합니다(디자인 README 8-6). */
export function KakaoSymbol({ size = 20 }: { size?: number }) {
  return (
    <svg {...base(size)} viewBox="0 0 20 20">
      <path d="M4 2.5h12a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H9l-4 3.5v-3.5H4a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2z" fill="#000000" />
    </svg>
  );
}
