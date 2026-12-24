import { useEffect, useRef, useState } from 'react';
import { useSpaceKey, type BoardProps } from './Board';

const W = 520, H = 640, LINE = 150, HOLD_Y = 74; // 서버 Planets.WIDTH·HEIGHT 안. 이 선 위로 넘친 채 버티면 끝
const CR = 200; // 그릇 바닥 양쪽 모서리의 둥근 반지름. 공이 가운데로 굴러 모인다
const BOWL = `M0 0V${H - CR}A${CR} ${CR} 0 0 0 ${CR} ${H}H${W - CR}A${CR} ${CR} 0 0 0 ${W} ${H - CR}V0Z`;
const R = [23, 31, 41, 53, 66, 80, 96, 114, 135, 158, 184]; // 보라가 통 폭의 60%쯤. 금방 차오르게
/** 작은 것부터 무지개 순서 */
const NAMES = ['빨강', '다홍', '주황', '노랑', '연두', '초록', '청록', '하늘', '파랑', '남색', '보라'];
const COLORS = ['#e8313f', '#f4622c', '#fb9a1c', '#ffd93b', '#a9d93c', '#3fae4d', '#1fb8a6', '#4fb3f5', '#2b63e0', '#33308f', '#a045d6'];
const DROP_KINDS = [0, 0, 0, 1, 1, 1, 2, 2, 3, 4]; // 떨어뜨릴 공은 작은 다섯 가지 중에서, 작을수록 자주
const G = 1900, SUBSTEPS = 4, BOUNCE = 0.15, COOLDOWN = 450, REPORT_MS = 400, OVER_SECONDS = 2;
/** k 공을 만들면 얻는 점수. 보라 둘이 합쳐지면 사라지며 100점 */
const points = (k: number) => (k > 10 ? 100 : (k * (k + 1)) / 2);
const pick = () => DROP_KINDS[Math.floor(Math.random() * DROP_KINDS.length)];

type Body = { k: number; x: number; y: number; vx: number; vy: number; a: number; age: number; dead?: boolean };

/** 한 틱. 중력, 벽, 서로 밀어내기. 같은 공끼리 닿으면 합친다. 얻은 점수를 돌려준다 */
function step(bodies: Body[], h: number) {
  let gain = 0;
  for (const b of bodies) {
    b.vy += G * h;
    b.x += b.vx * h;
    b.y += b.vy * h;
    b.vx *= 0.999;
    b.vy *= 0.999;
    b.a += (b.vx * h) / R[b.k];
    b.age += h;
  }
  const born: Body[] = [];
  for (let pass = 0; pass < 2; pass++) {
    for (let i = 0; i < bodies.length; i++) {
      const a = bodies[i];
      if (a.dead) continue;
      for (let j = i + 1; j < bodies.length; j++) {
        const b = bodies[j];
        if (b.dead) continue;
        const dx = b.x - a.x, dy = b.y - a.y, min = R[a.k] + R[b.k];
        const d2 = dx * dx + dy * dy;
        if (d2 >= min * min) continue;
        if (a.k === b.k) {
          a.dead = b.dead = true;
          gain += points(a.k + 1);
          if (a.k < R.length - 1) born.push({ k: a.k + 1, x: (a.x + b.x) / 2, y: (a.y + b.y) / 2, vx: (a.vx + b.vx) / 2, vy: Math.min(0, (a.vy + b.vy) / 2), a: 0, age: 0 });
          break;
        }
        const d = Math.sqrt(d2) || 0.01, nx = dx / d, ny = dy / d, over = min - d;
        const ma = R[a.k] ** 2, mb = R[b.k] ** 2, sum = ma + mb;
        a.x -= nx * over * (mb / sum); a.y -= ny * over * (mb / sum);
        b.x += nx * over * (ma / sum); b.y += ny * over * (ma / sum);
        const vn = (b.vx - a.vx) * nx + (b.vy - a.vy) * ny;
        if (vn < 0) {
          const imp = (-(1 + BOUNCE) * vn) / (1 / ma + 1 / mb);
          a.vx -= (imp / ma) * nx; a.vy -= (imp / ma) * ny;
          b.vx += (imp / mb) * nx; b.vy += (imp / mb) * ny;
        }
      }
    }
    for (const b of bodies) {
      const r = R[b.k];
      if (b.x < r) { b.x = r; b.vx = -b.vx * BOUNCE; }
      if (b.x > W - r) { b.x = W - r; b.vx = -b.vx * BOUNCE; }
      // 바닥: 모서리 원(가운데는 바로 아래 점) 안쪽으로 밀어 넣는다. 가운데 평평한 곳에서는 y <= H - r과 같다
      if (b.y > H - CR) {
        const cx = Math.min(W - CR, Math.max(CR, b.x)), cy = H - CR;
        const dx = b.x - cx, dy = b.y - cy, d = Math.hypot(dx, dy), lim = CR - r;
        if (d > lim && d > 0) {
          const nx = dx / d, ny = dy / d;
          b.x = cx + nx * lim; b.y = cy + ny * lim;
          const vn = b.vx * nx + b.vy * ny;
          if (vn > 0) { b.vx -= (1 + BOUNCE) * vn * nx; b.vy -= (1 + BOUNCE) * vn * ny; }
          b.vx *= 0.99;
        }
      }
    }
  }
  const alive = bodies.filter((b) => !b.dead);
  bodies.length = 0;
  bodies.push(...alive, ...born);
  return gain;
}

/**
 * 공 합치기: 각자 자기 통. 통 위를 움직여 자리를 고르고 누르거나 스페이스로 떨어뜨린다. 같은 공끼리 닿으면 다음 공으로 합쳐진다.
 * 물리는 여기서 돌리고, 통 모습과 점수를 REPORT_MS마다 서버로 보낸다(다른 사람 화면에 작게 보인다). 공이 선 위에 OVER_SECONDS 넘게 있으면 끝
 */
export default function PlanetsBoard({ room, canMove, onJar, children }: Omit<BoardProps, 'onMove'> & {
  onJar: (items: number[], score: number, over: boolean) => void;
}) {
  const { me, players: names } = room;
  const mine = room.jars[me];
  const sim = useRef({ bodies: [] as Body[], score: 0, over: false, danger: 0, held: pick(), next: pick(), readyAt: 0, x: W / 2, sentAt: 0, dirty: false });
  const [, setFrame] = useState(0);
  const active = canMove && !!mine && !mine.over;
  const onJarRef = useRef(onJar);
  onJarRef.current = onJar;

  // 판이 시작되면 서버에 있는 내 통으로 맞춘다(새 판이면 빈 통, 새로고침이면 하던 통)
  useEffect(() => {
    if (!room.playing || !mine) return;
    const s = sim.current;
    s.bodies = [];
    for (let i = 0; i < mine.items.length; i += 3) s.bodies.push({ k: mine.items[i], x: mine.items[i + 1], y: mine.items[i + 2], vx: 0, vy: 0, a: 0, age: 9 });
    Object.assign(s, { score: mine.score, over: mine.over, danger: 0, dirty: false });
    setFrame((f) => f + 1);
  }, [room.playing]); // eslint-disable-line react-hooks/exhaustive-deps

  const send = (over: boolean) => {
    const s = sim.current;
    onJarRef.current(s.bodies.flatMap((b) => [b.k, Math.round(Math.min(W, Math.max(0, b.x))), Math.round(b.y)]), s.score, over);
    s.sentAt = performance.now();
    s.dirty = false;
  };

  useEffect(() => {
    if (!active) return;
    let id = 0, last = performance.now();
    const loop = (now: number) => {
      const s = sim.current;
      const dt = Math.min(1 / 30, (now - last) / 1000);
      last = now;
      for (let i = 0; i < SUBSTEPS; i++) s.score += step(s.bodies, dt / SUBSTEPS);
      if (s.bodies.length) s.dirty = true;
      const high = s.bodies.some((b) => b.age > 1.2 && b.y - R[b.k] < LINE);
      s.danger = high ? s.danger + dt : 0;
      if (s.danger > OVER_SECONDS) {
        s.over = true;
        send(true);
        setFrame((f) => f + 1);
        return;
      }
      if (s.dirty && now - s.sentAt > REPORT_MS) send(false);
      setFrame((f) => f + 1);
      id = requestAnimationFrame(loop);
    };
    id = requestAnimationFrame(loop);
    return () => cancelAnimationFrame(id);
  }, [active]); // eslint-disable-line react-hooks/exhaustive-deps

  const drop = () => {
    const s = sim.current;
    if (!active || s.over || performance.now() < s.readyAt) return;
    const r = R[s.held];
    s.bodies.push({ k: s.held, x: Math.min(W - r, Math.max(r, s.x)), y: HOLD_Y, vx: 0, vy: 0, a: 0, age: 0 });
    s.held = s.next;
    s.next = pick();
    s.readyAt = performance.now() + COOLDOWN;
  };
  useSpaceKey(drop);
  const aim = (e: React.PointerEvent<SVGSVGElement>) => {
    const rect = e.currentTarget.getBoundingClientRect();
    sim.current.x = ((e.clientX - rect.left) / rect.width) * W;
  };

  const s = sim.current;
  const over = s.over || !!mine?.over;
  const ready = active && !over && performance.now() >= s.readyAt;
  const heldX = Math.min(W - R[s.held], Math.max(R[s.held], s.x));
  const others = room.jars.map((jar, i) => ({ jar, i })).filter(({ i }) => i !== me && names[i] !== null);
  return (
    <div className="planets-area">
      <div className="planets-main">
        {mine ? (
          <>
            <p className="planets-head" role="status">
              <strong>{s.score}점</strong>
              <span>{over ? '넘쳤어요! 여기까지' : active ? '클릭하거나 스페이스로 떨어뜨리세요' : ''}</span>
              {active && !over && (
                <span className="planets-next">다음 <svg viewBox="-24 -24 48 48" aria-label={NAMES[s.next]}><Ball k={s.next} scale={20 / R[s.next]} /></svg></span>
              )}
            </p>
            <svg className={`planets-jar${active ? ' live' : ''}${over ? ' over' : ''}`} viewBox={`0 0 ${W} ${H}`} onPointerMove={aim} onPointerDown={(e) => { aim(e); drop(); }}>
              <path d={BOWL} className="planets-bowl" />
              <path className={`planets-line${s.danger > 0 ? ' warn' : ''}`} d={`M0 ${LINE}H${W}`} />
              {active && !over && (
                <g opacity={ready ? 1 : 0.4}>
                  <path className="planets-guide" d={`M${heldX} ${HOLD_Y + R[s.held]}V${H}`} />
                  <g transform={`translate(${heldX} ${HOLD_Y})`}><Ball k={s.held} /></g>
                </g>
              )}
              {s.bodies.map((b, i) => (
                <g key={i} transform={`translate(${b.x} ${b.y})`}>
                  <Ball k={b.k} angle={b.a} scale={b.age < 0.15 ? 0.6 + (0.4 * b.age) / 0.15 : 1} />
                </g>
              ))}
            </svg>
            <ol className="planets-chain" aria-label="합쳐지는 순서">
              {NAMES.map((name, k) => (
                <li key={k} title={name}><svg viewBox="-24 -24 48 48" aria-hidden><Ball k={k} scale={(10 + k) / R[k]} /></svg></li>
              ))}
            </ol>
          </>
        ) : (
          <p className="planets-head"><span>관전 중이에요</span></p>
        )}
      </div>
      {others.length > 0 && (
        <ul className="planets-others" aria-label="다른 사람 통">
          {others.map(({ jar, i }) => (
            <li key={i} className={jar.over ? 'over' : undefined}>
              <svg viewBox={`0 0 ${W} ${H}`} aria-hidden>
                <path d={BOWL} className="planets-bowl" />
                <path className="planets-line" d={`M0 ${LINE}H${W}`} />
                {Array.from({ length: jar.items.length / 3 }, (_, n) => (
                  <g key={n} transform={`translate(${jar.items[3 * n + 1]} ${jar.items[3 * n + 2]})`}><Ball k={jar.items[3 * n]} /></g>
                ))}
              </svg>
              <span><b>{names[i]}</b> {jar.score}점{jar.over ? ' · 끝' : ''}</span>
            </li>
          ))}
        </ul>
      )}
      {children}
    </div>
  );
}

/** 반지름 r인 원을 PX 크기 도트로 찍은 path */
const PX = 5;
function disc(r: number) {
  let d = '';
  for (let y = -Math.ceil(r / PX); y < r / PX; y++) {
    const half = Math.round(Math.sqrt(Math.max(0, r * r - ((y + 0.5) * PX) ** 2)) / PX) * PX;
    if (half) d += `M${-half} ${y * PX}h${2 * half}v${PX}h${-2 * half}z`;
  }
  return d;
}
const EDGE = R.map(disc), FILL = R.map((r) => disc(r - PX));

/** 공 하나. (0,0)이 가운데. 얼굴만 angle만큼 굴러가고 빛은 그대로 */
function Ball({ k, angle = 0, scale = 1 }: { k: number; angle?: number; scale?: number }) {
  const e = R[k] * 0.16; // 눈 한 칸
  return (
    <g transform={scale === 1 ? undefined : `scale(${scale})`}>
      <path d={EDGE[k]} fill="#191f28" />
      <path d={FILL[k]} fill={COLORS[k]} />
      <rect x={-R[k] * 0.55} y={-R[k] * 0.62} width={e * 1.6} height={e * 1.6} fill="#fff" opacity={0.75} />
      <path transform={`rotate(${(angle * 180) / Math.PI})`} fill={k > 7 ? '#fff' : '#191f28'}
        d={`M${-2.5 * e} ${-e}h${e}v${1.5 * e}h${-e}zM${1.5 * e} ${-e}h${e}v${1.5 * e}h${-e}zM${-e} ${1.5 * e}h${2 * e}v${0.8 * e}h${-2 * e}z`} />
    </g>
  );
}
