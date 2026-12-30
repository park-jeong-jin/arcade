import { useEffect, useRef, useState, type PointerEvent, type ReactNode } from 'react';
import type { RoomState, Stroke } from '../hooks/useChat';

// 서버 Drawing.COLORS, Drawing.WIDTHS와 개수가 같아야 한다. 흰색은 지우개로 쓴다
const COLORS: [string, string][] = [
  ['#1f2430', '검정'], ['#6b7280', '회색'], ['#ffffff', '흰색(지우개)'], ['#ef4444', '빨강'],
  ['#f97316', '주황'], ['#facc15', '노랑'], ['#22c55e', '초록'], ['#0ea5e9', '하늘'],
  ['#2563eb', '파랑'], ['#8b5cf6', '보라'], ['#ec4899', '분홍'], ['#92400e', '갈색'],
];
const WIDTHS = [3, 7, 14, 26, 44];
const W = 1000; // 서버 Drawing.WIDTH x HEIGHT와 같은 좌표
const H = 750;
const SEND_MS = 50; // 그리는 중에 이만큼마다 모아서 보낸다

function paint(ctx: CanvasRenderingContext2D, s: Stroke) {
  if (s.clear) {
    ctx.fillStyle = '#fff';
    ctx.fillRect(0, 0, W, H);
    return;
  }
  const p = s.points;
  ctx.strokeStyle = COLORS[s.color][0];
  ctx.lineWidth = WIDTHS[s.width];
  ctx.lineCap = 'round';
  ctx.lineJoin = 'round';
  ctx.beginPath();
  ctx.moveTo(p[0], p[1]);
  // 점 하나만 찍었을 때도 보이도록 아주 짧은 선을 긋는다 (길이 0인 선은 그려지지 않는다)
  if (p.length === 2) ctx.lineTo(p[0] + 0.1, p[1]);
  for (let i = 2; i < p.length; i += 2) ctx.lineTo(p[i], p[i + 1]);
  ctx.stroke();
}

export interface SketchProps {
  room: RoomState;
  /** 내가 지금 그리는 사람인지 */
  drawer: boolean;
  onStroke: (stroke: Stroke) => void;
  /** 다른 사람이 그린 선을 받을 함수를 등록한다 */
  onRemoteStroke: (handler: ((stroke: Stroke) => void) | null) => void;
  children?: ReactNode;
}

/**
 * 그림판. 그리는 사람은 직접 그리고 조각마다 서버로 보낸다. 나머지는 서버가 전해준 조각을 그린다.
 * 방 상태(room.strokes)가 오면 그때까지의 그림을 처음부터 다시 그린다. 그리는 사람은 자기 화면이 가장 최신이라
 * 라운드가 바뀔 때만 다시 그린다 (아직 서버에 닿지 않은 선이 지워지지 않도록)
 */
export default function Sketch({ room, drawer, onStroke, onRemoteStroke, children }: SketchProps) {
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const [color, setColor] = useState(0);
  const [width, setWidth] = useState(1);
  const roundRef = useRef<string | null>(null);
  const pending = useRef<number[]>([]);
  const last = useRef<[number, number] | null>(null);
  const sentAt = useRef(0);
  const sentAny = useRef(false);
  const round = `${room.moves.length}|${room.playing}|${room.prompt}`;
  const canDraw = drawer && room.playing;

  const ctx = () => canvasRef.current?.getContext('2d') ?? null;

  useEffect(() => {
    const c = ctx();
    if (!c || (drawer && roundRef.current === round)) return;
    roundRef.current = round;
    last.current = null; // 긋던 중에 누가 맞혀 라운드가 넘어갔으면 거기서 끊는다
    pending.current = [];
    paint(c, { color: 0, width: 0, points: [], clear: true });
    room.strokes.forEach((s) => paint(c, s));
  }, [room, drawer, round]);

  useEffect(() => {
    onRemoteStroke((s) => {
      const c = ctx();
      if (c) paint(c, s);
    });
    return () => onRemoteStroke(null);
  }, [onRemoteStroke]);

  const pos = (e: PointerEvent<HTMLCanvasElement>): [number, number] => {
    const r = e.currentTarget.getBoundingClientRect();
    return [Math.round(((e.clientX - r.left) / r.width) * W), Math.round(((e.clientY - r.top) / r.height) * H)];
  };

  const flush = (force: boolean) => {
    // 이어 그리는 조각은 앞 조각의 마지막 점에서 시작하므로, 점이 하나뿐이면 새로 그은 게 없다
    if (pending.current.length > 2 || (force && !sentAny.current)) {
      onStroke({ color, width, points: pending.current, clear: false });
      sentAny.current = true;
    }
    pending.current = last.current ? [...last.current] : [];
    sentAt.current = Date.now();
  };

  const down = (e: PointerEvent<HTMLCanvasElement>) => {
    if (!canDraw) return;
    e.currentTarget.setPointerCapture(e.pointerId);
    const p = pos(e);
    last.current = p;
    pending.current = [...p];
    sentAny.current = false;
    sentAt.current = Date.now();
    const c = ctx();
    if (c) paint(c, { color, width, points: p, clear: false });
  };

  const move = (e: PointerEvent<HTMLCanvasElement>) => {
    if (!last.current) return;
    const p = pos(e);
    const c = ctx();
    if (c) paint(c, { color, width, points: [...last.current, ...p], clear: false });
    last.current = p;
    pending.current.push(...p);
    if (Date.now() - sentAt.current >= SEND_MS || pending.current.length >= 300) flush(false);
  };

  const up = () => {
    if (!last.current) return;
    flush(true);
    last.current = null;
    pending.current = [];
  };

  const clear = () => {
    const stroke = { color: 0, width: 0, points: [], clear: true };
    const c = ctx();
    if (c) paint(c, stroke);
    onStroke(stroke);
  };

  return (
    <div className="sketch">
      <div className="canvas-wrap">
        <canvas
          ref={canvasRef}
          width={W}
          height={H}
          className={canDraw ? 'drawing' : ''}
          aria-label={canDraw ? '그림판. 여기에 그려주세요' : '그림판'}
          onPointerDown={down}
          onPointerMove={move}
          onPointerUp={up}
          onPointerCancel={up}
        />
        {children}
      </div>
      {canDraw && (
        <div className="tools">
          <div className="palette" role="radiogroup" aria-label="색">
            {COLORS.map(([hex, name], i) => (
              <button key={hex} type="button" role="radio" aria-checked={color === i} aria-label={name} title={name}
                className={color === i ? 'swatch-btn on' : 'swatch-btn'} style={{ background: hex }} onClick={() => setColor(i)} />
            ))}
          </div>
          <div className="widths" role="radiogroup" aria-label="굵기">
            {WIDTHS.map((w, i) => (
              <button key={w} type="button" role="radio" aria-checked={width === i} aria-label={`굵기 ${i + 1}`}
                className={width === i ? 'width-btn on' : 'width-btn'} onClick={() => setWidth(i)}>
                <i style={{ width: Math.max(4, w / 2), height: Math.max(4, w / 2), background: COLORS[color][0] }} />
              </button>
            ))}
          </div>
          <button type="button" className="plain" onClick={clear}>전체 지우기</button>
        </div>
      )}
    </div>
  );
}
