import { useEffect, useRef, useState } from 'react';
import type { RemotePointer } from '../hooks/useChat';
import { SEAT_COLORS } from './Board';

/** 다른 사람 포인터 색. 관전자는 회색 */
export const cursorColor = (names: (string | null)[], name: string, colors = SEAT_COLORS) => colors[names.indexOf(name)] ?? '#868e96';

type MyPointer = Omit<RemotePointer, 'name'>;
export interface PointerProps {
  /** 내 포인터를 다른 사람에게 보낸다 */
  onPointer: (p: MyPointer) => void;
  /** 다른 사람의 포인터를 받을 함수를 등록한다 */
  onRemotePointer: (handler: ((p: RemotePointer) => void) | null) => void;
}

/** 판 위 포인터 나누기. send로 내 포인터를 보내고(초당 25번까지), fresh가 4초 안에 소식이 온 다른 사람들 */
export function usePointers({ onPointer, onRemotePointer }: PointerProps) {
  const [others, setOthers] = useState<Record<string, RemotePointer & { at: number }>>({});
  const [, setTick] = useState(0);
  useEffect(() => {
    onRemotePointer((p) => setOthers((o) => ({ ...o, [p.name]: { ...p, at: Date.now() } })));
    const id = setInterval(() => setTick((t) => t + 1), 2000);
    return () => { onRemotePointer(null); clearInterval(id); };
  }, [onRemotePointer]);
  const sentAt = useRef(0);
  const send = (p: MyPointer, force = false) => {
    const t = performance.now();
    if (!force && t - sentAt.current < 40) return;
    sentAt.current = t;
    onPointer(p);
  };
  const fresh = Object.values(others).filter((p) => p.on && Date.now() - p.at < 4000);
  return { send, fresh };
}

/**
 * 합 10과 반응속도의 포인터. 위치는 판 안에서의 비율(0~1)로 보내 창 크기가 달라도 같은 곳을 가리킨다.
 * sel은 합 10에서 드래그 중인 사각형의 두 모서리 칸(stone, dx에 실어 보낸다)
 */
export function useSharedPointer(props: PointerProps) {
  const { send, fresh } = usePointers(props);
  const share = (e: React.PointerEvent<HTMLElement>, sel: { from: number; to: number } | null = null, on = true, force = false) => {
    const r = e.currentTarget.getBoundingClientRect();
    send({ x: (e.clientX - r.left) / r.width, y: (e.clientY - r.top) / r.height, stone: sel ? sel.from : -1, dx: sel ? sel.to : 0, dy: 0, on }, force);
  };
  return { share, fresh };
}

/** 다른 사람 포인터들. 이름은 판을 가려서 색(순위표의 자리 색)으로만 구분한다. 감싼 요소가 position: relative여야 한다 */
export function Cursors({ fresh, names }: { fresh: RemotePointer[]; names: (string | null)[] }) {
  return <>{fresh.map((p) => (
    <span key={p.name} className="sum-cursor" aria-hidden="true"
      style={{ left: `${p.x * 100}%`, top: `${p.y * 100}%`, '--who': cursorColor(names, p.name) } as React.CSSProperties}>
      <svg viewBox="0 0 24 34"><path d="M1 1v26l7-7 5 11 5-2-5-11h10z" /></svg>
    </span>
  ))}</>;
}
