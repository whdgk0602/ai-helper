const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? '/api';
const STORAGE_KEY = 'chaenggyeodeurim.currentUser';

/** 401을 받으면 발생합니다. AuthProvider가 듣고 로그아웃 + 만료 안내로 보냅니다. */
export const UNAUTHORIZED_EVENT = 'chaenggyeodeurim:unauthorized';

export class ApiError extends Error {
  constructor(public status: number, message: string) {
    super(message);
  }
}

/** 시간 초과나 연결 끊김처럼 서버의 응답 자체를 받지 못한 경우입니다. */
export class NetworkError extends Error {
  constructor(message = '서버에 연결하지 못했습니다.') {
    super(message);
  }
}

// ── 서버 상태 (콜드 스타트) ─────────────────────────────
// 무료 플랜 서버는 오래 쉬면 첫 응답까지 최대 50초 걸립니다. 아직 한 번도 응답을 받지 못한
// 상태에서 요청이 coldStartMs를 넘기면 'waking'으로 알려 "서버를 깨우는 중" 화면을 띄웁니다.
export type ServerStatus = 'unknown' | 'waking' | 'ready';

let settings = { coldStartMs: 3000, timeoutMs: 60000 };
let status: ServerStatus = 'unknown';
const listeners = new Set<(status: ServerStatus) => void>();

export function configureApi(next: Partial<typeof settings>) {
  settings = { ...settings, ...next };
}

export function subscribeServerStatus(listener: (status: ServerStatus) => void): () => void {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

export function getServerStatus(): ServerStatus {
  return status;
}

export function resetServerStatus() {
  status = 'unknown';
}

function setStatus(next: ServerStatus) {
  if (status === next) return;
  status = next;
  listeners.forEach((listener) => listener(next));
}

function getStoredToken(): string | null {
  const raw = localStorage.getItem(STORAGE_KEY);
  if (!raw) return null;
  try {
    const parsed = JSON.parse(raw) as { token?: string };
    return parsed.token ?? null;
  } catch {
    return null;
  }
}

export async function apiRequest<T>(path: string, options: RequestInit = {}): Promise<T> {
  const token = getStoredToken();
  let timeoutId: ReturnType<typeof setTimeout> | undefined;
  const timedOut = new Promise<never>((_, reject) => {
    timeoutId = setTimeout(() => {
      reject(new NetworkError('요청 시간이 초과되었습니다.'));
    }, settings.timeoutMs);
  });
  const coldStartId =
    status === 'ready' ? undefined : setTimeout(() => status !== 'ready' && setStatus('waking'), settings.coldStartMs);

  let response: Response;
  try {
    // 시간 초과는 타이머 경쟁으로 판정합니다. (jsdom 테스트 환경에서 AbortSignal을 fetch가 받지 않아 signal은 쓰지 않습니다)
    response = await Promise.race([
      fetch(`${API_BASE_URL}${path}`, {
        ...options,
        headers: {
          'Content-Type': 'application/json',
          ...(token ? { Authorization: `Bearer ${token}` } : {}),
          ...options.headers,
        },
      }),
      timedOut,
    ]);
  } catch (e) {
    // 서버를 깨우다 실패했다면 콜드 스타트 화면을 내리고 연결 끊김 화면에 넘깁니다.
    if (status === 'waking') setStatus('unknown');
    throw e instanceof NetworkError ? e : new NetworkError();
  } finally {
    clearTimeout(timeoutId);
    clearTimeout(coldStartId);
  }

  setStatus('ready');

  if (!response.ok) {
    if (response.status === 401) {
      localStorage.removeItem(STORAGE_KEY);
      window.dispatchEvent(new Event(UNAUTHORIZED_EVENT));
    }
    const body = await response.json().catch(() => ({ error: response.statusText }));
    throw new ApiError(response.status, body.error ?? '요청 처리 중 오류가 발생했습니다.');
  }

  const text = await response.text();
  if (!text) {
    return undefined as T;
  }

  return JSON.parse(text) as T;
}
