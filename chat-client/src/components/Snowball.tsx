import { useEffect, useRef, useState } from 'react';
import type { SnowballTable } from '../hooks/useChat';
import type { BoardProps } from './Board';
import { outline, toPaths, type Grid } from './pixels';

// 서버 Snowball의 상수와 같아야 한다
const GROUND = 480, HAND_X = 42, HAND_Y = 112, HILL_X = 500, HILL_H = 170, X = [130, 870];
const MIN_PULL = 30, MAX_PULL = 240, HP = 100, MAX_WIND = 10;
/** 부위. y는 땅에서 중심까지의 높이 */
const PARTS = [{ name: '머리', y: 138, r: 25 }, { name: '몸통', y: 88, r: 28 }, { name: '밑동', y: 35, r: 37 }];
const FRAME_MS = 25; // 서버가 40fps로 기록한다
const HIT_MS = 900; // 떨어진 뒤 결과를 보여주는 시간
const COLOR = ['#1f5fd0', '#c92a52']; // 자리마다 글자와 체력 색
const AIM = '#a84300', LINE = '#33465c';
const FLAKES = Array.from({ length: 36 }, (_, i) => ({ x: (i * i * 113 + i * 277 + 40) % 990, y: (i * i * 71 + i * 163 + 20) % 440, size: i % 3 ? 4 : 6 }));

const PX = 6; // 도트 한 칸
/** 오른쪽을 보는 도트 눈사람. 발밑 가운데가 (0, 0). 둥근 몸은 판정에 쓰는 PARTS로 그려서 보이는 대로 맞는다 */
function drawSnowman(color: string, dark: string, dizzy: boolean) {
  const cols = 24, rows = 33; // 외곽선 한 칸씩 포함
  let grid: Grid = Array.from({ length: rows }, () => Array(cols).fill(null));
  const rowAt = (height: number) => rows - 1 - Math.floor(height / PX);
  const put = (from: number, to: number, height: number, fill: string) => { for (let c = from; c <= to; c++) grid[rowAt(height)][c] = fill; };
  for (const { y, r } of [...PARTS].reverse()) {
    grid.forEach((row, i) => row.forEach((_, c) => {
      const dx = (c - 11.5) * PX, h = (rows - 0.5 - i) * PX;
      if (Math.hypot(dx, h - y) <= r) row[c] = dx < -r * 0.35 || h < y - r * 0.6 ? '#b9d2e6' : '#ffffff';
    }));
  }
  put(7, 16, 117, color); put(7, 16, 111, color); put(7, 8, 111, dark); // 목도리
  for (const h of [105, 99, 93, 87, 81]) { put(8, 8, h, color); put(9, 9, h, dark); }
  put(7, 16, 153, '#ffffff'); // 모자
  [[7, 16], [7, 16], [8, 15], [9, 14]].forEach(([a, b], i) => { put(a, b, 159 + i * PX, color); put(a, a, 159 + i * PX, dark); });
  put(11, 12, 183, '#ffffff');
  if (dizzy) for (const c of [10, 14]) { put(c, c, 147, LINE); put(c + 2, c + 2, 147, LINE); put(c + 1, c + 1, 141, LINE); put(c, c, 135, LINE); put(c + 2, c + 2, 135, LINE); }
  else for (const c of [12, 15]) { put(c, c, 141, LINE); put(c, c, 135, LINE); }
  put(16, 18, 129, '#f08c00');
  put(12, 12, 99, LINE); put(12, 12, 81, LINE);
  grid = outline(grid, LINE);
  for (const [c, h] of [[17, 99], [18, 105], [4, 93], [3, 87], [2, 81]]) put(c, c, h, '#b5793d'); // 팔과 장갑은 외곽선 없이
  put(18, 19, 111, color); put(18, 19, 117, color);
  return toPaths(grid, (-cols / 2) * PX, -rows * PX, PX);
}
const SNOWMEN = [['#2b6fe0', '#1a4aa0'], ['#e0355f', '#a01f43']].map(([color, dark]) => [drawSnowman(color, dark, false), drawSnowman(color, dark, true)]);

/** 계단 모양 산. 눈이 쌓이는 높이(snow)보다 높은 칸에는 흰 줄 */
function ridge(height: (i: number) => number, fill: string, snow = 0) {
  const top = Array.from({ length: 50 }, (_, i) => Math.floor(height(i) / 12) * 12);
  return (
    <>
      <path d={`M0 560${top.map((y) => `V${y}h20`).join('')}V560z`} fill={fill} />
      <path d={top.map((y, i) => (y <= snow ? `M${i * 20} ${y}h20v12h-20z` : '')).join('')} fill="#fff" />
    </>
  );
}

/** 움직이지 않는 배경과 눈벽. 눈벽 폭은 서버 판정(HILL_W 25 + 눈덩이 12)과 거의 같다 */
const SCENE = (
  <>
    <rect width={1000} height={560} fill="#bfe3f5" />
    <path d="M800 60h48v12h12v12h12v48h-12v12h-12v12h-48v-12h-12v-12h-12v-48h12v-12h12z" fill="#ffd84d" />
    <path d="M800 72h24v12h-24zM788 84h12v24h-12z" fill="#fff3b8" />
    {ridge((i) => 390 - 120 * Math.abs(Math.sin(i * 0.135 + 1.75)) - 24 * Math.sin(i * 0.41), '#9cc8e2', 288)}
    {ridge((i) => 444 - 46 * Math.abs(Math.sin(i * 0.19 + 1.2)), '#c4e0ee')}
    {[30, 250, 320, 680, 750, 960].map((x) => (
      <g key={x} transform={`translate(${x} 0)`}>
        <path d="M-6 468h12v12h-12zM-30 444h60v24h-60zM-22 420h44v24h-44zM-14 396h28v24h-28zM-6 380h12v16h-12z" fill="#2f8f7a" />
        <path d="M-6 380h12v8h-12zM-14 396h20v6h-20zM-22 420h28v6h-28zM-30 444h36v6h-36z" fill="#fff" />
      </g>
    ))}
    <rect y={GROUND} width={1000} height={80} fill="#fff" />
    <path d="M0 504h140v8h-140zM220 520h200v8h-200zM520 500h160v8h-160zM740 524h220v8h-220zM60 540h120v8h-120zM600 544h90v8h-90z" fill="#c3d9ea" />
    <g transform={`translate(${HILL_X} ${GROUND})`}>
      <path d={`M-42 0V${18 - HILL_H}h12v-12h12v-12h36v12h12v12h12V0z`} fill={LINE} />
      <path d={`M-36 0V${24 - HILL_H}h12v-12h12v-12h24v12h12v12h12V0z`} fill="#fff" />
      <path d="M-36-146h12V0h-12zM-24-120h36v6h-36zM-24-78h60v6h-60zM-24-36h60v6h-60zM0-114h6v36h-6zM18-72h6v36h-6zM-6-30h6v30h-6z" fill="#c3d9ea" />
    </g>
  </>
);

function Snowman({ seat, hurt, out, active }: { seat: number; hurt: boolean; out: boolean; active: boolean }) {
  const dir = seat === 0 ? 1 : -1; // 서로 마주 본다
  return (
    <g transform={`translate(${X[seat]} ${GROUND})`}>
      {active && <path d="M-18-228h36v8h-36zM-12-220h24v8h-24zM-6-212h12v8h-12z" fill="#f08c00" />}
      <g className={hurt ? 'hurt' : undefined}>
        <g transform={`${out ? `translate(${dir * 75} -36) rotate(${-dir * 90}) ` : ''}scale(${dir} 1)`}>{SNOWMEN[seat][hurt || out ? 1 : 0]}</g>
      </g>
    </g>
  );
}

/** 도트 눈덩이 */
const BALL = ({ x, y }: { x: number; y: number }) => (
  <g transform={`translate(${x} ${y})`}>
    <path d="M-6-15h12v3h6v6h3v12h-3v6h-6v3h-12v-3h-6v-6h-3v-12h3v-6h6z" fill={LINE} />
    <path d="M-6-12h12v6h6v12h-6v6h-12v-6h-6v-12h6z" fill="#fff" />
  </g>
);

/** 눈싸움: 내 차례에 판 아무 데나 누르고 뒤로 당겼다 놓으면 서버가 궤적을 계산해 보내고, 여기서는 재생만 한다 */
export default function SnowballBoard({ room, table, canMove, onShoot, children }: Omit<BoardProps, 'onMove'> & {
  table: SnowballTable; onShoot: (stone: number, dx: number, dy: number) => void;
}) {
  const names = room.players;
  const svgRef = useRef<SVGSVGElement>(null);
  const [drag, setDrag] = useState<{ x: number; y: number; dx: number; dy: number } | null>(null);
  const [anim, setAnim] = useState<{ id: number; start: number } | null>(null);
  const [now, setNow] = useState(0);
  const { shot } = table;
  const shotId = shot?.id ?? 0;
  const [seen, setSeen] = useState(shotId); // 들어오기 전에 던진 것은 재생하지 않는다

  useEffect(() => {
    if (shotId === 0 || shotId === seen) { setSeen(shotId); return; }
    const start = performance.now();
    setNow(start);
    setAnim({ id: shotId, start });
    const total = (shot!.frames.length / 2 - 1) * FRAME_MS + HIT_MS;
    let id = 0;
    const loop = () => {
      const t = performance.now();
      setNow(t);
      if (t - start < total) id = requestAnimationFrame(loop);
      else { setAnim(null); setSeen(shotId); }
    };
    id = requestAnimationFrame(loop);
    return () => cancelAnimationFrame(id);
  }, [shotId]); // eslint-disable-line react-hooks/exhaustive-deps

  // 새 수가 막 도착해 재생을 시작하기 전 한 화면에도 결과가 먼저 보이지 않게 shotId로 판단한다
  const busy = shotId !== 0 && shotId !== seen;
  const last = shot ? shot.frames.length / 2 - 1 : 0;
  const f = anim?.id === shotId ? Math.max(0, (now - anim.start) / FRAME_MS) : 0;
  const landed = f >= last;
  const at = (i: number) => ({ x: shot!.frames[2 * i], y: shot!.frames[2 * i + 1] });
  let ball: { x: number; y: number } | null = null;
  if (busy && shot) {
    const i = Math.min(Math.floor(f), last), a = at(i), b = at(Math.min(i + 1, last)), t = Math.min(f, last) - i;
    ball = { x: a.x + (b.x - a.x) * t, y: a.y + (b.y - a.y) * t };
  }
  const trail = busy && shot ? shot.frames.slice(0, 2 * (Math.min(Math.floor(f), last) + 1)).join(' ') : '';
  const hitSeat = busy && landed && shot && shot.damage > 0 ? 1 - shot.seat : -1;
  // 날아가는 동안은 던질 때의 바람과 맞기 전 체력을 보여준다
  const wind = busy && shot ? shot.wind : table.wind;
  const hp = [0, 1].map((seat) => table.hp[seat] + (busy && !landed && shot && shot.seat !== seat ? shot.damage : 0));

  const ready = canMove && !busy;
  useEffect(() => { if (!ready) setDrag(null); }, [ready]);
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => { if (e.key === 'Escape') setDrag(null); };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, []);

  const point = (e: React.PointerEvent) => new DOMPoint(e.clientX, e.clientY).matrixTransform(svgRef.current!.getScreenCTM()!.inverse());
  const onDown = (e: React.PointerEvent) => {
    if (!ready || e.button !== 0) return;
    svgRef.current!.setPointerCapture(e.pointerId);
    const p = point(e);
    setDrag({ x: p.x, y: p.y, dx: 0, dy: 0 });
  };
  const onMove = (e: React.PointerEvent) => {
    if (!drag) return;
    const p = point(e);
    setDrag({ ...drag, dx: p.x - drag.x, dy: p.y - drag.y });
  };
  const onUp = () => {
    if (drag && ready && Math.hypot(drag.dx, drag.dy) >= MIN_PULL) onShoot(0, drag.dx, drag.dy);
    setDrag(null);
  };

  const pull = drag ? Math.hypot(drag.dx, drag.dy) : 0;
  const reach = pull > 0 ? Math.min(pull, MAX_PULL) / pull : 0; // 점선은 당긴 만큼 그대로 늘고, 세기가 최대가 되는 곳에서 같이 멈춘다
  const aiming = drag && pull >= MIN_PULL;
  const hand = { x: room.me === 1 ? X[1] - HAND_X : X[0] + HAND_X, y: GROUND - HAND_Y };
  const tip = { x: hand.x - (drag?.dx ?? 0) * reach, y: hand.y - (drag?.dy ?? 0) * reach };
  const hint = busy ? (!landed ? '' : shot!.damage > 0 ? `${PARTS[shot!.part].name} 명중! -${shot!.damage}` : '빗나갔어요')
    : drag ? (aiming ? '놓으면 던져요' : '여기서 놓으면 취소돼요')
    : ready ? '아무 데나 누르고 뒤로 당겼다 놓으세요'
    : room.playing ? `${names[room.turn] ?? ''}님 차례` : '';
  const windText = wind === 0 ? '바람 없음' : `바람 ${wind > 0 ? '오른쪽' : '왼쪽'} ${Math.abs(wind)}`;

  return (
    <div className="snowball">
      <div className="snowball-head">
        {[0, 1].map((seat) => (
          <div key={seat} className="snowball-hp" style={{ '--seat': COLOR[seat] } as React.CSSProperties}>
            <span className="who"><i>{seat + 1}P</i><span>{names[seat] ?? room.seatNames[seat]}{seat === room.me && ' (나)'}</span><b>{hp[seat]}</b></span>
            <div className="cells" role="meter" aria-valuemin={0} aria-valuemax={HP} aria-valuenow={hp[seat]} aria-label={`${names[seat] ?? room.seatNames[seat]} 체력`}>
              {Array.from({ length: HP / 5 }, (_, i) => <i key={i} className={i * 5 < hp[seat] ? 'on' : undefined} />)}
            </div>
          </div>
        ))}
      </div>
      <svg ref={svgRef} className={`snowball-board${ready ? ' ready' : ''}`} viewBox="0 0 1000 560" role="img" aria-label={`눈싸움 판. ${windText}`}
        onPointerDown={onDown} onPointerMove={onMove} onPointerUp={onUp} onPointerCancel={() => setDrag(null)}>
        {SCENE}
        <g className="flakes" fill="#fff" style={{ '--drift': `${wind * 12}px` } as React.CSSProperties}>
          {FLAKES.map((s, i) => <rect key={i} x={s.x} y={s.y} width={s.size} height={s.size} style={{ animationDelay: `${-(i % 12) * 0.35}s` }} />)}
        </g>
        {[0, 1].map((seat) => (
          <Snowman key={seat} seat={seat} hurt={hitSeat === seat} out={!busy && hp[seat] === 0} active={!busy && room.playing && room.turn === seat} />
        ))}
        {aiming && (
          <g fill={AIM} pointerEvents="none">
            {/* 던질 방향과 세기(길이)만 보여준다. 어디에 떨어질지는 바람을 보고 짐작한다 */}
            {Array.from({ length: Math.floor((pull * reach) / 16) }, (_, i) => {
              const t = ((i + 1) * 16) / (pull * reach);
              return <rect key={i} x={hand.x + (tip.x - hand.x) * t - 4} y={hand.y + (tip.y - hand.y) * t - 4} width={8} height={8} />;
            })}
            <rect x={tip.x - 8} y={tip.y - 8} width={16} height={16} />
            {BALL(hand)}
          </g>
        )}
        {trail && <polyline points={trail} fill="none" stroke="#5b7c9b" strokeWidth={6} strokeDasharray="6 12" />}
        {ball && !landed && BALL(ball)}
        {ball && landed && (
          <g className="splat" style={{ transformOrigin: `${ball.x}px ${ball.y}px` }} fill="#fff" stroke={LINE} strokeWidth={3}>
            {[0, 1, 2, 3, 4, 5, 6].map((k) => <rect key={k} x={ball.x + Math.cos(Math.PI * (1 + k / 6)) * 42 - 6} y={ball.y + Math.sin(Math.PI * (1 + k / 6)) * 42 - 6} width={12} height={12} />)}
          </g>
        )}
        {hitSeat >= 0 && <text className="snowball-damage" x={X[hitSeat]} y={GROUND - 206} textAnchor="middle">-{shot!.damage}</text>}
      </svg>
      <div className="snowball-foot">
        <strong role="status">{hint}</strong>
        <div className="snowball-wind">
          <span>{windText}</span>
          <div className="cells" aria-hidden="true">
            {Array.from({ length: 2 * MAX_WIND + 1 }, (_, i) => i - MAX_WIND).map((n) => (
              <i key={n} className={n === 0 ? 'zero' : n * wind > 0 && Math.abs(n) <= Math.abs(wind) ? 'on' : undefined} />
            ))}
          </div>
        </div>
      </div>
      {!busy && children /* 결과 카드는 마지막 눈덩이를 다 본 뒤에 */}
    </div>
  );
}
