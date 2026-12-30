import { memo, useEffect, useRef, useState, type FormEvent } from 'react';
import type { ChatMessage, RoomState, Status } from '../hooks/useChat';
import UserList, { type Member } from './UserList';

function formatTime(ts: number) {
  return new Date(ts).toLocaleTimeString('ko-KR', { hour: '2-digit', minute: '2-digit' });
}

interface Props {
  status: Status;
  username: string;
  users: string[];
  messages: ChatMessage[];
  /** 방에 없으면 null이고 탭도 보이지 않는다 */
  room: RoomState | null;
  roomMessages: ChatMessage[];
  onSend: (content: string) => void;
  /** 이 사람을 내 방으로 초대한다 */
  onInvite: (name: string) => void;
  onSendRoom: (content: string) => void;
}

type Tab = 'room' | 'all';

const lastChat = (list: ChatMessage[]) => list.filter((m) => m.type === 'CHAT').at(-1);

function roomMembers(room: RoomState): Member[] {
  const seats = [...room.players.map((name, i) => [name, room.seatNames[i]]), ...room.spectators.map((name) => [name, '관전'])];
  return seats
    .filter(([name]) => name !== null)
    .map(([name, role]) => ({
      name: name!,
      host: name === room.host,
      role: [role, room.playing && room.reserved.includes(name!) && '다음 판 예약', room.offline.includes(name!) && '연결 끊김'].filter(Boolean).join(' · '),
    }));
}

/** 메시지 목록. 게임 상태(room)는 땅따먹기에서 초당 몇 번씩 바뀌고 입력칸도 글자마다 다시 그리니, 목록이 바뀔 때만 다시 그린다 */
const Messages = memo(function Messages({ list }: { list: ChatMessage[] }) {
  return list.map((m, i) =>
    m.type === 'CHAT' ? (
      <li key={i} className={m.mine ? 'mine' : 'other'}>
        {!m.mine && <span className="sender">{m.sender}</span>}
        <div className="bubble">{m.content}</div>
        <span className="time">{formatTime(m.timestamp)}</span>
      </li>
    ) : (
      <li key={i} className="system">{m.content}</li>
    ),
  );
});

/** 채팅창. 탭(게임방/전체)마다 메시지와 참여자 목록이 함께 바뀐다 */
export default function ChatRoom({
  status, username, users, messages, room, roomMessages, onSend, onInvite, onSendRoom,
}: Props) {
  const [text, setText] = useState('');
  const listRef = useRef<HTMLUListElement>(null);
  const atBottom = useRef(true); // 사용자가 맨 아래를 보고 있을 때만 따라 내려간다
  const [tab, setTab] = useState<Tab>('room');
  const [seen, setSeen] = useState<Partial<Record<Tab, ChatMessage>>>({}); // 탭마다 마지막으로 본 메시지

  const active: Tab = room ? tab : 'all';
  const lists = { room: roomMessages, all: messages };
  const list = lists[active];

  useEffect(() => {
    setSeen((prev) => ({ ...prev, [active]: lastChat(list) }));
  }, [active, list]);

  // 탭을 바꾸면 그 탭의 최신 메시지로
  useEffect(() => {
    atBottom.current = true;
  }, [active]);

  // 새 메시지가 오면 채팅 목록 안에서만 맨 아래로 (scrollIntoView는 바깥 화면까지 끌어내린다)
  useEffect(() => {
    const el = listRef.current;
    if (el && atBottom.current) el.scrollTop = el.scrollHeight; // 부드럽게 내리면 내려가는 동안 온 메시지를 놓치고 그 자리에 멈춘다
  }, [list]);

  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (!text.trim()) return;
    (active === 'room' ? onSendRoom : onSend)(text);
    setText('');
  };

  return (
    <div className="chat">
      <header>
        {room ? (
          (['room', 'all'] as const).map((t) => {
            const latest = lastChat(lists[t]); // 새로 들어온 방에는 아직 없다
            return <button key={t} type="button" className="tab" aria-pressed={t === active} onClick={() => setTab(t)}>
              {t === 'room' ? '게임방' : '전체'}
              {t !== active && latest && latest !== seen[t] && <i className="unread" role="img" aria-label="새 메시지" />}
            </button>;
          })
        ) : (
          <strong>전체 채팅</strong>
        )}
      </header>

      <div className="chat-body">
        <div className="room">
          {/* 탭마다 새로 만든다: 탭을 바꿀 때 지난 메시지를 통째로 읽어주지 않고, 새로 온 메시지만 읽는다 */}
          <ul
            key={active}
            className="messages"
            aria-live="polite"
            ref={listRef}
            onScroll={(e) => {
              const el = e.currentTarget;
              atBottom.current = el.scrollHeight - el.scrollTop - el.clientHeight < 40;
            }}
          >
            <Messages list={list} />
          </ul>

          <form className="input" onSubmit={submit}>
            <input
              autoFocus
              aria-label="메시지"
              maxLength={1000}
              value={text}
              placeholder={status === 'connected' ? '메시지 입력' : '연결을 기다리는 중…'}
              disabled={status !== 'connected'}
              onChange={(e) => setText(e.target.value)}
            />
            <button type="submit" className="primary" disabled={status !== 'connected' || !text.trim()}>전송</button>
          </form>
        </div>
        {active === 'room' && room ? (
          <UserList title="게임방" members={roomMembers(room)} username={username} />
        ) : (
          <UserList title="접속 중" members={users.map((name) => ({ name }))} username={username}
            onInvite={room && status === 'connected' ? onInvite : undefined} inRoom={room ? [...room.players, ...room.spectators] : []} />
        )}
      </div>
    </div>
  );
}
