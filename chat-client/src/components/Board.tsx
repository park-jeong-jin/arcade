import { useEffect, useRef, useState, useSyncExternalStore } from 'react';
import type { ChatMessage, RoomState } from '../hooks/useChat';

/** 게임판이 받는 것. children은 끝났을 때 판 위에 뜨는 결과 카드 */
export interface BoardProps {
  room: RoomState;
  /** 지금 둘 수 있는지. 차례가 있는 게임은 내 차례, 없는 게임은 앉아서 하는 중 */
  canMove: boolean;
  onMove: (cell: number) => void;
  children: React.ReactNode;
}

/** 게임판 위에 겹치는 HUD를 그린다. seat는 자리마다 이름 위에 붙일 막대와 점수, below는 시계 밑에 붙일 것 */
export type Hud = (seat?: (i: number) => { bar: React.ReactNode; value: number }, below?: React.ReactNode) => React.ReactNode;

/** 자리마다 말과 포인터 색 */
export const SEAT_COLORS = ['#3b5bdb', '#e03131', '#2f9e44', '#f08c00', '#9c36b5', '#0c8599'];

/** 채팅칸이 처음부터 포커스를 갖고 있어서, 움직일 수 있게 되면(active) 입력칸의 포커스를 빼 바로 키가 먹게 한다 */
export function useKeysReady(active: boolean) {
  useEffect(() => {
    const el = document.activeElement;
    if (active && el instanceof HTMLElement && el.matches('input, textarea')) el.blur();
  }, [active]);
}

/** 스페이스를 누르면 부른다. 입력칸·버튼에서 누른 건 무시한다 */
export function useSpaceKey(onSpace: () => void, active: boolean) {
  const ref = useRef(onSpace);
  ref.current = onSpace;
  useKeysReady(active);
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.code !== 'Space' || e.repeat || (e.target as HTMLElement).closest('input, textarea, button')) return;
      e.preventDefault();
      ref.current();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, []);
}

/**
 * 라운드가 끝날 때마다 판 가운데에 잠깐(1.2초) 뜨는 결과. n은 끝난 라운드 수, text는 마지막 라운드의 결과.
 * 다시 들어왔을 때 지난 라운드를 또 띄우지 않게 이미 본 수를 기억한다. 감싼 요소가 position: relative여야 한다 (.type-note 안에서는 그 줄에 뜬다)
 */
export function RoundFlash({ n, text, mine }: { n: number; text: string; mine: boolean }) {
  const [shown, setShown] = useState<{ text: string; mine: boolean } | null>(null);
  const seen = useRef(n);
  useEffect(() => {
    const fresh = n > seen.current;
    seen.current = n;
    if (!fresh) return;
    setShown({ text, mine });
    const id = window.setTimeout(() => setShown(null), 1200);
    return () => clearTimeout(id);
  }, [n]); // eslint-disable-line react-hooks/exhaustive-deps
  return shown && <span className={shown.mine ? 'round-flash mine' : 'round-flash'}>{shown.text}</span>;
}

/** 화면이 이 조건(CSS 미디어 쿼리)에 맞는지 */
export function useMedia(query: string) {
  return useSyncExternalStore((changed) => {
    const media = matchMedia(query);
    media.addEventListener('change', changed);
    return () => media.removeEventListener('change', changed);
  }, () => matchMedia(query).matches);
}
export const PHONE = '(max-width: 599px)';
/** 손가락으로 하는 화면이면 안내에서 클릭·스페이스 얘기를 뺀다 */
export const TOUCH = matchMedia('(pointer: coarse)').matches;

/** 자리에 앉은(또는 이번 판에서 나간) 사람의 이름 */
export const nameOf = (room: RoomState, seat: number) => room.players[seat] ?? room.quit[seat] ?? '(나감)';

/** 라운드 점: 끝난 라운드는 그 라운드의 주인공(past) 색, 지금은 노랑, 남은 것은 흰색. 주인공이 여럿이면 나눠 칠하고 없으면 회색 */
export function RoundMarks({ past, total, what }: { past: number[][]; total: number; what: string }) {
  return (
    <span className="round-marks" role="img" aria-label={`${total}라운드 중 ${Math.min(past.length + 1, total)}번째. 점의 색은 ${what}`} title={`색은 ${what}`}>
      {Array.from({ length: total }, (_, i) => (
        <i key={i} className={i < past.length ? 'done' : i === past.length ? 'now' : undefined}>{past[i]?.map((seat) => <b key={seat} className={`m${seat}`} />)}</i>
      ))}
    </span>
  );
}

const BUBBLE_MS = 4_000;

/** 이름 밑에 잠깐 뜨는, 방금 한 말. 이어서 말하면 아래로 세 개까지 쌓인다. 채팅창이 이미 읽어 주니 화면에만 보인다. 감싼 요소가 position: relative여야 한다 */
export function Bubbles({ messages }: { messages: ChatMessage[] }) {
  const [, redraw] = useState(0);
  const shown = messages.filter((m) => (m.at ?? 0) + BUBBLE_MS > Date.now()).slice(-3);
  const oldest = shown[0]?.at;
  useEffect(() => {
    if (oldest === undefined) return;
    const id = setTimeout(() => redraw((n) => n + 1), oldest + BUBBLE_MS + 50 - Date.now());
    return () => clearTimeout(id);
  }, [oldest]);
  return shown.length > 0 ? (
    <span className="says" aria-hidden="true">
      {shown.map((m) => <span key={`${m.at} ${m.content}`} className="say"><span>{m.content}</span></span>)}
    </span>
  ) : null;
}

/** 남은 시간이 이만큼이면 눈에 띄게 알린다 */
const SOON_MS = 10_000;

/** 남은 시간(ms). 시간 초과 판정은 서버가 하고 여기서는 보여주기만 한다 */
function useLeft(room: RoomState, ms: number) {
  const end = room.at + ms; // 컴퓨터마다 시계가 달라서 끝나는 시각 대신 남은 시간을 받는다
  const [left, setLeft] = useState(() => Math.max(0, end - Date.now()));
  useEffect(() => {
    const tick = () => setLeft(Math.max(0, end - Date.now()));
    tick();
    const id = setInterval(tick, 250);
    return () => clearInterval(id);
  }, [end]);
  return left;
}

/** 이번 차례의 남은 시간 */
export function Countdown({ room, ms }: { room: RoomState; ms: number }) {
  const left = useLeft(room, ms);
  const s = Math.ceil(left / 1000);
  return (
    <span role="timer" className={left <= SOON_MS ? 'timer urgent' : 'timer'}>
      {s >= 60 ? `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}` : `${s}초`}
    </span>
  );
}

/**
 * 큰 시계와 그 밑(좁으면 옆)의 차례. auto를 주면 내 차례가 10초 남았을 때 시간이 지나면 벌어질 일로 바뀐다. children은 그 밑에 붙는다.
 * 차례가 없거나 단계가 있는 게임은 label로 할 일을 보여주고, own으로 내가 할 일인지(하늘색) 알려준다
 */
export function Clock({ room, auto, label, own, children }: { room: RoomState; auto?: string; label?: string; own?: boolean; children?: React.ReactNode }) {
  const { playing, turn, me, turnMs } = room;
  const left = useLeft(room, turnMs ?? 0);
  const mine = playing && (own ?? (me >= 0 && turn === me)), soon = playing && turnMs !== null && left <= SOON_MS;
  return (
    <div className={`hud-clock${mine ? ' mine' : ''}${soon ? ' soon' : ''}`}>
      {(turnMs !== null || room.rules.turnSeconds > 0) && <b role="timer">{playing ? Math.ceil(left / 1000) : '-'}</b>}
      {(turn >= 0 || label) && <span role="status">{!playing ? '게임 끝' : soon && mine && auto ? `초 뒤 ${auto}` : label ?? (mine ? '내 차례' : `${room.players[turn] ?? ''} 차례`)}</span>}
      {children}
    </div>
  );
}

/** 게임 영역 위의 안내. 차례 시간이 10초 남으면 남은 초와 시간이 지나면 벌어질 일(auto)로 바뀐다. 안내 자리를 그대로 써서 판이 밀리지 않는다 */
export function TurnNote({ room, ms, auto, mine, className, children }: { room: RoomState; ms: number; auto: string; mine: boolean; className: string; children: React.ReactNode }) {
  const left = useLeft(room, ms);
  if (left > SOON_MS) return <p role="status" className={className}>{children}</p>;
  return (
    <p role="status" className={mine ? 'game-note hurry mine' : 'game-note hurry'}>
      {/* 초마다 읽어 주지 않게 숫자는 화면에만 */}
      <strong aria-hidden="true">{Math.ceil(left / 1000)}</strong>
      <span>{mine ? `시간이 지나면 ${auto}` : `${room.players[room.turn] ?? ''}님 차례`}</span>
    </p>
  );
}

/** 방장이 바뀌기까지 10초 남으면 게임 영역 맨 위에 겹쳐 뜬다. 결과를 보는 중에 떠도 판이 밀리지 않게 자리를 차지하지 않는다 */
export function HostNote({ room, ms }: { room: RoomState; ms: number }) {
  const left = useLeft(room, ms);
  if (left > SOON_MS) return null;
  return (
    <div className="host-note">
      <p role="status" className="game-note hurry">
        <strong aria-hidden="true">{Math.ceil(left / 1000)}초</strong>
        <span>곧 방장이 바뀌어요</span>
      </p>
    </div>
  );
}
