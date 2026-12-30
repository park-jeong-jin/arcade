import { useEffect, useRef, useState } from 'react';
import { play } from '../hooks/useAlert';
import { Countdown, useKeysReady, type BoardProps } from './Board';

// 글자가 아니라 키 자리(code)로 본다. 대문자나 한글 입력 상태(W가 ㅈ)에서도 같다
const ARROW_KEYS: Record<string, number> = { ArrowUp: 0, ArrowRight: 1, ArrowDown: 2, ArrowLeft: 3, KeyW: 0, KeyD: 1, KeyS: 2, KeyA: 3 };
const ARROW_NAMES = ['위', '오른쪽', '아래', '왼쪽'];
const AHEAD = 5; // 누를 칸 위로 미리 보여줄 화살표 수
const FLYING = 3; // 빨리 쳐도 날아가는 것이 끊기지 않게 남겨 두는, 방금 친 화살표 수
const DX = [0, 1, 0, -1], DY = [-1, 0, 1, 0];

/**
 * 방향키·WASD를 0↑ 1→ 2↓ 3←로 넘긴다. 입력칸·열린 창에서 누른 건 무시한다. active는 움직일 수 있는지
 */
export function useArrowKeys(onDir: (dir: number) => void, active: boolean) {
  const ref = useRef(onDir);
  ref.current = onDir;
  useKeysReady(active);
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      const dir = ARROW_KEYS[e.code];
      const el = e.target instanceof Element ? e.target : null;
      if (dir === undefined || e.repeat || e.ctrlKey || e.metaKey || e.altKey || el?.closest('input, textarea, [contenteditable], dialog[open]')) return;
      e.preventDefault();
      ref.current(dir);
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, []);
}

/** 터치 기기용 방향 버튼 (마우스가 있으면 CSS로 숨긴다) */
export function ArrowPad({ onPress, sideways }: { onPress: (dir: number) => void; sideways?: boolean }) {
  return (
    <div className="arrow-pad">
      {(sideways ? [3, 1] : [0, 3, 2, 1]).map((d) => (
        <button key={d} type="button" className={`d${d} dir${d}`} aria-label={ARROW_NAMES[d]} onPointerDown={(e) => { e.preventDefault(); onPress(d); }}><Arrow dir={d} /></button>
      ))}
    </div>
  );
}

function Arrow({ dir }: { dir: number }) {
  return (
    <svg viewBox="0 0 24 24" aria-hidden="true" style={{ transform: `rotate(${dir * 90}deg)` }}>
      <path d="M12 3l8 9h-5v9H9v-9H4z" />
    </svg>
  );
}

/** 맞힐 때마다 짧게, 콤보가 쌓일수록 한 옥타브까지 높아진다. 틀리면 낮게 */
const tick = (combo: number) => play([440 * 2 ** (Math.min(combo, 30) / 30)], 0.06, 'triangle');
const thud = () => play([120], 0.14, 'square');

/**
 * 화살표: 모두 같은 줄(board)을 각자 누른다. 자리마다 한 줄씩, 맨 아래 큰 칸이 지금 누를 화살표이고 그 위로 다음 화살표가 쌓여 있다.
 * 맞히면 칸이 튀고 친 화살표가 그 방향으로 날아간다(칸 뒤로 지나가 다음 화살표를 가리지 않는다). 콤보 10마다 내 줄이 한 단계씩 달아오른다.
 * 내 줄은 서버를 기다리지 않고 바로 움직인다(판정은 서버 Arrows가 다시 한다). 보낼 때 위치를 같이 보내 늦은 중복은 서버가 버린다
 */
export default function ArrowBoard({ room, canMove, onMove, children }: BoardProps) {
  const seq = room.board;
  const dirAt = (n: number) => seq[n % seq.length];
  const server = room.moves[room.me] ?? 0;
  const [pos, setPos] = useState(server);
  const [wrong, setWrong] = useState({ n: 0, at: -1 }); // 틀릴 때마다 n을 늘려 흔들기를 다시 건다. at은 틀린 위치
  const [combo, setCombo] = useState(0); // 연속으로 맞힌 수. 화면에만 보여준다
  // 새 판이 시작되면 서버 위치로 맞추고, 서버가 앞서 있으면(다시 연결 등) 따라간다
  useEffect(() => { setPos(server); setCombo(0); setWrong({ n: 0, at: -1 }); }, [room.playing]); // eslint-disable-line react-hooks/exhaustive-deps
  useEffect(() => setPos((p) => Math.max(p, server)), [server]);
  // 보낸 입력이 끊겨 사라지면 화면만 앞서 간다(서버는 위치가 다른 입력을 버린다). 서버가 한동안 안 따라오면 서버 위치로
  useEffect(() => {
    if (pos <= server) return;
    const id = setTimeout(() => setPos(server), 700);
    return () => clearTimeout(id);
  }, [pos, server]);
  const press = (dir: number) => {
    if (!canMove) return;
    onMove(pos * 4 + dir);
    if (dir === dirAt(pos)) {
      setPos(pos + 1);
      setCombo(combo + 1);
      tick(combo);
    } else {
      setWrong((w) => ({ n: w.n + 1, at: pos }));
      setCombo(0);
      thud();
    }
  };
  useArrowKeys(press, canMove);
  const lanes = room.players.flatMap((name, i) => (name === null ? [] : [i]));
  return (
    <div className="arrows-area">
      {room.playing && room.turnMs !== null && <Countdown room={room} ms={room.turnMs} />}
      <div className="arrow-lanes">
        {lanes.map((i) => {
          const mine = i === room.me;
          const at = mine ? pos : room.moves[i] ?? 0;
          const missed = mine && wrong.at === at;
          return (
            <div key={i} className={mine ? 'arrow-lane mine' : 'arrow-lane'} data-heat={mine ? Math.min(3, Math.floor(combo / 10)) : undefined}>
              <div className="arrow-stack">
                {/* 방금 친 것(n < at)은 날아가고, 나머지는 한 칸씩 내려온다 */}
                {Array.from({ length: FLYING + 1 + AHEAD }, (_, k) => at - FLYING + k).filter((n) => n >= 0 && n !== at).map((n) => (
                  <span key={n} className={`arrow dir${dirAt(n)}${n < at ? ' gone' : n === at + 1 ? ' soon' : ''}`}
                    style={{ '--k': n - at, '--dx': DX[dirAt(n)], '--dy': DY[dirAt(n)] } as React.CSSProperties}>
                    <Arrow dir={dirAt(n)} />
                  </span>
                ))}
                {/* key: 같은 방향이 이어지거나 또 틀려도 다시 튄다 */}
                <span key={`${at}:${mine ? wrong.n : 0}`} className={`arrow-target dir${dirAt(at)}${missed ? ' miss' : at > 0 ? ' hit' : ''}`}>
                  <Arrow dir={dirAt(at)} />
                  {missed && <b>-1</b>}
                </span>
                {mine && combo >= 3 && <span key={combo} className="arrow-combo">{combo} 콤보</span>}
              </div>
              <div className="arrow-player">
                <i className={`avatar m${i}`} />
                <span className="title">{room.players[i]}{mine && ' (나)'}</span>
                <span key={room.scores[i] ?? 0} className="meta beat">{room.scores[i] ?? 0}점</span>
              </div>
            </div>
          );
        })}
      </div>
      {canMove && <ArrowPad onPress={press} sideways={room.rules.sideways} />}
      {children}
    </div>
  );
}
