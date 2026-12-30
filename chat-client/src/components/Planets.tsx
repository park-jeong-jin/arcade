import { useEffect, useRef, useState } from 'react';
import { Clock, TOUCH, useSpaceKey, type BoardProps } from './Board';

// 위가 뚫린 그릇 하나와 그 위의 공중. 서버 Planets.WIDTH·HEIGHT 안이어야 한다
const W = 540, CX = W / 2, HOLD_TOP = 46; // 집게에 매달린 공의 맨 위
const RIM = 300, DEPTH = 240; // 그릇 입구의 높이와 깊이. 얕을수록 빨리 넘친다. 신중히 떨어뜨려도 40~50초면 차는 깊이
const HW = 190, WALL = 20; // 그릇 안쪽 폭의 절반(가장 큰 공도 들어가야 한다)과 벽 두께. 바닥은 반지름 HW인 반원
const BOTTOM = RIM + DEPTH, GROUND = BOTTOM + 35, H = GROUND + 5;
const R = [23, 31, 41, 53, 66, 80, 96, 114, 135, 158, 184];
/** 작은 것부터 무지개 순서 */
const NAMES = ['빨강', '다홍', '주황', '노랑', '연두', '초록', '청록', '하늘', '파랑', '남색', '보라'];
const COLORS = ['#e8313f', '#f4622c', '#fb9a1c', '#ffd93b', '#a9d93c', '#3fae4d', '#1fb8a6', '#4fb3f5', '#2b63e0', '#33308f', '#a045d6'];
const DROP_KINDS = [0, 0, 0, 1, 1, 1, 2, 2, 3, 4]; // 떨어뜨릴 공은 작은 다섯 가지 중에서, 작을수록 자주
const G = 1900, SUBSTEPS = 4, BOUNCE = 0.15, COOLDOWN = 450, REPORT_MS = 400, FALL_SECONDS = 0.7; // 밖으로 떨어지는 것을 보여주고 끝낸다
/** k 공을 만들면 얻는 점수. 보라 둘이 합쳐지면 사라지며 100점 */
const points = (k: number) => (k > 10 ? 100 : (k * (k + 1)) / 2);
const pick = () => DROP_KINDS[Math.floor(Math.random() * DROP_KINDS.length)];

/** 공이 그릇 안으로만 떨어지게 한 가로 위치 */
const inside = (x: number, k: number) => Math.min(CX + HW - R[k], Math.max(CX - HW + R[k], x));

type Body = { k: number; x: number; y: number; vx: number; vy: number; a: number; age: number; dead?: boolean; /** 그릇 밖으로 넘쳤다 */ out?: boolean };

/** 공이 (cx, cy)에서 lim보다 가까우면(sign 1) 밀어내고, 멀면(-1) 끌어들인다. 부딪힌 만큼 튕긴다 */
function keep(b: Body, cx: number, cy: number, lim: number, sign: 1 | -1) {
  const dx = b.x - cx, dy = b.y - cy, d = Math.hypot(dx, dy);
  if (d === 0 || (d - lim) * sign >= 0) return;
  const nx = dx / d, ny = dy / d, vn = b.vx * nx + b.vy * ny;
  b.x = cx + nx * lim; b.y = cy + ny * lim;
  if (vn * sign < 0) { b.vx -= (1 + BOUNCE) * vn * nx; b.vy -= (1 + BOUNCE) * vn * ny; }
}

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
      if (!b.out && b.y > RIM && Math.abs(b.x - CX) > HW + WALL / 2) { b.out = true; b.vx *= 0.3; } // 그릇 바로 옆에 떨어지게
      if (b.out) {
        if (b.y > GROUND - r) { b.y = GROUND - r; b.vy = -Math.abs(b.vy) * 0.3; b.vx *= 0.8; }
        continue;
      }
      // 입구의 둥근 테두리. 가운데가 이것을 넘어가면 밖으로 떨어진다
      for (const side of [-1, 1]) keep(b, CX + side * (HW + WALL / 2), RIM, r + WALL / 2, 1);
      if (b.y > RIM) {
        if (b.x < CX - HW + r) { b.x = CX - HW + r; b.vx = Math.abs(b.vx) * BOUNCE; }
        if (b.x > CX + HW - r) { b.x = CX + HW - r; b.vx = -Math.abs(b.vx) * BOUNCE; }
        if (b.y > BOTTOM - HW) keep(b, CX, BOTTOM - HW, HW - r, -1);
      }
    }
  }
  const alive = bodies.filter((b) => !b.dead);
  bodies.length = 0;
  bodies.push(...alive, ...born);
  return gain;
}

/**
 * 공 합치기: 각자 자기 그릇. 공중의 집게를 움직여 자리를 고르고 누르거나 스페이스로 떨어뜨린다. 같은 공끼리 닿으면 다음 공으로 합쳐진다.
 * 물리는 여기서 돌리고, 그릇 모습과 점수를 REPORT_MS마다 서버로 보낸다(다른 사람 화면에 작게 보인다). 공이 하나라도 그릇 밖으로 떨어지면 끝
 */
export default function PlanetsBoard({ room, canMove, onJar, children }: Omit<BoardProps, 'onMove'> & {
  onJar: (items: number[], score: number, over: boolean) => void;
}) {
  const { me, players: names } = room;
  const mine = room.jars[me];
  const sim = useRef({ bodies: [] as Body[], score: 0, over: false, fall: 0, held: pick(), next: pick(), readyAt: 0, x: CX, sentAt: 0, dirty: false });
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
    Object.assign(s, { score: mine.score, over: mine.over, fall: 0, dirty: false });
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
      if (s.bodies.some((b) => b.out)) s.fall += dt;
      if (s.fall > FALL_SECONDS) {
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
    if (!active || s.over || s.fall > 0 || performance.now() < s.readyAt) return;
    s.bodies.push({ k: s.held, x: inside(s.x, s.held), y: HOLD_TOP + R[s.held], vx: 0, vy: 0, a: 0, age: 0 });
    s.held = s.next;
    s.next = pick();
    s.readyAt = performance.now() + COOLDOWN;
  };
  useSpaceKey(drop, active);
  const aim = (e: React.PointerEvent<SVGSVGElement>) => {
    const rect = e.currentTarget.getBoundingClientRect();
    sim.current.x = ((e.clientX - rect.left) / rect.width) * W;
  };

  const s = sim.current;
  const over = s.over || s.fall > 0 || !!mine?.over;
  const heldX = inside(s.x, s.held);
  const grown = Math.min(1, 1 - (s.readyAt - performance.now()) / COOLDOWN); // 떨어뜨린 뒤 집게가 다시 공을 쥐기까지 0~1
  const high = s.bodies.some((b) => !b.out && b.age > 1.2 && b.y < RIM); // 입구 위로 쌓였다
  const others = room.jars.map((jar, i) => ({ jar, i })).filter(({ i }) => i !== me && names[i] !== null);
  return (
    <div className="planets-area">
      <div className="planets-main">
        <div className="clock-bar"><Clock room={room} label={!mine ? '관전 중이에요' : over ? '넘쳤어요! 여기까지' : TOUCH ? '눌러서 떨어뜨리세요' : '클릭하거나 스페이스로 떨어뜨리세요'} own={active && !over} /></div>
        {mine && (
          <>
            <p className="planets-head" role="status">
              <strong>{room.playing ? s.score : mine.score}점</strong>{/* 끝나면 순위에 쓰인 서버 점수. 마지막 0.4초는 못 보냈을 수 있다 */}
              {active && !over && (
                <span className="planets-next">다음 <svg viewBox="-24 -24 48 48" aria-label={NAMES[s.next]}><Ball k={s.next} scale={20 / R[s.next]} /></svg></span>
              )}
            </p>
            <svg className={`planets-jar${active ? ' live' : ''}${over ? ' over' : ''}`} viewBox={`0 0 ${W} ${H}`} onPointerMove={aim} onPointerDown={(e) => { aim(e); drop(); }}>
              <Bowl warn={high && !over} />
              {active && !over && <path className="planets-guide" d={`M${heldX} ${HOLD_TOP + 2 * R[s.held]}V${BOTTOM - HW + Math.sqrt(HW ** 2 - (heldX - CX) ** 2)}`} />}
              <Claw x={heldX} r={R[s.held]} open={!active || over || grown < 0.4} />
              {active && !over && grown > 0.4 && (
                <g transform={`translate(${heldX} ${HOLD_TOP + R[s.held]})`}><Ball k={s.held} scale={(grown - 0.4) / 0.6} /></g>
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
        )}
      </div>
      {others.length > 0 && (
        <ul className="planets-others" aria-label="다른 사람 그릇">
          {others.map(({ jar, i }) => (
            <li key={i} className={jar.over ? 'over' : undefined}>
              <svg viewBox={`0 0 ${W} ${H}`} aria-hidden>
                <Bowl />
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

/** 안쪽에서 grow만큼 바깥으로 키운 그릇 모양. 입구부터 바닥까지 도트로 찍는다 */
function cup(grow: number) {
  let d = '';
  const r = HW + grow, cy = BOTTOM - HW;
  for (let y = RIM; y < BOTTOM + grow; y += PX) {
    const half = Math.round(Math.sqrt(Math.max(0, r * r - Math.max(0, y + PX / 2 - cy) ** 2)) / PX) * PX;
    d += `M${CX - half} ${y}h${2 * half}v${PX}h${-2 * half}z`;
  }
  return d;
}
const CUP = [cup(WALL), cup(WALL - PX), cup(PX), cup(0)];

/** 위가 뚫린 그릇. warn이면 입구 테두리가 붉게 깜빡인다 */
function Bowl({ warn = false }: { warn?: boolean }) {
  return (
    <g>
      <path d={`M0 ${GROUND}h${W}v${PX}h${-W}z`} className="planets-ink" />
      <path d={`M${CX - 75} ${BOTTOM + WALL - PX}h150v20h-150z`} className="planets-ink" />
      <path d={`M${CX - 70} ${BOTTOM + WALL}h140v10h-140z`} className="planets-wall" />
      <path d={CUP[0]} className="planets-ink" />
      <path d={CUP[1]} className="planets-wall" />
      <path d={CUP[2]} className="planets-ink" />
      <path d={CUP[3]} className="planets-inside" />
      {[CX - HW - WALL - PX, CX + HW].map((x) => (
        <g key={x}>
          <path d={`M${x} ${RIM - 10}h${WALL + PX}v25h${-WALL - PX}z`} className="planets-ink" />
          <path d={`M${x + PX} ${RIM - 5}h${WALL - PX}v15h${PX - WALL}z`} className={`planets-rim${warn ? ' warn' : ''}`} />
        </g>
      ))}
    </g>
  );
}

/** 공중의 집게. 공의 맨 위가 HOLD_TOP에 매달리고, open이면 양팔을 벌려 놓는다 */
function Claw({ x, r, open }: { x: number; r: number; open: boolean }) {
  const a = r + 4 + (open ? 14 : 0), foot = HOLD_TOP + r * 1.5; // 팔까지의 거리, 손끝 높이
  return (
    <g>
      <path d={`M0 0h${W}v${PX}h${-W}z`} className="planets-ink" />
      <g transform={`translate(${x} 0)`}>
        <path d="M-25 0h50v20h-50z M-5 20h10v10h-10z" className="planets-ink" />
        <path d="M-20 5h40v10h-40z" className="planets-wall" />
        {[-1, 1].map((side) => (
          <g key={side} transform={`scale(${side} 1)`}>
            <path d={`M0 30h${a + 10}V${foot + 10}H${a - 10}v-10h10V40H0z`} className="planets-ink" />
          </g>
        ))}
      </g>
    </g>
  );
}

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
