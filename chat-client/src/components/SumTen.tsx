import { useEffect, useRef, useState } from 'react';
import { Clock, PHONE, useMedia, type BoardProps } from './Board';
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
/** 사각형을 판 격자 위 자리로. 절대 위치 요소라 격자 칸 흐름은 건드리지 않는다. tall이면 가로세로가 바뀌어 있다 */
const boxArea = (b: Box, tall: boolean) => {
  const x = `${b.x1 + 1} / ${b.x2 + 2}`, y = `${b.y1 + 1} / ${b.y2 + 2}`;
  return tall ? { gridColumn: y, gridRow: x } : { gridColumn: x, gridRow: y };
};

/**
 * 합 10: 숫자판을 드래그해 사각형을 고르고, 남은 숫자 합이 목표(규칙 sumTarget, 10~12)면 서버에 보낸다(from * 170 + to).
 * 휴대폰에서는 칸이 커지게 판을 세워(tall) 10칸 x 17줄로 보여준다. 칸 번호는 그대로고 화면의 가로세로만 바뀐다.
 * 판정은 서버가 지금 판으로 다시 한다. 칸은 판 안의 좌표로 계산해서, 판 밖으로 끌어도 가장자리 칸으로 잡힌다
 */
export default function SumBoard({ room, canMove, onMove, children, ...pointer }: BoardProps & PointerProps) {
  const [drag, setDrag] = useState<{ from: number; to: number } | null>(null);
  // 다른 사람 포인터와 드래그 중인 사각형(stone=시작 칸, dx=끝 칸)
  const tall = useMedia(PHONE);
  const turned = <T extends { x: number; y: number }>(p: T): T => (tall ? { ...p, x: p.y, y: p.x } : p); // 포인터는 눕힌 판의 비율로 주고받는다
  const { share, fresh: raw } = useSharedPointer({ ...pointer, onPointer: (p) => pointer.onPointer(turned(p)) });
  const fresh = raw.map(turned);
  const { board, players: names } = room;
  // 끝난 뒤 지울 수 있던 사각형들. 수와 같은 꼴(from * 170 + to)로 온다
  const missed = room.playing ? [] : room.legal.map((m) => boxOf(Math.floor(m / CELLS), m % CELLS));
  const box = drag && boxOf(drag.from, drag.to);
  const picked = (c: number) => !!box && c % W >= box.x1 && c % W <= box.x2 && Math.floor(c / W) >= box.y1 && Math.floor(c / W) <= box.y2;
  const total = box ? board.reduce((t, v, c) => (picked(c) ? t + v : t), 0) : 0;
  const target = room.rules.sumTarget, hit = total === target;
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
    const across = (e.clientX - r.left - PAD) / (r.width - 2 * PAD), down = (e.clientY - r.top - PAD) / (r.height - 2 * PAD);
    const x = Math.min(W - 1, Math.max(0, Math.floor((tall ? down : across) * W)));
    const y = Math.min(H - 1, Math.max(0, Math.floor((tall ? across : down) * H)));
    return y * W + x;
  };
  return (
    <div className="sum-area">
      <div className="clock-bar"><Clock room={room} label={box ? `합 ${total}` : `드래그해서 합 ${target} 만들기`} own={hit} /></div>
      <div className={`sum-grid${hit ? ' ten' : ''}${tall ? ' tall' : ''}`} role="group"
        aria-label="숫자판. 방향키로 옮기고 Shift+방향키로 넓힌 뒤 Enter로 지워요"
        tabIndex={canMove ? 0 : -1}
        onKeyDown={(e) => {
          if (!canMove) return;
          const step = ({ ArrowUp: [0, -1], ArrowDown: [0, 1], ArrowLeft: [-1, 0], ArrowRight: [1, 0] } as Record<string, number[]>)[e.key];
          if (step) {
            if (tall) step.reverse();
            e.preventDefault();
            const at = drag?.to ?? 0;
            const x = Math.min(W - 1, Math.max(0, at % W + step[0]));
            const y = Math.min(H - 1, Math.max(0, Math.floor(at / W) + step[1]));
            const to = y * W + x;
            setDrag(e.shiftKey && drag ? { ...drag, to } : { from: to, to });
          } else if (e.key === 'Enter' || e.key === ' ') {
            e.preventDefault();
            if (drag && hit) { onMove(drag.from * CELLS + drag.to); setDrag({ from: drag.to, to: drag.to }); }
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
          if (drag && hit) onMove(drag.from * CELLS + drag.to); // 합이 안 맞으면 보내지 않는다
          setDrag(null);
          share(e, null, true, true);
        }}
        onPointerLeave={(e) => { if (!drag) share(e, null, false, true); }}
        onPointerCancel={() => setDrag(null)}>
        {board.map((v, c) => <span key={c} data-n={v}>{v || ''}</span>)}
        {pops.flatMap((p) => p.cells.map(([c, v]) => {
          const [cols, rows] = tall ? [H, W] : [W, H], [col, row] = tall ? [Math.floor(c / W), c % W] : [c % W, Math.floor(c / W)];
          return (
            <b key={`${p.id}-${c}`} className="sum-pop" aria-hidden="true" style={{
              ...boxArea(boxOf(c, c), tall), '--down': rows - 1 - row, '--ms': `${900 - 400 * (row / rows)}ms`, // 높은 데서 떨어질수록 오래
              '--dx': `${col === 0 ? 60 : col === cols - 1 ? -60 : (c * 37) % 201 - 100}%`, '--r': `${(c * 53) % 241 - 120}deg`,
            } as React.CSSProperties}>{v}</b>
          );
        }))}
        {missed.map((b, i) => <i key={i} className="sum-box missed" style={boxArea(b, tall)} />)}
        {fresh.map((p) => p.stone >= 0 && (
          <i key={`box-${p.name}`} className="sum-box other" style={{ ...boxArea(boxOf(p.stone, p.dx), tall), '--who': cursorColor(names, p.name) } as React.CSSProperties} />
        ))}
        {box && <i className={`sum-box${hit ? ' ten' : ''}${(tall ? box.x1 : box.y1) === 0 ? ' low' : ''}`} style={boxArea(box, tall)}>{hit && <b>합 {target}!</b>}</i>}
        <Cursors fresh={fresh} names={names} />
      </div>
      {children}
    </div>
  );
}
