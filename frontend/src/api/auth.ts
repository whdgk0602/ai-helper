import { apiRequest } from './client';

export interface CurrentUser {
  id: number;
  kakaoId: string;
  name: string;
  email: string | null;
  token: string;
}

export function loginWithKakao(code: string, redirectUri: string): Promise<CurrentUser> {
  return apiRequest<CurrentUser>('/auth/kakao/login', {
    method: 'POST',
    body: JSON.stringify({ code, redirectUri }),
  });
}
