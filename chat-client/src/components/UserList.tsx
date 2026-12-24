import { useState } from 'react';

export interface Member {
  name: string;
  /** 이름 옆에 작게 보이는 역할 (흑, 관전 등) */
  role?: string;
  host?: boolean;
}

interface Props {
  title: string;
  members: Member[];
  username: string;
  /** 있으면 방 밖의 사람 옆에 초대 버튼을 보여준다 */
  onInvite?: (name: string) => void;
  inRoom?: (string | null)[];
}

const INVITE_MS = 10_000; // 서버 RoomController.INVITE_MS

function InviteButton({ name, onInvite }: { name: string; onInvite: (name: string) => void }) {
  const [sent, setSent] = useState(false);
  return (
    <button type="button" className="plain invite" aria-label={`${name}님 초대`} disabled={sent} onClick={() => {
      onInvite(name);
      setSent(true);
      setTimeout(() => setSent(false), INVITE_MS);
    }}>초대</button>
  );
}

/** 방장 표시. 닉네임 앞에 붙인다 */
export const HostMark = () => <span className="host-mark" role="img" aria-label="방장" title="방장">👑</span>;

export default function UserList({ title, members, username, onInvite, inRoom = [] }: Props) {
  const [open, setOpen] = useState(false); // 좁은 화면에서만 접힌다. 넓으면 CSS가 늘 펼쳐 둔다
  return (
    <aside className={open ? 'users open' : 'users'} aria-label={title}>
      <strong>{title} {members.length}명</strong>
      <button type="button" className="users-toggle" aria-expanded={open} onClick={() => setOpen(!open)}>
        {title} {members.length}명<span aria-hidden="true">{open ? '▲' : '▼'}</span>
      </button>
      <ul>
        {members.map(({ name, role, host }) => (
          <li key={name}>
            {host && <><HostMark /> </>}
            {name === username ? `${name} (나)` : name}
            {onInvite && name !== username && !inRoom.includes(name) && <> <InviteButton name={name} onInvite={onInvite} /></>}
            {role && <small>{role}</small>}
          </li>
        ))}
      </ul>
    </aside>
  );
}
