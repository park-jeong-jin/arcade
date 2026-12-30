import { Fragment, useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import type { ShellCups, ShellStep } from '../hooks/useChat';
import type { BoardProps } from './Board';
import { Forest, Squirrel } from './Squirrel';

const SHOW = 1800; // 서버 Shell.SHOW_MS, LOWER_MS. 고르는 시간은 turnMs(서버 마감)로 센다
const LOWER = 700;
const PICK = 5000; // 서버 Shell.PICK_MS. 줄어드는 막대에만 쓴다

/** 섞기 한 번 뒤 자리. 서버 Shell.move와 같다 */
function shellMove(at: number, s: ShellStep) {
  const group = s.swap.find((g) => g.includes(at));
  return group ? group[(group.indexOf(at) + 1) % group.length] : at;
}

const clampTo = (v: number, lo: number, hi: number) => Math.min(hi, Math.max(lo, v));

/** count마리를 엇갈린 격자로 세운다. 자리마다 발 위치(판 폭·높이의 %)와 다람쥐 폭(판 폭의 %) */
function shellLayout(count: number) {
  const cols = Math.ceil(Math.sqrt(count * 1.9)); // 서버 Shell.cols와 같은 식
  const rows = Math.ceil(count / cols);
  const top = 36, bottom = 94; // 나무 아래 풀밭
  const w = Math.min(78 / (cols + 0.5), ((bottom - top) / rows) * 0.95 * (9 / 16) / 1.1, 15);
  const spots = Array.from({ length: count }, (_, i) => {
    const r = Math.floor(i / cols), col = i % cols;
    const inRow = r === rows - 1 ? count - r * cols : cols; // 마지막 줄은 가운데로
    return { x: 50 + (col - (inRow - 1) / 2 + (r % 2 ? 0.25 : -0.25)) * (90 / (cols + 0.5)), y: top + ((r + 1) / rows) * (bottom - top), row: r };
  });
  return { w, spots };
}

/**
 * 도토리 찾기: 서버가 보낸 섞는 순서를 그대로 재생한다. 다람쥐 i는 처음에 자리 i에 서고, 섞을 때마다 새 자리로 옮긴 뒤 온 길을 animate로 보여준다.
 * 같은 무리는 같은 쪽으로 살짝 휘어서 서로 비켜 지나가고, 페이크는 다가갔다 돌아온다. 섞기가 끝나면 자리를 고른다. 판정은 서버 Shell이 한다
 */
export default function ShellBoard({ room, cups: c, canMove, onMove, children }: BoardProps & { cups: ShellCups }) {
  const { count } = c;
  const base = useMemo(() => performance.now(), [c]); // 이 상태를 받은 시각. inMs는 여기서부터 센다
  const [now, setNow] = useState(base);
  const [mine, setMine] = useState<{ round: number; slots: number[] }>({ round: 0, slots: [] });
  const refs = useRef<(HTMLButtonElement | null)[]>([]);
  const fieldRef = useRef<HTMLDivElement>(null);
  const { w, spots } = useMemo(() => shellLayout(count), [count]);
  // 애니메이션 시계. 게임 중에만 돈다
  useEffect(() => {
    if (!room.playing) return;
    const id = setInterval(() => setNow(performance.now()), 40);
    return () => clearInterval(id);
  }, [c, room.playing]);
  const t = now - base - c.inMs; // 도토리를 보여주기 시작한 뒤 지난 시간
  const swapStart = SHOW + LOWER;
  // 섞기마다 시작하는 때. 마지막 값은 다 끝나는 때
  const starts = useMemo(() => c.steps.reduce((a, s) => [...a, a[a.length - 1] + s.moveMs], [swapStart]), [c]); // eslint-disable-line react-hooks/exhaustive-deps
  const swapEnd = starts[starts.length - 1];
  const names = room.players;
  const phase = !room.playing || t < 0 ? 'reveal' : t < SHOW ? 'show' : t < swapStart ? 'lower' : t < swapEnd ? 'shuffle' : 'pick';
  // 지금까지 시작한 섞기 수. 시작한 것은 이미 목표 자리에 있고, 아래 효과가 온 길을 moveMs 동안 보여준다
  const k = phase === 'shuffle' ? Math.min(c.steps.length, starts.filter((at) => at <= t).length) : phase === 'pick' ? c.steps.length : 0;
  const slots = useMemo(() => {
    const at = Array.from({ length: count }, (_, i) => i); // 다람쥐마다 지금 자리
    for (let i = 0; i < k; i++) for (let n = 0; n < count; n++) at[n] = shellMove(at[n], c.steps[i]);
    return at;
  }, [c, k, count]);
  useLayoutEffect(() => { // 새 자리가 한 프레임 비치기 전에 건다
    const field = fieldRef.current?.getBoundingClientRect();
    if (!field || k === 0 || phase !== 'shuffle' || matchMedia('(prefers-reduced-motion: reduce)').matches) return;
    const s = c.steps[k - 1];
    /** 자리 to에 선 다람쥐가 지금까지 온 길. path(u)는 u(0~1)일 때 from→to 방향으로 간 비율과 옆으로 휜 비율 */
    const run = (to: number, from: number, target: number, path: (u: number) => [number, number]) => {
      const el = refs.current[slots.indexOf(to)];
      const [a, b, home] = [spots[from], spots[target], spots[to]];
      const dx = ((b.x - a.x) / 100) * field.width, dy = ((b.y - a.y) / 100) * field.height, far = Math.hypot(dx, dy);
      // 앞뒤는 움직이는 내내 그대로 둔다. 똑같이 생긴 둘이 겹친 채 앞뒤가 바뀌면 지나간 것과 되돌아간 것이 거꾸로 보인다
      const zIndex = Math.round(Math.max(a.y, b.y)) + (dx > 0 ? 1 : 0); // 오른쪽으로 가는 쪽이 아래로 휘니 앞
      const side = Math.min(1, (field.height * 0.3) / (far * 0.5)); // 먼 길은 판 밖으로 나가지 않게 덜 휜다
      el?.animate(Array.from({ length: 17 }, (_, i) => {
        const [go, off] = path(i / 16);
        const x = clampTo(a.x + ((dx * go - dy * off * side) / field.width) * 100, w / 2, 100 - w / 2);
        const y = clampTo(a.y + ((dy * go + dx * off * side) / field.height) * 100, 30, 98);
        return { translate: `${((x - home.x) / 100) * field.width}px ${((y - home.y) / 100) * field.height}px`, zIndex };
      }), { duration: s.moveMs, easing: 'cubic-bezier(.3, .15, .7, .85)' });
      const hops = 2, lean = Math.sign(dx) * 4;
      el?.querySelector('.squirrel-body')?.animate([{ transform: 'scaleY(.94)' }, { transform: `translateY(-10%) rotate(${lean}deg)` }, { transform: 'scaleY(.94)' }],
        { duration: s.moveMs / hops, iterations: hops, easing: 'ease-in-out' });
    };
    const bend = 0.07; // 거의 직선. 똑같이 생긴 둘이 겹치면 지나갔는지 되돌아갔는지 알 수 없어 살짝만 비켜 간다
    s.swap.forEach((g) => g.forEach((from, j) => {
      const to = g[(j + 1) % g.length];
      run(to, from, to, (u) => [u, bend * Math.sin(Math.PI * u)]);
    }));
    // 페이크는 둘 다 보일 만큼만 다가갔다가 온 길로 돌아간다. 더 다가가면 자리를 바꾼 것과 구별이 안 된다
    s.fake.forEach((g) => g.forEach((from, j) => run(from, from, g[1 - j], (u) => [0.3 * Math.sin(Math.PI * u), bend * Math.sin(Math.PI * u)])));
  }, [k]); // eslint-disable-line react-hooks/exhaustive-deps
  const reveal = phase === 'reveal';
  // 도토리를 든 다람쥐. 공개 때는 모두 제자리(다람쥐 i = 자리 i)라 정답 자리가 곧 다람쥐
  const holders = reveal ? c.lastBalls : phase === 'show' ? c.balls : [];
  const picked = mine.round === c.round ? mine.slots : [];
  const last = reveal ? c.lastPicks[room.me] : undefined; // 첫 라운드 전과 관전 중에는 없다
  const gains = (reveal && c.lastGains[room.me]) || [];
  const gain = gains.reduce((a, b) => a + b, 0);
  const left = Math.ceil(((room.turnMs ?? 0) - (now - base)) / 1000);
  const chosen = c.picked.filter(Boolean).length;
  const players = names.filter((n) => n !== null).length;
  const many = c.balls.length > 1;
  const choose = canMove && phase === 'pick' && picked.length < c.balls.length;
  const status = reveal ? (c.lastBalls.length === 0 ? '도토리를 잘 보세요' : last === undefined ? '이 다람쥐였어요' : gain > 0 ? `${many ? `${gains.filter((g) => g > 0).length}개 ` : ''}찾았어요! +${gain}점` : last.length === 0 ? '못 골랐어요' : '아니었어요')
    : phase === 'show' ? '도토리를 잘 보세요' : phase === 'lower' ? '숨겼어요!' : phase === 'shuffle' ? '섞는 중…'
    : !choose ? `기다리는 중… (${chosen}/${players}명 고름)` : `도토리를 가진 다람쥐를 고르세요${many ? ` ${picked.length}/${c.balls.length}` : ''} · ${Math.max(0, left)}초`;
  return (
    <div className="shell-area">
      <p className={`shell-status${gain > 0 ? ' good' : ''}`} role="status">
        <small>{c.round}/{room.rules.rounds} 라운드 · </small>{status}
      </p>
      <div ref={fieldRef} className={`shell-field ${phase}${choose ? ' choose' : ''}`} style={{ '--w': `${w}%` } as React.CSSProperties}>
        <Forest />
        {phase === 'pick' && <i className="shell-timer" style={{ animationDuration: `${PICK}ms` }} />}
        {Array.from({ length: count }, (_, n) => {
          const slot = reveal ? n : slots[n];
          const at = spots[slot];
          const pickers = reveal ? c.lastPicks.flatMap((p, i) => { const g = c.lastGains[i][p.indexOf(slot)]; return p.includes(slot) && names[i] ? [<span key={i}><i className={`swatch m${i}`} /><b>{names[i]}</b>{g ? ` +${g}` : ''}</span>] : []; }) : [];
          return (
            <Fragment key={n}>
            <button ref={(el) => { refs.current[n] = el; }} type="button" disabled={!choose || picked.includes(slot)} aria-label={`${slot + 1}번 다람쥐`}
              className={`squirrel${picked.includes(slot) && !reveal ? ' mine' : ''}${reveal && holders.includes(slot) ? ' right' : ''}${holders.includes(n) ? ' holding' : ''}`}
              style={{ left: `${at.x}%`, top: `${at.y}%`, zIndex: Math.round(at.y) }}
              onClick={() => { setMine({ round: c.round, slots: [...picked, slot] }); onMove(slot); }}>
              <div className="squirrel-body">
                <Squirrel acorn={holders.includes(n)} />
              </div>
            </button>
            {/* 다람쥐 밖에 둬야 옆 다람쥐의 후광에 가리지 않는다 */}
            {pickers.length > 0 && <span className={`squirrel-pick${holders.includes(slot) ? ' right' : ''}`} style={{ left: `${at.x}%`, top: `min(${at.y}%, calc(100% - 26px))` }}>{pickers}</span>}
            </Fragment>
          );
        })}
      </div>
      {children}
    </div>
  );
}
