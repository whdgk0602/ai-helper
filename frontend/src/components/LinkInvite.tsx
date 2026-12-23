import { useMutation } from '@tanstack/react-query';
import { useCallback, useId, useState } from 'react';
import { createLinkInvite, Parent } from '../api/parents';
import { Sheet } from './ui';

/** 부모님이 본인 휴대폰에서 연동하도록 링크를 만들어 보냅니다. again이면 끊긴 연결을 다시 잇는 용도입니다. */
export function LinkInvite({ parent, again }: { parent: Parent; again: boolean }) {
  const id = useId();
  const [open, setOpen] = useState(false);
  const [copied, setCopied] = useState<'yes' | 'failed' | null>(null);
  const close = useCallback(() => setOpen(false), []);
  const invite = useMutation({ mutationFn: () => createLinkInvite(parent.id) });
  const url = invite.data;
  const text = `${parent.name} 님, 약 드실 시간을 카카오톡으로 알려드릴게요. 링크를 누르고 동의해 주세요.`;
  const label = again ? '연동 링크 다시 보내기' : '연동 링크 보내기';

  const start = () => {
    setCopied(null);
    setOpen(true);
    invite.mutate();
  };
  const copy = async () => {
    try {
      await navigator.clipboard.writeText(`${text}\n${url}`);
      setCopied('yes');
    } catch {
      setCopied('failed');
    }
  };
  // 공유 창을 그냥 닫아도 거절되므로 오류로 다루지 않습니다.
  const share = () => navigator.share({ text, url }).catch(() => undefined);

  return (
    <>
      <button
        type="button"
        className={`btn ${again ? 'btn--soft' : 'btn--primary'} btn--block item__link-btn`}
        aria-label={`${parent.name} 님께 ${label}`}
        onClick={start}
      >
        {label}
      </button>
      <Sheet open={open} onClose={close} labelledBy={`${id}-title`}>
        <h2 id={`${id}-title`}>{parent.name} 님께 링크를 보내 주세요</h2>
        <p>부모님 휴대폰에서 링크를 열고 동의하시면 연동돼요. 7일 동안 한 번만 쓸 수 있어요.</p>
        <div className="form">
          {invite.isError ? (
            <p className="field__error" role="alert">
              링크를 만들지 못했어요. 닫고 다시 시도해 주세요.
            </p>
          ) : (
            <div className="field">
              <label htmlFor={`${id}-url`}>연동 링크</label>
              <input
                id={`${id}-url`}
                readOnly
                value={url ?? ''}
                placeholder="링크를 만들고 있어요"
                onFocus={(e) => e.target.select()}
              />
              <p className="field__hint" role="status">
                {copied === 'yes' && '복사했어요. 부모님께 보내 주세요.'}
                {copied === 'failed' && '복사하지 못했어요. 위 링크를 직접 복사해 주세요.'}
              </p>
            </div>
          )}
          {url && typeof navigator.share === 'function' && (
            <button type="button" className="btn btn--primary btn--block" onClick={share}>
              공유하기
            </button>
          )}
          <div className="sheet__actions">
            <button type="button" className="btn btn--gray" onClick={close}>
              닫기
            </button>
            <button type="button" className="btn btn--soft" onClick={copy} disabled={!url}>
              복사하기
            </button>
          </div>
        </div>
      </Sheet>
    </>
  );
}
