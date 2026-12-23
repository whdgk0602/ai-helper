import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { LIVE_REFRESH, listLogs, LogStatus, MedicationLog, resolveStatus, STATUS_LABELS } from '../api/logs';
import { DAYS_OF_WEEK, formatDays, getSchedule, ScheduleDetail } from '../api/schedules';
import { useAuth } from '../auth/AuthContext';
import { StatusIcon } from '../components/Icons';
import { EmptyPicture, MedIcon } from '../components/Illustrations';
import {
  Breadcrumbs,
  isForbidden,
  QueryErrorView,
  Skeleton,
  SkeletonRow,
  SkeletonWeek,
  StateView,
} from '../components/ui';

const PAGE_SIZE = 7;
const WEEKDAY = ['일', '월', '화', '수', '목', '금', '토'];

// 서버는 시간대 없는 한국 시각(LocalDateTime)을 보냅니다. Date 변환 없이 문자열로 다뤄 시간대 오차를 피합니다.
function datePart(iso: string): string {
  return iso.slice(0, 10);
}
function timePart(iso: string): string {
  return iso.slice(11, 16);
}
function toKey(d: Date): string {
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${d.getFullYear()}-${m}-${day}`;
}
function fromKey(key: string): Date {
  const [y, m, d] = key.split('-').map(Number);
  return new Date(y, m - 1, d);
}
function addDays(d: Date, n: number): Date {
  const next = new Date(d);
  next.setDate(d.getDate() + n);
  return next;
}

function dateLabel(key: string, todayKey: string): string {
  const d = fromKey(key);
  const base = `${d.getMonth() + 1}월 ${d.getDate()}일 ${WEEKDAY[d.getDay()]}`;
  if (key === todayKey) return `오늘 ${base}`;
  if (key === toKey(addDays(fromKey(todayKey), -1))) return `어제 ${base}`;
  return base;
}

/** 빈 이력 화면의 "첫 알림은 ○○에 보내요" 문구용 다음 알림 시각. */
function nextReminderLabel(schedule: ScheduleDetail, now: Date): string | null {
  if (!schedule.active || schedule.daysOfWeek.length === 0) return null;
  const jsDayToApi = (d: Date) => DAYS_OF_WEEK[(d.getDay() + 6) % 7];
  const nowTime = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`;
  for (let i = 0; i < 8; i++) {
    const day = addDays(now, i);
    if (!schedule.daysOfWeek.includes(jsDayToApi(day))) continue;
    if (i === 0 && schedule.reminderTime <= nowTime) continue;
    const when = i === 0 ? '오늘' : i === 1 ? '내일' : `${day.getMonth() + 1}월 ${day.getDate()}일(${WEEKDAY[day.getDay()]})`;
    return `${when} ${schedule.reminderTime}`;
  }
  return null;
}

export function LogsPage() {
  const { scheduleId } = useParams<{ scheduleId: string }>();
  const scheduleIdNum = Number(scheduleId);
  const { logout } = useAuth();
  const [visibleCount, setVisibleCount] = useState(PAGE_SIZE);

  const scheduleQuery = useQuery({ queryKey: ['schedule', scheduleIdNum], queryFn: () => getSchedule(scheduleIdNum) });
  const logsQuery = useQuery({ queryKey: ['logs', scheduleIdNum], queryFn: () => listLogs(scheduleIdNum), ...LIVE_REFRESH });

  const schedule = scheduleQuery.data;
  const crumbs = [
    { label: '부모님', to: '/parents' },
    ...(schedule ? [{ label: schedule.parentName, to: `/parents/${schedule.parentId}/schedules` }] : []),
    { label: schedule?.medName ?? '복용 이력' },
  ];

  const error = isForbidden(scheduleQuery.error) ? scheduleQuery.error : logsQuery.error;

  if (logsQuery.isLoading) {
    return (
      <>
        <Breadcrumbs items={crumbs} />
        <section className="section section--fill loading">
          <p className="text-muted" role="status">
            복용 이력을 불러오고 있어요
          </p>
          <SkeletonWeek height={40} />
          <Skeleton height={54} radius={16} />
          <SkeletonRow />
          <SkeletonRow />
          <SkeletonRow />
        </section>
      </>
    );
  }

  // 자동 갱신이 실패해도 이미 보이던 이력은 그대로 둡니다.
  if (error && !logsQuery.data) {
    return (
      <>
        <Breadcrumbs items={isForbidden(error) ? [crumbs[0], { label: '접근 제한' }] : crumbs} />
        <QueryErrorView
          error={error}
          title={
            <>
              복용 이력을
              <br />
              불러오지 못했어요
            </>
          }
          body={'약을 안 드셨다는 뜻은 아니에요.\n잠시 후 다시 시도해 주세요.'}
          onRetry={() => {
            scheduleQuery.refetch();
            logsQuery.refetch();
          }}
          onSwitchAccount={logout}
        />
      </>
    );
  }

  const logs = [...(logsQuery.data ?? [])].sort((a, b) => (a.scheduledAt < b.scheduledAt ? 1 : -1));

  if (logs.length === 0) {
    const next = schedule ? nextReminderLabel(schedule, new Date()) : null;
    return (
      <>
        <Breadcrumbs items={crumbs} />
        <StateView
          illustration={<EmptyPicture />}
          title="아직 기록이 없어요"
          body={
            next
              ? `첫 알림은 ${next}에 보내요.\n부모님이 답하시면 여기에 쌓여요.`
              : schedule?.ended
                ? '알림을 종료한 약이에요.'
                : '알림이 꺼져 있어요.\n스케줄에서 알림을 켜면 기록이 쌓여요.'
          }
        >
          {schedule && (
            <Link to={`/parents/${schedule.parentId}/schedules`} className="btn btn--soft btn--block">
              스케줄 보기
            </Link>
          )}
        </StateView>
      </>
    );
  }

  const todayKey = toKey(new Date());
  const weekKeys = Array.from({ length: 7 }, (_, i) => toKey(addDays(fromKey(todayKey), i - 6)));
  const statusByDay = new Map<string, LogStatus>();
  // 최신순이므로 같은 날 기록이 여럿이면 가장 최근 것이 남도록 처음 본 것만 씁니다.
  for (const log of logs) {
    const key = datePart(log.scheduledAt);
    if (!statusByDay.has(key)) statusByDay.set(key, resolveStatus(log));
  }
  const weekLogs = logs.filter((l) => datePart(l.scheduledAt) >= weekKeys[0]);
  const countOf = (status: LogStatus) => weekLogs.filter((l) => resolveStatus(l) === status).length;

  const visible = logs.slice(0, visibleCount);

  return (
    <>
      <Breadcrumbs items={crumbs} />
      <div className="split split--logs">
        <div className="split__aside">
          <section className="section week-section">
            <div className="page-head">
              <MedIcon size={52} />
              <div>
                <h1>{schedule?.medName ?? '복용 이력'}</h1>
                {schedule && (
                  <p>
                    {formatDays(schedule.daysOfWeek)} {schedule.reminderTime}
                    {schedule.ended ? ' · 종료한 약' : !schedule.active && ' · 알림 꺼짐'}
                  </p>
                )}
              </div>
            </div>
            <WeekSummary
              weekKeys={weekKeys}
              statusByDay={statusByDay}
              counts={{ taken: countOf('taken'), missed: countOf('missed'), failed: countOf('failed') }}
            />
          </section>
        </div>
        <div className="split__main">
          <section className="section section--fill timeline-section">
            <ol className="timeline" aria-label="복용 기록 (최신순)">
              {visible.map((log) => (
                <TimelineItem key={log.id} log={log} todayKey={todayKey} />
              ))}
            </ol>
            {visibleCount < logs.length && (
              <button
                type="button"
                className="btn btn--gray btn--block"
                onClick={() => setVisibleCount((c) => c + PAGE_SIZE)}
              >
                이전 기록 더 보기
              </button>
            )}
          </section>
        </div>
      </div>
    </>
  );
}

const COUNT_LABELS = { taken: '완료', missed: '미응답', failed: '실패' } as const;

function WeekSummary({
  weekKeys,
  statusByDay,
  counts,
}: {
  weekKeys: string[];
  statusByDay: Map<string, LogStatus>;
  counts: Record<keyof typeof COUNT_LABELS, number>;
}) {
  const days = weekKeys.map((key, i) => ({
    key,
    today: i === weekKeys.length - 1,
    label: i === weekKeys.length - 1 ? '오늘' : WEEKDAY[fromKey(key).getDay()],
    status: statusByDay.get(key),
  }));
  const description = days.map((d) => `${d.label} ${d.status ? STATUS_LABELS[d.status] : '알림 없음'}`).join(', ');

  return (
    <section className="week-summary" aria-labelledby="week-title">
      <h2 id="week-title">최근 7일</h2>
      <div className="week" role="img" aria-label={`최근 7일: ${description}`}>
        {days.map((d) => (
          <div key={d.key} className={`day-result ${d.today ? 'day-result--today' : ''}`}>
            {d.label}
            {d.status && <StatusIcon status={d.status} size={36} />}
          </div>
        ))}
      </div>
      {/* 대기중은 요약 건수에 넣지 않습니다(디자인 README 4번) */}
      <dl className="week-counts">
        {(['taken', 'missed', 'failed'] as const).map((status) => (
          <div key={status} data-status={status}>
            <dt>{COUNT_LABELS[status]}</dt>
            <dd>{counts[status]}건</dd>
          </div>
        ))}
      </dl>
    </section>
  );
}

function TimelineItem({ log, todayKey }: { log: MedicationLog; todayKey: string }) {
  const status = resolveStatus(log);
  let note: string | null = null;
  if (status === 'pending') note = '답을 기다리고 있어요';
  if (status === 'missed') note = '1시간 동안 답이 없었어요';
  if (status === 'failed') note = log.sendFailureReason;

  return (
    <li className="timeline__item" data-status={status}>
      <span className="timeline__icon">
        <StatusIcon status={status} size={32} />
      </span>
      <div className="timeline__content">
        <div className="timeline__head">
          <strong className="timeline__status">{STATUS_LABELS[status]}</strong>
          <span className="timeline__date">{dateLabel(datePart(log.scheduledAt), todayKey)}</span>
        </div>
        <p>
          예정 {timePart(log.scheduledAt)}
          {status === 'taken' && log.respondedAt && (
            <>
              {' · 응답 '}
              <b>{timePart(log.respondedAt)}</b>
              {datePart(log.respondedAt) !== datePart(log.scheduledAt) && ` (${dateLabel(datePart(log.respondedAt), todayKey)})`}
            </>
          )}
        </p>
        {note && <p className="timeline__note">{note}</p>}
      </div>
    </li>
  );
}
