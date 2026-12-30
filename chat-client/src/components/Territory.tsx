import { useEffect, useRef } from 'react';
import { ArrowPad, useArrowKeys } from './Arrows';
import { Countdown, type BoardProps } from './Board';

const W = 30; // 서버 Territory.W, H
const H = 20;
const VW = W + 1;
const TICK = 150; // 서버 Territory.TICK_MS
const LATE = 4; // 서버 Territory.LATE: 방향에 더하면 방금 지난 모퉁이에서 꺾는다

const xy = (v: number) => [v % VW, Math.floor(v / VW)];
const near = (a: number, b: number) => { const [ax, ay] = xy(a), [bx, by] = xy(b); return Math.abs(ax - bx) + Math.abs(ay - by) === 1; };

/** 화면의 말. 위치와, 마지막으로 떠난 꼭짓점부터 서버의 말이 있는 꼭짓점까지 */
type Seen = { x: number; y: number; path: number[] };

/** 서버의 말까지 남은 칸 */
const ahead = ({ x, y, path }: Seen) => {
  if (path.length < 2) return 0;
  const [nx, ny] = xy(path[1]);
  return Math.abs(nx - x) + Math.abs(ny - y) + path.length - 2;
};

/**
 * 땅따먹기: 칸은 땅 주인 색, 그 위 SVG에 꼭짓점 좌표로 긋는 중인 선과 사람을 그린다. 서버가 틱마다 보낸다.
 * 말은 받은 꼭짓점들을 차례로 지나가며 이어 움직이고, 선은 말이 지나간 데까지만 그린다 (늦게 오면 그만큼 빨리 따라간다).
 * 방향키·WASD, 판 위 스와이프, 터치 기기의 방향 버튼으로 방향만 보낸다. 움직임과 판정은 모두 서버 Territory가 한다
 */
export default function TerritoryBoard({ room, canMove, onMove, children }: BoardProps) {
  const swipe = useRef<{ x: number; y: number } | null>(null);
  const svg = useRef<SVGSVGElement>(null);
  const seen = useRef<Seen[]>([]); // 자리마다
  const lines = useRef(room.lines);
  lines.current = room.lines;
  // 보이는 말에서 가까운 모퉁이에서 꺾는다. 서버의 말까지 반 칸 넘게 남았으면 서버는 그 모퉁이를 이미 지났다
  const steer = (dir: number) => {
    const s = seen.current[room.me];
    if (canMove) onMove(s && ahead(s) > 0.5 ? dir + LATE : dir);
  };
  useArrowKeys(steer, canMove);
  useEffect(() => {
    room.moves.forEach((v, p) => {
      if (v < 0) return;
      const [x, y] = xy(v), s = seen.current[p], n = s ? s.path.length : 0;
      if (n > 0 && v === s.path[n - 1]) return;
      if (n > 0 && near(v, s.path[n - 1])) s.path.push(v);
      else if (n > 1 && near(v, s.path[n - 2])) { // 한 걸음을 물러 그 모퉁이에서 꺾었다. 지나온 만큼을 새 방향으로 옮긴다
        s.path[n - 1] = v;
        if (n > 2) return;
        const [fx, fy] = xy(s.path[0]), gone = Math.abs(s.x - fx) + Math.abs(s.y - fy);
        s.x = fx + (x - fx) * gone;
        s.y = fy + (y - fy) * gone;
      } else seen.current[p] = { x, y, path: [v] }; // 처음이거나 다시 나왔으면 바로 그 자리로
    });
  }, [room.moves]);
  useEffect(() => {
    let id = 0, last = performance.now();
    const frame = (now: number) => {
      const dt = Math.min(now - last, 100);
      last = now;
      seen.current.forEach((s, p) => {
        // 틱이 조금 늦게 와도 멈칫하지 않게 남은 길이 짧으면 살짝 느리게, 밀렸으면 그만큼 빨리 간다
        const left = ahead(s);
        let go = (dt / TICK) * (left > 2 ? left : 0.8 + 0.3 * left);
        while (go > 0 && s.path.length > 1) {
          const [x, y] = xy(s.path[1]), rest = Math.abs(x - s.x) + Math.abs(y - s.y);
          if (rest > go) {
            s.x += Math.sign(x - s.x) * Math.min(go, Math.abs(x - s.x));
            s.y += Math.sign(y - s.y) * Math.min(go, Math.abs(y - s.y));
            break;
          }
          s.x = x; s.y = y; go -= rest;
          if (s.path.length === 2) break; // 다 왔다. 떠난 꼭짓점은 무를 때 쓰니 남겨 둔다
          s.path.shift();
        }
        const head = svg.current?.querySelector(`[data-head='${p}']`);
        head?.setAttribute('cx', `${s.x}`);
        head?.setAttribute('cy', `${s.y}`);
        const line = lines.current[p] ?? [], passed = line.slice(0, Math.max(0, line.length - s.path.length + 1));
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
