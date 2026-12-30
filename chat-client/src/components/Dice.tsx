import { useEffect, useRef, useState } from 'react';

/** 던지기 한 번. id가 바뀌면 빼두지 않은 주사위를 새로 던진다. values는 주사위마다 나온 눈(1~6), ms는 멈출 때까지 걸리는 시간 */
export interface DiceRoll { id: number; values: number[]; ms: number }

interface Props {
  count: number;
  /** 누르고 있거나 결과를 기다리는 중: 빼두지 않은 주사위가 손(포인터)으로 모여 손바닥 안에서 튕기며 섞인다 */
  shaking: boolean;
  /** 있으면 area 위로 던져 거기 머물고, null이 되면 손으로 돌아온다 */
  roll: DiceRoll | null;
  /** 주사위가 떨어질 판 */
  area: React.RefObject<Element>;
  /** 빼둔 주사위. tray 안에 왼쪽부터 작은 눈 순서로 놓이고 던져지지 않는다 */
  kept?: boolean[];
  tray?: React.RefObject<Element>;
  /** 있으면 멈춘 주사위를 눌러 빼두거나 되돌린다 */
  onPick?: (i: number) => void;
  /** 멈춘 첫 주사위 위에 뜨는 글자 */
  badge?: string;
  /** 주사위가 손을 떠나 있을 때 누를 자리에 보일 말 */
  label?: string;
  disabled: boolean;
  onHold: () => void;
  /** speed는 놓는 순간 포인터의 빠르기(px/ms) */
  onRelease: (speed: number) => void;
  onCancel: () => void;
  /** 쥐고 있는 동안의 포인터 자리. area 안에서의 비율이라 화면 크기가 달라도 같은 곳을 가리킨다 (판 밖이면 0~1을 벗어난다) */
  onGrip?: (at: Point) => void;
  /** 남이 쥐고 있는 자리(onGrip이 준 값). 있으면 그 손을 따라 흔들리고, 놓은 방향으로 던져진다 */
  hand?: React.MutableRefObject<Point | null>;
}

const SIDE = 48; // CSS의 .die 크기
/** 눈마다 3x3 자리(0~8)에 찍는 점 */
const PIPS = [[4], [0, 8], [0, 4, 8], [0, 2, 6, 8], [0, 2, 4, 6, 8], [0, 2, 3, 5, 6, 8]];
/** 그 눈이 앞으로 오게 하는 회전. CSS의 .face.f1~f6 배치와 짝 */
const FACE = ['rotateY(0deg)', 'rotateX(-90deg)', 'rotateY(-90deg)', 'rotateY(90deg)', 'rotateX(90deg)', 'rotateY(180deg)'];

/** 부딪힐 때마다 도는 방향이 바뀐다 */
const tumble = (d: Die, wild: number) => { d.w = [Math.random() - 0.5, Math.random() - 0.5, (Math.random() - 0.5) * 0.5, (450 + Math.random() * 650) * wild]; };

/**
 * 손안에서 튕기며 섞이기. 손바닥은 palm이 중심인 반지름 radius의 오목한 그릇이고, 흔들리는 바닥이 주사위를 계속 쳐 올린다.
 * 바닥, 손 가장자리, 다른 주사위에 부딪힐 때마다 방향과 회전이 바뀐다. wild는 1(가만히 쥠)부터 커질수록 세다
 */
function rattle(held: Die[], palm: Point, radius: number, wild: number, seconds: number) {
  const steps = Math.max(1, Math.ceil(seconds / 0.008)), dt = seconds / steps;
  for (let n = 0; n < steps; n++) {
    held.forEach((d, i) => {
      d.vh -= 2800 * dt;
      d.x += d.v.x * dt;
      d.y += d.v.y * dt;
      d.h += d.vh * dt;
      if (d.h < 8) { // 바닥이 쳐 올린다
        d.h = 8;
        d.vh = (230 + Math.random() * 230) * Math.sqrt(wild);
        const a = Math.random() * Math.PI * 2, kick = (140 + Math.random() * 260) * wild;
        d.v = { x: d.v.x * 0.3 + Math.cos(a) * kick, y: d.v.y * 0.3 + Math.sin(a) * kick };
        tumble(d, wild);
      }
      const ox = d.x - palm.x, oy = d.y - palm.y, r = Math.hypot(ox, oy);
      if (r > radius) { // 손 가장자리. 멀리 있던 것(막 쥐었을 때)은 빠르게 끌려온다
        const nx = ox / r, ny = oy / r, near = Math.max(radius, r * Math.exp(-dt * 26)), into = d.v.x * nx + d.v.y * ny;
        d.x = palm.x + nx * near;
        d.y = palm.y + ny * near;
        if (into > 0) {
          d.v.x -= 1.85 * into * nx;
          d.v.y -= 1.85 * into * ny;
          tumble(d, wild);
        }
      }
      for (let j = 0; j < i; j++) { // 주사위끼리. 높이까지 쳐서 위로 넘어가기도 한다
        const e = held[j], dx = d.x - e.x, dy = d.y - e.y, dh = d.h - e.h, gap = Math.hypot(dx, dy, dh) || 1;
        if (gap >= 36) continue;
        const nx = dx / gap, ny = dy / gap, nh = dh / gap, push = (36 - gap) / 2;
        d.x += nx * push; d.y += ny * push;
        e.x -= nx * push; e.y -= ny * push;
        const closing = (d.v.x - e.v.x) * nx + (d.v.y - e.v.y) * ny + (d.vh - e.vh) * nh;
        if (closing >= 0) continue;
        const f = closing * 0.95; // 같은 무게라 부딪힌 방향의 속도를 거의 맞바꾼다
        d.v.x -= f * nx; d.v.y -= f * ny; d.vh -= f * nh;
        e.v.x += f * nx; e.v.y += f * ny; e.vh += f * nh;
        tumble(d, wild);
        tumble(e, wild);
      }
    });
  }
  for (const d of held) d.rot = new DOMMatrix().rotateAxisAngle(d.w[0], d.w[1], d.w[2], d.w[3] * seconds).multiply(d.rot);
}

type Point = { x: number; y: number };
type Box = { l: number; r: number; t: number; b: number };
/** 던진 뒤 한 순간. w는 그 순간 도는 방향과 빠르기(도/s) */
type Step = { x: number; y: number; h: number; w: [number, number, number] };
/** spot은 멈춘 자리(판 안쪽에서 0~1). 화면 크기가 바뀌어도 판을 따라간다 */
type Die = { x: number; y: number; h: number; tilt: number; face: number; spot: Point; fly: { steps: Step[]; rots: DOMMatrix[]; start: number; ms: number } | null;
  /** 손안에서의 속도(px/s), 회전축과 빠르기(도/s), 지금까지 돈 자세 */
  v: Point; vh: number; w: [number, number, number, number]; rot: DOMMatrix };

const FLICK = 0.35; // 이보다 빨리(px/ms) 놓으면 그 방향으로 뿌려 벽에 튕긴다
const clamp = (v: number, lo: number, hi: number) => Math.min(Math.max(v, lo), Math.max(lo, hi));

const STEP = 1 / 120, GAP = SIDE + 3; // 던지기 계산 간격(초), 멈춘 주사위 사이의 최소 거리
const apart = (a: Point, b: Point) => Math.max(Math.abs(a.x - b.x), Math.abs(a.y - b.y)); // 멈추면 반듯한 네모라 가로세로 중 먼 쪽만 떨어지면 안 겹친다

/** 한 번 던져 본다. 바닥, 벽, 서로에게 부딪히며 구르다 마찰로 멈출 때까지의 기록. box.b는 손이 있는 아래 끝, low는 멈춰도 되는 아래 끝 */
function toss(from: Die[], v: Point, spread: number, box: Box, low: number): Step[][] {
  const some = (n: number) => (Math.random() - 0.5) * n;
  const all = from.map((d) => {
    const turn = some(spread), power = 1 + some(0.35), c = Math.cos(turn) * power, z = Math.sin(turn) * power;
    return { x: d.x, y: d.y, h: d.h, vx: v.x * c - v.y * z, vy: v.x * z + v.y * c, vh: 330 + some(160), w: [0, 0, 0] as Step['w'], up: true, flat: false, inside: false, log: [] as Step[] };
  });
  type Body = (typeof all)[number];
  // 가는 쪽으로 구르는 회전. 한 변만큼 가면 90도. 부딪히면 조금 비틀린다
  const roll = (d: Body, twist: number) => { d.w = [(-d.vy * 90) / SIDE + some(twist), (d.vx * 90) / SIDE + some(twist), some(twist)]; };
  all.forEach((d) => roll(d, 500));
  for (let n = 0; n < 2.4 / STEP; n++) {
    for (const d of all) {
      d.x += d.vx * STEP;
      d.y += d.vy * STEP;
      if (d.up) {
        d.vh -= 2800 * STEP;
        d.h += d.vh * STEP;
        if (d.h <= 0) { // 바닥에 떨어졌다. 약하면 그대로 구른다
          d.h = 0;
          d.vh *= -0.45;
          d.vx *= 0.86;
          d.vy *= 0.86;
          d.up = d.vh > 70;
          roll(d, d.up ? 300 : 0);
        }
      } else {
        const speed = Math.hypot(d.vx, d.vy), slow = Math.max(0, 1 - (420 * STEP) / (speed || 1));
        d.vx *= slow;
        d.vy *= slow;
        if (slow === 0) d.flat = true; // 한 번 멈춰 누웠으면 다시 부딪혀도 누운 채 밀리기만 한다
        if (d.flat) d.w = [0, 0, 0];
        else roll(d, 0);
      }
      if (d.y <= low) d.inside = true; // 손에서 판으로 들어서면 되돌아 나오지 않는다
      const x = clamp(d.x, box.l, box.r), y = clamp(d.y, box.t, d.inside ? low : box.b);
      if (x !== d.x) { d.x = x; d.vx *= -0.7; if (!d.flat) roll(d, d.up ? 300 : 0); }
      if (y !== d.y) { d.vy = y === box.b && !d.inside ? -Math.max(700, d.vy * 0.6) : d.vy * -0.7; d.y = y; if (!d.flat) roll(d, d.up ? 300 : 0); }
    }
    const size = Math.min(GAP + 5, 34 + n); // 손안에서는 붙어 있었으니 조금씩 벌어지게 한다
    all.forEach((d, i) => {
      for (let j = 0; j < i; j++) {
        const e = all[j], dx = d.x - e.x, dy = d.y - e.y, gap = Math.hypot(dx, dy, d.h - e.h), side = Math.hypot(dx, dy) || 1;
        if (gap >= size) continue;
        const nx = dx / side, ny = dy / side, push = Math.min(3, (size - gap) / 2), closing = (d.vx - e.vx) * nx + (d.vy - e.vy) * ny;
        d.x = clamp(d.x + nx * push, box.l, box.r); d.y = clamp(d.y + ny * push, box.t, d.inside ? low : box.b);
        e.x = clamp(e.x - nx * push, box.l, box.r); e.y = clamp(e.y - ny * push, box.t, e.inside ? low : box.b);
        if (closing >= 0) continue;
        const f = closing * 0.85; // 같은 무게라 부딪힌 방향의 속도를 거의 맞바꾼다
        d.vx -= f * nx; d.vy -= f * ny;
        e.vx += f * nx; e.vy += f * ny;
        for (const o of [d, e]) if (!o.flat) roll(o, o.up ? 300 : 0);
      }
    });
    for (const d of all) d.log.push({ x: d.x, y: d.y, h: d.h, w: d.w });
    if (all.every((d) => !d.up && d.vx === 0 && d.vy === 0)) break;
  }
  return all.map((d) => d.log);
}

/** 겹치거나 판 밖에 멈추거나 너무 오래 구르면 다시 던져 본다. 다 안 되면 가장 나은 것 */
function throwDice(from: Die[], flick: Point | null, box: Box, low: number, ms: number) {
  let best: Step[][] = [], least = Infinity;
  for (let n = 0; n < 60 && least > 0; n++) {
    // 뿌리지 않았으면 판 가운데쯤으로 툭 던진다
    const v = flick ?? { x: (Math.random() - 0.5) * 500, y: -(box.b - box.t) * (1.6 + Math.random() * 0.8) - 150 };
    const logs = toss(from, v, 0.5 + n * 0.02, box, low), ends = logs.map((l) => l[l.length - 1]);
    let bad = Math.max(0, logs[0] ? logs[0].length * STEP - (ms / 1000) * 1.25 : 0) * 20;
    ends.forEach((e, i) => {
      bad += Math.max(0, e.y - low);
      for (let j = 0; j < i; j++) bad += Math.max(0, GAP - apart(e, ends[j]));
    });
    if (bad < least) { least = bad; best = logs; }
  }
  return best;
}

/** 다 멈췄을 때 0도가 되도록 끝에서부터 거꾸로 돌려 놓은 자세들. 그래서 어떤 눈이든 반듯하게 멈춘다 */
function rewind(steps: Step[]) {
  const rots = [new DOMMatrix()];
  for (let n = steps.length - 1; n > 0; n--) {
    const [x, y, z] = steps[n].w, rate = Math.hypot(x, y, z);
    rots.push(rate ? new DOMMatrix().rotateAxisAngle(x, y, z, -rate * STEP).multiply(rots[rots.length - 1]) : rots[rots.length - 1]);
  }
  return rots.reverse();
}

/**
 * 주사위(여러 개도 된다). 쥐고 흔들다 놓으면 놓는 순간의 방향과 빠르기로 던져진다. 눈은 부모가 roll로 정해 준다.
 * 남이 던진 것과 키보드로 던진 것은 손에서 판 가운데쯤으로 던진다.
 * 던지는 순간 멈출 때까지를 미리 다 계산해 두고(throwDice) 그대로 보여준다. 정해진 자리는 없고 굴러가다 멈춘 곳이 자리다.
 * 던질 때 말고는 있어야 할 자리(손, 떨어진 곳, 빼두는 칸)로 늘 부드럽게 따라간다
 */
export default function Dice(props: Props) {
  const { count, shaking, roll, kept, onPick, badge, label, disabled, onHold, onRelease, onCancel } = props;
  const slot = useRef<HTMLDivElement>(null);
  const els = useRef<(HTMLElement | null)[]>([]);
  const tag = useRef<HTMLElement>(null);
  const live = useRef(props);
  live.current = props;
  const dice = useRef<Die[]>([]);
  const thrown = useRef<number | null>(null); // 마지막으로 던진 roll의 id
  // 쥔 손: 포인터의 화면 좌표와 빠르기(px/ms). held가 false면 놓고 결과를 기다리는 중
  const grip = useRef<{ x: number; y: number; vx: number; vy: number; at: number; held: boolean } | null>(null);

  useEffect(() => {
    const still = matchMedia('(prefers-reduced-motion: reduce)');
    let frame = 0, last = performance.now();
    const draw = (now: number) => {
      frame = requestAnimationFrame(draw);
      const p = live.current, s = slot.current?.getBoundingClientRect(), a = p.area.current?.getBoundingClientRect(), t = p.tray?.current?.getBoundingClientRect();
      if (!s || !a) return;
      const cx = s.x + s.width / 2, cy = s.y + s.height / 2, ease = 1 - Math.exp(-(now - last) / 60);
      const before = last;
      last = now;
      const fresh = p.roll !== null && p.roll.id !== thrown.current;
      if (fresh) thrown.current = p.roll!.id;
      const box = { l: a.left + SIDE / 2 - cx, r: a.right - SIDE / 2 - cx, t: a.top + SIDE / 2 - cy, b: Math.max(a.bottom, s.bottom) - SIDE / 2 - cy };
      const far = p.hand?.current;
      if (far) { // 띄엄띄엄 오는 남의 손을 부드럽게 따라간다
        const to = { x: a.left + far.x * a.width, y: a.top + far.y * a.height }, o = grip.current ?? to, dt = Math.max(1, now - before);
        const x = o.x + (to.x - o.x) * ease, y = o.y + (to.y - o.y) * ease;
        grip.current = { x, y, vx: (x - o.x) / dt, vy: (y - o.y) / dt, at: now, held: false };
      }
      const g = grip.current;
      if (g?.held && now - g.at > 60) { g.vx *= 0.8; g.vy *= 0.8; } // 멈춘 채 쥐고 있으면 빠르기도 잦아든다
      const speed = g ? Math.hypot(g.vx, g.vy) : 0;
      // 빼둔 것은 작은 눈부터. 같은 눈이면 번호 순서
      const row = p.kept && p.roll ? [...Array(count).keys()].filter((i) => p.kept![i]).sort((i, j) => p.roll!.values[i] - p.roll!.values[j] || i - j) : [];
      if (p.shaking && !still.matches) {
        const held = dice.current.filter((_, i) => i < count && !p.kept?.[i]), radius = count > 1 ? 26 + held.length * 4 : 17, m = radius * 0.7;
        const palm = g ? { x: clamp(g.x - cx, box.l + m, box.r - m), y: clamp(g.y - cy, box.t + m, box.b - m) } : { x: 0, y: 0 };
        rattle(held, palm, radius, 1 + Math.min(0.9, speed * 0.6), Math.min(0.05, (now - before) / 1000));
      }
      // 손: 한 개면 가운데, 여러 개면 한 움큼으로 모인다
      const hand = (i: number) => ({ x: (i - (count - 1) / 2) * 38, y: count > 1 ? (i % 2 ? -12 : 12) : 0 });
      for (let i = 0; i < count; i++) dice.current[i] ??= { ...hand(i), h: 14, tilt: 1, face: 1, spot: { x: 0.5, y: 0.5 }, fly: null, v: { x: 0, y: 0 }, vh: 0, w: [1, 1, 0, 0], rot: new DOMMatrix() };
      const low = Math.min(a.bottom, s.top) - SIDE / 2 - cy, wide = box.r - box.l, tall = low - box.t; // 손이 있는 자리에는 멈추지 않는다
      if (fresh) {
        const isKept = (i: number) => !!p.kept?.[i] && !!t, free = dice.current.filter((_, i) => !isKept(i));
        const push = Math.min(2200, Math.max(900, speed * 1000)) / (speed || 1);
        const logs = throwDice(free, g && speed > FLICK ? { x: g.vx * push, y: g.vy * push } : null, box, low, p.roll!.ms || 1500);
        const ends: Point[] = logs.map((l) => l[l.length - 1]);
        free.forEach((d, n) => { d.fly = { steps: logs[n], rots: rewind(logs[n]), start: now, ms: still.matches ? 0 : p.roll!.ms }; });
        for (let n = free.length; n < dice.current.length; n++) { // 빼둔 것도 되돌릴 자리가 있어야 한다. 가장 빈 곳
          const room = (q: Point) => Math.min(...ends.map((e) => apart(q, e)));
          ends.push(Array.from({ length: 80 }, () => ({ x: box.l + Math.random() * wide, y: box.t + Math.random() * tall })).reduce((m, q) => (room(q) > room(m) ? q : m)));
        }
        [...free, ...dice.current.filter((_, i) => isKept(i))].forEach((d, n) => { d.spot = { x: (ends[n].x - box.l) / wide, y: (ends[n].y - box.t) / tall }; });
      }
      for (let i = 0; i < count; i++) {
        const el = els.current[i];
        if (!el) continue;
        const d = dice.current[i];
        const keep = !!p.kept?.[i] && !!t, out = p.roll !== null && !p.shaking;
        const goal = keep ? { x: t.x + (t.width * (row.indexOf(i) + 0.5)) / count - cx, y: t.y + t.height / 2 - cy }
          : out ? { x: box.l + wide * d.spot.x, y: box.t + tall * d.spot.y } : hand(i);
        if (fresh) d.face = p.roll!.values[i];
        let spin = '';
        const k = d.fly ? (now - d.fly.start) / Math.max(1, d.fly.ms) : 1;
        if (d.fly && out && !keep && k < 1 && d.fly.ms > 0) {
          const { steps, rots } = d.fly, at = k * (steps.length - 1), n = Math.floor(at), q = steps[n], r = steps[Math.min(n + 1, steps.length - 1)], m = rots[n];
          d.x = q.x + (r.x - q.x) * (at - n);
          d.y = q.y + (r.y - q.y) * (at - n);
          // 네모라서 모서리로 서면 그만큼 들린다. 구를 때 덜컹거리는 느낌
          d.h = Math.max(q.h + (r.h - q.h) * (at - n), (Math.abs(m.m13) + Math.abs(m.m23) + Math.abs(m.m33) - 1) * (SIDE / 2) * Math.min(1, k / 0.15));
          d.tilt = Math.max(0, 1 - k / 0.4);
          spin = m.toString();
        } else {
          const jump = d.fly?.ms === 0 || still.matches ? 1 : ease; // 막 들어왔으면 바로 그 자리에
          d.fly = null;
          const held = p.shaking && !keep;
          let h = keep || out ? 0 : held ? 20 : 14;
          if (held && !still.matches) {
            spin = d.rot.toString(); // 자리와 높이는 rattle이 정했다
          } else if (!keep && !out && !p.disabled && !still.matches) h = 16 + Math.sin(now / 420 + i) * 6; // 내 차례에는 둥실둥실
          if (!held || still.matches) {
            d.x += (goal.x - d.x) * jump;
            d.y += (goal.y - d.y) * jump;
            d.h += (h - d.h) * jump;
          }
          d.tilt += ((keep || out ? 0 : 1) - d.tilt) * jump; // 손에서만 비스듬히. 판에서는 내려다본 것처럼 나온 면이 반듯하다
        }
        const [shadow, cube] = el.children as unknown as HTMLElement[];
        const pose = new DOMMatrix(`rotateX(${-16 * d.tilt}deg) rotateY(${14 * d.tilt}deg) ${spin} ${FACE[d.face - 1]}`);
        el.style.transform = `translate(${d.x}px, ${d.y}px)`;
        el.style.zIndex = p.shaking ? `${Math.round(d.h)}` : ''; // 튀어 오른 것이 위에 보인다
        cube.style.transform = `translateY(${-d.h * 0.5}px) scale(${1 + d.h / 700}) perspective(600px) ${pose}`;
        // 화면과 거의 수직인 면(f1~f6 순서)은 그리지 않는다. 보이는 폭은 2px도 안 되는데 GPU가 가는 줄로 잘못 그릴 수 있다. SIDE/2/600은 원근에서 면이 딱 서는 값. 보이는 면은 왼쪽 위에서 오는 빛을 받는 만큼 세 단계로 밝다
        const lit = (x: number, y: number, z: number) => -0.35 * x - 0.6 * y + 0.72 * z;
        const front = lit(pose.m31, pose.m32, pose.m33), down = lit(pose.m21, pose.m22, pose.m23), right = lit(pose.m11, pose.m12, pose.m13);
        [[pose.m33, front], [-pose.m23, -down], [pose.m13, right], [-pose.m13, -right], [pose.m23, down], [-pose.m33, -front]].forEach(([n, light], f) => {
          const { style } = cube.children[f] as HTMLElement;
          style.visibility = n > SIDE / 2 / 600 + 0.03 ? '' : 'hidden';
          style.setProperty('--tone', light > 0.6 ? '#fff' : light > 0.2 ? '#e3e8ed' : '#c5cdd6');
        });
        shadow.style.transform = `translate(${d.h * 0.25}px, ${8 + d.h * 0.45}px) scale(${1 + d.h / 200})`;
        shadow.style.opacity = `${0.42 - Math.min(0.26, d.h / 400)}`;
        if (i === 0 && tag.current) tag.current.style.transform = `translate(${goal.x}px, ${goal.y + (goal.y - 84 < box.t - 10 ? 84 : -84)}px)`;
      }
      if (fresh) grip.current = null; // 이번 던지기에 다 썼다. 다음에 남이 던질 때 쓰이지 않게
    };
    frame = requestAnimationFrame(draw);
    return () => cancelAnimationFrame(frame);
  }, [count]);

  const drop = () => {
    const g = grip.current;
    if (!g?.held) return;
    g.held = false;
    onRelease(Math.hypot(g.vx, g.vy));
  };
  const key = (e: React.KeyboardEvent) => e.key === ' ' || e.key === 'Enter';
  return (
    <div ref={slot} className={`dice${roll ? ' thrown' : ''}${shaking ? ' shaking' : ''}`} style={{ width: count > 1 ? 260 : 112 }}>
      <button type="button" className="dice-hold" disabled={disabled} aria-label={`${label ?? '주사위'}. 쥐고 흔들다 놓으면 던져요`}
        onPointerDown={(e) => { if (e.button !== 0) return; e.currentTarget.setPointerCapture(e.pointerId); grip.current = { x: e.clientX, y: e.clientY, vx: 0, vy: 0, at: performance.now(), held: true }; onHold(); }}
        onPointerMove={(e) => {
          const g = grip.current, t = performance.now();
          if (g?.held && !(e.buttons & 1)) return drop(); // 창 밖에서 떼면 pointerup이 안 올 수 있다. 돌아왔을 때 떼어져 있으면 놓은 것
          if (!g?.held || t - g.at < 4) return;
          const f = Math.min(1, (t - g.at) / 40); // 40ms쯤의 평균 빠르기
          grip.current = { x: e.clientX, y: e.clientY, vx: g.vx + ((e.clientX - g.x) / (t - g.at) - g.vx) * f, vy: g.vy + ((e.clientY - g.y) / (t - g.at) - g.vy) * f, at: t, held: true };
          const a = props.area.current?.getBoundingClientRect();
          if (a) props.onGrip?.({ x: (e.clientX - a.left) / a.width, y: (e.clientY - a.top) / a.height });
        }}
        onPointerUp={drop} onLostPointerCapture={drop}
        onPointerCancel={() => { if (grip.current) grip.current.held = false; onCancel(); }} onBlur={() => { if (!grip.current?.held) onCancel(); }} /* 키보드로 쥔 것만. 포인터는 포커스를 잃어도 놓는 걸 받는다 */
        onContextMenu={(e) => e.preventDefault()}
        onKeyDown={(e) => { if (key(e)) { e.preventDefault(); if (!e.repeat) { grip.current = null; onHold(); } } }}
        onKeyUp={(e) => { if (key(e)) { e.preventDefault(); onRelease(0); } }}>
        {label && roll && !shaking && !disabled && <span className="dice-label">{label}</span>}
      </button>
      {Array.from({ length: count }, (_, i) => {
        const body = (
          <>
            <span className="die-shadow" />
            <span className="cube">
              {PIPS.map((pips, f) => (
                <span key={f} className={`face f${f + 1}`}>
                  {Array.from({ length: 9 }, (_, c) => <i key={c} className={pips.includes(c) ? 'pip' : undefined} />)}
                </span>
              ))}
            </span>
          </>
        );
        const set = (el: HTMLElement | null) => { els.current[i] = el; };
        const pick = shaking ? undefined : onPick;
        // 빼둘 수 있는 게임은 늘 버튼. 쥐고 멈출 때마다 태그가 바뀌면 주사위가 새로 만들어져 번쩍인다
        return kept
          ? <button key={i} type="button" ref={set} className={pick ? 'die pick' : 'die'} disabled={!pick} aria-pressed={!!kept[i]}
              // 누르다 조금 밀려도 빼둔다. 마우스·터치는 놓을 때, 키보드는 click(detail 0)으로
              onPointerDown={(e) => { if (e.button === 0) e.currentTarget.setPointerCapture(e.pointerId); }}
              onPointerUp={(e) => { if (e.currentTarget.hasPointerCapture(e.pointerId)) pick?.(i); }}
              aria-label={`${i + 1}번째 주사위 ${roll?.values[i] ?? ''}. 누르면 ${kept[i] ? '되돌려요' : '빼둬요'}`} onClick={(e) => { if (e.detail === 0) pick?.(i); }}>{body}</button>
          : <span key={i} ref={set} className="die">{body}</span>;
      })}
      {roll && badge && <span ref={tag} className="dice-badge" aria-hidden="true"><b>{badge}</b></span>}
    </div>
  );
}

/**
 * 누르고 있으면 흔들고 놓으면 send를 한 번 부른다. 결과가 와서 can이 false가 될 때까지는 계속 흔들린다.
 * takeMs는 이번 던지기가 구를 시간. 세게 던질수록 조금 더 오래 구른다(눈에는 영향 없음). 남이 던졌으면 기본값
 */
export function useShake(can: boolean, send: () => void) {
  const [shaking, setShaking] = useState(false);
  const heldAt = useRef(0); // 0이면 누르고 있지 않다
  const ms = useRef(1400);
  useEffect(() => {
    if (!shaking) return;
    if (!can) { heldAt.current = 0; setShaking(false); return; }
    // 보낸 게 끊겨 사라지면 다시 굴릴 수 있게 한다
    const id = setInterval(() => { if (heldAt.current === 0) setShaking(false); }, 3000);
    return () => clearInterval(id);
  }, [shaking, can]);
  return {
    shaking: shaking && can,
    onHold: () => {
      if (!can || shaking) return;
      heldAt.current = performance.now();
      setShaking(true);
    },
    onRelease: (speed: number) => {
      if (!shaking || heldAt.current === 0) return;
      ms.current = 1400 + Math.min(400, speed * 200);
      heldAt.current = 0;
      if (can) send();
    },
    onCancel: () => { if (heldAt.current !== 0) { heldAt.current = 0; setShaking(false); } },
    takeMs: () => { const v = ms.current; ms.current = 1400; return v; },
  };
}
