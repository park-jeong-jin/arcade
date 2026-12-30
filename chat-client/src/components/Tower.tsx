import { useEffect, useRef, useState } from 'react';
import { Clock, TOUCH, useSpaceKey, type BoardProps } from './Board';

const W = 1000, H = 1400, FH = 80, GROUND = H - 120; // 서버 Tower.WIDTH. 층 높이와 땅 높이는 화면용
const SWING = 220; // 블록이 판 밖으로 이만큼까지 나갔다 돌아온다
const C = 20, X0 = -400, COLS = 90; // 부서진 조각 한 변, 조각이 쌓이는 칸의 왼쪽 끝과 칸 수(판 밖 땅까지)
const GRAVITY = 2600;
const INK = '#191f28';
const COLORS = ['#e0355f', '#f08c00', '#ffd84d', '#7bbf4a', '#2f8f7a', '#22a0c8', '#2b6fe0', '#7c5ce0'];
/** 층마다 색이 다르다. 0층(받침)은 회색 */
const color = (i: number) => (i === 0 ? '#8b95a1' : COLORS[(i - 1) % COLORS.length]);

/** n층(1부터)에서 블록이 움직이는 속도(단위/초). 높이 올라갈수록 빨라진다 */
const speed = (n: number) => Math.min(1800, 520 + 55 * n);

/** 시작한 지 t초 뒤 블록의 왼쪽 끝. 홀수 층은 왼쪽에서, 짝수 층은 오른쪽에서 출발해 양 끝을 오간다 */
function swingLeft(n: number, width: number, t: number) {
  const span = W + 2 * SWING - width;
  const p = (t * speed(n)) % (2 * span);
  const d = p < span ? p : 2 * span - p;
  return -SWING + (n % 2 ? d : span - d);
}

type Piece = { x: number; w: number; n: number }; // n층 자리에 있던 x~x+w 조각
type Chunk = { x: number; y: number; vx: number; vy: number; color: string }; // x는 가운데, y는 아래쪽

/** n층에서 잘려 나간 조각. 아래층(prev)과 새 층(cur)만 보면 어느 쪽이 잘렸는지 안다 */
function cutOf(floors: number[], n: number): Piece | null {
  const [px, pw, cx, cw] = floors.slice(2 * n - 2, 2 * n + 2);
  if (cw === pw) return null;
  return cx > px ? { x: px + pw, w: pw - cw, n } : { x: cx + cw - pw, w: pw - cw, n };
}

const colX = (b: number) => X0 + b * C + C / 2;
const colOf = (x: number) => Math.min(COLS - 1, Math.max(0, Math.floor((x - X0) / C)));

/** 칸마다 탑 꼭대기 높이(땅에서). 위층은 늘 아래층 안에 있어서 아래부터 덮는 층을 센다 */
function towerTop(floors: number[]) {
  return Array.from({ length: COLS }, (_, b) => {
    const x = colX(b);
    let i = 0;
    while (i < floors.length / 2 && x >= floors[2 * i] && x < floors[2 * i] + floors[2 * i + 1]) i++;
    return i * FH;
  });
}

const emptyPile = (): string[][] => Array.from({ length: COLS }, () => []);

/**
 * 잘린 조각을 네모 블록으로 쪼개 떨어뜨리고, 떨어진 블록은 칸마다 쌓는다. 옆 칸이 두 개 넘게 낮으면 그쪽으로 굴러 떨어진다.
 * 처음 그릴 때(관전·새로고침)나 움직임 줄이기 설정이면 애니메이션 없이 바로 쌓는다
 */
function useDebris(floors: number[], miss: Piece | null) {
  const sim = useRef({ pile: emptyPile(), top: [] as number[], chunks: [] as Chunk[], len: 0 });
  const [, setFrame] = useState(0);
  const [running, setRunning] = useState(false);

  const surf = (b: number) => (b < 0 || b >= COLS ? Infinity : sim.current.top[b] + sim.current.pile[b].length * C);
  const step = (dt: number) => {
    const s = sim.current;
    s.chunks = s.chunks.filter((c) => {
      const from = colOf(c.x), to = colOf(c.x + c.vx * dt);
      if (to !== from && c.y > GROUND - surf(to)) c.vx = 0; // 옆이 막혔다(탑이나 더미)
      c.x += c.vx * dt;
      c.vy += GRAVITY * dt;
      c.y += c.vy * dt;
      const b = colOf(c.x), h = surf(b);
      if (c.y < GROUND - h) return true;
      const next = surf(b - 1) < surf(b + 1) ? b - 1 : b + 1;
      if (h - surf(next) >= 2 * C) { // 굴러 떨어진다
        Object.assign(c, { x: colX(next), y: GROUND - h, vx: 0, vy: 0 });
        return true;
      }
      s.pile[b].push(c.color);
      return false;
    });
  };
  const spawn = (p: Piece) => {
    const [x, w] = floors.slice(2 * Math.min(p.n, floors.length / 2 - 1));
    const dir = p.x + p.w / 2 > x + w / 2 ? 1 : -1; // 잘린 쪽. 탑에서 먼 쪽으로 튄다
    const across = Math.max(1, Math.round(p.w / C));
    for (let i = 0; i < across; i++) {
      let b = colOf(p.x + ((i + 0.5) * p.w) / across);
      while (sim.current.top[b] > p.n * FH) b += dir; // 얇은 조각이 탑과 같은 칸이면 바깥 칸으로
      for (let k = 0; k < FH / C; k++) {
        sim.current.chunks.push({ x: colX(b), y: GROUND - p.n * FH - k * C, vx: dir * (20 + Math.random() * 160), vy: -Math.random() * 260, color: color(p.n) });
      }
    }
  };
  const start = (instant: boolean) => {
    if (instant || matchMedia('(prefers-reduced-motion: reduce)').matches) {
      for (let k = 0; k < 900 && sim.current.chunks.length; k++) step(1 / 60);
      setFrame((f) => f + 1);
    } else if (sim.current.chunks.length) setRunning(true);
  };

  const n = floors.length / 2;
  useEffect(() => {
    const s = sim.current;
    const first = s.len === 0;
    if (n < s.len) Object.assign(s, { pile: emptyPile(), chunks: [], len: 0 }); // 새 판
    s.top = towerTop(floors);
    for (let i = Math.max(1, s.len); i < n; i++) {
      const p = cutOf(floors, i);
      if (p) spawn(p);
    }
    s.len = n;
    start(first);
  }, [n]); // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => {
    if (miss) { spawn(miss); start(false); }
  }, [miss]); // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => {
    if (!running) return;
    let id = 0, last = performance.now();
    const loop = (now: number) => {
      step(Math.min(0.033, (now - last) / 1000));
      last = now;
      setFrame((f) => f + 1);
      if (sim.current.chunks.length) id = requestAnimationFrame(loop);
      else setRunning(false);
    };
    id = requestAnimationFrame(loop);
    return () => cancelAnimationFrame(id);
  }, [running]); // eslint-disable-line react-hooks/exhaustive-deps

  const { pile, chunks } = sim.current;
  return [
    ...pile.flatMap((col, b) => col.map((c, k) => ({ x: colX(b), y: GROUND - (sim.current.top[b] ?? 0) - k * C, color: c }))),
    ...chunks,
  ];
}

/** 블록 한 층. 검은 테두리에 윗면만 밝다 */
function Block({ x, y, w, i }: { x: number; y: number; w: number; i: number }) {
  const inner = Math.max(0, w - 12);
  return (
    <g transform={`translate(${x} ${y})`}>
      <rect width={w} height={FH} fill={INK} />
      <rect x={6} y={6} width={inner} height={FH - 12} fill={color(i)} />
      <rect x={6} y={6} width={inner} height={10} fill="#fff" opacity={0.6} />
    </g>
  );
}

/** 하늘과 땅, 떨어진 조각, 쌓은 층들. cam만큼 아래로 내려 꼭대기가 화면 위쪽에 오게 한다 */
function Stack({ floors, cam, miss, children }: { floors: number[]; cam: { z: number; css: string }; miss?: Piece | null; children?: React.ReactNode }) {
  const debris = useDebris(floors, miss ?? null);
  const n = floors.length / 2;
  return (
    <g style={{ transform: cam.css }} className="tower-cam">
      <rect x={-W} y={GROUND} width={3 * W} height={H * 2} fill="#a5d592" />
      <rect x={-W} y={GROUND} width={3 * W} height={8} fill={INK} />
      {Array.from({ length: Math.floor(floors.length / 20) + 1 }, (_, k) => {
        const y = GROUND - ((k + 1) * 10 + 1) * FH;
        return (
          <g key={k} className="tower-mark">
            <path d={`M${-W} ${y}H${2 * W}`} />
            <text x={(16 - (W * (1 - cam.z)) / 2) / cam.z} y={y - 12 / cam.z} style={{ fontSize: 30 / cam.z }}>{(k + 1) * 10}층</text>
          </g>
        );
      })}
      {debris.map((c, i) => (
        <g key={i} transform={`translate(${Math.round(c.x - C / 2)} ${Math.round(c.y - C)})`}>
          <rect width={C} height={C} fill={INK} /><rect x={3} y={3} width={C - 6} height={C - 6} fill={c.color} />
        </g>
      ))}
      {Array.from({ length: n }, (_, i) => <Block key={i} x={floors[2 * i]} y={GROUND - (i + 1) * FH} w={floors[2 * i + 1]} i={i} />)}
      {children}
    </g>
  );
}

/**
 * 탑이 높아지면 줌아웃해서 땅부터 꼭대기까지 한 화면에 담는다. MIN_ZOOM보다 작아지지는 않고, 그 뒤로는 꼭대기를 따라 올라간다.
 * 꼭대기(움직이는 블록 위)는 화면 위에서 TOP_GAP 아래에 온다
 */
const MIN_ZOOM = 0.4, TOP_GAP = GROUND * 0.3;
function camFor(count: number) {
  const span = (count + 2) * FH; // 땅부터 움직이는 블록 위까지
  const z = Math.max(MIN_ZOOM, Math.min(1, (GROUND - TOP_GAP) / span));
  const y = Math.max(GROUND * (1 - z), TOP_GAP - z * (GROUND - span));
  return { z, css: `translate(${(W * (1 - z)) / 2}px, ${y}px) scale(${z})` };
}

/**
 * 탑 쌓기: 각자 자기 탑. 내 탑에서는 블록이 좌우로 움직이고, 누르거나 스페이스를 치면 그 자리(왼쪽 끝)를 보낸다.
 * 자르고 쌓는 판정은 서버 Tower가 한다. 잘린 부분은 네모 조각으로 부서져 아래에 쌓인다. 다른 사람 탑은 옆에 작게 보인다
 */
export default function TowerBoard({ room, canMove, onMove, children }: BoardProps) {
  const { me, players: names } = room;
  const mine = room.towers[me];
  const count = mine ? mine.floors.length / 2 : 0; // 바닥 포함 층 수. 다음 블록은 count층
  const top = mine ? { x: mine.floors[mine.floors.length - 2], w: mine.floors[mine.floors.length - 1] } : { x: 300, w: 400 };
  const active = canMove && !!mine && !mine.fell;
  const [t0, setT0] = useState(0);
  const [now, setNow] = useState(0);
  const [sent, setSent] = useState<{ x: number; n: number } | null>(null); // 보내고 답을 기다리는 블록
  const [held, setHeld] = useState<number | null>(null); // 손가락을 댄 순간의 블록 자리. 쓸어서 화면을 넘기는 것이면 버린다
  const [miss, setMiss] = useState<Piece | null>(null);
  const [perfect, setPerfect] = useState(0);

  // 답이 오면 딱 맞았는지·빗나갔는지 보고 다음 블록을 처음부터 움직인다. 잘린 조각은 Stack이 층 변화로 알아서 부순다
  useEffect(() => {
    if (sent && mine) {
      const prevW = mine.floors[2 * sent.n - 1];
      if (mine.fell && count === sent.n) setMiss({ x: sent.x, w: prevW, n: sent.n });
      else if (count > sent.n && top.w === prevW) setPerfect((p) => p + 1);
      setSent(null);
    }
    if (mine && !mine.fell) setMiss(null);
    setT0(performance.now());
  }, [count, mine?.fell, room.playing]); // eslint-disable-line react-hooks/exhaustive-deps

  // 보낸 수가 연결이 끊기며 사라졌으면 답이 오지 않는다. 다시 움직이게 푼다
  useEffect(() => {
    if (canMove) return;
    setSent(null);
    setHeld(null);
  }, [canMove]);

  useEffect(() => {
    if (!active || sent) return;
    let id = 0;
    const loop = () => { setNow(performance.now()); id = requestAnimationFrame(loop); };
    id = requestAnimationFrame(loop);
    return () => cancelAnimationFrame(id);
  }, [active, sent]);

  const left = Math.round(swingLeft(count, top.w, Math.max(0, now - t0) / 1000));
  const drop = (x: number) => {
    setHeld(null);
    if (!active || sent) return;
    setSent({ x, n: count });
    onMove(x);
  };
  useSpaceKey(() => drop(left), active);

  const most = Math.max(10, ...room.towers.map((tw) => tw.floors.length / 2 - 1)); // 휴대폰의 높이 막대가 가득 차는 층
  const others = room.towers.map((tw, i) => ({ tw, i })).filter(({ i }) => i !== me && names[i] !== null);
  return (
    <div className="tower-area">
      {/* 내 탑 영역 어디를 눌러도 떨어뜨린다(제목줄·여백 포함). 마우스는 왼쪽 버튼만.
          손가락은 뗄 때 떨어뜨린다(자리는 댄 순간). 쓸어 넘기면 브라우저가 pointercancel을 보낸다 */}
      <div className={`tower-main${active ? ' live' : ''}`}
        onPointerDown={(e) => { if (e.button !== 0) return; if (e.pointerType === 'touch') setHeld(left); else drop(left); }}
        onPointerUp={() => { if (held !== null) drop(held); }} onPointerCancel={() => setHeld(null)}>
        <div className="clock-bar"><Clock room={room} label={!mine ? '관전 중이에요' : mine.fell ? '빗나갔어요! 여기까지' : TOUCH ? '눌러서 멈추세요' : '클릭 또는 스페이스!'} own={active} /></div>
        {mine && (
          <div className="tower-frame">
            <strong className="tower-count">{count - 1}층</strong>
            <svg preserveAspectRatio="xMidYMax meet" className={`tower-view${active ? ' live' : ''}${mine.fell ? ' fell' : ''}`} viewBox={`0 0 ${W} ${H}`}>
              <rect width={W} height={H} fill="#d6e4fb" />
              <Stack floors={mine.floors} cam={camFor(count)} miss={miss}>
                {active && <Block x={sent?.x ?? held ?? left} y={GROUND - (count + 1) * FH} w={top.w} i={count} />}
              </Stack>
              {perfect > 0 && <text key={perfect} className="tower-perfect" x={W / 2} y={300}>딱!</text>}
            </svg>
          </div>
        )}
      </div>
      {others.length > 0 && (
        <ul className="tower-others" aria-label="다른 사람 탑">
          {others.map(({ tw, i }) => (
            <li key={i} className={tw.fell ? 'fell' : undefined}>
              <svg viewBox={`0 0 ${W} ${H}`} aria-hidden>
                <rect width={W} height={H} fill="#d6e4fb" />
                <Stack floors={tw.floors} cam={camFor(tw.floors.length / 2)} />
              </svg>
              {/* 휴대폰에서는 그림 대신 높이만 */}
              <div className="tower-rail" aria-hidden="true"><i className={`m${i}`} style={{ '--n': tw.floors.length / 2 - 1, '--most': most } as React.CSSProperties} /></div>
              <span><b>{names[i]}</b> {tw.floors.length / 2 - 1}층{tw.fell ? ' · 끝' : ''}</span>
            </li>
          ))}
        </ul>
      )}
      {children}
    </div>
  );
}
