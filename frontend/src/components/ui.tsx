// 여러 화면이 함께 쓰는 작은 컴포넌트: 상태 화면, 시트, 브레드크럼, 스켈레톤.
import { ReactNode, useEffect, useRef, useSyncExternalStore } from 'react';
import { Link } from 'react-router-dom';
import { ApiError, NetworkError } from '../api/client';
import { BrandMark, ChevronLeft, ChevronRight, LockIcon, NoSignalIcon, PillIcon } from './Icons';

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

// ── 약통 그림 ─────────────────────────────────────────
type PillboxMark = 'pill' | 'no-signal' | 'lock' | 'none';

export function Pillbox({ mark }: { mark: PillboxMark }) {
  return (
    <div className="pillbox" aria-hidden="true">
      {Array.from({ length: 7 }, (_, i) => {
        if (i !== 3 || mark === 'none') return <span key={i} className="pillbox__cell" />;
        const muted = mark === 'no-signal';
        return (
          <span key={i} className={`pillbox__cell ${muted ? 'pillbox__cell--muted' : 'pillbox__cell--focus'}`}>
            {mark === 'pill' && <PillIcon size={28} />}
            {mark === 'no-signal' && <NoSignalIcon size={22} />}
            {mark === 'lock' && <LockIcon size={22} />}
          </span>
        );
      })}
    </div>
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
    <section className="state" role={live ? 'status' : undefined}>
      {illustration}
      <div className="state__text">
        <h2 className="state__title">{title}</h2>
        {body && <p className="state__body">{body}</p>}
      </div>
      {children && <div className="state__actions">{children}</div>}
    </section>
  );
}

export function NetworkErrorView({ onRetry }: { onRetry: () => void }) {
  return (
    <StateView
      illustration={<Pillbox mark="no-signal" />}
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
      illustration={<Pillbox mark="lock" />}
      title="이 화면을 볼 권한이 없어요"
      body={'다른 계정으로 등록한 부모님의 기록이에요.\n등록할 때 쓴 계정으로 로그인해 주세요.'}
    >
      <Link to="/parents" className="btn btn--primary btn--block">
        내 부모님 목록으로
      </Link>
      <button type="button" className="btn btn--ghost btn--block" onClick={onSwitchAccount}>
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
  body = '잠시 후 다시 시도해 주세요.\n등록한 정보는 지워지지 않았어요.',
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
      illustration={<Pillbox mark="no-signal" />}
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
            <BrandMark size={26} />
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
          <div className="pillbox pillbox--wide" aria-hidden="true">
            {Array.from({ length: 7 }, (_, i) => (
              <span key={i} className="pillbox__cell">
                <PillIcon size={24} />
              </span>
            ))}
          </div>
        }
        title="서버를 깨우는 중이에요"
        body={'오랜만에 접속하면 준비 시간이 필요해요.\n최대 50초까지 걸릴 수 있어요.\n다 되면 자동으로 열려요.'}
      />
    </BareScreen>
  );
}

// ── 시트 / 대화상자 ────────────────────────────────────
/**
 * <dialog>의 showModal()로 엽니다. 닫히면 열었던 버튼으로 초점을 돌려줍니다.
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
        <Link to={parent.to} className="crumbs__back" aria-label={`${parent.label}(으)로 돌아가기`}>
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
              {!last && <ChevronRight size={14} color="#8F7F89" />}
            </li>
          );
        })}
      </ol>
    </nav>
  );
}

// ── 스켈레톤 ──────────────────────────────────────────
export function Skeleton({ width, height = 20 }: { width: number | string; height?: number }) {
  return <span className="skeleton" style={{ width, height }} />;
}

export function CardSkeleton({ lines = 3 }: { lines?: number }) {
  return (
    <div className="card" aria-hidden="true" style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
      <Skeleton width="45%" height={24} />
      {Array.from({ length: lines - 1 }, (_, i) => (
        <Skeleton key={i} width={i % 2 ? '55%' : '70%'} height={16} />
      ))}
    </div>
  );
}
