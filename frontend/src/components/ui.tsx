// 여러 화면이 함께 쓰는 작은 컴포넌트: 상태 화면, 시트, 브레드크럼, 스켈레톤.
import { ReactNode, useEffect, useRef, useSyncExternalStore } from 'react';
import { Link } from 'react-router-dom';
import { ApiError, NetworkError } from '../api/client';
import { BrandMark, ChevronLeft, ChevronRight, LockIcon } from './Icons';
import { SleepingMandarin, WorriedMandarin } from './Illustrations';

// ── 반응형 ────────────────────────────────────────────
const DESKTOP_QUERY = '(min-width: 960px)';

function subscribeDesktop(onChange: () => void) {
  if (typeof window.matchMedia !== 'function') return () => {};
  const mql = window.matchMedia(DESKTOP_QUERY);
  mql.addEventListener('change', onChange);
  return () => mql.removeEventListener('change', onChange);
}

/** 960px 이상이면 true. 등록 폼을 시트로 띄울지, 오른쪽 단에 항상 보일지 정합니다. */
export function useIsDesktop(): boolean {
  return useSyncExternalStore(subscribeDesktop, () =>
    typeof window.matchMedia === 'function' ? window.matchMedia(DESKTOP_QUERY).matches : false
  );
}

// ── 상태 화면 ─────────────────────────────────────────
export function StateView({
  illustration,
  title,
  body,
  children,
  live = false,
}: {
  illustration: ReactNode;
  title: ReactNode;
  body?: ReactNode;
  children?: ReactNode;
  /** 로딩 문구처럼 바뀌는 내용이면 role="status"로 알립니다 */
  live?: boolean;
}) {
  return (
    <section className="section state" role={live ? 'status' : undefined}>
      {illustration}
      <div className="state__text">
        <h1 className="state__title">{title}</h1>
        {body && <p className="state__body">{body}</p>}
      </div>
      {children && <div className="state__actions">{children}</div>}
    </section>
  );
}

export function NetworkErrorView({ onRetry }: { onRetry: () => void }) {
  return (
    <StateView
      illustration={<WorriedMandarin />}
      title={
        <>
          인터넷 연결이
          <br />
          끊긴 것 같아요
        </>
      }
      body={'와이파이나 데이터를 확인한 뒤\n다시 시도해 주세요.'}
    >
      <button type="button" className="btn btn--primary btn--block" onClick={onRetry}>
        다시 시도
      </button>
    </StateView>
  );
}

export function ForbiddenView({ onSwitchAccount }: { onSwitchAccount: () => void }) {
  return (
    <StateView
      illustration={
        <span className="state__locked">
          <WorriedMandarin />
          <LockIcon />
        </span>
      }
      title="이 화면을 볼 권한이 없어요"
      body={'다른 계정으로 등록한 부모님의 기록이에요.\n등록할 때 쓴 계정으로 로그인해 주세요.'}
    >
      <Link to="/parents" className="btn btn--primary btn--block">
        내 부모님 목록으로
      </Link>
      <button type="button" className="btn btn--text btn--block" onClick={onSwitchAccount}>
        다른 계정으로 로그인
      </button>
    </StateView>
  );
}

/**
 * 조회 실패를 원인에 맞는 화면으로 바꿉니다.
 * 연결 끊김·시간 초과 → 연결 끊김 화면, 403 → 접근 제한, 그 밖에는 화면별 오류 문구.
 */
export function QueryErrorView({
  error,
  title,
  body = '등록한 정보는 그대로 있어요.\n잠시 후 다시 시도해 주세요.',
  onRetry,
  onSwitchAccount,
}: {
  error: unknown;
  title: ReactNode;
  body?: string;
  onRetry: () => void;
  onSwitchAccount: () => void;
}) {
  if (error instanceof NetworkError) return <NetworkErrorView onRetry={onRetry} />;
  if (error instanceof ApiError && error.status === 403) return <ForbiddenView onSwitchAccount={onSwitchAccount} />;
  return (
    <StateView
      illustration={<WorriedMandarin />}
      title={title}
      body={body}
    >
      <button type="button" className="btn btn--primary btn--block" onClick={onRetry}>
        다시 불러오기
      </button>
    </StateView>
  );
}

export function isForbidden(error: unknown): boolean {
  return error instanceof ApiError && error.status === 403;
}

/** 로그인 전 화면(콜드 스타트, 연동 콜백 등)의 틀 */
export function BareScreen({ children, brand = true }: { children: ReactNode; brand?: boolean }) {
  return (
    <div className="screen">
      {brand && (
        <div className="screen__brand">
          <span className="brand">
            <BrandMark />
            챙겨드림
          </span>
        </div>
      )}
      {children}
    </div>
  );
}

export function ColdStartScreen() {
  return (
    <BareScreen>
      <StateView
        live
        illustration={
          <span className="sleeping" aria-hidden="true">
            <span className="sleeping__body">
              <SleepingMandarin />
            </span>
            <span className="sleeping__z">z</span>
            <span className="sleeping__z sleeping__z--big">z</span>
          </span>
        }
        title="서버를 깨우는 중이에요"
        body={'오랜만에 오셔서 잠들어 있었어요.\n최대 50초까지 걸릴 수 있어요.\n다 되면 자동으로 열려요.'}
      />
    </BareScreen>
  );
}

// ── 시트 / 대화상자 ────────────────────────────────────
/**
 * <dialog>의 showModal()로 엽니다. 안쪽에 data-autofocus가 있으면 그 요소에 첫 초점을 줍니다
 * (React의 autoFocus는 dialog가 열리기 전에 실행돼 효과가 없습니다). 닫히면 열었던 버튼으로 초점을 돌려줍니다.
 * 960px 미만에서는 아래에서 올라오는 시트, 이상에서는 가운데 대화상자입니다(components.css).
 */
export function Sheet({
  open,
  onClose,
  labelledBy,
  children,
}: {
  open: boolean;
  onClose: () => void;
  labelledBy: string;
  children: ReactNode;
}) {
  const ref = useRef<HTMLDialogElement>(null);
  const openerRef = useRef<Element | null>(null);

  useEffect(() => {
    const dialog = ref.current;
    if (!dialog) return;
    if (open && !dialog.open) {
      openerRef.current = document.activeElement;
      dialog.showModal();
      dialog.querySelector<HTMLElement>('[data-autofocus]')?.focus();
    } else if (!open && dialog.open) {
      dialog.close();
    }
  }, [open]);

  useEffect(() => {
    const dialog = ref.current;
    if (!dialog) return;
    const handleClose = () => {
      onClose();
      if (openerRef.current instanceof HTMLElement) openerRef.current.focus();
    };
    dialog.addEventListener('close', handleClose);
    return () => dialog.removeEventListener('close', handleClose);
  }, [onClose]);

  return (
    <dialog ref={ref} className="sheet" aria-labelledby={labelledBy}>
      {open && children}
    </dialog>
  );
}

// ── 브레드크럼 ────────────────────────────────────────
export interface Crumb {
  label: string;
  to?: string;
}

/** 뒤로 가기는 바로 위 단계로 이동합니다(디자인 README 5번). */
export function Breadcrumbs({ items }: { items: Crumb[] }) {
  const parent = items[items.length - 2];
  return (
    <nav className="crumbs" aria-label="현재 위치">
      {parent?.to && (
        <Link to={parent.to} className="crumbs__back" aria-label="뒤로 가기">
          <ChevronLeft />
        </Link>
      )}
      <ol>
        {items.map((item, i) => {
          const last = i === items.length - 1;
          return (
            <li key={`${item.label}-${i}`}>
              {last || !item.to ? (
                <span aria-current={last ? 'page' : undefined}>{item.label}</span>
              ) : (
                <Link to={item.to}>{item.label}</Link>
              )}
              {!last && <ChevronRight size={14} />}
            </li>
          );
        })}
      </ol>
    </nav>
  );
}

// ── 스켈레톤 ──────────────────────────────────────────
export function Skeleton({ width = '100%', height, radius }: { width?: number | string; height: number; radius?: number }) {
  return <span className="skeleton" style={{ width, height, borderRadius: radius }} />;
}

export function SkeletonRow() {
  return (
    <div className="loading__row" aria-hidden="true">
      <Skeleton width={52} height={52} radius={26} />
      <div className="loading__text">
        <Skeleton width={84} height={20} />
        <Skeleton width={132} height={15} />
      </div>
    </div>
  );
}

export function SkeletonWeek({ height }: { height: number }) {
  return (
    <div className="week" aria-hidden="true">
      {Array.from({ length: 7 }, (_, i) => (
        <Skeleton key={i} height={height} radius={height / 2} />
      ))}
    </div>
  );
}

/** 목록 화면의 로딩. detail은 항목 아래에 붙는 자리 표시의 모양입니다. */
export function ListSkeleton({ message, detail }: { message: string; detail: 'tile' | 'week' }) {
  return (
    <section className="section section--fill loading">
      <p className="text-muted" role="status">
        {message}
      </p>
      {[0, 1].map((i) => (
        <div key={i} className="loading" aria-hidden="true">
          <SkeletonRow />
          {detail === 'tile' ? <Skeleton height={52} radius={16} /> : <SkeletonWeek height={34} />}
        </div>
      ))}
    </section>
  );
}
