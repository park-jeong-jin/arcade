import { useEffect, useRef, useState, type FormEvent } from 'react';
import type { QuizCard, RoomState } from '../hooks/useChat';
import { Countdown } from './Board';

/** 고르는 문제 종류 (서버 Quiz의 상수). 규칙에서는 더해서 쓴다. 롤은 스킬 1 + 칭호 2 + 아이템 4를 한꺼번에 */
export const QUIZ_KINDS: [number, string][] = [[32, '상식'], [8, '사자성어'], [16, '신조어'], [7, '롤']];
const ASK: Record<number, string> = {
  32: '상식 · 정답은?', 8: '이 뜻의 사자성어는?', 16: '이 뜻의 신조어는?',
  1: '롤 · 이 스킬의 이름은?', 2: '롤 · 이 칭호를 가진 챔피언은?', 4: '롤 · 이 아이템의 가격은?',
};

/** 퀴즈: 이번 문제와 힌트, 입력칸. 판정과 힌트를 여는 때는 서버가 정한다 */
export default function Quiz({ room, quiz: q, canPlay, onType, children }: {
  room: RoomState; quiz: QuizCard; canPlay: boolean; onType: (text: string) => void; children: React.ReactNode;
}) {
  const [text, setText] = useState('');
  const inputRef = useRef<HTMLInputElement>(null);
  const open = canPlay && q.answer === null;
  const price = q.kind === 4;
  useEffect(() => {
    setText('');
    if (open) inputRef.current?.focus();
  }, [q.round, open]);
  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (!open || !text.trim()) return;
    onType(text);
    setText('');
  };
  const missed = q.answer === null && q.misses > 0;
  return (
    <div className="typing quiz">
      <p className="quiz-ask">{q.round}/{room.rules.rounds} · {ASK[q.kind]}</p>
      <p className="sentence">{q.question}</p>
      <div className="quiz-hint" role="status">
        {q.answer !== null ? <strong>{price ? `${Number(q.answer).toLocaleString()}골드` : q.answer}</strong>
          : q.blanks === null ? <span>잠시 뒤 글자 수가 나와요</span>
          : <Blanks text={q.blanks} />}
      </div>
      <form className="type-input" onSubmit={submit}>
        <input ref={inputRef} autoComplete="off" spellCheck={false} maxLength={50} aria-label="답 입력" inputMode={price ? 'numeric' : undefined}
          placeholder={!canPlay ? (room.playing ? '관전 중' : '') : q.answer !== null ? '다음 문제를 기다리는 중…' : '답을 입력하고 Enter'}
          disabled={!open} value={text} onChange={(e) => setText(e.target.value)} />
        {room.playing && q.answer === null && <Countdown room={room} ms={q.leftMs} />}
      </form>
      {/* key: 같은 안내가 또 나와도 다시 흔든다 */}
      <p key={`${q.round}-${q.misses}`} className={missed ? 'quiz-note miss' : 'quiz-note'} role="status">
        {missed ? '틀렸어요' : q.answer === null ? null : q.solver < 0 ? '아무도 못 맞혔어요' : `${room.players[q.solver] ?? '(나감)'} +1점`}
      </p>
      {/* 라이엇 팬 프로젝트 정책(Legal Jibber Jabber)이 요구하는 고지 */}
      {q.kind < 8 && <small className="quiz-legal" lang="en">This quiz was created under Riot Games' "Legal Jibber Jabber" policy using assets owned by Riot Games. Riot Games does not endorse or sponsor this project.</small>}
      {children}
    </div>
  );
}

/** 글자 수 힌트. 안 열린 글자는 밑줄 칸, 띄어쓰기에서만 줄이 바뀐다 */
function Blanks({ text }: { text: string }) {
  return (
    <span className="quiz-blanks" role="img" aria-label={`힌트 ${[...text].map((c) => (c === '_' ? '빈칸' : c)).join(' ')}`}>
      {text.split(' ').map((word, w) => (
        <span key={w}>{[...word].map((c, i) => <i key={i} className={c === '_' || /[\p{L}\p{N}]/u.test(c) ? 'cell' : undefined}>{c === '_' ? '' : c}</i>)}</span>
      ))}
    </span>
  );
}
