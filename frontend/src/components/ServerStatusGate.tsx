import { ReactNode, useSyncExternalStore } from 'react';
import { getServerStatus, subscribeServerStatus } from '../api/client';
import { ColdStartScreen } from './ui';

/**
 * 첫 요청이 3초를 넘기면(서버가 잠들어 있으면) "서버를 깨우는 중" 화면을 덮어 씌웁니다.
 * 아래 화면은 그대로 두므로 응답이 오면 자동으로 이어서 열립니다.
 */
export function ServerStatusGate({ children }: { children: ReactNode }) {
  const status = useSyncExternalStore(subscribeServerStatus, getServerStatus);
  return (
    <>
      <div hidden={status === 'waking'} style={{ height: '100%' }}>
        {children}
      </div>
      {status === 'waking' && <ColdStartScreen />}
    </>
  );
}
