import { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { linkParentKakao } from '../api/parents';
import { parentLinkCallbackRedirectUri } from '../auth/kakao';

export function ParentKakaoCallbackPage() {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const code = searchParams.get('code');
    const parentId = searchParams.get('state');
    if (!code || !parentId) {
      setError('카카오 연동에 필요한 정보가 없습니다.');
      return;
    }

    linkParentKakao(Number(parentId), code, parentLinkCallbackRedirectUri())
      .then(() => navigate('/parents', { replace: true }))
      .catch(() => setError('카카오 계정 연동에 실패했습니다. 다시 시도해주세요.'));
  }, [searchParams, navigate]);

  if (error) {
    return <p>{error}</p>;
  }

  return <p>카카오 계정 연동 처리 중입니다...</p>;
}
