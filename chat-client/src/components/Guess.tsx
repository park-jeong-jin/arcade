import { useEffect, useRef, useState } from 'react';
import type { BoardProps } from './Board';

/** 추측 게임(숫자야구, 업다운): 기록과 입력창. 판정은 서버가 하고, 잘못된 입력도 서버가 거절해 오류로 알려준다 */
export default function Guesses({ room, canMove, onMove, children }: BoardProps) {
  const listRef = useRef<HTMLOListElement>(null);
  const [value, setValue] = useState('');
  const baseball = room.game === 'BASEBALL';
  const n = room.rules.digits;
  const input = baseball
    ? { pattern: `[0-9]{${n}}`, maxLength: n, placeholder: `숫자 ${n}개`, help: `0~9 중 서로 다른 숫자 ${n}개. 먼저 ${n}S를 내면 이겨요`, hit: `${n}S` }
    : { pattern: '[1-9][0-9]?|100', maxLength: 3, placeholder: '1~100', help: '1~100 중 하나. UP/DOWN을 보고 먼저 맞히면 이겨요', hit: '정답' };
  useEffect(() => {
    listRef.current?.lastElementChild?.scrollIntoView({ block: 'nearest' });
  }, [room.moves.length]);
  // 업다운: 지금까지의 UP/DOWN으로 좁혀진 범위
  let lo = 1, hi = 100;
  room.moves.forEach((g, i) => {
    if (room.results[i] === 'UP') lo = Math.max(lo, g + 1);
    if (room.results[i] === 'DOWN') hi = Math.min(hi, g - 1);
  });
  const callClass = (r: string) => r === input.hit ? 'call hit' : r === 'UP' ? 'call up' : r === 'DOWN' ? 'call down' : 'call';
  return (
    <div className="baseball">
      {!baseball && room.moves.length > 0 && room.playing && (
        <div className="range" aria-label={`남은 범위 ${lo}~${hi}`}>
          <span style={{ left: `${lo - 1}%`, width: `${Math.max(1, hi - lo + 1)}%` }} />
          <small>1</small><b>{lo === hi ? lo : `${lo} ~ ${hi}`}</b><small>100</small>
        </div>
      )}
      <div className="guess-main">
        <div className="guess-log">
          <ol ref={listRef}>
            {room.moves.map((guess, i) => (
              <li key={i}>
                <i className={`swatch m${room.movers[i]}`} />
                <span className="who">{room.players[room.movers[i]] ?? '(나감)'}</span>
                <b>{baseball ? String(guess).padStart(n, '0') : guess}</b>
                <span className={callClass(room.results[i])}>{room.results[i] === 'UP' ? '▲ UP' : room.results[i] === 'DOWN' ? '▼ DOWN' : room.results[i]}</span>
              </li>
            ))}
            {room.moves.length === 0 && <li className="empty">{input.help}</li>}
          </ol>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              if (!canMove) return;
              onMove(Number(value));
              setValue('');
            }}
          >
            <input name="guess" inputMode="numeric" autoComplete="off" required pattern={input.pattern} maxLength={input.maxLength}
              placeholder={input.placeholder} aria-label="추측할 숫자" disabled={!room.playing}
              value={value} onChange={(e) => setValue(e.target.value.replace(/\D/g, ''))} />
            {/* 차례가 아니어도 미리 입력해 둘 수 있고, 던지기만 내 차례에 된다 */}
            <button type="submit" className="primary" disabled={!canMove}>{canMove || !room.playing ? '던지기' : '차례 기다리는 중'}</button>
          </form>
        </div>
        {/* 키보드 없이 누르는 숫자판. 숫자야구는 이미 넣은 숫자를 막는다 */}
        <div className="keypad" role="group" aria-label="숫자판">
          {[1, 2, 3, 4, 5, 6, 7, 8, 9, 0].map((d) => (
            <button key={d} type="button" className={d === 0 ? 'zero' : undefined}
              disabled={!room.playing || value.length >= input.maxLength || (baseball && value.includes(String(d)))}
              onClick={() => setValue(value + d)}>{d}</button>
          ))}
          <button type="button" className="back" aria-label="지우기" disabled={!room.playing || !value}
            onClick={() => setValue(value.slice(0, -1))}>⌫</button>
        </div>
      </div>
      {children}
    </div>
  );
}
