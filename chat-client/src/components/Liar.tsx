import { useEffect, useState, type FormEvent } from 'react';
import type { LiarCard } from '../hooks/useChat';
import { Clock, nameOf, RoundMarks, type BoardProps } from './Board';
import { Dots, Face } from './pixels';

const MAX_LINE = 60; // 서버 Liar.MAX_LINE
const TAIL = ['KKWWWWKK', '.KWWWWK.', '..KWWK..', '...KK...'], CHECK = ['.......X', '......XX', 'X....XX.', 'XX..XX..', '.XXXX...', '..XX....'];

/**
 * 라이어 게임: 무대 위에 사람마다 자리 하나. 한 말이 그 사람 위에 말풍선으로 쌓이고 투표도 그 자리에서 한다.
 * 셋까지는 크게 한 줄, 넷부터는 세 명씩 두 층(.tiers). 내 제시어만 오고 라이어는 공개할 때 온다
 */
export default function LiarBoard({ room, card: c, canMove, onMove, onType, children }: BoardProps & { card: LiarCard; onType: (text: string) => void }) {
  const [text, setText] = useState('');
  useEffect(() => setText(''), [c.round, c.phase, c.lines.length]); // 거절되면(제시어가 들어감) 고쳐 쓰게 그대로 남는다
  const { reveal: r } = c;
  const name = (seat: number) => nameOf(room, seat);
  const mine = canMove && room.turn === room.me;
  const guessing = c.phase === 'GUESS', voting = c.phase === 'VOTE';
  const seats = room.players.flatMap((n, i) => (n === null ? [] : [i]));
  const voters = seats.filter((i) => room.quit[i] === null);
  const spot = r ? r.liar : room.playing ? room.turn : -1; // 조명을 받는 자리
  const votesFor = (seat: number) => (r ? seats.filter((i) => r.votes[i] === seat) : []);
  const void_ = r !== null && r.gains.every((g) => g === 0); // 라이어가 나가 무효
  const label = voting ? `투표 ${voters.filter((i) => c.voted[i]).length}/${voters.length}` : guessing ? '제시어 맞히기' : undefined;
  const sub = r ? (r.decoy ? `라이어의 제시어는 ${r.decoy}` : '이번 제시어')
    : guessing ? (c.liar ? '맞히면 1점을 얻어요' : '라이어가 맞히면 라이어가 1점')
    : c.liar ? '들키지 않게 아는 척하세요' : c.word === null ? '라운드가 끝나면 나와요'
    : room.rules.foolLiar ? '나만 다른 제시어일 수도 있어요' : '라이어 몰래 설명하세요';
  const hint = !room.playing ? '게임 끝'
    : r ? [r.guess !== null && `${name(r.liar)}님의 답 "${r.guess}" ${r.gains[r.liar] > 0 ? '정답!' : '땡!'}`, ...seats.filter((i) => r.gains[i] > 0).map((i) => `${name(i)} +${r.gains[i]}점`)].filter(Boolean).join(' · ')
    : voting ? (!canMove ? '누가 라이어일까요?' : c.vote < 0 ? '누가 라이어일까요? 채팅으로 얘기해 보고 고르세요' : '모두 고를 때까지 바꿀 수 있어요')
    : guessing ? `${name(room.turn)}님이 제시어를 맞히는 중…` : `${name(room.turn)}님이 설명하는 중…`;
  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (mine && text.trim()) onType(text);
  };
  return (
    <div className={`stage liar${seats.length > 3 ? ' tiers' : ''}`}>
      <div className="liar-top">
        <div className={c.liar && !r ? 'liar-word me' : 'liar-word'}>
          <small>주제 · {c.topic}</small>
          <strong>{r ? r.word : c.liar ? '당신은 라이어!' : c.word ?? '???'}</strong>
          <span>{sub}</span>
        </div>
        {r ? (
          <div className="liar-banner" role="status">
            <strong>라이어는 {name(r.liar)}!</strong>
            <span>{void_ ? '나가서 이번 라운드는 무효예요' : r.caught ? `${votesFor(r.liar).length}표를 받아 잡혔어요` : '못 잡았어요'}</span>
          </div>
        ) : <div className="stage-clock"><Clock room={room} label={label} own={voting ? canMove && c.vote < 0 : undefined} /></div>}
        <RoundMarks past={c.past.map((seat) => [seat])} total={room.rules.rounds} what="그 라운드의 라이어" />
      </div>
      {c.again && !r && !guessing && <p className="liar-again">동점이라 한 바퀴 더!</p>}
      <ol className="liar-seats" aria-label="설명">
        {seats.map((i) => {
          const lines = c.lines.filter((l) => l.seat === i);
          return (
            <li key={i} className={i === spot ? 'spot' : undefined}>
              <div className="liar-said">
                {lines.map((l, k) => <p key={k} className={`${k < lines.length - 1 ? 'old' : ''}${l.text ? '' : ' none'}`}>{l.text || '말하지 못했어요'}</p>)}
                {lines.length > 0 && <Dots className="liar-tail" rows={TAIL} colors={{ K: '#191f28', W: '#fff' }} />}
              </div>
              <Face seat={i} mood={r?.liar === i ? 'mask' : 'smile'} />
              <strong className="liar-name" title={name(i)}><span>{name(i)}{i === room.me && ' (나)'}</span>{voting && c.voted[i] && <span role="img" aria-label="투표함"><Dots rows={CHECK} colors={{ X: '#15803d' }} /></span>}</strong>
              <div className="liar-act">
                {r ? <span className="liar-votes">{votesFor(i).length > 0 ? <>받은 표 {votesFor(i).map((v) => <i key={v} className={`swatch m${v}`} role="img" aria-label={name(v)} title={name(v)} />)}</> : '받은 표 없음'}</span>
                  : room.quit[i] !== null ? <span>기권</span>
                  : voting && canMove && (i === room.me ? <span>나에게는 투표할 수 없어요</span>
                    : <button type="button" className={c.vote === i ? 'primary' : 'plain'} aria-pressed={c.vote === i} aria-label={`${name(i)}, 라이어 같아요`} onClick={() => onMove(i)}>라이어 같아요</button>)}
              </div>
            </li>
          );
        })}
        {/* 두 층일 때 빈자리에도 마룻바닥이 이어지게 */}
        {seats.length > 3 && Array.from({ length: 6 - seats.length }, (_, k) => <li key={`empty${k}`} className="empty" aria-hidden="true" />)}
      </ol>
      <div className="liar-foot">
        {mine && !r ? (
          <form onSubmit={submit}>
            <input autoFocus autoComplete="off" spellCheck={false} maxLength={MAX_LINE} aria-label={guessing ? '제시어 맞히기' : '한 줄 설명'}
              placeholder={guessing ? '제시어는 무엇일까요?' : '제시어는 빼고 설명하세요'} value={text} onChange={(e) => setText(e.target.value)} />
            <button type="submit" className="primary" disabled={!text.trim()}>{guessing ? '맞히기' : '말하기'}</button>
          </form>
        ) : <p role="status">{hint}</p>}
      </div>
      {children}
    </div>
  );
}
