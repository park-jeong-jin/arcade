import { useEffect, useRef } from 'react';
import { ArrowPad, useArrowKeys } from './Arrows';
import { Countdown, type BoardProps } from './Board';

const W = 30; // 서버 Territory.W, H
const H = 20;
const VW = W + 1;
const TICK = 150; // 서버 Territory.TICK_MS

/**
 * 땅따먹기: 칸은 땅 주인 색, 그 위 SVG에 꼭짓점 좌표로 긋는 중인 선과 사람을 그린다. 서버가 틱마다 보낸다.
 * 말은 받은 꼭짓점들을 차례로 지나가며 이어 움직이고, 선은 말이 지나간 데까지만 그린다 (늦게 오면 그만큼 빨리 따라간다).
 * 방향키·WASD, 판 위 스와이프, 터치 기기의 방향 버튼으로 방향만 보낸다. 움직임과 판정은 모두 서버 Territory가 한다
 */
export default function TerritoryBoard({ room, canMove, onMove, children }: BoardProps) {
  const steer = (dir: number) => canMove && onMove(dir);
  useArrowKeys(steer, canMove);
  const swipe = useRef<{ x: number; y: number } | null>(null);
  const xy = (v: number) => [v % VW, Math.floor(v / VW)];
  const svg = useRef<SVGSVGElement>(null);
  const seen = useRef<{ x: number; y: number; todo: number[] }[]>([]); // 자리마다 화면의 위치와 아직 안 지나간 꼭짓점들
  const lines = useRef(room.lines);
  lines.current = room.lines;
  useEffect(() => {
    room.moves.forEach((v, p) => {
      if (v < 0) return;
      const [x, y] = xy(v), s = seen.current[p];
      const [lx, ly] = s?.todo.length ? xy(s.todo[s.todo.length - 1]) : [s?.x, s?.y];
      // 처음이거나 다시 나왔으면(한 칸보다 멀면) 바로 그 자리로
      if (!s || Math.abs(lx! - x) + Math.abs(ly! - y) > 1.01) seen.current[p] = { x, y, todo: [] };
      else if (lx !== x || ly !== y) s.todo.push(v);
    });
  }, [room.moves]); // eslint-disable-line react-hooks/exhaustive-deps
  useEffect(() => {
    let id = 0, last = performance.now();
    const frame = (now: number) => {
      const dt = Math.min(now - last, 100);
      last = now;
      seen.current.forEach((s, p) => {
        let go = (dt / TICK) * Math.max(1, s.todo.length);
        while (go > 0 && s.todo.length) {
          const [x, y] = xy(s.todo[0]), left = Math.abs(x - s.x) + Math.abs(y - s.y);
          if (left <= go) { s.x = x; s.y = y; s.todo.shift(); go -= left; continue; }
          s.x += Math.sign(x - s.x) * Math.min(go, Math.abs(x - s.x));
          s.y += Math.sign(y - s.y) * Math.min(go, Math.abs(y - s.y));
          go = 0;
        }
        const head = svg.current?.querySelector(`[data-head='${p}']`);
        head?.setAttribute('cx', `${s.x}`);
        head?.setAttribute('cy', `${s.y}`);
        const line = lines.current[p] ?? [], passed = line.slice(0, Math.max(0, line.length - s.todo.length));
        svg.current?.querySelector(`[data-line='${p}']`)?.setAttribute('points', passed.length ? [...passed.map((v) => xy(v).join()), `${s.x},${s.y}`].join(' ') : '');
      });
      id = requestAnimationFrame(frame);
    };
    id = requestAnimationFrame(frame);
    return () => cancelAnimationFrame(id);
  }, []);
  return (
    <div className="land-area">
      {room.playing && room.turnMs !== null && <Countdown room={room} ms={room.turnMs} />}
      <div className="land-board" aria-label="땅"
        onPointerDown={(e) => { swipe.current = { x: e.clientX, y: e.clientY }; }}
        onPointerMove={(e) => {
          const s = swipe.current;
          if (!s) return;
          const dx = e.clientX - s.x, dy = e.clientY - s.y;
          if (Math.max(Math.abs(dx), Math.abs(dy)) < 24) return;
          steer(Math.abs(dx) > Math.abs(dy) ? (dx > 0 ? 1 : 3) : dy > 0 ? 2 : 0);
          swipe.current = { x: e.clientX, y: e.clientY }; // 계속 끌면 다시 꺾을 수 있다
        }}
        onPointerUp={() => { swipe.current = null; }}
        onPointerCancel={() => { swipe.current = null; }}>
        <div className="land-grid">
          {room.board.map((v, c) => <span key={`${c}-${v}`} className={v ? `own m${v - 1}` : undefined} />)}
        </div>
        <svg ref={svg} viewBox={`0 0 ${W} ${H}`} preserveAspectRatio="none" aria-hidden="true">
          <rect className="land-edge" width={W} height={H} />
          {/* 선과 말의 위치는 위의 frame이 넣는다 */}
          {room.moves.map((_, p) => <polyline key={p} data-line={p} className={`land-line m${p}`} />)}
          {room.moves.map((v, p) => v >= 0 && (
            <circle key={p} data-head={p} className={`land-head m${p}${p === room.me ? ' me' : ''}`} r={p === room.me ? 0.55 : 0.45} />
          ))}
        </svg>
      </div>
      {canMove && <ArrowPad onPress={steer} />}
      {children}
    </div>
  );
}
