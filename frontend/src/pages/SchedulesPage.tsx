import { FormEvent, useCallback, useId, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { listParents } from '../api/parents';
import {
  DAY_LABELS,
  DAYS_OF_WEEK,
  deleteSchedule,
  endSchedule,
  formatDays,
  formatDaysSentence,
  listSchedules,
  registerSchedule,
  Schedule,
  setScheduleActive,
  updateSchedule,
} from '../api/schedules';
import { useAuth } from '../auth/AuthContext';
import { ChevronRight, PlusIcon } from '../components/Icons';
import { EmptyPicture, MedIcon, ParentIcon } from '../components/Illustrations';
import { Breadcrumbs, ListSkeleton, isForbidden, QueryErrorView, Sheet, StateView, useIsDesktop } from '../components/ui';

export function SchedulesPage() {
  const { parentId } = useParams<{ parentId: string }>();
  const parentIdNum = Number(parentId);
  const { user, logout } = useAuth();
  const userId = user!.id;
  const queryClient = useQueryClient();
  const isDesktop = useIsDesktop();
  const [sheetOpen, setSheetOpen] = useState(false);
  const [editing, setEditing] = useState<Schedule | null>(null);
  const [ending, setEnding] = useState<Schedule | null>(null);
  const [deleting, setDeleting] = useState<Schedule | null>(null);
  const closeSheet = useCallback(() => setSheetOpen(false), []);
  const closeEdit = useCallback(() => setEditing(null), []);
  const closeEnd = useCallback(() => setEnding(null), []);
  const closeDelete = useCallback(() => setDeleting(null), []);
  const queryKey = ['schedules', parentIdNum];
  const refresh = () => {
    queryClient.invalidateQueries({ queryKey });
    queryClient.invalidateQueries({ queryKey: ['schedule'] });
    queryClient.invalidateQueries({ queryKey: ['missedCount', userId] });
  };

  const parentsQuery = useQuery({ queryKey: ['parents', userId], queryFn: () => listParents(userId) });
  const parents = parentsQuery.data ?? [];
  const parentName = parents.find((p) => p.id === parentIdNum)?.name;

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
    onSettled: refresh,
  });

  const deleteMutation = useMutation({
    mutationFn: (id: number) => deleteSchedule(id),
    onSuccess: () => {
      setDeleting(null);
      refresh();
    },
  });

  const endMutation = useMutation({
    mutationFn: (id: number) => endSchedule(id),
    onSuccess: () => {
      setEnding(null);
      refresh();
    },
  });

  const registerForm = (inSheet: boolean) => (
    <ScheduleForm
      parentId={parentIdNum}
      inSheet={inSheet}
      onDone={() => {
        setSheetOpen(false);
        refresh();
      }}
      onCancel={closeSheet}
    />
  );

  const schedules = (schedulesQuery.data ?? []).filter((s) => !s.ended);
  const ended = (schedulesQuery.data ?? []).filter((s) => s.ended);
  const sorted = [...schedules].sort((a, b) => a.reminderTime.localeCompare(b.reminderTime));

  let main;
  if (schedulesQuery.isLoading) {
    main = <ListSkeleton message="복약 스케줄을 불러오고 있어요" detail="week" />;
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
        body={'등록한 스케줄은 그대로 있어요.\n잠시 후 다시 시도해 주세요.'}
        onRetry={() => schedulesQuery.refetch()}
        onSwitchAccount={logout}
      />
    );
  } else if (schedules.length === 0) {
    main = (
      <StateView
        illustration={<EmptyPicture />}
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
      <section className="section section--fill list-section">
        <div className="page-head">
          <ParentIcon parentId={parentIdNum} parents={parents} size={52} />
          <div>
            <h1>{parentName ?? '부모님'} 님의 약</h1>
            <p>복약 스케줄 {schedules.length}개</p>
          </div>
        </div>
        <div className="items">
          {sorted.map((schedule) => (
            <ScheduleItem
              key={schedule.id}
              schedule={schedule}
              onToggle={() => toggleMutation.mutate({ id: schedule.id, active: !schedule.active })}
              onEdit={() => setEditing(schedule)}
              onEnd={() => setEnding(schedule)}
            />
          ))}
        </div>
        {!isDesktop && (
          <button type="button" className="btn btn--soft btn--block" onClick={() => setSheetOpen(true)}>
            <PlusIcon />
            스케줄 등록
          </button>
        )}
      </section>
    );
  }

  const showForm = isDesktop && !schedulesQuery.isError;
  const forbidden = isForbidden(schedulesQuery.error);

  return (
    <>
      <Breadcrumbs
        items={[{ label: '부모님', to: '/parents' }, { label: forbidden ? '접근 제한' : parentName ?? '복약 스케줄' }]}
      />
      <div className={`split ${showForm ? '' : 'split--single'}`}>
        <div className="split__main">
          {main}
          {ended.length > 0 && <EndedSchedules schedules={ended} onDelete={setDeleting} />}
        </div>
        {showForm && <aside className="split__aside section">{registerForm(false)}</aside>}
      </div>

      {!isDesktop && (
        <Sheet open={sheetOpen} onClose={closeSheet} labelledBy="add-schedule-title">
          {registerForm(true)}
        </Sheet>
      )}

      <Sheet open={editing !== null} onClose={closeEdit} labelledBy="edit-schedule-title">
        {editing && (
          <ScheduleForm
            parentId={parentIdNum}
            schedule={editing}
            inSheet
            onDone={() => {
              setEditing(null);
              refresh();
            }}
            onCancel={closeEdit}
          />
        )}
      </Sheet>

      <Sheet open={ending !== null} onClose={closeEnd} labelledBy="end-schedule-title">
        {ending && (
          <>
            <h2 id="end-schedule-title">{ending.medName} 알림을 종료할까요?</h2>
            <p>더 이상 알림을 보내지 않아요. 복용 이력은 ‘종료한 약’에 남아요. 잠시 쉬는 약이라면 알림만 꺼 두세요.</p>
            {endMutation.isError && <p className="field__error">종료하지 못했어요. 잠시 후 다시 시도해 주세요.</p>}
            <div className="sheet__actions">
              <button
                type="button"
                className="btn btn--gray"
                onClick={() => endMutation.mutate(ending.id)}
                disabled={endMutation.isPending}
              >
                종료하기
              </button>
              <button type="button" className="btn btn--primary" onClick={closeEnd} data-autofocus>
                그대로 두기
              </button>
            </div>
          </>
        )}
      </Sheet>

      <Sheet open={deleting !== null} onClose={closeDelete} labelledBy="delete-schedule-title">
        {deleting && (
          <>
            <h2 id="delete-schedule-title">{deleting.medName} 이력을 삭제할까요?</h2>
            <p>
              지금까지의 복용 이력이 <strong>모두 지워지고 되돌릴 수 없어요.</strong>
            </p>
            <div className="sheet__actions">
              <button
                type="button"
                className="btn btn--delete"
                onClick={() => deleteMutation.mutate(deleting.id)}
                disabled={deleteMutation.isPending}
              >
                삭제하기
              </button>
              <button type="button" className="btn btn--primary" onClick={closeDelete} data-autofocus>
                그대로 두기
              </button>
            </div>
          </>
        )}
      </Sheet>
    </>
  );
}

function ScheduleItem({
  schedule,
  onToggle,
  onEdit,
  onEnd,
}: {
  schedule: Schedule;
  onToggle: () => void;
  onEdit: () => void;
  onEnd: () => void;
}) {
  const daysText = formatDays(schedule.daysOfWeek);
  return (
    <article className={`item item--med ${schedule.active ? '' : 'is-off'}`} aria-label={schedule.medName}>
      <div className="item__row">
        <MedIcon />
        <div className="item__text">
          <h2 className="item__name">{schedule.medName}</h2>
          <p>
            <span className="item__time">{schedule.reminderTime}</span> <span>{daysText}</span>
          </p>
        </div>
        <button
          type="button"
          className="switch"
          role="switch"
          aria-checked={schedule.active}
          aria-label={`${schedule.medName} 알림`}
          onClick={onToggle}
        >
          <span>{schedule.active ? '켜짐' : '꺼짐'}</span>
          <span className="switch__track" />
        </button>
      </div>
      <div className="week" role="img" aria-label={`알림 요일: ${daysText}`}>
        {DAYS_OF_WEEK.map((d) => (
          <span key={d} className={`day ${schedule.daysOfWeek.includes(d) ? 'day--on' : ''}`}>
            {DAY_LABELS[d]}
          </span>
        ))}
      </div>
      <div className="item__foot">
        <Link to={`/schedules/${schedule.id}/logs`} className="item__logs">
          복용 이력
          <ChevronRight />
        </Link>
        <span className="item__actions">
          <button type="button" className="item__delete" onClick={onEdit} aria-label={`${schedule.medName} 수정`}>
            수정
          </button>
          <button type="button" className="item__delete" onClick={onEnd} aria-label={`${schedule.medName} 종료`}>
            종료
          </button>
        </span>
      </div>
    </article>
  );
}

function EndedSchedules({ schedules, onDelete }: { schedules: Schedule[]; onDelete: (schedule: Schedule) => void }) {
  return (
    <details className="section ended">
      <summary>종료한 약 {schedules.length}개</summary>
      <ul>
        {schedules.map((schedule) => (
          <li key={schedule.id}>
            <div className="item__text">
              <strong>{schedule.medName}</strong>
              <span className="item__sub">
                {schedule.reminderTime} {formatDays(schedule.daysOfWeek)}
              </span>
            </div>
            <Link to={`/schedules/${schedule.id}/logs`} className="item__logs" aria-label={`${schedule.medName} 복용 이력`}>
              이력
              <ChevronRight />
            </Link>
            <button
              type="button"
              className="item__delete"
              onClick={() => onDelete(schedule)}
              aria-label={`${schedule.medName} 삭제`}
            >
              삭제
            </button>
          </li>
        ))}
      </ul>
    </details>
  );
}

/** 등록과 수정이 함께 쓰는 폼. schedule을 주면 그 값을 채우고 수정합니다. */
function ScheduleForm({
  parentId,
  schedule,
  inSheet,
  onDone,
  onCancel,
}: {
  parentId: number;
  schedule?: Schedule;
  inSheet: boolean;
  onDone: () => void;
  onCancel: () => void;
}) {
  const id = useId();
  const [medName, setMedName] = useState(schedule?.medName ?? '');
  const [reminderTime, setReminderTime] = useState(schedule?.reminderTime ?? '08:00');
  const [days, setDays] = useState<string[]>(schedule?.daysOfWeek ?? []);
  const [showNameError, setShowNameError] = useState(false);

  const mutation = useMutation({
    mutationFn: () => {
      const input = { medName: medName.trim(), reminderTime, daysOfWeek: days };
      return schedule ? updateSchedule(schedule.id, input) : registerSchedule(parentId, input);
    },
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
  const nameChanged = schedule !== undefined && !nameMissing && medName.trim() !== schedule.medName;
  const timingChanged =
    schedule !== undefined &&
    (reminderTime !== schedule.reminderTime ||
      days.length !== schedule.daysOfWeek.length ||
      days.some((d) => !schedule.daysOfWeek.includes(d)));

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

  const submitButton = (
    <button
      type="submit"
      className="btn btn--primary"
      disabled={noDays || mutation.isPending}
      aria-describedby={noDays ? `${id}-days` : undefined}
    >
      {schedule ? '저장하기' : '등록하기'}
    </button>
  );

  return (
    <form className="form" onSubmit={handleSubmit} noValidate>
      <h2 className="form__title" id={schedule ? 'edit-schedule-title' : inSheet ? 'add-schedule-title' : undefined}>
        {schedule ? `${schedule.medName} 수정` : '언제 어떤 약을 드시나요?'}
      </h2>
      <div className="form__fields">
        <div className="field">
          <label htmlFor={`${id}-name`}>약 이름</label>
          <input
            id={`${id}-name`}
            type="text"
            placeholder="예: 혈압약"
            value={medName}
            data-autofocus={inSheet || undefined}
            aria-invalid={showNameError && nameMissing ? true : undefined}
            aria-describedby={showNameError && nameMissing ? `${id}-name-error` : undefined}
            onChange={(e) => setMedName(e.target.value)}
          />
          {showNameError && nameMissing && (
            <span className="field__error" id={`${id}-name-error`}>
              약 이름을 입력해 주세요
            </span>
          )}
          {nameChanged && (
            <span className="field__hint" role="status">
              지난 이력의 이름도 함께 바뀌어요. 다른 약이라면 새로 등록해 주세요.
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
          <legend className="legend">요일</legend>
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
              </button>
            ))}
          </div>
        </fieldset>
        <p className={`form__summary ${noDays ? 'form__summary--missing' : ''}`} id={`${id}-days`} role="status">
          {noDays ? '요일을 하나 이상 골라 주세요' : `${formatDaysSentence(days)} ${reminderTime}에 알려드려요`}
        </p>
        {timingChanged && !noDays && (
          <p className="field__hint" role="status">
            오늘 이미 드셨거나 답을 기다리는 중이면, 바뀐 알림은 내일부터 적용돼요.
          </p>
        )}
      </div>
      {mutation.isError && <p className="field__error">{schedule ? '저장' : '등록'}하지 못했어요. 잠시 후 다시 시도해 주세요.</p>}
      {inSheet ? (
        <div className="form__actions">
          <button type="button" className="btn btn--gray" onClick={onCancel}>
            취소
          </button>
          {submitButton}
        </div>
      ) : (
        submitButton
      )}
    </form>
  );
}
