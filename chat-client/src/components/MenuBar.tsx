import { useRef } from 'react';
import { SOUND_KEY, beep } from '../hooks/useAlert';
import type { Status } from '../hooks/useChat';

const STATUS_LABEL: Record<Status, string> = {
  connecting: '연결 중…',
  connected: '연결됨',
  error: '서버에 연결할 수 없음',
};

interface Props {
  username: string;
  status: Status;
  onRename: (name: string) => void;
}

/** 설정 톱니바퀴. 색은 글자색을 따른다 */
export const Gear = () => (
  <svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={1.8} strokeLinecap="round" strokeLinejoin="round"><circle cx={12} cy={12} r={3} /><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z" /></svg>
);

/** 화면 맨 위 메뉴바. 톱니바퀴를 누르면 설정(닉네임 변경)이 열린다 */
export default function MenuBar({ username, status, onRename }: Props) {
  const dialogRef = useRef<HTMLDialogElement>(null);
  const inputRef = useRef<HTMLInputElement>(null);
  const disabled = status !== 'connected';

  const open = () => {
    inputRef.current!.value = username;
    dialogRef.current!.showModal();
    inputRef.current!.select();
  };

  return (
    <header className="menubar">
      <strong>아케이드</strong>
      <span className={`status ${status}`}>{STATUS_LABEL[status]}</span>
      <span className="nickname">{username}</span>
      <button className="gear" aria-label="설정" title="설정" disabled={disabled} onClick={open}>
        <Gear />
      </button>

      {/* 바깥(backdrop)을 누르면 target이 dialog 자신이 된다 */}
      <dialog
        ref={dialogRef}
        className="settings"
        aria-label="설정"
        onClick={(e) => e.target === e.currentTarget && e.currentTarget.close()}
      >
        {/* method="dialog": 제출하면 브라우저가 알아서 닫는다 */}
        <form method="dialog" onSubmit={() => onRename(inputRef.current!.value)}>
          <label htmlFor="nickname">닉네임</label>
          <div>
            <input id="nickname" ref={inputRef} required maxLength={20} autoComplete="off" />
            <button type="submit" className="primary" disabled={disabled}>변경</button>
            <button type="button" className="plain" onClick={() => dialogRef.current!.close()}>닫기</button>
          </div>
          <label className="sound">
            <input type="checkbox" defaultChecked={localStorage.getItem(SOUND_KEY) !== 'off'} onChange={(e) => {
              localStorage.setItem(SOUND_KEY, e.target.checked ? 'on' : 'off');
              if (e.target.checked) beep();
            }} />
            소리 (다른 창을 볼 때 내 차례 알림, 화살표 효과음)
          </label>
        </form>
      </dialog>
    </header>
  );
}
