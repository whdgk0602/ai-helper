import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { deleteParent, listParents, registerParent } from '../api/parents';
import { useAuth } from '../auth/AuthContext';
import { buildKakaoAuthorizeUrl, parentLinkCallbackRedirectUri } from '../auth/kakao';

export function ParentsPage() {
  const { user } = useAuth();
  const userId = user!.id;
  const queryClient = useQueryClient();
  const [name, setName] = useState('');
  const [phone, setPhone] = useState('');

  const parentsQuery = useQuery({
    queryKey: ['parents', userId],
    queryFn: () => listParents(userId),
  });

  const registerMutation = useMutation({
    mutationFn: () => registerParent(userId, { name, phone: phone || undefined }),
    onSuccess: () => {
      setName('');
      setPhone('');
      queryClient.invalidateQueries({ queryKey: ['parents', userId] });
    },
  });

  const deleteMutation = useMutation({
    mutationFn: (parentId: number) => deleteParent(parentId),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['parents', userId] }),
  });

  return (
    <div>
      <h2>부모님 목록</h2>

      <form
        onSubmit={(e) => {
          e.preventDefault();
          registerMutation.mutate();
        }}
      >
        <input placeholder="이름" value={name} onChange={(e) => setName(e.target.value)} required />
        <input placeholder="전화번호" value={phone} onChange={(e) => setPhone(e.target.value)} />
        <button type="submit" disabled={registerMutation.isPending}>
          부모님 등록
        </button>
      </form>

      {parentsQuery.isLoading && <p>불러오는 중...</p>}

      <ul>
        {parentsQuery.data?.map((parent) => (
          <li key={parent.id}>
            <Link to={`/parents/${parent.id}/schedules`}>{parent.name}</Link>
            {parent.kakaoLinked ? ' (카카오 연동됨)' : ' (카카오 미연동)'}
            <button onClick={() => deleteMutation.mutate(parent.id)}>삭제</button>
            {!parent.kakaoLinked && (
              <button
                onClick={() =>
                  (window.location.href = buildKakaoAuthorizeUrl(parentLinkCallbackRedirectUri(), String(parent.id)))
                }
              >
                카카오 계정 연동하기
              </button>
            )}
          </li>
        ))}
      </ul>
    </div>
  );
}
