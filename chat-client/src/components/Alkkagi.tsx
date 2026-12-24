import { useEffect, useRef, useState } from 'react';
import type { AlkkagiTable } from '../hooks/useChat';
import type { BoardProps } from './Board';
import { Disc, Stone, type Tone } from './pixels';
import { cursorColor, usePointers, type PointerProps } from './Pointer';

const SIZE = 1000, R = 30, MAX_PULL = 240, STONES = 5; // 서버 Alkkagi.SIZE, R, MAX_PULL, STONES
const C = SIZE / 2; // 판 중심. 중심에서 변까지도 C
const FRAME_MS = 25; // 서버가 40fps로 기록한다
const COOLDOWN_MS = 500; // 서버 Alkkagi.COOLDOWN_MS. 실시간 모드에서 한 번 튕긴 뒤 기다리는 시간
const LINES = Array.from({ length: 17 }, (_, i) => ((i - 1.5) * SIZE) / 13); // 육각형은 0~1000보다 넓다. 판 모양으로 잘라 그린다
const CURSOR = ['#4263eb', '#e03131', '#2f9e44', '#7048e8']; // 자리마다 포인터. 관전자는 회색
const STONE: Tone[] = ['b', 'w', 'g', 'p']; // 자리마다 돌 색 (흑, 백, 초록, 보라)

/** 판은 변이 2n개인 정다각형(2명 사각형, 3명 육각형, 4명 팔각형). 변 2i가 자리 i 쪽. 서버 Alkkagi와 같은 모양 */
function polygon(n: number) {
  const normals = Array.from({ length: 2 * n }, (_, k) => Math.PI / 2 + (k * Math.PI) / n);
  const corner = C / Math.cos(Math.PI / (2 * n));
  const points = (grow: number) => normals.map((a) => {
    const v = a + Math.PI / (2 * n);
    return `${C + Math.cos(v) * (corner + grow)},${C + Math.sin(v) * (corner + grow)}`;
  }).join(' ');
  /** 판 밖으로 나간 거리. 안이면 음수 */
  const outside = (x: number, y: number) => Math.max(...normals.map((a) => (x - C) * Math.cos(a) + (y - C) * Math.sin(a))) - C;
  const extent = Math.max(...normals.map((a) => Math.abs(Math.cos(a + Math.PI / (2 * n))) * corner)); // 내 변을 아래로 돌려도 같다
  return { points, outside, extent };
}

type Pull = { stone: number; dx: number; dy: number };

/** 당기는 고무줄과 힘. 날아갈 쪽 경로는 보여주지 않는다. 당긴 길이는 MAX_PULL까지 */
function Aim({ x, y, dx, dy, color }: { x: number; y: number; dx: number; dy: number; color: string }) {
  const len = Math.hypot(dx, dy);
  if (len < R) return null; // 돌 안쪽이면 놓아도 취소
  const k = Math.min(len, MAX_PULL) / len;
  const [px, py] = [dx * k, dy * k];
  const power = Math.min(len, MAX_PULL) / MAX_PULL;
  return (
    <g className="aim" pointerEvents="none">
      <line x1={x} y1={y} x2={x + px} y2={y + py} stroke={color} strokeWidth={5} strokeLinecap="round" opacity={0.55} />
      <circle cx={x + px} cy={y + py} r={6 + power * 6} fill={color} /> {/* 날아갈 쪽은 안 보여준다. 당긴 끝의 점 크기가 힘 */}
    </g>
  );
}

/**
 * 실시간 모드는 차례가 없다. 서버가 50ms마다 돌 위치를 보내고, 그 사이는 CSS transition으로 잇는다.
 * 라운드 모드는 모두 한 수씩 몰래 정한다(서버가 남의 당기는 모습을 가린다). 모두 정하면 서버가 한꺼번에 굴린 움직임을 재생한다.
 * 알까기: 내 차례에 내 돌을 눌러 뒤로 당겼다 놓으면 서버가 굴린다. 서버가 보낸 움직임(frames)을 재생하고,
 * 방 사람들의 포인터와 당기는 모습은 /room.pointer로 주고받아 그대로 그린다
 */
export default function AlkkagiBoard({ room, table, canMove, onShoot, children, ...pointer }: Omit<BoardProps, 'onMove'> & PointerProps & {
  table: AlkkagiTable; onShoot: (stone: number, dx: number, dy: number) => void;
}) {
  const { me, players: names } = room;
  const { send, fresh } = usePointers(pointer);
  const svgRef = useRef<SVGSVGElement>(null);
  const boardRef = useRef<SVGGElement>(null); // 판 좌표계. 백 자리는 판을 뒤집어 내 돌이 아래에 온다
  const [pull, setPull] = useState<Pull | null>(null);
  const [anim, setAnim] = useState<{ frames: number[][]; start: number } | null>(null);
  const [now, setNow] = useState(0);
  const seen = useRef<number | null | undefined>(undefined); // 처음 들어왔을 때 이미 있던 수는 재생하지 않는다
  const realtime = room.rules.alkkagiMode === 1, together = room.rules.alkkagiMode === 2, turnMode = room.rules.alkkagiMode === 0;
  const [cooling, setCooling] = useState(false); // 실시간 모드에서 방금 튕겨 기다리는 중
  const [myLock, setMyLock] = useState<Pull | null>(null); // 라운드에서 정해 둔 내 수. 나만 흐리게 본다

  // 새 수가 오면 처음부터 재생한다
  const shotId = table.shot?.id ?? null;
  useEffect(() => {
    if (seen.current !== undefined && shotId !== null && shotId !== seen.current && table.shot) {
      setAnim({ frames: table.shot.frames, start: performance.now() });
    }
    setMyLock(null);
    seen.current = shotId;
  }, [shotId]); // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => {
    if (!anim) return;
    let id = 0;
    const loop = () => {
      const t = performance.now();
      if (t - anim.start >= (anim.frames.length - 1) * FRAME_MS) { setAnim(null); return; }
      setNow(t);
      id = requestAnimationFrame(loop);
    };
    id = requestAnimationFrame(loop);
    return () => cancelAnimationFrame(id);
  }, [anim]);

  // 돌 위치: 재생 중이면 기록 사이를 이어서, 아니면 지금 자리
  const n = table.stones.length / STONES;
  const board = polygon(n);
  const stones = table.stones.map((s, i) => {
    if (!anim) return { ...s, fade: s.alive ? 1 : 0 };
    const f = Math.max(0, (now - anim.start) / FRAME_MS); // 재생 첫 화면은 now가 아직 시작 전 값이다
    const a = anim.frames[Math.min(Math.floor(f), anim.frames.length - 1)], b = anim.frames[Math.min(Math.floor(f) + 1, anim.frames.length - 1)];
    const t = f - Math.floor(f);
    const x = a[2 * i] + (b[2 * i] - a[2 * i]) * t, y = a[2 * i + 1] + (b[2 * i + 1] - a[2 * i + 1]) * t;
    const out = Math.max(board.outside(x, y), 0); // 판 밖으로 나간 만큼 흐려진다
    const goneBefore = !s.alive && anim.frames[0][2 * i] === x && anim.frames[0][2 * i + 1] === y && out > 0;
    return { ...s, x, y, fade: goneBefore ? 0 : Math.max(0, 1 - out / 50) };
  });

  const toBoard = (e: React.PointerEvent) => {
    const m = boardRef.current?.getScreenCTM()?.inverse();
    if (!m) return { x: 0, y: 0 };
    const p = new DOMPoint(e.clientX, e.clientY).matrixTransform(m);
    return { x: p.x, y: p.y };
  };

  const turnDeg = me > 0 ? (-360 * me) / n : 0; // 내 변이 아래에 오게 판을 돌린다
  const locked = together && table.locked[me];
  const ready = canMove && !anim && !cooling && !locked;
  const onDown = (e: React.PointerEvent, i: number) => {
    if (!ready || table.stones[i].owner !== me || !table.stones[i].alive) return;
    svgRef.current?.setPointerCapture(e.pointerId);
    setPull({ stone: i, dx: 0, dy: 0 });
  };
  const onMoveSvg = (e: React.PointerEvent) => {
    if (pull && e.buttons & 2) { cancel(); return; } // 왼쪽을 누른 채 오른쪽을 눌렀다
    const p = toBoard(e);
    let next = pull;
    if (pull) {
      const s = table.stones[pull.stone];
      next = { stone: pull.stone, dx: p.x - s.x, dy: p.y - s.y };
      setPull(next);
    }
    send({ x: p.x, y: p.y, stone: next?.stone ?? -1, dx: next?.dx ?? 0, dy: next?.dy ?? 0, on: true });
  };
  /** 당기던 것 취소: 돌 위로 되돌려 놓기, Esc, 오른쪽 클릭 */
  const cancel = () => {
    if (!pull) return;
    setPull(null);
    send({ x: 0, y: 0, stone: -1, dx: 0, dy: 0, on: true }, true);
  };
  const cancelRef = useRef(cancel);
  cancelRef.current = cancel;
  useEffect(() => {
    if (!pull) return;
    const onKey = (e: KeyboardEvent) => { if (e.key === 'Escape') cancelRef.current(); };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [!pull]); // eslint-disable-line react-hooks/exhaustive-deps
  const onUp = (e: React.PointerEvent) => {
    if (!pull) return;
    const p = toBoard(e);
    if (Math.hypot(pull.dx, pull.dy) >= R) {
      onShoot(pull.stone, pull.dx, pull.dy);
      if (together) setMyLock(pull);
      if (realtime) {
        setCooling(true);
        setTimeout(() => setCooling(false), COOLDOWN_MS);
      }
    }
    setPull(null);
    send({ x: p.x, y: p.y, stone: -1, dx: 0, dy: 0, on: true }, true);
  };

  const seats = Array.from({ length: n }, (_, k) => (Math.max(me, 0) + k) % n); // 나부터
  const left = Array.from({ length: n }, (_, o) => table.stones.filter((s) => s.owner === o && s.alive).length);
  const othersLocked = table.locked.filter((l, i) => l && i !== me).length;
  const color = (name: string) => cursorColor(names, name, CURSOR);
  const hint = pull ? (Math.hypot(pull.dx, pull.dy) < R ? '여기서 놓으면 취소돼요' : '놓으면 날아가요 · Esc나 오른쪽 클릭으로 취소')
    : !room.playing ? ''
    : together ? (anim ? '' : me < 0 ? '수를 정하는 중' : locked ? '정했어요 · 다른 사람을 기다리는 중…'
      : `몰래 한 수를 정하세요${othersLocked ? ` · ${n === 2 ? '상대는' : `${othersLocked}명`} 정했어요` : ''}`)
    : realtime ? (cooling ? '장전 중…' : me >= 0 ? '아무 때나 내 돌을 당겼다 놓으세요' : '실시간 대결 중')
    : anim ? '' : canMove ? '내 차례예요 · 내 돌을 당겼다 놓으세요' : `${names[room.turn] ?? ''}님 차례`;

  return (
    <div className={room.playing ? 'alkkagi' : 'alkkagi idle'}>
      <p className={n > 2 ? 'alkkagi-status many' : 'alkkagi-status'} role="status">
        {seats.map((seat, k) => {
          const side = <span key={seat} className={turnMode && room.playing && room.turn === seat ? 'on' : undefined}
            title={turnMode && room.playing && room.turn === seat ? '이 사람 차례' : undefined}>
            <Stone tone={STONE[seat]} /> {names[seat] ?? room.seatNames[seat]}{seat === me && ' (나)'} · {left[seat]}
          </span>;
          return k === 0 ? [side, <strong key="hint">{hint}</strong>] : side;
        })}
      </p>
      <svg ref={svgRef} className={`alkkagi-board${realtime ? ' realtime' : ''}${ready ? ' ready' : ''}${pull ? ' pulling' : ''}`} viewBox={`${C - board.extent - 70} -70 ${2 * board.extent + 140} 1140`}
        onPointerMove={onMoveSvg} onPointerUp={onUp} onPointerCancel={cancel}
        onContextMenu={(e) => { if (pull) { e.preventDefault(); cancel(); } }}
        onPointerLeave={() => !pull && send({ x: 0, y: 0, stone: -1, dx: 0, dy: 0, on: false }, true)}>
        <g ref={boardRef} transform={turnDeg ? `rotate(${turnDeg} ${C} ${C})` : undefined}>
        <polygon points={board.points(10)} fill="#b7834a" stroke="#191f28" strokeWidth={8} />
        <polygon points={board.points(0)} fill="#e4b874" />
        <g stroke="#a8743c" strokeWidth={3} shapeRendering="auto" clipPath="url(#alkkagi-board)">
          {LINES.map((v) => <path key={v} d={`M${v} -200V${SIZE + 200}M-200 ${v}H${SIZE + 200}`} />)}
        </g>
        {[5, 8, 11].flatMap((a) => [5, 8, 11].map((b) => <rect key={`${a}${b}`} x={LINES[a] - 7} y={LINES[b] - 7} width={14} height={14} fill="#7a4f2a" />))}
        {table.blocks.map((b, i) => (
          <g key={`block-${i}`} pointerEvents="none" transform={`translate(${b.x} ${b.y}) rotate(${-turnDeg})`}><Disc r={b.r} tone="block" /></g>
        ))}
        {stones.map((s, i) => s.fade > 0 && (
          <g key={i} opacity={s.fade} style={{ transform: `translate(${s.x}px, ${s.y}px)${turnDeg ? ` rotate(${-turnDeg}deg)` : ''}` }}
            className={`stone ${STONE[s.owner]}${ready && s.owner === me && s.alive ? ' mine' : ''}`}
            onPointerDown={(e) => onDown(e, i)}>
            <Disc r={s.r} tone={STONE[s.owner]} />
          </g>
        ))}
        {myLock && locked && <g opacity={0.45}><Aim x={table.stones[myLock.stone].x} y={table.stones[myLock.stone].y} dx={myLock.dx} dy={myLock.dy} color={CURSOR[me] ?? '#191f28'} /></g>}
        {pull && <Aim x={table.stones[pull.stone].x} y={table.stones[pull.stone].y} dx={pull.dx} dy={pull.dy} color={CURSOR[me] ?? '#191f28'} />}
        {fresh.map((p) => (
          <g key={p.name} pointerEvents="none">
            {p.stone >= 0 && table.stones[p.stone] && <Aim x={table.stones[p.stone].x} y={table.stones[p.stone].y} dx={p.dx} dy={p.dy} color={color(p.name)} />}
            <g transform={`translate(${p.x} ${p.y})${turnDeg ? ` rotate(${-turnDeg})` : ''}`} className="cursor">
              <path d="M0 0v34l9-9 7 15 7-3-7-15h13z" fill={color(p.name)} stroke="#fff" strokeWidth={3} strokeLinejoin="round" />
              <text x={24} y={52} fill={color(p.name)}>{p.name}</text>
            </g>
          </g>
        ))}
        </g>
        <defs>
          <clipPath id="alkkagi-board"><polygon points={board.points(0)} /></clipPath>
        </defs>
      </svg>
      {!anim && children /* 결과 카드는 마지막 수를 다 본 뒤에 */}
    </div>
  );
}
