import { useEffect, useRef, useState } from 'react';
import type { RoomState } from '../hooks/useChat';

/** 게임판이 받는 것. children은 끝났을 때 판 위에 뜨는 결과 카드 */
export interface BoardProps {
  room: RoomState;
  /** 지금 둘 수 있는지. 차례가 있는 게임은 내 차례, 없는 게임은 앉아서 하는 중 */
  canMove: boolean;
  onMove: (cell: number) => void;
  children: React.ReactNode;
}

/** 자리마다 말과 포인터 색 */
export const SEAT_COLORS = ['#3b5bdb', '#e03131', '#2f9e44', '#f08c00', '#9c36b5', '#0c8599'];

/** 스페이스를 누르면 부른다. 입력칸·버튼에서 누른 건 무시한다 */
export function useSpaceKey(onSpace: () => void) {
  const ref = useRef(onSpace);
  ref.current = onSpace;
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
 * 다시 들어왔을 때 지난 라운드를 또 띄우지 않게 이미 본 수를 기억한다. 감싼 요소가 position: relative여야 한다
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

/** 남은 시간이 이만큼이면 눈에 띄게 알린다 */
const SOON_MS = 10_000;

/** 남은 시간(ms). 시간 초과 판정은 서버가 하고 여기서는 보여주기만 한다 */
function useLeft(room: RoomState, ms: number) {
  const [left, setLeft] = useState(ms);
  useEffect(() => {
    const end = Date.now() + ms; // 컴퓨터마다 시계가 달라서 끝나는 시각 대신 남은 시간을 받는다
    const tick = () => setLeft(Math.max(0, end - Date.now()));
    tick();
    const id = setInterval(tick, 250);
    return () => clearInterval(id);
  }, [room, ms]);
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
