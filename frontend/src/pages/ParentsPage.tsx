import { FormEvent, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { deleteParent, listParents, Parent, registerParent } from '../api/parents';
import { listSchedules } from '../api/schedules';
import { useAuth } from '../auth/AuthContext';
import { buildKakaoAuthorizeUrl, parentLinkCallbackRedirectUri } from '../auth/kakao';

export function ParentsPage() {
  const { user } = useAuth();
  const userId = user!.id;
  const queryClient = useQueryClient();
  const [showForm, setShowForm] = useState(false);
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
      setShowForm(false);
      queryClient.invalidateQueries({ queryKey: ['parents', userId] });
    },
  });

  const deleteMutation = useMutation({
    mutationFn: (parentId: number) => deleteParent(parentId),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['parents', userId] }),
  });

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    registerMutation.mutate();
  };

  if (parentsQuery.isLoading) {
    return <p style={{ color: 'var(--ink-soft)', fontSize: 14.5 }}>불러오는 중...</p>;
  }

  const parents = parentsQuery.data ?? [];

  if (parents.length === 0) {
    return (
      <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', gap: 16, paddingTop: 32 }}>
        <span
          style={{
            width: 64,
            height: 64,
            borderRadius: 22,
            background: 'var(--plum-soft)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            fontSize: 26,
          }}
        >
          👋
        </span>
        <div style={{ textAlign: 'center' }}>
          <h2 style={{ fontSize: 19 }}>첫 부모님을 등록해주세요</h2>
          <p style={{ fontSize: 14, color: 'var(--ink-soft)', marginTop: 6, lineHeight: 1.6 }}>
            이름과 전화번호만 있으면 바로 시작할 수 있어요.
            <br />
            카카오 연동은 다음 화면에서 진행합니다.
          </p>
        </div>
        <RegisterForm
          name={name}
          phone={phone}
          onNameChange={setName}
          onPhoneChange={setPhone}
          onSubmit={handleSubmit}
          pending={registerMutation.isPending}
        />
      </div>
    );
  }

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
      <h2 style={{ fontSize: 19 }}>부모님 목록</h2>

      {parents.map((parent) => (
        <ParentCard key={parent.id} parent={parent} onDelete={() => deleteMutation.mutate(parent.id)} />
      ))}

      {showForm ? (
        <div
          style={{
            background: 'var(--surface)',
            border: '1px solid var(--line)',
            borderRadius: 'var(--radius-card)',
            padding: 17,
          }}
        >
          <RegisterForm
            name={name}
            phone={phone}
            onNameChange={setName}
            onPhoneChange={setPhone}
            onSubmit={handleSubmit}
            pending={registerMutation.isPending}
          />
          <button
            onClick={() => setShowForm(false)}
            style={{ marginTop: 10, fontSize: 13, color: 'var(--ink-faint)' }}
          >
            취소
          </button>
        </div>
      ) : (
        <button
          onClick={() => setShowForm(true)}
          style={{
            height: 50,
            borderRadius: 'var(--radius-block)',
            border: '1px dashed #c9b8c0',
            color: 'var(--plum)',
            fontSize: 14.5,
            fontWeight: 600,
          }}
        >
          ＋ 부모님 추가
        </button>
      )}
    </div>
  );
}

function RegisterForm({
  name,
  phone,
  onNameChange,
  onPhoneChange,
  onSubmit,
  pending,
}: {
  name: string;
  phone: string;
  onNameChange: (v: string) => void;
  onPhoneChange: (v: string) => void;
  onSubmit: (e: FormEvent) => void;
  pending: boolean;
}) {
  return (
    <form onSubmit={onSubmit} style={{ display: 'flex', flexDirection: 'column', gap: 12, width: '100%', maxWidth: 340 }}>
      <Field label="이름">
        <input placeholder="이름" value={name} onChange={(e) => onNameChange(e.target.value)} required style={inputStyle} />
      </Field>
      <Field label="전화번호">
        <input placeholder="전화번호 (선택)" value={phone} onChange={(e) => onPhoneChange(e.target.value)} style={inputStyle} />
      </Field>
      <button
        type="submit"
        disabled={pending}
        style={{
          height: 50,
          borderRadius: 'var(--radius-block)',
          background: 'var(--plum)',
          color: '#fff',
          fontSize: 15,
          fontWeight: 600,
        }}
      >
        등록하기
      </button>
    </form>
  );
}

function Field({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <label style={{ display: 'flex', flexDirection: 'column', gap: 6, fontSize: 12.5, fontWeight: 600, color: 'var(--ink-soft)' }}>
      {label}
      {children}
    </label>
  );
}

const inputStyle: React.CSSProperties = {
  height: 48,
  borderRadius: 13,
  background: 'var(--paper)',
  border: '1px solid var(--line-outer)',
  padding: '0 14px',
  fontSize: 15,
  fontWeight: 400,
};

function ParentCard({ parent, onDelete }: { parent: Parent; onDelete: () => void }) {
  const schedulesQuery = useQuery({
    queryKey: ['schedules', parent.id],
    queryFn: () => listSchedules(parent.id),
  });
  const scheduleCount = schedulesQuery.data?.length ?? null;

  return (
    <div
      style={{
        background: 'var(--surface)',
        border: '1px solid var(--line)',
        borderRadius: 'var(--radius-card)',
        overflow: 'hidden',
      }}
    >
      <div style={{ display: 'flex', alignItems: 'center', gap: 12, padding: '14px 16px' }}>
        <span
          style={{
            width: 44,
            height: 44,
            borderRadius: 'var(--radius-avatar)',
            background: 'var(--plum-soft)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            fontSize: 17,
            fontWeight: 600,
            color: 'var(--plum)',
            flexShrink: 0,
          }}
        >
          {parent.name.slice(0, 1)}
        </span>
        <div style={{ flex: 1, minWidth: 0 }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <span style={{ fontSize: 17, fontWeight: 600 }}>{parent.name}</span>
            <span
              style={{
                fontSize: 11.5,
                fontWeight: 600,
                padding: '2px 8px',
                borderRadius: 'var(--radius-pill)',
                background: parent.kakaoLinked ? 'var(--good-bg)' : 'var(--pending-bg)',
                color: parent.kakaoLinked ? 'var(--good-text)' : 'var(--pending-text)',
              }}
            >
              {parent.kakaoLinked ? '연동됨' : '미연동'}
            </span>
          </div>
          {parent.phone && <span style={{ fontSize: 13, color: 'var(--ink-faint)' }}>{parent.phone}</span>}
        </div>
        <button onClick={onDelete} style={{ fontSize: 12.5, color: 'var(--ink-faint)', flexShrink: 0 }}>
          삭제
        </button>
      </div>

      {!parent.kakaoLinked && (
        <div style={{ margin: '0 16px 14px', background: 'var(--paper)', borderRadius: 'var(--radius-block)', padding: 12 }}>
          <p style={{ fontSize: 13, color: 'var(--ink-soft)', marginBottom: 8 }}>
            카카오 계정을 연동해야 리마인더를 보낼 수 있어요.
          </p>
          <button
            onClick={() =>
              (window.location.href = buildKakaoAuthorizeUrl(parentLinkCallbackRedirectUri(), String(parent.id)))
            }
            style={{
              width: '100%',
              height: 44,
              borderRadius: 'var(--radius-pill)',
              background: 'var(--kakao-bg)',
              color: 'var(--kakao-text)',
              fontSize: 14.5,
              fontWeight: 600,
            }}
          >
            카카오 계정 연동하기
          </button>
        </div>
      )}

      <Link
        to={`/parents/${parent.id}/schedules`}
        style={{
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          borderTop: '1px solid var(--line)',
          padding: '10px 16px',
          fontSize: 13,
          color: 'var(--ink-soft)',
        }}
      >
        <span>{scheduleCount === null ? '스케줄 확인 중...' : `스케줄 ${scheduleCount}개`}</span>
        <span>›</span>
      </Link>
    </div>
  );
}
