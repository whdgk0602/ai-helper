export function buildKakaoAuthorizeUrl(redirectUri: string, state?: string, scope?: string): string {
  const params = new URLSearchParams({
    client_id: import.meta.env.VITE_KAKAO_REST_API_KEY,
    redirect_uri: redirectUri,
    response_type: 'code',
  });
  if (state) {
    params.set('state', state);
  }
  if (scope) {
    params.set('scope', scope);
  }
  return `https://kauth.kakao.com/oauth/authorize?${params.toString()}`;
}

/** 로그인과 같은 콜백 주소를 쓰므로 state로 구분합니다. */
export const ALERT_STATE = 'alerts';

export function buildAlertConsentUrl(): string {
  return buildKakaoAuthorizeUrl(loginCallbackRedirectUri(), ALERT_STATE, 'talk_message');
}

export function loginCallbackRedirectUri(): string {
  return `${window.location.origin}/oauth/callback`;
}

export function parentLinkCallbackRedirectUri(): string {
  return `${window.location.origin}/parents/kakao-callback`;
}

/** state에 연동 링크 토큰을 담아, 콜백에서 어느 부모님인지 알아냅니다. */
export function buildParentLinkUrl(token: string, scope?: string): string {
  return buildKakaoAuthorizeUrl(parentLinkCallbackRedirectUri(), token, scope);
}
