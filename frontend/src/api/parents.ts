import { apiRequest } from './client';

export interface Parent {
  id: number;
  name: string;
  kakaoTestUserId: string | null;
  phone: string | null;
  kakaoLinked: boolean;
}

export interface ParentRegisterInput {
  name: string;
  kakaoTestUserId?: string;
  phone?: string;
}

export function listParents(userId: number): Promise<Parent[]> {
  return apiRequest<Parent[]>(`/users/${userId}/parents`);
}

export function registerParent(userId: number, input: ParentRegisterInput): Promise<Parent> {
  return apiRequest<Parent>(`/users/${userId}/parents`, {
    method: 'POST',
    body: JSON.stringify(input),
  });
}

export function deleteParent(parentId: number): Promise<void> {
  return apiRequest<void>(`/parents/${parentId}`, { method: 'DELETE' });
}

/** 부모님이 본인 휴대폰에서 열 연동 링크. 7일 동안 한 번만 쓸 수 있습니다. */
export async function createLinkInvite(parentId: number): Promise<string> {
  const { token } = await apiRequest<{ token: string }>(`/parents/${parentId}/link-invite`, { method: 'POST' });
  return `${window.location.origin}/link/${token}`;
}

export interface ParentLink {
  parentName: string;
  childName: string | null;
}

// 아래 두 요청은 로그인하지 않은 부모님이 링크 토큰만으로 보냅니다.
export function getParentLink(token: string): Promise<ParentLink> {
  return apiRequest<ParentLink>(`/parent-links/${encodeURIComponent(token)}`);
}

export function linkParentKakao(token: string, code: string, redirectUri: string): Promise<void> {
  return apiRequest<void>(`/parent-links/${encodeURIComponent(token)}`, {
    method: 'POST',
    body: JSON.stringify({ code, redirectUri }),
  });
}
