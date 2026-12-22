import { createContext, ReactNode, useContext, useEffect, useMemo, useState } from 'react';
import { UNAUTHORIZED_EVENT } from '../api/client';
import type { CurrentUser } from '../api/auth';

const STORAGE_KEY = 'chaenggyeodeurim.currentUser';

interface AuthContextValue {
  user: CurrentUser | null;
  /** 401로 세션이 끊겼을 때 true. 로그인 화면에서 "로그인이 만료되었어요"를 보여줍니다. */
  sessionExpired: boolean;
  login: (user: CurrentUser) => void;
  logout: () => void;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

function readStoredUser(): CurrentUser | null {
  const raw = localStorage.getItem(STORAGE_KEY);
  if (!raw) return null;
  try {
    return JSON.parse(raw) as CurrentUser;
  } catch {
    return null;
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<CurrentUser | null>(() => readStoredUser());
  const [sessionExpired, setSessionExpired] = useState(false);

  useEffect(() => {
    const onUnauthorized = () => {
      setUser(null);
      setSessionExpired(true);
    };
    window.addEventListener(UNAUTHORIZED_EVENT, onUnauthorized);
    return () => window.removeEventListener(UNAUTHORIZED_EVENT, onUnauthorized);
  }, []);

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      sessionExpired,
      login: (loggedInUser: CurrentUser) => {
        localStorage.setItem(STORAGE_KEY, JSON.stringify(loggedInUser));
        setUser(loggedInUser);
        setSessionExpired(false);
      },
      logout: () => {
        localStorage.removeItem(STORAGE_KEY);
        setUser(null);
      },
    }),
    [user, sessionExpired]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
}
