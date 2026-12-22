import { FormEvent, useCallback, useId, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { listParents } from '../api/parents';
import {
  DAY_LABELS,
  DAYS_OF_WEEK,
  deleteSchedule,
  formatDays,
  listSchedules,
  registerSchedule,
  Schedule,
  setScheduleActive,
} from '../api/schedules';
import { useAuth } from '../auth/AuthContext';
import { ChevronRight, PlusIcon } from '../components/Icons';
import { Breadcrumbs, CardSkeleton, Pillbox, QueryErrorView, Sheet, StateView, useIsDesktop } from '../components/ui';

export function SchedulesPage() {
  const { parentId } = useParams<{ parentId: string }>();
  const parentIdNum = Number(parentId);
  const { user, logout } = useAuth();
  const userId = user!.id;
  const queryClient = useQueryClient();
  const isDesktop = useIsDesktop();
  const [sheetOpen, setSheetOpen] = useState(false);
  const [deleting, setDeleting] = useState<Schedule | null>(null);
  const closeSheet = useCallback(() => setSheetOpen(false), []);
  const closeDelete = useCallback(() => setDeleting(null), []);
  const queryKey = ['schedules', parentIdNum];

  const parentsQuery = useQuery({ queryKey: ['parents', userId], queryFn: () => listParents(userId) });
  const parentName = parentsQuery.data?.find((p) => p.id === parentIdNum)?.name ?? '부모님';

  const schedulesQuery = useQuery({ queryKey, queryFn: () => listSchedules(parentIdNum) });

  // 토글은 누르는 즉시 바꾸고, 저장에 실패하면 원래 값으로 되돌립니다.
  const toggleMutation = useMutation({
    mutationFn: ({ id, active }: { id: number; active: boolean }) => setScheduleActive(id, active),
    onMutate: async ({ id, active }) => {
      await queryClient.cancelQueries({ queryKey });
      const previous = queryClient.getQueryData<Schedule[]>(queryKey);
      queryClient.setQueryData<Schedule[]>(queryKey, (old) => old?.map((s) => (s.id === id ? { ...s, active } : s)));
      return { previous };
    },
    onError: (_error, _vars, context) => {
      if (context?.previous) queryClient.setQueryData(queryKey, context.previous);
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey }),
  });

  const deleteMutation = useMutation({
    mutationFn: (id: number) => deleteSchedule(id),
    onSuccess: () => {
      setDeleting(null);
      queryClient.invalidateQueries({ queryKey });
      queryClient.invalidateQueries({ queryKey: ['missedCount', userId] });
    },
  });

  const registerForm = (inSheet: boolean) => (
    <RegisterScheduleForm
      parentId={parentIdNum}
      inSheet={inSheet}
      onDone={() => {
        setSheetOpen(false);
        queryClient.invalidateQueries({ queryKey });
      }}
      onCancel={closeSheet}
    />
  );

  const schedules = schedulesQuery.data ?? [];
  const sorted = [...schedules].sort((a, b) => a.reminderTime.localeCompare(b.reminderTime));

  let main;
  if (schedulesQuery.isLoading) {
    main = (
      <>
        <p className="text-muted" role="status">
          복약 스케줄을 불러오고 있어요
        </p>
        <div className="card-grid">
          <CardSkeleton lines={4} />
          <CardSkeleton lines={4} />
        </div>
      </>
    );
  } else if (schedulesQuery.isError) {
    main = (
      <QueryErrorView
        error={schedulesQuery.error}
        title={
          <>
            스케줄을
            <br />
            불러오지 못했어요
          </>
        }
        body={'잠시 후 다시 시도해 주세요.\n등록한 스케줄은 그대로 있어요.'}
        onRetry={() => schedulesQuery.refetch()}
        onSwitchAccount={logout}
      />
    );
  } else if (schedules.length === 0) {
    main = (
      <StateView
        illustration={<Pillbox mark="pill" />}
        title="아직 등록한 약이 없어요"
        body={'약 이름과 시각, 요일을 정해 두면\n그때마다 카카오톡을 보내드려요.'}
      >
        {!isDesktop && (
          <button type="button" className="btn btn--primary btn--block" onClick={() => setSheetOpen(true)}>
            <PlusIcon />
            스케줄 등록
          </button>
        )}
      </StateView>
    );
  } else {
    main = (
      <>
        <div className="title-row">
          <h1 className="page-title">복약 스케줄</h1>
          {!isDesktop && (
            <button type="button" className="btn btn--primary btn--compact" onClick={() => setSheetOpen(true)}>
              <PlusIcon />
              스케줄 등록
            </button>
          )}
        </div>
        <div className="card-grid">
          {sorted.map((schedule) => (
            <ScheduleCard
              key={schedule.id}
              schedule={schedule}
              onToggle={() => toggleMutation.mutate({ id: schedule.id, active: !schedule.active })}
              onDelete={() => setDeleting(schedule)}
            />
          ))}
        </div>
      </>
    );
  }

  return (
    <>
      <Breadcrumbs items={[{ label: '부모님 목록', to: '/parents' }, { label: parentName }]} />
      <div className="split">
        <div className="split__main">{main}</div>
        {isDesktop && !schedulesQuery.isError && <aside className="split__aside card">{registerForm(false)}</aside>}
      </div>

      {!isDesktop && (
        <Sheet open={sheetOpen} onClose={closeSheet} labelledBy="add-schedule-title">
          {registerForm(true)}
        </Sheet>
      )}

      <Sheet open={deleting !== null} onClose={closeDelete} labelledBy="delete-schedule-title">
        {deleting && (
          <>
            <h2 id="delete-schedule-title">{deleting.medName} 스케줄을 삭제할까요?</h2>
            <p>
              이 약의 복용 이력도 함께 <strong>지워지고, 되돌릴 수 없어요.</strong> 잠시 쉬는 약이라면 알림만 꺼 두세요.
            </p>
            <div className="sheet__actions">
              <button
                type="button"
                className="btn btn--danger"
                onClick={() => deleteMutation.mutate(deleting.id)}
                disabled={deleteMutation.isPending}
              >
                삭제하기
              </button>
              <button type="button" className="btn btn--secondary" onClick={closeDelete} autoFocus>
                그대로 두기
              </button>
            </div>
          </>
        )}
      </Sheet>
    </>
  );
}

function ScheduleCard({
  schedule,
  onToggle,
  onDelete,
}: {
  schedule: Schedule;
  onToggle: () => void;
  onDelete: () => void;
}) {
  const days = DAYS_OF_WEEK.filter((d) => schedule.daysOfWeek.includes(d)).map((d) => DAY_LABELS[d]);
  return (
    <article className={`card s-card ${schedule.active ? '' : 'card--inactive'}`} aria-label={schedule.medName}>
      <div className="s-card__body">
        <div className="s-card__top">
          <span className="s-card__time">{schedule.reminderTime}</span>
          <button
            type="button"
            className="switch"
            role="switch"
            aria-checked={schedule.active}
            aria-label={`${schedule.medName} 알림`}
            onClick={onToggle}
          >
            <span className="switch__label">{schedule.active ? '켜짐' : '꺼짐'}</span>
            <span className="switch__track" />
          </button>
        </div>
        <div className="s-card__name-row">
          <h2 className="s-card__name">{schedule.medName}</h2>
          <span className="s-card__days">{formatDays(schedule.daysOfWeek)}</span>
        </div>
        <div className="week" role="img" aria-label={`알림 요일: ${days.join(', ')}`}>
          {DAYS_OF_WEEK.map((d) => (
            <span key={d} className={`day ${schedule.daysOfWeek.includes(d) ? 'day--on' : ''}`}>
              {DAY_LABELS[d]}
            </span>
          ))}
        </div>
      </div>
      <div className="card-foot">
        <Link to={`/schedules/${schedule.id}/logs`} className="card-foot__link">
          복용 이력
          <ChevronRight size={18} />
        </Link>
        <button type="button" className="p-card__del" onClick={onDelete} aria-label={`${schedule.medName} 삭제`}>
          삭제
        </button>
      </div>
    </article>
  );
}

function RegisterScheduleForm({
  parentId,
  inSheet,
  onDone,
  onCancel,
}: {
  parentId: number;
  inSheet: boolean;
  onDone: () => void;
  onCancel: () => void;
}) {
  const id = useId();
  const [medName, setMedName] = useState('');
  const [reminderTime, setReminderTime] = useState('08:00');
  const [days, setDays] = useState<string[]>([]);
  const [showNameError, setShowNameError] = useState(false);

  const mutation = useMutation({
    mutationFn: () => registerSchedule(parentId, { medName: medName.trim(), reminderTime, daysOfWeek: days }),
    onSuccess: () => {
      setMedName('');
      setReminderTime('08:00');
      setDays([]);
      setShowNameError(false);
      onDone();
    },
  });

  const nameMissing = medName.trim() === '';
  const noDays = days.length === 0;

  const toggleDay = (day: string) =>
    setDays((prev) => (prev.includes(day) ? prev.filter((d) => d !== day) : [...prev, day]));

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (nameMissing) {
      setShowNameError(true);
      return;
    }
    if (noDays) return;
    mutation.mutate();
  };

  const daysText = formatDays(days);

  return (
    <form className="form" onSubmit={handleSubmit} noValidate>
      <h2 className="form__title" id={inSheet ? 'add-schedule-title' : undefined}>
        스케줄 등록
      </h2>
      <div className="field">
        <label htmlFor={`${id}-name`}>약 이름</label>
        <input
          id={`${id}-name`}
          type="text"
          placeholder="예: 혈압약"
          value={medName}
          autoFocus={inSheet}
          aria-invalid={showNameError && nameMissing ? true : undefined}
          aria-describedby={showNameError && nameMissing ? `${id}-name-error` : undefined}
          onChange={(e) => setMedName(e.target.value)}
        />
        {showNameError && nameMissing && (
          <span className="field__error" id={`${id}-name-error`}>
            약 이름을 입력해 주세요
          </span>
        )}
      </div>
      <div className="field">
        <label htmlFor={`${id}-time`}>알림 시각</label>
        <input
          id={`${id}-time`}
          type="time"
          required
          value={reminderTime}
          onChange={(e) => setReminderTime(e.target.value || '08:00')}
        />
      </div>
      <fieldset>
        <legend className="legend">
          요일<span className="field__hint">여러 개 선택할 수 있어요</span>
        </legend>
        <div className="week" role="group" aria-label="요일">
          {DAYS_OF_WEEK.map((day) => (
            <button
              key={day}
              type="button"
              className="day-chip"
              aria-pressed={days.includes(day)}
              onClick={() => toggleDay(day)}
            >
              {DAY_LABELS[day]}
              <svg className="day-chip__check" width="14" height="14" viewBox="0 0 24 24" aria-hidden="true">
                <path
                  d="M5 12.5l4.6 4.6L19 7.5"
                  fill="none"
                  stroke="#FFFFFF"
                  strokeWidth="3.4"
                  strokeLinecap="round"
                  strokeLinejoin="round"
                />
              </svg>
            </button>
          ))}
        </div>
      </fieldset>
      {noDays ? (
        <p className="field__error" id={`${id}-days-error`}>
          요일을 하나 이상 골라 주세요
        </p>
      ) : (
        <p className="schedule-preview" aria-live="polite">
          {daysText === '매일' ? '매일' : `매주 ${daysText}`} {reminderTime}에 알려드려요
        </p>
      )}
      {mutation.isError && <p className="field__error">등록하지 못했어요. 잠시 후 다시 시도해 주세요.</p>}
      <div className={`form__actions ${inSheet ? '' : 'form__actions--single'}`}>
        {inSheet && (
          <button type="button" className="btn btn--ghost" onClick={onCancel}>
            취소
          </button>
        )}
        <button
          type="submit"
          className="btn btn--primary"
          disabled={noDays || mutation.isPending}
          aria-describedby={noDays ? `${id}-days-error` : undefined}
        >
          등록하기
        </button>
      </div>
    </form>
  );
}
