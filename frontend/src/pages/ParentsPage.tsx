import { FormEvent, useCallback, useId, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { deleteParent, listParents, Parent, registerParent } from '../api/parents';
import { listSchedules } from '../api/schedules';
import { useAuth } from '../auth/AuthContext';
import { buildKakaoAuthorizeUrl, parentLinkCallbackRedirectUri } from '../auth/kakao';
import { ChevronRight, PlusIcon, TakenIcon, UnlinkedIcon } from '../components/Icons';
import { MissedBand } from '../components/MissedBand';
import { CardSkeleton, Pillbox, QueryErrorView, Sheet, StateView, useIsDesktop } from '../components/ui';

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

  let main;
  if (parentsQuery.isLoading) {
    main = (
      <>
        <div className="state__text" role="status" style={{ textAlign: 'left' }}>
          <p className="eyebrow hide-desktop">부모님 목록</p>
          <p className="text-muted">부모님 목록을 불러오고 있어요</p>
        </div>
        <div className="card-grid">
          <CardSkeleton lines={4} />
          <CardSkeleton lines={4} />
        </div>
      </>
    );
  } else if (parentsQuery.isError) {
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
        illustration={<Pillbox mark="pill" />}
        title={
          <>
            첫 번째 부모님을
            <br />
            등록해 주세요
          </>
        }
        body={'이름만 있으면 돼요.\n부모님은 앱을 설치하지 않으셔도 돼요.'}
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
      <>
        <div>
          <p className="eyebrow hide-desktop">부모님 목록</p>
          <div className="title-row">
            <h1 className="page-title">부모님 {parents.length}분</h1>
            {!isDesktop && (
              <button type="button" className="btn btn--primary btn--compact" onClick={() => setSheetOpen(true)}>
                <PlusIcon />
                부모님 등록
              </button>
            )}
          </div>
        </div>
        <div className="card-grid">
          {parents.map((parent) => (
            <ParentCard key={parent.id} parent={parent} onDelete={() => setDeleting(parent)} />
          ))}
        </div>
      </>
    );
  }

  const showBand = !parentsQuery.isError && !(parentsQuery.isSuccess && parents.length === 0);

  return (
    <>
      <p className="eyebrow show-desktop">부모님 목록</p>
      <div className="split">
        <div className="split__main">
          {showBand && <MissedBand variant="large" />}
          {main}
        </div>
        {isDesktop && !parentsQuery.isError && <aside className="split__aside card">{registerForm(false)}</aside>}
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
        부모님 등록
      </h2>
      <div className="field">
        <label htmlFor={`${id}-name`}>
          이름<span className="field__hint">필수</span>
        </label>
        <input
          id={`${id}-name`}
          type="text"
          placeholder="예: 김영숙"
          value={name}
          autoFocus={inSheet}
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
      {mutation.isError && <p className="field__error">등록하지 못했어요. 잠시 후 다시 시도해 주세요.</p>}
      {inSheet ? (
        <div className="form__actions">
          <button type="button" className="btn btn--ghost" onClick={onCancel}>
            취소
          </button>
          <button type="submit" className="btn btn--primary" disabled={mutation.isPending}>
            등록하기
          </button>
        </div>
      ) : (
        <>
          <button type="submit" className="btn btn--primary btn--block" disabled={mutation.isPending}>
            등록하기
          </button>
          <p className="form__note">부모님은 앱을 설치하지 않으셔도 돼요.</p>
        </>
      )}
    </form>
  );
}

function useScheduleCount(parentId: number) {
  const query = useQuery({
    queryKey: ['schedules', parentId],
    queryFn: () => listSchedules(parentId),
  });
  return query.data?.length ?? null;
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
  const scheduleCount = useScheduleCount(parent.id);
  return (
    <>
      <h2 id="delete-parent-title">{parent.name} 님을 삭제할까요?</h2>
      <p>
        {scheduleCount !== null && scheduleCount > 0 ? `복약 스케줄 ${scheduleCount}개와 복용 이력이 ` : '등록한 정보가 '}
        <strong>모두 지워지고, 되돌릴 수 없어요.</strong> 부모님께 알림도 더 이상 가지 않아요.
      </p>
      <div className="sheet__actions">
        <button type="button" className="btn btn--danger" onClick={onConfirm} disabled={pending}>
          삭제하기
        </button>
        <button type="button" className="btn btn--secondary" onClick={onCancel} autoFocus>
          그대로 두기
        </button>
      </div>
    </>
  );
}

function ParentCard({ parent, onDelete }: { parent: Parent; onDelete: () => void }) {
  const scheduleCount = useScheduleCount(parent.id);

  return (
    <article className="card p-card" aria-label={parent.name}>
      <div className="p-card__body">
        <div className="p-card__head">
          <div>
            <h2 className="p-card__name">{parent.name}</h2>
            <p className="text-muted tabular">{parent.phone || '전화번호 없음'}</p>
          </div>
          <button type="button" className="p-card__del" onClick={onDelete} aria-label={`${parent.name} 삭제`}>
            삭제
          </button>
        </div>
        <p className="p-card__status" data-linked={parent.kakaoLinked}>
          {parent.kakaoLinked ? <TakenIcon size={20} /> : <UnlinkedIcon size={20} />}
          {parent.kakaoLinked ? '카카오 연동됨' : '카카오 미연동'}
        </p>
        {!parent.kakaoLinked && (
          <button
            type="button"
            className="btn btn--primary p-card__link"
            onClick={() =>
              (window.location.href = buildKakaoAuthorizeUrl(parentLinkCallbackRedirectUri(), String(parent.id)))
            }
          >
            카카오 계정 연동하기
          </button>
        )}
      </div>
      <Link to={`/parents/${parent.id}/schedules`} className="card-foot">
        <span>{scheduleCount === null ? '복약 스케줄 확인 중' : `복약 스케줄 ${scheduleCount}개`}</span>
        <ChevronRight size={18} />
      </Link>
    </article>
  );
}
