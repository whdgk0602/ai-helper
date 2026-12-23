import { FormEvent, useCallback, useId, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { getResponseRates, LIVE_REFRESH, ParentToday } from '../api/logs';
import { deleteParent, listParents, Parent, registerParent } from '../api/parents';
import { listSchedules } from '../api/schedules';
import { useAuth } from '../auth/AuthContext';
import { ChevronRight, PlusIcon, StatusIcon, TakenIcon, UnlinkedIcon } from '../components/Icons';
import { EmptyPicture, ParentIcon } from '../components/Illustrations';
import { LinkInvite } from '../components/LinkInvite';
import { MissedAlertSetting } from '../components/MissedAlertSetting';
import { MissedBand, useMissedSummary } from '../components/MissedBand';
import { ListSkeleton, QueryErrorView, Sheet, StateView, useIsDesktop } from '../components/ui';

export function ParentsPage() {
  const { user, logout } = useAuth();
  const userId = user!.id;
  const queryClient = useQueryClient();
  const isDesktop = useIsDesktop();
  const [sheetOpen, setSheetOpen] = useState(false);
  const [deleting, setDeleting] = useState<Parent | null>(null);
  const closeSheet = useCallback(() => setSheetOpen(false), []);
  const closeDelete = useCallback(() => setDeleting(null), []);

  const parentsQuery = useQuery({
    queryKey: ['parents', userId],
    queryFn: () => listParents(userId),
    ...LIVE_REFRESH, // 부모님이 연동을 마치면 화면에 반영됩니다
  });

  const deleteMutation = useMutation({
    mutationFn: (parentId: number) => deleteParent(parentId),
    onSuccess: () => {
      setDeleting(null);
      queryClient.invalidateQueries({ queryKey: ['parents', userId] });
      queryClient.invalidateQueries({ queryKey: ['missedCount', userId] });
    },
  });

  const registerForm = (inSheet: boolean) => (
    <RegisterParentForm
      userId={userId}
      inSheet={inSheet}
      onDone={() => {
        setSheetOpen(false);
        queryClient.invalidateQueries({ queryKey: ['parents', userId] });
      }}
      onCancel={closeSheet}
    />
  );

  const parents = parentsQuery.data ?? [];
  // 자동 갱신이 실패해도 이미 보이던 목록은 그대로 둡니다.
  const loadFailed = parentsQuery.isError && !parentsQuery.data;

  let main;
  if (parentsQuery.isLoading) {
    main = <ListSkeleton message="부모님 목록을 불러오고 있어요" detail="tile" />;
  } else if (loadFailed) {
    main = (
      <QueryErrorView
        error={parentsQuery.error}
        title={
          <>
            부모님 목록을
            <br />
            불러오지 못했어요
          </>
        }
        onRetry={() => parentsQuery.refetch()}
        onSwitchAccount={logout}
      />
    );
  } else if (parents.length === 0) {
    main = (
      <StateView
        illustration={<EmptyPicture />}
        title="어떤 분을 챙겨드릴까요?"
        body={'부모님 이름만 있으면 시작할 수 있어요.\n앱을 설치하지 않으셔도 돼요.'}
      >
        {!isDesktop && (
          <button type="button" className="btn btn--primary btn--block" onClick={() => setSheetOpen(true)}>
            <PlusIcon />
            부모님 등록
          </button>
        )}
      </StateView>
    );
  } else {
    main = (
      <section className="section section--fill list-section">
        <h1 className="list-title">
          부모님 <span>{parents.length}</span>
        </h1>
        <div className="items">
          {parents.map((parent) => (
            <ParentItem key={parent.id} parent={parent} parents={parents} onDelete={() => setDeleting(parent)} />
          ))}
        </div>
        {!isDesktop && (
          <button type="button" className="btn btn--soft btn--block" onClick={() => setSheetOpen(true)}>
            <PlusIcon />
            부모님 등록
          </button>
        )}
      </section>
    );
  }

  const showBand = !loadFailed && !(parentsQuery.data && parents.length === 0);
  const showForm = isDesktop && !loadFailed;

  return (
    <>
      <div className={`split ${showForm ? '' : 'split--single'}`}>
        <div className="split__main">
          {showBand && <MissedBand variant="large" />}
          {main}
          {parents.length > 0 && <MissedAlertSetting />}
        </div>
        {showForm && <aside className="split__aside section">{registerForm(false)}</aside>}
      </div>

      {!isDesktop && (
        <Sheet open={sheetOpen} onClose={closeSheet} labelledBy="add-parent-title">
          {registerForm(true)}
        </Sheet>
      )}

      <Sheet open={deleting !== null} onClose={closeDelete} labelledBy="delete-parent-title">
        {deleting && (
          <DeleteParentConfirm
            parent={deleting}
            pending={deleteMutation.isPending}
            onConfirm={() => deleteMutation.mutate(deleting.id)}
            onCancel={closeDelete}
          />
        )}
      </Sheet>
    </>
  );
}

function RegisterParentForm({
  userId,
  inSheet,
  onDone,
  onCancel,
}: {
  userId: number;
  inSheet: boolean;
  onDone: () => void;
  onCancel: () => void;
}) {
  const id = useId();
  const [name, setName] = useState('');
  const [phone, setPhone] = useState('');
  const [showError, setShowError] = useState(false);

  const mutation = useMutation({
    mutationFn: () => registerParent(userId, { name: name.trim(), phone: phone.trim() || undefined }),
    onSuccess: () => {
      setName('');
      setPhone('');
      setShowError(false);
      onDone();
    },
  });

  const nameMissing = name.trim() === '';

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (nameMissing) {
      setShowError(true);
      return;
    }
    mutation.mutate();
  };

  return (
    <form className="form" onSubmit={handleSubmit} noValidate>
      <h2 className="form__title" id={inSheet ? 'add-parent-title' : undefined}>
        어떤 분을 챙겨드릴까요?
      </h2>
      <div className="form__fields">
        <div className="field">
          <label htmlFor={`${id}-name`}>
            이름<span className="field__hint">필수</span>
          </label>
          <input
            id={`${id}-name`}
            type="text"
            placeholder="예: 김영숙"
            value={name}
            data-autofocus={inSheet || undefined}
            aria-invalid={showError && nameMissing ? true : undefined}
            aria-describedby={showError && nameMissing ? `${id}-name-error` : undefined}
            onChange={(e) => setName(e.target.value)}
          />
          {showError && nameMissing && (
            <span className="field__error" id={`${id}-name-error`}>
              이름을 입력해 주세요
            </span>
          )}
        </div>
        <div className="field">
          <label htmlFor={`${id}-phone`}>
            전화번호<span className="field__hint">선택</span>
          </label>
          <input
            id={`${id}-phone`}
            type="tel"
            inputMode="tel"
            placeholder="010-0000-0000"
            value={phone}
            onChange={(e) => setPhone(e.target.value)}
          />
        </div>
      </div>
      {mutation.isError && <p className="field__error">등록하지 못했어요. 잠시 후 다시 시도해 주세요.</p>}
      {inSheet ? (
        <div className="form__actions">
          <button type="button" className="btn btn--gray" onClick={onCancel}>
            취소
          </button>
          <button type="submit" className="btn btn--primary" disabled={mutation.isPending}>
            등록하기
          </button>
        </div>
      ) : (
        <button type="submit" className="btn btn--primary btn--block" disabled={mutation.isPending}>
          등록하기
        </button>
      )}
    </form>
  );
}

/** 진행 중인 스케줄만 셉니다. 종료한 약까지 있는지는 hasAny로 구분합니다. */
function useScheduleCount(parentId: number) {
  const query = useQuery({
    queryKey: ['schedules', parentId],
    queryFn: () => listSchedules(parentId),
  });
  return {
    count: query.data ? query.data.filter((s) => !s.ended).length : null,
    hasAny: (query.data?.length ?? 0) > 0,
  };
}

function DeleteParentConfirm({
  parent,
  pending,
  onConfirm,
  onCancel,
}: {
  parent: Parent;
  pending: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}) {
  const { count: scheduleCount, hasAny } = useScheduleCount(parent.id);
  return (
    <>
      <h2 id="delete-parent-title">{parent.name} 님을 삭제할까요?</h2>
      <p>
        {scheduleCount ? `복약 스케줄 ${scheduleCount}개와 복용 이력이 ` : hasAny ? '종료한 약의 복용 이력까지 ' : '등록한 정보가 '}
        <strong>모두 지워지고 되돌릴 수 없어요.</strong> 부모님께 알림도 더 이상 가지 않아요.
      </p>
      <div className="sheet__actions">
        <button type="button" className="btn btn--delete" onClick={onConfirm} disabled={pending}>
          삭제하기
        </button>
        <button type="button" className="btn btn--primary" onClick={onCancel} data-autofocus>
          그대로 두기
        </button>
      </div>
    </>
  );
}

/** 해당하는 것 중 자녀가 먼저 알아야 할 것 하나만 보여줍니다. */
function TodayLine({ today }: { today: ParentToday | undefined }) {
  if (!today) return <span className="item__today">오늘 예정된 약이 없어요</span>;
  const [status, text] =
    today.missed > 0
      ? (['missed', `오늘 미응답 ${today.missed}건`] as const)
      : today.failed > 0
        ? (['failed', `오늘 발송 실패 ${today.failed}건`] as const)
        : today.completed === today.total
          ? (['taken', '오늘 약을 다 드셨어요'] as const)
          : (['pending', `오늘 ${today.total}번 중 ${today.completed}번 완료`] as const);
  return (
    <span className="item__today" data-status={status}>
      <StatusIcon status={status} size={18} />
      {text}
    </span>
  );
}

function ParentItem({ parent, parents, onDelete }: { parent: Parent; parents: Parent[]; onDelete: () => void }) {
  const { count: scheduleCount } = useScheduleCount(parent.id);
  const { data: summary, isError } = useMissedSummary();
  const { user } = useAuth();
  const { data: rates } = useQuery({
    queryKey: ['responseRates', user!.id],
    queryFn: () => getResponseRates(user!.id),
    refetchOnWindowFocus: true,
  });
  const rate = rates?.find((r) => r.parentId === parent.id);
  const parentsToday = isError ? undefined : summary?.parents;
  const today = parentsToday?.find((p) => p.parentId === parent.id);
  const tel = parent.phone ? `tel:${parent.phone.replace(/[^\d+]/g, '')}` : null;

  return (
    <article className="item" aria-label={parent.name}>
      <div className="item__row">
        <ParentIcon parentId={parent.id} parents={parents} />
        <div className="item__text">
          <h2 className="item__name">{parent.name}</h2>
          {tel ? (
            <a className="item__sub item__phone" href={tel}>
              {parent.phone}
            </a>
          ) : (
            <span className="item__sub">전화번호 없음</span>
          )}
          <span className="item__link-state" data-linked={parent.kakaoLinked}>
            {parent.kakaoLinked ? <TakenIcon size={16} /> : <UnlinkedIcon />}
            {parent.kakaoLinked ? '카카오 연동됨' : '카카오 미연동'}
          </span>
        </div>
        <button type="button" className="item__delete" onClick={onDelete} aria-label={`${parent.name} 삭제`}>
          삭제
        </button>
      </div>
      {parentsToday && <TodayLine today={today} />}
      {rate && (
        <p className="item__rate">
          최근 30일 알림 {rate.sent}번 중 {rate.answered}번 답하셨어요 ({Math.floor((rate.answered / rate.sent) * 100)}%)
        </p>
      )}
      {tel && today !== undefined && today.missed > 0 && (
        <a className="btn btn--primary btn--block item__link-btn" href={tel} aria-label={`${parent.name} 님께 전화하기`}>
          전화하기
        </a>
      )}
      {(!parent.kakaoLinked || (today !== undefined && today.failed > 0)) && (
        <LinkInvite parent={parent} again={parent.kakaoLinked} />
      )}
      <Link to={`/parents/${parent.id}/schedules`} className="tile">
        <span>복약 스케줄 {scheduleCount === null ? '확인 중' : <b>{scheduleCount}개</b>}</span>
        <ChevronRight size={18} />
      </Link>
    </article>
  );
}
