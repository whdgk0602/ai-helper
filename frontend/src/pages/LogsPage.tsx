import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { listLogs, MedicationLog } from '../api/logs';

type LogState = 'completed' | 'pending' | 'missed' | 'failed';

const STATE_CONFIG: Record<LogState, { symbol: string; label: string; text: string; bg: string; bar?: string }> = {
  completed: { symbol: '✓', label: '복용 완료', text: 'var(--good-text)', bg: 'var(--good-bg)' },
  pending: { symbol: '…', label: '대기중', text: 'var(--pending-text)', bg: 'var(--pending-bg)' },
  missed: { symbol: '!', label: '미응답', text: 'var(--missed-text)', bg: 'var(--missed-bg)', bar: 'var(--missed-bar)' },
  failed: { symbol: '×', label: '발송 실패', text: 'var(--failed-text)', bg: 'var(--failed-bg)', bar: 'var(--failed-bar)' },
};

function resolveState(log: MedicationLog): LogState {
  if (log.status === 'COMPLETED') return 'completed';
  if (log.status === 'MISSED') return 'missed';
  return log.sendFailureReason ? 'failed' : 'pending';
}

function isToday(iso: string): boolean {
  const d = new Date(iso);
  const now = new Date();
  return d.toDateString() === now.toDateString();
}

function dateLabel(iso: string): string {
  if (isToday(iso)) return '오늘';
  const d = new Date(iso);
  return `${d.getMonth() + 1}.${d.getDate()}`;
}

function timeLabel(iso: string): string {
  return iso.slice(11, 16);
}

function minutesBetween(a: string, b: string): number {
  return Math.round((new Date(b).getTime() - new Date(a).getTime()) / 60000);
}

const PAGE_SIZE = 10;

export function LogsPage() {
  const { scheduleId } = useParams<{ scheduleId: string }>();
  const scheduleIdNum = Number(scheduleId);
  const [visibleCount, setVisibleCount] = useState(PAGE_SIZE);

  const logsQuery = useQuery({
    queryKey: ['logs', scheduleIdNum],
    queryFn: () => listLogs(scheduleIdNum),
  });

  const logs = logsQuery.data ?? [];
  const sorted = [...logs].sort((a, b) => (a.scheduledAt < b.scheduledAt ? 1 : -1));

  const now = Date.now();
  const recent = sorted.filter((l) => now - new Date(l.scheduledAt).getTime() <= 7 * 24 * 60 * 60 * 1000);
  const completedCount = recent.filter((l) => resolveState(l) === 'completed').length;
  const missedCount = recent.filter((l) => resolveState(l) === 'missed').length;

  const visible = sorted.slice(0, visibleCount);

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
      <div>
        <h2 style={{ fontSize: 19 }}>복용 이력</h2>
        {sorted.length > 0 && (
          <p style={{ marginTop: 4, fontSize: 12.5, color: 'var(--ink-faint)' }}>
            최근 7일 · 완료 {completedCount} · 미응답 {missedCount}
          </p>
        )}
      </div>

      {logsQuery.isLoading && <p style={{ color: 'var(--ink-soft)', fontSize: 14.5 }}>불러오는 중...</p>}
      {sorted.length === 0 && !logsQuery.isLoading && (
        <p style={{ color: 'var(--ink-soft)', fontSize: 14.5 }}>기록이 없습니다.</p>
      )}

      <ul>
        {visible.map((log, i) => (
          <li
            key={log.id}
            style={{
              display: 'grid',
              gridTemplateColumns: '44px 18px 1fr',
              columnGap: 4,
            }}
          >
            <span
              style={{
                paddingTop: 14,
                fontSize: 12.5,
                fontWeight: isToday(log.scheduledAt) ? 600 : 400,
                color: isToday(log.scheduledAt) ? 'var(--ink)' : 'var(--ink-faint)',
              }}
            >
              {dateLabel(log.scheduledAt)}
            </span>

            <span style={{ position: 'relative', display: 'flex', justifyContent: 'center' }}>
              {i !== visible.length - 1 && (
                <span
                  style={{
                    position: 'absolute',
                    top: 20,
                    bottom: -12,
                    width: 1.5,
                    background: 'var(--line)',
                  }}
                />
              )}
              <span
                style={{
                  marginTop: 18,
                  width: 11,
                  height: 11,
                  borderRadius: '50%',
                  background: STATE_CONFIG[resolveState(log)].text,
                  flexShrink: 0,
                  zIndex: 1,
                }}
              />
            </span>

            <LogCard log={log} />
          </li>
        ))}
      </ul>

      {visibleCount < sorted.length && (
        <button
          onClick={() => setVisibleCount((c) => c + PAGE_SIZE)}
          style={{ alignSelf: 'center', fontSize: 13.5, color: 'var(--ink-soft)', padding: '8px 0' }}
        >
          이전 기록 더 보기
        </button>
      )}
    </div>
  );
}

function LogCard({ log }: { log: MedicationLog }) {
  const state = resolveState(log);
  const config = STATE_CONFIG[state];

  let sub: string | null = null;
  if (state === 'completed' && log.respondedAt) {
    const diff = minutesBetween(log.scheduledAt, log.respondedAt);
    sub = diff <= 0 ? '바로 응답했어요' : `${diff}분 만에 응답했어요`;
  } else if (state === 'pending') {
    sub = '메시지 발송됨 · 응답 대기';
  } else if (state === 'missed') {
    sub = '전화로 확인해보시는 건 어때요?';
  } else if (state === 'failed') {
    sub = log.sendFailureReason;
  }

  return (
    <div
      style={{
        marginBottom: 12,
        background: 'var(--surface)',
        border: '1px solid var(--line)',
        borderLeft: config.bar ? `2px solid ${config.bar}` : '1px solid var(--line)',
        borderRadius: 'var(--radius-block)',
        padding: '12px 14px',
      }}
    >
      <div style={{ display: 'flex', alignItems: 'baseline', justifyContent: 'space-between', gap: 8 }}>
        <span style={{ fontSize: 15.5, fontWeight: 600 }}>{timeLabel(log.scheduledAt)} 예정</span>
        <span
          style={{
            fontSize: 11.5,
            fontWeight: 600,
            padding: '2px 8px',
            borderRadius: 'var(--radius-pill)',
            background: config.bg,
            color: config.text,
            whiteSpace: 'nowrap',
          }}
        >
          {config.symbol} {config.label}
        </span>
      </div>
      {sub && <p style={{ marginTop: 4, fontSize: 13, color: 'var(--ink-soft)' }}>{sub}</p>}
      {state === 'failed' && (
        <Link to="/parents" style={{ display: 'inline-block', marginTop: 8, fontSize: 12.5, fontWeight: 600, color: config.text }}>
          카카오 연동 확인하기 ›
        </Link>
      )}
    </div>
  );
}
