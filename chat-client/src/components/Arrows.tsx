import { useEffect, useRef, useState } from 'react';
import { Countdown, type BoardProps } from './Board';

// 글자가 아니라 키 자리(code)로 본다. 대문자나 한글 입력 상태(W가 ㅈ)에서도 같다
const ARROW_KEYS: Record<string, number> = { ArrowUp: 0, ArrowRight: 1, ArrowDown: 2, ArrowLeft: 3, KeyW: 0, KeyD: 1, KeyS: 2, KeyA: 3 };
const ARROW_NAMES = ['위', '오른쪽', '아래', '왼쪽'];
const AHEAD = 7; // 줄마다 보여줄 화살표 수

/**
 * 방향키·WASD를 0↑ 1→ 2↓ 3←로 넘긴다. 입력칸·열린 창에서 누른 건 무시한다.
 * 채팅칸이 처음부터 포커스를 갖고 있어서, 움직일 수 있게 되면(active) 입력칸의 포커스를 빼 바로 방향키가 먹게 한다
 */
export function useArrowKeys(onDir: (dir: number) => void, active: boolean) {
  const ref = useRef(onDir);
  ref.current = onDir;
  useEffect(() => {
    const el = document.activeElement;
    if (active && el instanceof HTMLElement && el.matches('input, textarea')) el.blur();
  }, [active]);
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

/**
 * 화살표: 모두 같은 줄(board)을 각자 누른다. 자리마다 한 줄씩, 맨 아래 캐릭터 위로 다음 화살표가 쌓여 있다.
 * 내 줄은 서버를 기다리지 않고 바로 움직인다(판정은 서버 Arrows가 다시 한다). 보낼 때 위치를 같이 보내 늦은 중복은 서버가 버린다
 */
export default function ArrowBoard({ room, canMove, onMove, children }: BoardProps) {
  const seq = room.board;
  const server = room.moves[room.me] ?? 0;
  const [pos, setPos] = useState(server);
  const [wrong, setWrong] = useState({ n: 0, at: -1 }); // 틀릴 때마다 n을 늘려 흔들기를 다시 건다. at 위치에 머무는 동안 빨갛게
  const [combo, setCombo] = useState(0); // 연속으로 맞힌 수. 화면에만 보여준다
  // 새 판이 시작되면 서버 위치로 맞추고, 서버가 앞서 있으면(다시 연결 등) 따라간다
  useEffect(() => { setPos(server); setCombo(0); }, [room.playing]); // eslint-disable-line react-hooks/exhaustive-deps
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
    if (dir === seq[pos % seq.length]) {
      setPos(pos + 1);
      setCombo((c) => c + 1);
    } else {
      setWrong((w) => ({ n: w.n + 1, at: pos }));
      setCombo(0);
    }
  };
  useArrowKeys(press, canMove);
  const lanes = room.players.flatMap((name, i) => (name === null ? [] : [i]));
  return (
    <div className="arrows-area">
      {room.playing && room.turnMs !== null && <Countdown room={room} ms={room.turnMs} />}
      <div className="arrow-lanes">
        {lanes.map((i) => {
          const at = i === room.me ? pos : room.moves[i] ?? 0;
          return (
            <div key={i} className={i === room.me ? 'arrow-lane mine' : 'arrow-lane'}>
              <div className="arrow-stack" key={i === room.me ? wrong.n : 0} data-wrong={i === room.me && wrong.at === pos ? '' : undefined}>
                {/* 방금 친 화살표(at - 1)는 제자리에서 눈 깜짝할 새 사라지고, 나머지는 한 칸씩 내려앉는다 */}
                {Array.from({ length: AHEAD + 2 }, (_, k) => at - 1 + k).filter((n) => n >= 0).map((n) => (
                  <span key={n} className={`arrow dir${seq[n % seq.length]}${n === at ? ' next' : n < at ? ' gone' : ''}`}
                    style={{ '--k': Math.max(0, n - at) } as React.CSSProperties}>
                    <Arrow dir={seq[n % seq.length]} />
                  </span>
                ))}
                {i === room.me && combo >= 3 && <span key={combo} className="arrow-combo">{combo} 콤보</span>}
              </div>
              <div className="arrow-player">
                <i className={`avatar m${i}`} />
                <span className="title">{room.players[i]}{i === room.me && ' (나)'}</span>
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
