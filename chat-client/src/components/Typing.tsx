import { useEffect, useRef, useState } from 'react';
import type { RoomState } from '../hooks/useChat';
import { Countdown, RoundFlash } from './Board';

/** 타자 대결 문장의 글자 사이에 서버가 끼워 둔 폭 없는 문자 (서버 Typing.HIDDEN) */
const HIDDEN = '\u2060';

/** 타자 대결: 이번 문장(문제)과 입력칸. 판정은 서버가 한다 */
export default function Sentence({ room, canType, onType, children }: {
  room: RoomState; canType: boolean; onType: (text: string) => void; children: React.ReactNode;
}) {
  const math = room.game === 'MATH';
  const [value, setValue] = useState('');
  const [wrong, setWrong] = useState(false); // 오타로 막혔다. 흔들기가 끝나면 다시 false
  const [missed, setMissed] = useState(false); // 암산: 틀린 답을 냈다. 다시 고치기 시작하면 false
  const pendingRef = useRef(false); // 한글 조합 중에 Enter를 눌렀다: 조합이 끝나면 제출한다
  // 이번 라운드에 정답을 보냈다. 맥 크롬은 조합 중 Enter에 keydown을 두 번(조합 중, 조합 끝) 보내서 한 번만 보내게 막는다
  const sentRef = useRef(false);
  const inputRef = useRef<HTMLInputElement>(null);
  const round = room.moves.length;
  const prompt = room.prompt ?? '';
  const sentence = prompt.replaceAll(HIDDEN, '');
  const expected = math ? solve(sentence) : sentence;
  useEffect(() => {
    setValue('');
    setWrong(false);
    setMissed(false);
    pendingRef.current = false;
    sentRef.current = false;
    if (canType) inputRef.current?.focus();
  }, [round, canType]);
  // 친 글자를 같은 자리의 글자와 하나씩 비교해 맞으면 초록, 틀리면 빨강.
  // 마지막 글자는 한글 조합 중(ㄱ → 가 → 각)일 수 있어서, 조합이 끝나 다음 글자로 넘어가기 전까지는 칠하지 않는다
  const color = (n: number) => {
    if (math) return undefined; // 암산은 식과 답이 달라 글자를 맞춰 볼 수 없다
    if (n === value.length - 1 && sentence.startsWith(value.slice(0, -1)) && sentence[n] !== value[n]) return 'next';
    if (n < value.length) return value[n] === sentence[n] ? 'done' : 'typo';
    return n === value.length && canType ? 'next' : undefined;
  };
  const typo = [...sentence].some((_, n) => color(n) === 'typo');
  const submit = (text: string) => {
    if (!canType || sentRef.current || !text.trim()) return;
    if (text.trim().replace(/\s+/g, ' ') !== expected) {
      setWrong(true); // 틀리면 보내지 않는다. 판정은 어차피 서버가 다시 한다
      setMissed(true);
      return;
    }
    sentRef.current = true;
    onType(text);
  };
  // 보여주는 문장은 숨은 문자를 그대로 두어 복사해도 서버가 알아채게 하고, 색만 깨끗한 문장의 위치로 칠한다
  let at = 0;
  const chars = [...prompt].map((c, k) => (c === HIDDEN ? c : <span key={k} className={color(at++)}>{c}</span>));
  return (
    <div className="typing">
      <ScoreTrack room={room} />
      {/* 복사를 막는 건 여기서, 붙여넣은 문장을 거절하는 건 서버에서 */}
      <p className={math ? 'sentence math' : 'sentence'} onCopy={(e) => e.preventDefault()}>
        {chars}{math && room.prompt && ' = ?'}
      </p>
      {/* 제출은 Enter로만. 한글 조합 중에 누른 Enter는 조합이 끝난 뒤(compositionend) 입력칸의 실제 값으로 보낸다.
          상태(value)는 마지막 글자가 아직 안 들어왔을 수 있어서 쓰지 않는다 */}
      <div className="type-input">
        <input ref={inputRef} className={wrong ? 'wrong' : undefined} autoComplete="off" spellCheck={false}
          maxLength={200} aria-label={math ? '답 입력' : '문장 입력'} inputMode={math ? 'numeric' : undefined}
          placeholder={canType ? `${math ? '답을' : '여기에'} 입력하고 Enter` : room.playing ? '관전 중' : ''}
          disabled={!canType} value={value} onChange={(e) => { setValue(e.target.value); setMissed(false); }}
          onKeyDown={(e) => {
            if (e.key !== 'Enter') return;
            e.preventDefault();
            if (e.nativeEvent.isComposing) pendingRef.current = true;
            else submit(e.currentTarget.value);
          }}
          onCompositionEnd={(e) => {
            if (!pendingRef.current) return;
            pendingRef.current = false;
            submit(e.currentTarget.value);
          }}
          onAnimationEnd={() => setWrong(false)}
          onPaste={(e) => e.preventDefault()} onDrop={(e) => e.preventDefault()} />
        {room.playing && room.turnMs !== null && <Countdown room={room} ms={room.turnMs} />}
      </div>
      {/* 쉬는 시간 없이 다음 문제가 나오니, 결과는 문제를 가리지 않게 입력칸 아래 줄에 띄운다 */}
      <div className="type-note">
        {math ? missed && <p className="type-hint">틀렸어요. 다시 계산해보세요</p>
          : (wrong || typo) && <p className="type-hint">오타가 있어요. 빨간 글자를 고쳐주세요</p>}
        {/* 라운드마다 먼저 친 사람(moves). 암산은 답까지 */}
        <RoundFlash n={round} mine={room.moves[round - 1] === room.me}
          text={`${room.moves[round - 1] >= 0 ? `${room.players[room.moves[round - 1]] ?? '(나감)'} +1점` : '시간 끝'}${math && room.answer ? ` · ${room.answer}` : ''}`} />
      </div>
      {children}
    </div>
  );
}

/**
 * 암산 문제("37 × 6")의 답. 틀린 답을 서버에 보내기 전에 걸러 흔들어 주려고 쓰고, 맞았는지는 서버가 다시 판정한다.
 * ponytail: 답을 화면에서 계산할 수 있으니 마음먹으면 자동으로 풀 수 있다. 계산기를 켜는 것과 다르지 않아 막지 않는다
 */
function solve(question: string) {
  const [a, op, b] = question.split(' ');
  const x = Number(a), y = Number(b);
  return String(op === '+' ? x + y : op === '\u2212' ? x - y : op === '\u00d7' ? x * y : x / y);
}

/** 타자·암산 대결 점수판: 0점부터 목표 점수까지 한 줄 위에 각자의 위치. 같은 점수면 위로 쌓는다 */
function ScoreTrack({ room }: { room: RoomState }) {
  const target = room.rules.rounds;
  const stacked = new Map<number, number>(); // 점수 -> 지금까지 쌓인 사람 수
  const runners = room.players.flatMap((name, i) => {
    if (name === null) return [];
    const score = Math.min(room.scores[i] ?? 0, target);
    const row = stacked.get(score) ?? 0;
    stacked.set(score, row + 1);
    return [{ name, i, score, row }];
  });
  const rows = Math.max(1, ...stacked.values());
  return (
    <div className="score-track" style={{ '--rows': rows } as React.CSSProperties}
      aria-label={`점수: ${runners.map((r) => `${r.name} ${r.score}점`).join(', ')} / 목표 ${target}점`}>
      {runners.map((r) => (
        <span key={r.i} className="runner" style={{ left: `${(r.score / target) * 100}%`, '--row': r.row } as React.CSSProperties}
          title={`${r.name} ${r.score}점`}>
          <i className={`swatch m${r.i}`} />{r.name}
        </span>
      ))}
      <div className="rail">
        {Array.from({ length: target + 1 }, (_, n) => <small key={n} style={{ left: `${(n / target) * 100}%` }}>{n === target ? `🏁 ${n}` : n}</small>)}
      </div>
    </div>
  );
}
