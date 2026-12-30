import { useEffect, useRef, useState } from 'react';
import type { RoomState, TenSecCard } from '../hooks/useChat';
import { nameOf, PHONE, RoundMarks, TOUCH, useMedia, useSpaceKey, type BoardProps } from './Board';
import { Coin } from './pixels';

const ROUND = 100_000; // 서버 TenSeconds.ROUND
const TARGET_MS = 10_000;
const SHOWN_MS = 2_000; // 시계를 보여주는 시간. 그 뒤로는 셔터로 가린다
const sec = (ms: number) => (ms / 1000).toFixed(2);

/** 10초 맞추기: 시계를 처음 2초만 보여주고 가린다. 누른 시간은 이 화면에서 재서 보낸다(연결이 느려도 손해가 없게). 채점은 서버 TenSeconds가 한다 */
export default function TenSecondsBoard({ room, card: c, canMove, onMove, children }: BoardProps & { card: TenSecCard }) {
  // 시계가 출발한 시각. 상태가 올 때마다 새로 계산하면 연결 지연만큼 흔들리니, 라운드가 바뀔 만큼 차이 날 때만 고친다
  const startRef = useRef(0);
  if (Math.abs(room.at + c.inMs - startRef.current) > 1_000) startRef.current = room.at + c.inMs;
  const start = startRef.current;
  const [sent, setSent] = useState(0); // 이미 누른 라운드의 출발 시각
  const [now, setNow] = useState(Date.now);
  const counting = room.playing && !c.times;
  useEffect(() => {
    if (!counting) return;
    setNow(Date.now());
    const id = setInterval(() => setNow(Date.now()), 50);
    return () => clearInterval(id);
  }, [counting, start]);

  const elapsed = now - start;
  const masked = elapsed >= SHOWN_MS;
  const pressed = c.done || sent === start;
  const open = canMove && counting && masked && !pressed;
  const press = () => {
    if (!open) return;
    setSent(start);
    onMove(c.round * ROUND + Date.now() - start);
  };
  useSpaceKey(press, canMove && counting);

  return (
    <div className="stage ten">
      <RoundMarks past={c.past} total={room.rules.rounds} what="점수를 얻은 사람" />
      {c.times ? <Results room={room} times={c.times} won={c.won ?? []} /> : (
        <>
          <div className="ten-machine">
            <p>10초에 멈춰라</p>
            <div className={masked ? 'ten-screen masked' : 'ten-screen'} role="timer" aria-label={masked ? '시계를 가렸어요' : undefined}>
              <b>{elapsed < 0 ? Math.min(3, Math.ceil(-elapsed / 1000)) : masked ? '??.??' : sec(elapsed)}</b>
            </div>
          </div>
          <div className="ten-press">
            {/* 눌렀다 떼는 때가 아니라 누르는 순간을 잰다. 키보드로 누르면 click만 온다 */}
            {room.me >= 0 && (
              <button type="button" className="big-button" disabled={!open} onPointerDown={(e) => e.button === 0 && press()} onClick={press}>
                <Coin tone="red" /><span>{pressed ? '눌렀어요' : elapsed < 0 ? '준비' : '멈춰!'}</span>
              </button>
            )}
            <span role="status">{pressed ? '다른 사람을 기다리는 중…' : canMove ? `10초라고 생각할 때 누르세요${TOUCH ? '' : ' · 스페이스도 돼요'}` : '모두 세는 중…'}</span>
          </div>
        </>
      )}
      {children}
    </div>
  );
}

/** 라운드 결과: 10초를 가운데 둔 자 위에 깃발로, 아래는 가까운 순서 */
function Results({ room, times, won }: { room: RoomState; times: number[]; won: boolean[] }) {
  const flag = useMedia(PHONE) ? 0.26 : 0.17; // 깃발 폭. 자의 폭에 대한 비율(CSS .ten-flag와 같다)
  const rows = room.players.flatMap((name, i) => (name === null ? [] : [{ i, ms: times[i], error: Math.abs(times[i] - TARGET_MS) }]))
    .sort((a, b) => (a.ms < 0 ? 1 : b.ms < 0 ? -1 : a.error - b.error));
  const pressed = rows.filter((r) => r.ms >= 0);
  const lo = Math.min(8, ...pressed.map((r) => Math.floor(r.ms / 1000))), hi = Math.max(12, ...pressed.map((r) => Math.ceil(r.ms / 1000)));
  // 깃발이 겹치면 한 층 위에 단다. 가까운 사람이 가장 위에 오게 먼 사람부터 놓는다
  const placed: { left: number; level: number }[] = [];
  const flags = [...pressed].reverse().map((r) => {
    const at = (r.ms / 1000 - lo) / (hi - lo), left = Math.min(1 - flag, Math.max(0, at - flag / 2));
    let level = 0;
    while (placed.some((p) => p.level === level && Math.abs(p.left - left) < flag + 0.01)) level++;
    placed.push({ left, level });
    return { ...r, at, left, level };
  });
  const names = rows.filter((r) => won[r.i]).map((r) => nameOf(room, r.i));
  const best = pressed[0]?.error;
  return (
    <>
      <h3 className="ten-title" role="status">
        {best === undefined ? '아무도 안 눌렀어요' : best < 5 ? `${names.join(' · ')}, 딱 10초!` : names.length > 0 ? `${names.join(' · ')}, ${sec(best)}초 차이!` : `${sec(best)}초 차이`}
      </h3>
      <div className="ten-ruler" aria-hidden="true" style={{ '--levels': Math.max(1, ...flags.map((f) => f.level + 1)), '--target': (10 - lo) / (hi - lo) } as React.CSSProperties}>
        <i className="ten-target" />
        {Array.from({ length: hi - lo + 1 }, (_, k) => <span key={k} className="ten-tick" style={{ left: `${(k / (hi - lo)) * 100}%` }}>{lo + k}초</span>)}
        {flags.map((f) => (
          <div key={f.i} className={won[f.i] ? 'won' : undefined} style={{ '--at': f.at, '--left': f.left, '--level': f.level } as React.CSSProperties}>
            <i className="ten-pole" />
            <span className="ten-flag"><em><i className={`swatch m${f.i}`} />{nameOf(room, f.i)}</em>{sec(f.ms)}초</span>
          </div>
        ))}
      </div>
      <ol className={rows.length > 3 ? 'ten-results many' : 'ten-results'} aria-label="이번 라운드 결과">
        {rows.map(({ i, ms, error }) => (
          <li key={i} className={won[i] ? 'won' : undefined}>
            <span>{ms < 0 ? '–' : `${rows.findIndex((r) => r.error === error) + 1}등`}</span>
            <strong>{nameOf(room, i)}{i === room.me && ' (나)'}</strong>
            <small>{ms < 0 ? '안 눌렀어요' : error < 5 ? '딱 맞았어요' : `${sec(error)}초 ${ms < TARGET_MS ? '빨랐어요' : '늦었어요'}`}</small>
            <b>{won[i] ? '+1점' : ''}</b>
          </li>
        ))}
      </ol>
    </>
  );
}
