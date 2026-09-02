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

export function linkParentKakao(parentId: number, code: string, redirectUri: string): Promise<Parent> {
  return apiRequest<Parent>(`/parents/${parentId}/kakao-link`, {
    method: 'POST',
    body: JSON.stringify({ code, redirectUri }),
  });
}
