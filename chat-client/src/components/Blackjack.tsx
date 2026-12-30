import type { BlackjackTable } from '../hooks/useChat';
import { Clock, type BoardProps } from './Board';
import { Card } from './OneCard';
import { Coin, type Tone } from './pixels';

/** 서버 Blackjack의 BETS와 두는 수 */
const BETS: [number, Tone][] = [[10, 'blue'], [20, 'red'], [50, 'b']];
const HIT = -1, STAND = -2, DOUBLE = -3;
/** 서버 Blackjack.DRAW_MS. 결과가 나올 때 딜러 카드를 한 장씩 뒤집는 간격 */
export const DRAW_MS = 600;
const OUTCOMES = { BLACKJACK: '블랙잭!', WIN: '이겼어요', PUSH: '비겼어요', LOSE: '졌어요', BUST: '넘겼어요' };
type Hand = BlackjackTable['hands'][number];

/** 건 칩을 옆에서 본 더미. 열 개에 한 겹, 여덟 겹까지 */
const Bet = ({ n }: { n: number }) => (
  <span className="bj-bet"><span aria-hidden="true">{Array.from({ length: Math.min(8, Math.max(1, Math.floor(n / 10))) }, (_, i) => <i key={i} />)}</span>{n}칩</span>
);

/** 블랙잭: 야추와 같은 초록 천. 위에 딜러, 가운데 크게 내 패, 양옆에 다른 사람. 첫 장을 보고 모두 동시에 걸고 받는다. 계산은 서버 Blackjack이 한다 */
export default function BlackjackBoard({ room, table: t, canMove, onMove, children }: BoardProps & { table: BlackjackTable }) {
  const settled = t.phase === 'SETTLE';
  // 딜러의 둘째 카드부터 차례로 뒤집고, 결과는 다 뒤집은 뒤에 보인다
  const flip = (i: number) => (settled && i > 0 ? { animationDelay: `${(i - 1) * DRAW_MS}ms` } : undefined);
  const after = settled ? { animationDelay: `${(t.dealer.length - 1) * DRAW_MS}ms` } : undefined;
  const me = room.me >= 0 ? t.hands[room.me] : undefined;
  const chips = room.scores[room.me] ?? 0;
  const others = room.players.flatMap((name, i) => (name === null || i === room.me ? [] : [i]));
  const half = Math.ceil(others.length / 2);
  const betting = canMove && !!me && !me.out && t.phase === 'BET' && me.bet === 0, acting = canMove && !!me && t.phase === 'PLAY' && !me.done;

  const seat = (i: number) => {
    const h: Hand = t.hands[i];
    const quit = room.quit[i] !== null;
    return (
      <li key={i} className={`${i === room.me ? 'mine' : ''}${h.total > 21 ? ' bust' : ''}`}>
        <strong className="bj-who"><i className={`swatch m${i}`} />{room.players[i]}{i === room.me && ' (나)'}</strong>
        {h.cards.length > 0 ? (
          <div className="bj-cards">
            {h.cards.map((card) => <span key={`${t.round} ${card}`} className="bj-card"><Card card={card} /></span>)}
            {t.phase === 'BET' && i === room.me && <span className="bj-slot">{betting && <>얼마를<br />걸까요?</>}</span>}
          </div>
        )
          : <div className="bj-empty">{h.out && !quit && '탈락'}</div>}
        <div className="bj-info">
          {t.phase !== 'BET' && h.total > 0 && <b>{h.total}</b>}
          {h.outcome ? <span className={`bj-outcome bj-late ${h.gain > 0 ? 'up' : h.gain < 0 ? 'down' : ''}`} style={after}>{OUTCOMES[h.outcome]}{h.gain !== 0 && ` ${h.gain > 0 ? '+' : '−'}${Math.abs(h.gain)}`}</span>
            : h.bet > 0 && <Bet n={h.bet} />}
        </div>
        {i !== room.me && <small>{quit ? '기권' : h.out ? '탈락' : settled || !room.playing ? '' : t.phase === 'BET' ? (h.bet > 0 ? '걸었어요' : '고민 중…') : h.total > 21 ? '넘겼어요' : h.done ? '멈췄어요' : '받는 중…'}</small>}
      </li>
    );
  };
  const hint = !room.playing ? '' : settled ? (t.round < room.rules.rounds ? '곧 다음 판이 시작돼요' : '마지막 판이 끝났어요')
    : me?.out && canMove ? '칩이 다 떨어졌어요. 끝날 때까지 구경해요'
    : me && canMove && me.total > 21 ? '21을 넘겨서 졌어요. 딜러가 넘겨도 못 돌려받아요' // 먼저 넘긴 쪽이 진다
    : me && canMove ? '다른 사람을 기다리는 중…' : t.phase === 'BET' ? '모두 거는 중…' : '모두 받는 중…';
  return (
    <div className="stage blackjack">
      <div className="bj-top">
        <div className="stage-clock">{!settled && <Clock room={room} label={t.phase === 'BET' ? '칩 걸기' : '카드 받기'} own={betting || acting} />}</div>
        <div className="bj-dealer">
          <div><strong>딜러</strong>{t.dealerTotal > 0 && <b key={t.phase} className={settled ? 'bj-late' : undefined} style={after}>{t.dealerTotal}</b>}</div>
          <div className="bj-cards">
            {t.dealer.length === 0 ? <><i className="bj-slot" /><i className="bj-slot" /></> : t.dealer.map((card, i) => (
              <span key={`${t.round} ${card}`} className="bj-card" style={flip(i)}>
                {card < 0 ? <span className="card back" role="img" aria-label="덮인 카드" /> : <Card card={card} />}
              </span>
            ))}
          </div>
        </div>
        <span className="bj-round">{t.round}번째 판 / {room.rules.rounds}</span>
      </div>
      <div className={others.length > 2 ? 'bj-table many' : 'bj-table'}>
        <ul>{others.slice(0, half).map(seat)}</ul>
        {me && <ul className="bj-me">{seat(room.me)}</ul>}
        <ul>{others.slice(half).map(seat)}</ul>
      </div>
      <div className="bj-foot">
        {betting ? (
          <div className="bj-chips" role="group" aria-label="칩 걸기">
            {BETS.filter(([n]) => n < chips).map(([n, tone]) => <button key={n} type="button" onClick={() => onMove(n)}><span><Coin tone={tone} /><b>{n}</b></span>{n}칩</button>)}
            <button type="button" onClick={() => onMove(chips)}><span className="gold"><Coin tone="gold" /><b>올인</b></span>{chips}칩 전부</button>
          </div>
        ) : acting ? (
          <div className="bj-actions" role="group" aria-label="카드 받기">
            <button type="button" className="primary" onClick={() => onMove(HIT)}>받기</button>
            <button type="button" className="plain" onClick={() => onMove(STAND)}>멈추기</button>
            <button type="button" className="plain" disabled={me.cards.length !== 2 || me.bet * 2 > chips} title="건 칩을 두 배로 하고 한 장만 더 받아요" onClick={() => onMove(DOUBLE)}>더블 {me.bet * 2}칩</button>
          </div>
        ) : <p role="status">{hint}</p>}
      </div>
      {children}
    </div>
  );
}
