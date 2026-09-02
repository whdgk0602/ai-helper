export function buildKakaoAuthorizeUrl(redirectUri: string, state?: string): string {
  const params = new URLSearchParams({
    client_id: import.meta.env.VITE_KAKAO_REST_API_KEY,
    redirect_uri: redirectUri,
    response_type: 'code',
  });
  if (state) {
    params.set('state', state);
  }
  return `https://kauth.kakao.com/oauth/authorize?${params.toString()}`;
}

export function loginCallbackRedirectUri(): string {
  return `${window.location.origin}/oauth/callback`;
}

export function parentLinkCallbackRedirectUri(): string {
  return `${window.location.origin}/parents/kakao-callback`;
}
