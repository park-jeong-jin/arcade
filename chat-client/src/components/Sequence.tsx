import { useEffect, useRef, useState } from 'react';
import { play } from '../hooks/useAlert';
import type { SequenceCard } from '../hooks/useChat';
import { Clock, nameOf, type BoardProps } from './Board';
import { Dots, Face } from './pixels';

/** 칸마다 이름, 켜진 색, 음, 그림. 서버 Sequence.CELLS만큼. 색을 구별하기 어려워도 그림으로 외울 수 있다 */
const CELLS: { name: string; color: string; note: number; art: string[] }[] = [
  { name: '하트', color: '#ff5c5c', note: 262, art: ['.........', '.XX...XX.', 'XXXX.XXXX', 'XXXXXXXXX', 'XXXXXXXXX', '.XXXXXXX.', '..XXXXX..', '...XXX...', '....X....'] },
  { name: '해', color: '#ff9f1a', note: 294, art: ['....X....', '.X.....X.', '...XXX...', '..XXXXX..', 'X.XXXXX.X', '..XXXXX..', '...XXX...', '.X.....X.', '....X....'] },
  { name: '별', color: '#ffd43b', note: 330, art: ['....X....', '....X....', '...XXX...', 'XXXXXXXXX', '.XXXXXXX.', '..XXXXX..', '..XXXXX..', '.XXX.XXX.', '.X.....X.'] },
  { name: '잎', color: '#51cf66', note: 349, art: ['......XXX', '....XXXXX', '..XXXXXXX', '.XXXXX.XX', '.XXXX.XX.', '.XXX.XXX.', '.XX.XXX..', '..XXXX...', 'XX.......'] },
  { name: '번개', color: '#22d3ee', note: 392, art: ['.....XXX.', '....XXX..', '...XXX...', '..XXX....', '.XXXXXXX.', '....XXX..', '...XXX...', '..XX.....', '.X.......'] },
  { name: '물방울', color: '#4d8dff', note: 440, art: ['....X....', '....X....', '...XXX...', '..XXXXX..', '.XXXXXXX.', '.XXXXXXX.', '.XXXXXXX.', '..XXXXX..', '...XXX...'] },
  { name: '달', color: '#9775fa', note: 494, art: ['...XXXX..', '..XXX....', '.XXX.....', '.XXX.....', '.XXX.....', '.XXXX....', '..XXXX..X', '...XXXXX.', '.........'] },
  { name: '꽃', color: '#ff7ac6', note: 523, art: ['..XX.XX..', '.XXX.XXX.', '.XXXXXXX.', '..XX.XX..', '.XXXXXXX.', '.XXX.XXX.', '..XX.XX..', '....X....', '....XX...'] },
  { name: '다이아', color: '#e9ecef', note: 587, art: ['.........', '..XXXXX..', '.X.XXX.X.', 'XXXXXXXXX', '.XXXXXXX.', '..XXXXX..', '...XXX...', '....X....', '.........'] },
];
const INK = { X: 'currentColor' };
const LIT_MS = 240, HURRY_MS = 120; // 빠르게 눌러 밀렸으면 짧게 반짝여 따라잡는다

/** 순서 외우기: 누가 누르든 모두에게 반짝인다. 순서를 다시 보여주지는 않으니 남의 차례도 봐야 한다 */
export default function SequenceBoard({ room, card: c, canMove, onMove, children }: BoardProps & { card: SequenceCard }) {
  const [lit, setLit] = useState<{ cell: number; n: number } | null>(null);
  const seen = useRef(c.presses);
  const queue = useRef<number[]>([]);
  const timer = useRef(0);
  useEffect(() => {
    const fresh = c.presses - seen.current;
    seen.current = c.presses;
    if (fresh <= 0) return; // 다시 들어왔거나 새 판
    // 여러 번 누른 것이 한꺼번에 와도 하나씩 반짝인다
    queue.current.push(...c.recent.slice(-fresh));
    const next = () => {
      const cell = queue.current.shift();
      timer.current = cell === undefined ? 0 : window.setTimeout(next, queue.current.length ? HURRY_MS : LIT_MS);
      setLit((prev) => (cell === undefined ? null : { cell, n: (prev?.n ?? 0) + 1 }));
      if (cell !== undefined) play([CELLS[cell].note], 0.25);
    };
    if (!timer.current) next();
  }, [c.presses]); // eslint-disable-line react-hooks/exhaustive-deps
  useEffect(() => () => { clearTimeout(timer.current); timer.current = 0; }, []);

  /** 그 자리 다음에 할 사람 */
  const after = (seat: number) => {
    for (let k = 1; k < c.out.length; k++) if (!c.out[(seat + k) % c.out.length]) return (seat + k) % c.out.length;
    return seat;
  };
  const missed = c.missed >= 0;
  const hint = !room.playing ? ''
    : missed ? `다음은 ${nameOf(room, after(c.missed))}! 같은 순서를 이어 가요`
    : canMove ? (c.length === 0 ? '아무 칸이나 눌러 시작하세요' : c.step === c.length ? '이제 한 칸을 더하세요!' : '순서대로 누르고, 마지막에 한 칸을 더하세요')
    : room.me >= 0 && !c.out[room.me] && after(room.turn) === room.me ? '다음이 내 차례예요. 순서를 외워 두세요' : '순서를 외워 두세요';
  return (
    <div className="stage sequence">
      {missed ? (
        <p className="sequence-miss" role="status"><Face seat={c.missed} mood="sad" />{nameOf(room, c.missed)} 탈락!{c.wrong < 0 && <small>시간을 넘겼어요</small>}</p>
      ) : <div className="stage-clock"><Clock room={room} /></div>}
      <div className={canMove ? 'sequence-pad mine' : 'sequence-pad'}>
        {CELLS.map(({ name, color, art }, cell) => {
          const state = !missed ? '' : cell === c.right ? 'right' : cell === c.wrong ? 'wrong' : '';
          return (
            <button key={cell} type="button" disabled={!canMove} className={state || undefined} style={{ '--cell': color } as React.CSSProperties}
              aria-label={`${name}${state === 'right' ? ', 이 칸이었어요' : state === 'wrong' ? ', 누른 칸' : ''}`} onClick={() => onMove(cell)}>
              <Dots rows={art} colors={INK} />
              {lit?.cell === cell && <i key={lit.n}><Dots rows={art} colors={INK} /></i>}
              {state && <em>{state === 'right' ? '이 칸이었어요' : '누른 칸'}</em>}
            </button>
          );
        })}
      </div>
      <div className="sequence-foot">
        <div className="sequence-steps" role="img" aria-label={`${c.length}칸 중 ${c.step}칸, 그다음 한 칸 더하기`}>
          {Array.from({ length: c.length }, (_, i) => <i key={i} className={i < c.step ? 'on' : undefined} />)}<i className="plus">+</i>
        </div>
        <span role="status">{hint}</span>
      </div>
      {children}
    </div>
  );
}
