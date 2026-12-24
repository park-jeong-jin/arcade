import { useEffect, useRef, useState } from 'react';
import { Countdown, type BoardProps } from './Board';
import { cursorColor, Cursors, useSharedPointer, type PointerProps } from './Pointer';

const W = 17; // 서버 SumTen.W, H
const H = 10;
const CELLS = W * H;
const PAD = 6; // .sum-grid의 padding

type Box = { x1: number; x2: number; y1: number; y2: number };
/** 두 모서리 칸으로 사각형 */
function boxOf(from: number, to: number): Box {
  const [ax, ay, bx, by] = [from % W, Math.floor(from / W), to % W, Math.floor(to / W)];
  return { x1: Math.min(ax, bx), x2: Math.max(ax, bx), y1: Math.min(ay, by), y2: Math.max(ay, by) };
}
/** 사각형을 판 격자 위 자리로. 절대 위치 요소라 격자 칸 흐름은 건드리지 않는다 */
const boxArea = (b: Box) => ({ gridColumn: `${b.x1 + 1} / ${b.x2 + 2}`, gridRow: `${b.y1 + 1} / ${b.y2 + 2}` });

/**
 * 합 10: 숫자판을 드래그해 사각형을 고르고, 남은 숫자 합이 10이면 서버에 보낸다(from * 170 + to).
 * 판정은 서버가 지금 판으로 다시 한다. 칸은 판 안의 좌표로 계산해서, 판 밖으로 끌어도 가장자리 칸으로 잡힌다
 */
export default function SumBoard({ room, canMove, onMove, children, ...pointer }: BoardProps & PointerProps) {
  const [drag, setDrag] = useState<{ from: number; to: number } | null>(null);
  // 다른 사람 포인터와 드래그 중인 사각형(stone=시작 칸, dx=끝 칸)
  const { share, fresh } = useSharedPointer(pointer);
  const { board, players: names } = room;
  // 끝난 뒤 지울 수 있던 사각형들. 수와 같은 꼴(from * 170 + to)로 온다
  const missed = room.playing ? [] : room.legal.map((m) => boxOf(Math.floor(m / CELLS), m % CELLS));
  const box = drag && boxOf(drag.from, drag.to);
  const picked = (c: number) => !!box && c % W >= box.x1 && c % W <= box.x2 && Math.floor(c / W) >= box.y1 && Math.floor(c / W) <= box.y2;
  const total = box ? board.reduce((t, v, c) => (picked(c) ? t + v : t), 0) : 0;
  useEffect(() => { if (!canMove) setDrag(null); }, [canMove]);
  // 누가 지웠든 사라진 칸은 통 튀어 판 맨 아랫줄까지 떨어진다. 직전 판과 비교해 0이 된 칸을 잠깐(1초) 따로 그린다
  const [pops, setPops] = useState<{ id: number; cells: number[][] }[]>([]);
  const before = useRef<number[] | null>(null);
  useEffect(() => {
    const prev = before.current;
    before.current = board;
    if (!prev) return;
    const cells = board.flatMap((v, c) => (prev[c] && !v ? [[c, prev[c]]] : []));
    if (!cells.length) return;
    const id = performance.now();
    setPops((p) => [...p, { id, cells }]);
    setTimeout(() => setPops((p) => p.filter((x) => x.id !== id)), 1000);
  }, [board]);
  const cellAt = (e: React.PointerEvent<HTMLDivElement>) => {
    const r = e.currentTarget.getBoundingClientRect(); // 판의 안쪽 여백(PAD)을 빼고 칸을 센다
    const x = Math.min(W - 1, Math.max(0, Math.floor(((e.clientX - r.left - PAD) / (r.width - 2 * PAD)) * W)));
    const y = Math.min(H - 1, Math.max(0, Math.floor(((e.clientY - r.top - PAD) / (r.height - 2 * PAD)) * H)));
    return y * W + x;
  };
  return (
    <div className="sum-area">
      <div className="sum-bar">
        <span className={total === 10 ? 'pick ten' : 'pick'} aria-live="polite">{box ? `합 ${total}` : '드래그해서 합 10 만들기'}</span>
        {room.playing && room.turnMs !== null && <Countdown room={room} ms={room.turnMs} />}
      </div>
      <div className={total === 10 ? 'sum-grid ten' : 'sum-grid'} role="group"
        aria-label="숫자판. 방향키로 옮기고 Shift+방향키로 넓힌 뒤 Enter로 지워요"
        tabIndex={canMove ? 0 : -1}
        onKeyDown={(e) => {
          if (!canMove) return;
          const step = ({ ArrowUp: [0, -1], ArrowDown: [0, 1], ArrowLeft: [-1, 0], ArrowRight: [1, 0] } as Record<string, number[]>)[e.key];
          if (step) {
            e.preventDefault();
            const at = drag?.to ?? 0;
            const x = Math.min(W - 1, Math.max(0, at % W + step[0]));
            const y = Math.min(H - 1, Math.max(0, Math.floor(at / W) + step[1]));
            const to = y * W + x;
            setDrag(e.shiftKey && drag ? { ...drag, to } : { from: to, to });
          } else if (e.key === 'Enter' || e.key === ' ') {
            e.preventDefault();
            if (drag && total === 10) { onMove(drag.from * CELLS + drag.to); setDrag({ from: drag.to, to: drag.to }); }
          } else if (e.key === 'Escape') setDrag(null);
        }}
        onPointerDown={(e) => {
          if (!canMove || e.button !== 0) return;
          e.currentTarget.setPointerCapture(e.pointerId);
          const c = cellAt(e);
          setDrag({ from: c, to: c });
          share(e, { from: c, to: c }, true, true);
        }}
        onPointerMove={(e) => {
          if (!drag || !e.buttons) { share(e, null); return; } // 키보드로 고른 사각형이 있어도 그냥 지나가는 마우스는 무시
          const c = cellAt(e);
          if (c !== drag.to) setDrag({ ...drag, to: c });
          share(e, { from: drag.from, to: c });
        }}
        onPointerUp={(e) => {
          if (drag && total === 10) onMove(drag.from * CELLS + drag.to); // 10이 아니면 보내지 않는다
          setDrag(null);
          share(e, null, true, true);
        }}
        onPointerLeave={(e) => { if (!drag) share(e, null, false, true); }}
        onPointerCancel={() => setDrag(null)}>
        {board.map((v, c) => <span key={c} data-n={v}>{v || ''}</span>)}
        {pops.flatMap((p) => p.cells.map(([c, v]) => (
          <b key={`${p.id}-${c}`} className="sum-pop" aria-hidden="true" style={{
            ...boxArea(boxOf(c, c)), '--down': H - 1 - Math.floor(c / W), '--ms': `${900 - 40 * Math.floor(c / W)}ms`, // 높은 데서 떨어질수록 오래
            '--dx': `${c % W === 0 ? 60 : c % W === W - 1 ? -60 : (c * 37) % 201 - 100}%`, '--r': `${(c * 53) % 241 - 120}deg`,
          } as React.CSSProperties}>{v}</b>
        )))}
        {missed.map((b, i) => <i key={i} className="sum-box missed" style={boxArea(b)} />)}
        {fresh.map((p) => p.stone >= 0 && (
          <i key={`box-${p.name}`} className="sum-box other" style={{ ...boxArea(boxOf(p.stone, p.dx)), '--who': cursorColor(names, p.name) } as React.CSSProperties} />
        ))}
        {box && <i className={total === 10 ? 'sum-box ten' : 'sum-box'} style={boxArea(box)} />}
        <Cursors fresh={fresh} names={names} />
      </div>
      {children}
    </div>
  );
}
