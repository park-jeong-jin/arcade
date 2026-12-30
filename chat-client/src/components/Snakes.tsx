import { useEffect, useRef, useState } from 'react';
import { SEAT_COLORS, type BoardProps } from './Board';
import Dice, { useShake, type DiceRoll } from './Dice';

const COLS = 8, GOAL = COLS * COLS; // 서버 Snakes.GOAL
const SIZE = COLS * 100; // 판 한 변. 한 칸이 100
/** 사다리(아래 → 위)와 뱀(머리 → 꼬리). 서버 Snakes.JUMPS와 같아야 한다 */
const JUMPS: Record<number, number> = {
  4: 47, 6: 44, 24: 54, 45: 60, 46: 61,
  17: 2, 23: 8, 33: 3, 36: 5, 55: 40,
};
const SNAKE = ['#5c940d', '#c2255c', '#6741d9', '#d9480f', '#087f5b', '#a61e4d', '#1864ab', '#846358'];
const STEP_MS = 190, SLIDE_MS = 700;
/** 숨은 탭은 타이머가 1초 이상으로 느려져 재생이 밀리니 기다리지 않는다 */
const sleep = (ms: number) => new Promise((done) => document.hidden ? done(null) : setTimeout(done, ms));

/** 칸의 중심. 왼쪽 아래 1에서 시작해 줄마다 방향이 바뀐다 */
function center(n: number) {
  const row = Math.floor((n - 1) / COLS), col = (n - 1) % COLS;
  return { x: (row % 2 ? COLS - 1 - col : col) * 100 + 50, y: SIZE - 50 - row * 100 };
}

function Ladder({ from, to }: { from: number; to: number }) {
  const a = center(from), b = center(to);
  const len = Math.hypot(b.x - a.x, b.y - a.y), ux = (b.x - a.x) / len, uy = (b.y - a.y) / len;
  const rungs = Array.from({ length: Math.floor(len / 38) }, (_, i) => 22 + i * 38).filter((d) => d < len - 8);
  const at = (d: number, side: number) => `${a.x + ux * d - uy * side} ${a.y + uy * d + ux * side}`;
  return (
    <path d={[-15, 15].map((s) => `M${at(0, s)}L${at(len, s)}`).join('') + rungs.map((d) => `M${at(d, -15)}L${at(d, 15)}`).join('')}
      fill="none" stroke="#c08447" strokeWidth={7} strokeLinecap="round" />
  );
}

function Snake({ from, to, color }: { from: number; to: number; color: string }) {
  const a = center(from), b = center(to);
  const len = Math.hypot(b.x - a.x, b.y - a.y), ux = (b.x - a.x) / len, uy = (b.y - a.y) / len;
  const waves = Math.max(1, Math.round(len / 170));
  const d = Array.from({ length: 49 }, (_, i) => {
    const t = i / 48, side = Math.sin(t * Math.PI * 2 * waves) * 15;
    return `${i ? 'L' : 'M'}${a.x + ux * len * t - uy * side} ${a.y + uy * len * t + ux * side}`;
  }).join('');
  return (
    <g fill="none" strokeLinecap="round" strokeLinejoin="round">
      <path d={d} stroke="#fff" strokeWidth={26} />
      <path d={d} stroke={color} strokeWidth={19} />
      <path d={d} stroke="#fff" strokeWidth={7} strokeDasharray="1 24" opacity={0.6} />
      <circle cx={a.x} cy={a.y} r={21} fill={color} stroke="#fff" strokeWidth={4} />
      {[-8, 8].map((s) => <circle key={s} cx={a.x + s} cy={a.y - 5} r={4} fill="#191f28" stroke="#fff" strokeWidth={3} />)}
    </g>
  );
}

/** 말만 움직일 때 다시 그리지 않게 한 번만 만들어 둔다 */
const BOARD = (
  <g>
    <rect x={-8} y={-8} width={SIZE + 16} height={SIZE + 16} rx={18} fill="#fff" stroke="#ced4da" strokeWidth={4} />
    {Array.from({ length: GOAL }, (_, i) => {
      const { x, y } = center(i + 1), to = JUMPS[i + 1];
      const fill = i + 1 === GOAL ? '#ffd43b' : to ? (to > i + 1 ? '#d3f9d8' : '#ffe3e3') : i % 2 ? '#fff' : '#edf2ff';
      return <rect key={i} x={x - 50} y={y - 50} width={100} height={100} fill={fill} />;
    })}
    {Object.entries(JUMPS).filter(([a, b]) => b > +a).map(([a, b]) => <Ladder key={a} from={+a} to={b} />)}
    {Object.entries(JUMPS).filter(([a, b]) => b < +a).map(([a, b], i) => <Snake key={a} from={+a} to={b} color={SNAKE[i % SNAKE.length]} />)}
    {/* 번호는 사다리와 뱀 위에. 흰 테두리로 가려지지 않게 */}
    {Array.from({ length: GOAL }, (_, i) => <text key={i} x={center(i + 1).x - 44} y={center(i + 1).y - 27}>{i + 1}</text>)}
  </g>
);

/**
 * 뱀 사다리. 주사위를 누르고 있으면 흔들리고 놓으면 서버에 굴려 달라고 한다. 눈은 서버(Snakes)가 정하고,
 * 여기서는 새로 온 눈(moves)마다 주사위가 구르고 → 말이 한 칸씩 걷고 → 사다리·뱀을 타는 것을 차례로 재생한다
 */
export default function SnakesBoard({ room, canMove, onMove, children }: BoardProps) {
  const names = room.players;
  const [shown, setShown] = useState(room.board); // 화면의 말 위치. 재생하는 동안은 서버보다 늦다
  const [roll, setRoll] = useState<DiceRoll | null>(null); // 판 위에 던져진 주사위
  const [badge, setBadge] = useState('');
  const boardRef = useRef<SVGSVGElement>(null);
  const [acting, setActing] = useState<number | null>(null); // 지금 재생 중인 자리
  const [sliding, setSliding] = useState(false);
  const [text, setText] = useState('');
  const latest = useRef(room);
  latest.current = room;
  const seen = useRef(room.moves.length); // 들어오기 전의 수는 재생하지 않는다
  const running = useRef(false);
  const mounted = useRef(true);

  useEffect(() => {
    mounted.current = true;
    return () => { mounted.current = false; };
  }, []);

  const busy = acting !== null || room.moves.length > seen.current;
  const canRoll = canMove && !busy;
  const { takeMs, ...shake } = useShake(canRoll, () => onMove(0));

  useEffect(() => {
    if (running.current) return; // 재생 중이면 아래 반복문이 이어서 집어 간다
    const play = async () => {
      running.current = true;
      while (mounted.current && !document.hidden && seen.current < latest.current.moves.length) { // 숨은 탭이면 아래에서 최신 판으로 건너뛴다
        const i = seen.current++;
        const seat = latest.current.movers[i], roll = latest.current.moves[i];
        const put = (n: number) => setShown((s) => s.map((v, p) => (p === seat ? n : v)));
        const ms = takeMs();
        setActing(seat);
        setText('');
        setBadge('');
        setRoll({ id: performance.now(), values: [roll], ms });
        await sleep(ms);
        if (!mounted.current) return;
        setBadge(`${roll}`);
        setText(`${roll}!`);
        await sleep(650);
        if (!mounted.current) return;
        setRoll(null); // 말이 걷는 길을 가리지 않게 제자리로 돌아온다
        await sleep(150);
        let at = positions.current[seat] ?? 1;
        for (let k = 0, dir = 1; k < roll; k++) {
          if (at === GOAL) dir = -1; // 끝을 넘치면 되돌아온다
          at += dir;
          put(at);
          await sleep(STEP_MS);
          if (!mounted.current) return;
        }
        const to = JUMPS[at];
        if (to) {
          setText(to > at ? `사다리! ${at} → ${to}` : `뱀이다! ${at} → ${to}`);
          await sleep(250);
          setSliding(true);
          put(to);
          await sleep(SLIDE_MS + 50);
          if (!mounted.current) return;
          setSliding(false);
        }
        await sleep(150);
      }
      running.current = false;
      if (!mounted.current) return;
      seen.current = latest.current.moves.length;
      setShown(latest.current.board);
      setActing(null);
    };
    if (room.moves.length > seen.current) void play();
    else { // 새 판이거나 막 들어왔다
      seen.current = room.moves.length;
      setShown(room.board);
      setText('');
    }
  }, [room.moves.length, room.playing]);
  const positions = useRef(shown);
  positions.current = shown;

  const active = acting ?? (room.playing ? room.turn : -1);
  const mine = center(shown[room.me] ?? 1);
  const covered = mine.y > SIZE - 200 && Math.abs(mine.x - SIZE / 2) < 120;
  const hint = text || (shake.shaking ? '놓으면 던져요!' : acting !== null ? '데구르르…'
    : canRoll ? '쥐고 흔들다 놓으세요' : room.playing ? `${names[room.turn] ?? ''}님 차례` : '');

  return (
    <div className="snakes">
      <div className="snakes-field">
      <svg ref={boardRef} className="snakes-board" viewBox={`-12 -12 ${SIZE + 24} ${SIZE + 24}`} role="img"
        aria-label={shown.map((n, i) => `${names[i] ?? '나간 사람'} ${n}칸`).join(', ')}>
        {BOARD}
        {shown.map((n, i) => {
          if (names[i] === null) return null;
          const { x, y } = center(n);
          const here = shown.flatMap((m, p) => (m === n && names[p] !== null ? [p] : [])), many = here.length > 1, a = Math.PI + (here.indexOf(i) * 2 * Math.PI) / here.length; // 같은 칸이면 둥글게 비켜 선다
          return (
            <g key={i} className={`token${i === acting && sliding ? ' slide' : ''}${i === active ? ' on' : ''}`}
              style={{ transform: `translate(${x + (many ? Math.cos(a) * 26 : 0)}px, ${y + (many ? Math.sin(a) * 26 : 0)}px)${many ? ' scale(.75)' : ''}` }}>
              <ellipse cy={22} rx={22} ry={8} fill="#000" opacity={0.25} />
              <path d="M-22 22C-22 4-10 2-10-6A15 15 0 1 1 10-6C10 2 22 4 22 22Z" fill={SEAT_COLORS[i]} stroke="#fff" strokeWidth={4} />
              {i === room.me && <circle cy={-17} r={5} fill="#fff" />}
            </g>
          );
        })}
      </svg>
        {/* 판 안 아래쪽에서 위로 던진다. 내 말이 가운데 아래에 있으면 가리지 않게 옆으로 비킨다 */}
        <div className="snakes-hand" style={{ left: covered ? '80%' : '50%' }}>
        <Dice count={1} roll={roll} area={boardRef} badge={badge} disabled={!canRoll} {...shake} onHold={() => { setText(''); shake.onHold(); }} />
        </div>
      </div>
      <div className="snakes-side">
        <strong className="snakes-hint" role="status">{hint}</strong>
        <ul className="snakes-ranks">
          {shown.map((n, i) => names[i] !== null && (
            <li key={i} className={i === active ? 'on' : undefined}>
              <i style={{ background: SEAT_COLORS[i] }} /><span>{names[i]}{i === room.me && ' (나)'}</span><b>{n}</b>
            </li>
          ))}
        </ul>
      </div>
      {!busy && children /* 결과 카드는 마지막 움직임을 다 본 뒤에 */}
    </div>
  );
}
