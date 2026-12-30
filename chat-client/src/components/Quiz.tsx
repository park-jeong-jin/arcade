import { useEffect, useRef, useState, type FormEvent } from 'react';
import type { QuizCard, RoomState } from '../hooks/useChat';
import { Countdown } from './Board';

/** 고르는 문제 종류 (서버 Quiz의 상수). 규칙에서는 더해서 쓴다. 롤은 스킬 1 + 칭호 2 + 아이템 4 + 대사 64를 한꺼번에 */
const LOL = 71;
export const QUIZ_KINDS: [number, string][] = [[32, '상식'], [8, '사자성어'], [16, '신조어'], [LOL, '롤']];
const ASK: Record<number, string> = {
  32: '상식 · 정답은?', 8: '이 뜻의 사자성어는?', 16: '이 뜻의 신조어는?',
  1: '롤 · 이 스킬을 쓰는 챔피언은?', 2: '롤 · 이 칭호를 가진 챔피언은?', 4: '롤 · 빈칸에 들어갈 아이템 이름은?', 64: '롤 · 이 대사의 주인공은?',
};

/** 퀴즈: 이번 문제와 힌트, 입력칸. 판정과 힌트를 여는 때는 서버가 정한다 */
export default function Quiz({ room, quiz: q, canPlay, onType, children }: {
  room: RoomState; quiz: QuizCard; canPlay: boolean; onType: (text: string) => void; children: React.ReactNode;
}) {
  const [text, setText] = useState('');
  const inputRef = useRef<HTMLInputElement>(null);
  const leftoverRef = useRef(false); // 정답이 공개될 때 치다 만 답이 그대로 남아 있다
  const revealed = q.answer !== null;
  // 정답이 공개된 동안에도 채팅처럼 계속 칠 수 있다. 다음 문제가 나올 때 치다 만 답은 지우고, 새로 치던 말은 남긴다
  useEffect(() => {
    if (revealed) { leftoverRef.current = true; return; }
    if (leftoverRef.current) setText('');
    if (canPlay) inputRef.current?.focus();
  }, [q.round, revealed, canPlay]);
  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (!canPlay || !text.trim()) return;
    onType(text);
    setText('');
  };
  const missed = !revealed && q.misses > 0;
  return (
    <div className="typing quiz">
      <p className="quiz-ask">{q.round}/{room.rules.rounds} · {ASK[q.kind]}</p>
      <p className="sentence">{q.question}</p>
      <div className="quiz-hint" role="status">
        {revealed ? <strong>{q.answer}</strong>
          : q.blanks === null ? <span>{q.kind === 4 ? '잠시 뒤 초성이 하나씩 열려요' : '잠시 뒤 글자 수가 나와요'}</span>
          : <Blanks text={q.blanks} />}
      </div>
      <form className="type-input" onSubmit={submit}>
        <input ref={inputRef} autoComplete="off" spellCheck={false} maxLength={50} aria-label="답 입력"
          placeholder={!canPlay ? (room.playing ? '관전 중' : '') : revealed ? '다음 문제까지 채팅할 수 있어요' : '답을 입력하고 Enter'}
          disabled={!canPlay} value={text} onChange={(e) => { setText(e.target.value); leftoverRef.current = false; }} />
        {room.playing && !revealed && <Countdown room={room} ms={q.leftMs} />}
      </form>
      {/* key: 같은 안내가 또 나와도 다시 흔든다 */}
      <p key={`${q.round}-${q.misses}`} className={missed ? 'quiz-note miss' : 'quiz-note'} role="status">
        {missed ? '틀렸어요' : !revealed ? null : q.solver < 0 ? '아무도 못 맞혔어요' : `${room.players[q.solver] ?? '(나감)'} +1점`}
      </p>
      {/* 라이엇 팬 프로젝트 정책(Legal Jibber Jabber)이 요구하는 고지 */}
      {(q.kind & LOL) !== 0 && <small className="quiz-legal" lang="en">This quiz was created under Riot Games' "Legal Jibber Jabber" policy using assets owned by Riot Games. Riot Games does not endorse or sponsor this project.</small>}
      {children}
    </div>
  );
}

/** 글자 수 힌트. 안 열린 자리는 밑줄 칸, 열리면 초성, 띄어쓰기에서만 줄이 바뀐다 */
function Blanks({ text }: { text: string }) {
  return (
    <span className="quiz-blanks" role="img" aria-label={`힌트 ${[...text].map((c) => (c === '_' ? '빈칸' : c)).join(' ')}`}>
      {text.split(' ').map((word, w) => (
        <span key={w}>{[...word].map((c, i) => <i key={i} className={c === '_' || /[\p{L}\p{N}]/u.test(c) ? 'cell' : undefined}>{c === '_' ? '' : c}</i>)}</span>
      ))}
    </span>
  );
}
