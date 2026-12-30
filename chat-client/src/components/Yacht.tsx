import { Fragment, useEffect, useRef, useState } from 'react';
import type { BoardProps, Hud } from './Board';
import Dice, { useShake, type DiceRoll } from './Dice';
import type { PointerProps } from './Pointer';

// 서버 Yacht와 같은 값
const DICE = 5, ROLLS = 3, RECORD = 100, BONUS_AT = 63, BONUS = 35;
const CATEGORIES: [string, string][] = [
  ['에이스', '1의 합'], ['듀스', '2의 합'], ['트레이', '3의 합'], ['포', '4의 합'], ['파이브', '5의 합'], ['식스', '6의 합'],
  ['초이스', '조건 없이 주사위 5개 눈의 합'], ['포카드', '같은 눈 4개면 모든 눈의 합'], ['풀하우스', '같은 눈 3개 + 2개면 모든 눈의 합'],
  ['스몰 스트레이트', '이어지는 눈 4개면 15점'], ['라지 스트레이트', '이어지는 눈 5개면 30점'], ['야추', '같은 눈 5개면 50점'],
];
const N = CATEGORIES.length;
const NONE = Array<boolean>(DICE).fill(false);
const bitsOf = (kept: boolean[]) => kept.reduce((bits, k, i) => bits | (k ? 1 << i : 0), 0);

/**
 * 야추. 눈과 점수는 모두 서버(Yacht)가 정한다. 멈춘 주사위를 누르면 빼두고, 다시 쥐었다 놓으면 나머지만 던진다.
 * 흔들고 빼두는 모습은 포인터로 남에게 보여주기만 하고(share), 진짜로 빼둔 것은 굴릴 때 보낸다. 예상 점수는 주사위가 멈춘 뒤에만 보여 결과를 미리 알 수 없다
 */
export default function YachtBoard({ room, canMove, onMove, onPointer, onRemotePointer, hud, say, children }: BoardProps & PointerProps & { hud: Hud; say: (name: string) => React.ReactNode }) {
  const { players: names, board, moves, movers } = room;
  const rolls = board[DICE] ?? 0;
  const now = board.slice(DICE + 2, DICE + 2 + N); // 지금 적으면 나오는 점수
  const cardOf = (p: number) => board.slice(DICE + 2 + N * (p + 1), DICE + 2 + N * (p + 2));
  const seats = names.flatMap((name, i) => ((name !== null || room.quit[i] !== null) && cardOf(i).length === N ? [i] : []));

  const [roll, setRoll] = useState<DiceRoll | null>(null);
  const [landedAt, setLandedAt] = useState(0); // 몇 번째 수까지 멈춘 걸 봤는지. 새 결과가 오는 순간 바로 '구르는 중'이 되어 점수가 먼저 비치지 않는다
  const landed = landedAt === moves.length;
  const [kept, setKept] = useState(NONE);
  const area = useRef<HTMLDivElement>(null), tray = useRef<HTMLDivElement>(null);
  const first = useRef(true); // 들어왔을 때 이미 나와 있던 주사위는 던지지 않고 그 자리에 둔다

  const canRoll = canMove && rolls < ROLLS && (rolls === 0 || landed) && !kept.every(Boolean);
  const { takeMs, ...mine } = useShake(canRoll, () => onMove(bitsOf(kept)));

  // 남의 차례에 그 사람이 흔들고 빼두는 모습. stone은 빼둔 비트, on은 흔드는 중, dx는 몇 번째 수 뒤인지(늦게 온 것을 거른다)
  const hand = useRef<{ x: number; y: number } | null>(null);
  const [watching, setWatching] = useState(false);
  const share = (on: boolean, keep = kept, at = { x: 0.5, y: 1 }) => onPointer({ ...at, stone: bitsOf(keep), dx: moves.length, dy: 0, on });
  const sentAt = useRef(0);
  const live = useRef(room);
  live.current = room;
  useEffect(() => {
    onRemotePointer((p) => {
      const r = live.current;
      if (!r.playing || p.name !== r.players[r.turn] || p.dx !== r.moves.length) return;
      hand.current = p.on ? { x: p.x, y: p.y } : null;
      setWatching(p.on);
      if (r.board[DICE] > 0) setKept(NONE.map((_, i) => (p.stone >> i & 1) === 1));
    });
    return () => onRemotePointer(null);
  }, [onRemotePointer]);
  const theirs = watching && !canMove && room.playing && !room.offline.includes(names[room.turn] ?? '');
  const shaking = mine.shaking || theirs;
  const shake = {
    ...mine, shaking,
    onHold: () => { if (canRoll && !mine.shaking) share(true); mine.onHold(); },
    onCancel: () => { if (mine.shaking) share(false); mine.onCancel(); },
    onGrip: (at: { x: number; y: number }) => {
      const t = performance.now();
      if (!mine.shaking || t - sentAt.current < 40) return;
      sentAt.current = t;
      share(true, kept, at);
    },
  };

  useEffect(() => {
    const ms = first.current ? 0 : takeMs();
    first.current = false;
    hand.current = null;
    setWatching(false);
    if (rolls === 0) { // 새 판이거나, 방금 적었거나, 차례인 사람이 나갔다: 다음 사람 손으로
      setRoll(null);
      setLandedAt(0);
      setKept(NONE);
      return;
    }
    setKept(NONE.map((_, i) => (board[DICE + 1] >> i & 1) === 1));
    setRoll({ id: moves.length, values: board.slice(0, DICE), ms });
    const id = setTimeout(() => setLandedAt(moves.length), ms);
    return () => clearTimeout(id);
  }, [moves.length, room.turn, room.playing]); // eslint-disable-line react-hooks/exhaustive-deps

  const resting = landed && roll !== null && rolls > 0;
  const pick = canMove && resting && rolls < ROLLS ? (i: number) => {
    const next = kept.map((v, j) => (j === i ? !v : v));
    setKept(next);
    share(false, next);
  } : undefined;
  // 특별한 족보가 나오면 이름을 띄운다. 큰 것 하나만
  const made = resting && !shaking ? [11, 10, 8, 7, 9].find((c) => now[c] > 0) : undefined;
  const lastMove = moves[moves.length - 1] ?? -1, lastSeat = movers[movers.length - 1];
  const left = ROLLS - rolls;
  const hint = !room.playing ? ''
    : theirs ? `${names[room.turn] ?? ''}님이 흔드는 중…`
    : !canMove ? '' // 누구 차례인지는 위의 시계에 있다
    : shake.shaking ? '놓으면 던져요!'
    : rolls === 0 ? '주사위를 쥐고 흔들다 놓아 던지세요'
    : !landed ? '데구르르…'
    : left === 0 ? '점수표에 적을 칸을 고르세요'
    : '남길 주사위를 눌러 빼두거나, 바로 점수를 적으세요';

  const who = (s: number) => names[s] === null ? `${room.quit[s]} (나감)`
    : room.quit[s] !== null ? `${names[s]} (기권)` : room.offline.includes(names[s]) ? `${names[s]} (끊김)` : names[s];
  const cell = (seat: number, c: number) => {
    const score = cardOf(seat)[c] ?? -1;
    const active = room.playing && seat === room.turn;
    if (score >= 0) return <td key={seat} className={`${active ? 'on' : ''}${lastMove === RECORD + c && lastSeat === seat ? ' just' : ''}`}>{score}</td>;
    if (!active || !resting) return <td key={seat} className={active ? 'on' : undefined} />;
    return (
      <td key={seat} className="on">
        {seat === room.me
          ? <button type="button" className={now[c] > 0 ? 'good' : undefined} disabled={!canMove || shake.shaking}
              aria-label={`${CATEGORIES[c][0]}에 ${now[c]}점 적기`} onClick={() => onMove(RECORD + c)}>{now[c]}</button>
          : <span className="maybe">{now[c]}</span>}
      </td>
    );
  };

  return (
    <div className="yacht">
      <div className="yacht-table">
        {hud()}
        <div ref={tray} className="yacht-tray">{NONE.map((_, i) => <i key={i} />)}</div>
        <div ref={area} className="yacht-area" />
        {made !== undefined && <strong key={roll?.id} className="yacht-hand">{CATEGORIES[made][0]}!</strong>}
        <Dice count={DICE} roll={roll} area={area} tray={tray} kept={kept} onPick={pick} disabled={!canRoll}
          label="쥐고 다시 던지기" hand={hand} {...shake} />
        {room.playing && (
          <div className="yacht-rolls" role="img" aria-label={`굴리기 ${left}번 남음`}>
            {Array.from({ length: ROLLS }, (_, i) => ( // 던질 때마다 위에서부터 하나씩 테두리만 남는다
              <svg key={i} className={i < rolls ? 'used' : undefined} viewBox="0 0 9 9" shapeRendering="crispEdges"><path d="M1 1h2v2h-2zM6 1h2v2h-2zM1 6h2v2h-2zM6 6h2v2h-2zM3.5 3.5h2v2h-2z" /></svg>
            ))}
          </div>
        )}
        <p className="yacht-hint" role="status">{hint}</p>
      </div>
      <div className="yacht-card">
        <table>
          <thead>
            <tr><th scope="col">점수표</th>{seats.map((s) => (
              <th key={s} scope="col" className={names[s] === null ? 'quit' : room.playing && s === room.turn ? 'on' : undefined} title={who(s)}><span>{s === room.me && names[s] !== null ? '나' : who(s)}</span>{names[s] !== null && say(names[s])}</th>
            ))}</tr>
          </thead>
          <tbody>
            {CATEGORIES.map(([name, desc], c) => (
              <Fragment key={name}>
                <tr><th scope="row" title={c < 6 ? desc : undefined}>{c < 6 && <b>{c + 1}</b>}{name}
                  {c >= 6 && <>
                    <button type="button" className="yacht-help" aria-label={`${name} 설명`} aria-describedby={`yacht-tip-${c}`}>?</button>
                    <span id={`yacht-tip-${c}`} role="tooltip">{desc}</span>
                  </>}
                </th>{seats.map((s) => cell(s, c))}</tr>
                {c === 5 && (
                  <tr className="sum"><th scope="row">보너스 +{BONUS}
                    <button type="button" className="yacht-help" aria-label="보너스 설명" aria-describedby="yacht-bonus-tip">?</button>
                    <span id="yacht-bonus-tip" role="tooltip">에이스부터 식스까지 여섯 칸의 합이 <b>{BONUS_AT}점 이상</b>이면 {BONUS}점을 더 받아요. 칸마다 같은 눈을 3개씩 모으면 딱 {BONUS_AT}점이에요.</span>
                  </th>{seats.map((s) => {
                    const upper = cardOf(s).slice(0, 6).reduce((t, v) => t + Math.max(0, v), 0);
                    return <td key={s} className={room.playing && s === room.turn ? 'on' : undefined}>{upper >= BONUS_AT ? `+${BONUS}` : <small>{upper}/{BONUS_AT}</small>}</td>;
                  })}</tr>
                )}
              </Fragment>
            ))}
            <tr className="sum total"><th scope="row">총점</th>{seats.map((s) => <td key={s} className={room.playing && s === room.turn ? 'on' : undefined}>{room.scores[s] ?? 0}</td>)}</tr>
          </tbody>
        </table>
      </div>
      {children}
    </div>
  );
}
