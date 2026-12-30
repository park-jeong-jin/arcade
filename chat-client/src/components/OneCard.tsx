import { useEffect, useState } from 'react';
import type { OneCardTable } from '../hooks/useChat';
import { Clock, RoundFlash, type BoardProps } from './Board';
import { Coin, Dots } from './pixels';

/** 원카드: 서버 OneCard의 뽑기·원카드 외치기 동작과 무늬(♠ ♥ ♦ ♣) */
const DRAW = -1;
const CALL = -2;
const SUIT_NAMES = ['스페이드', '하트', '다이아', '클로버'];
const RANKS = ['', 'A', '2', '3', '4', '5', '6', '7', '8', '9', '10', 'J', 'Q', 'K'];
const JOKER = 52;
const rankOf = (card: number) => (card >= JOKER ? 0 : (card % 13) + 1);
/** 손패 정렬. 받은순은 서버가 보낸 순서 그대로, 무늬순은 ♠♣♦♥ 안에서 A~K, 숫자순은 A~K 안에서 ♠♣♦♥. 조커는 언제나 맨 뒤 */
const SORTS = { got: '받은순', suit: '무늬순', rank: '숫자순' } as const;
type Sort = keyof typeof SORTS;
const SORT_KEY = 'onecard-sort';
const SUIT_ORDER = [0, 3, 2, 1]; // 카드 무늬 번호(♠ ♥ ♦ ♣) -> 정렬 위치(♠ ♣ ♦ ♥)
const sortKey = (sort: Sort, card: number) => {
  if (card >= JOKER) return 1000 + card;
  const suit = SUIT_ORDER[Math.floor(card / 13)];
  return sort === 'suit' ? suit * 13 + rankOf(card) : rankOf(card) * 4 + suit;
};

/** 무늬 그림(SUITS 순서)과 조커의 별 */
const PIPS = [
  ['...X...', '..XXX..', '.XXXXX.', 'XXXXXXX', 'XXXXXXX', '...X...', '..XXX..'],
  ['.XX.XX.', 'XXXXXXX', 'XXXXXXX', 'XXXXXXX', '.XXXXX.', '..XXX..', '...X...'],
  ['...X...', '..XXX..', '.XXXXX.', 'XXXXXXX', '.XXXXX.', '..XXX..', '...X...'],
  ['..XXX..', '..XXX..', 'XX.X.XX', 'XXXXXXX', 'XX.X.XX', '...X...', '..XXX..'],
];
const STAR = ['...X...', '...X...', 'XXXXXXX', '.XXXXX.', '..XXX..', '.XX.XX.', '.X...X.'];
const PIP = { X: 'currentColor' };

/** 카드 앞면: 왼쪽 위에 숫자, 아래에 도트 무늬. 조커(52 흑백, 53 컬러)는 별 */
export function Card({ card }: { card: number }) {
  if (card >= JOKER) {
    return <span className={`card joker ${card === JOKER ? 'mono' : 'color'}`} role="img" aria-label={card === JOKER ? '흑백 조커' : '컬러 조커'}><b>조커</b><Dots rows={STAR} colors={PIP} /></span>;
  }
  const suit = Math.floor(card / 13), rank = RANKS[rankOf(card)];
  return <span className={`card${suit === 1 || suit === 2 ? ' red' : ''}`} role="img" aria-label={`${SUIT_NAMES[suit]} ${rank}`}><b>{rank}</b><Dots rows={PIPS[suit]} colors={PIP} /></span>;
}

/** 지금 낼 수 있는 카드 안내. 숫자 뒤의 을/를은 읽는 소리(십, 삼, 육 …)를 따른다 */
function wanted({ top, suit, penalty }: OneCardTable) {
  if (penalty > 0) return `공격 +${penalty}! 공격 카드로 막거나 ${penalty}장 먹기`;
  if (suit < 0) return '아무 카드나 내세요';
  const rank = rankOf(top);
  return rank === 0 ? `${SUIT_NAMES[suit]}를 내세요` : `${SUIT_NAMES[suit]}나 ${RANKS[rank]}${[3, 6, 7, 8, 10].includes(rank) ? '을' : '를'} 내세요`;
}

/**
 * 원카드 판: 초록 천 위에 더미(누르면 뽑기), 바닥 카드, 원카드 버튼, 아래에 내 손패. 낼 수 있는 카드만 떠오르고, 7을 내면 바꿀 무늬를 고른다.
 * auto는 시간이 지나면 벌어질 일, note는 카드를 낼 때가 아닐 때의 안내
 */
export default function CardTable({ room, table, canMove, canCall, onMove, auto, note, children }: BoardProps & { table: OneCardTable; canCall: boolean; auto?: string; note: string | null }) {
  const [seven, setSeven] = useState<number | null>(null); // 무늬를 고르는 중인 7
  useEffect(() => { if (!canMove) setSeven(null); }, [canMove]); // 시간이 끝나 차례가 넘어가면 닫는다
  const [sort, setSort] = useState<Sort>(() => {
    const saved = localStorage.getItem(SORT_KEY); // 고른 정렬은 다음 판에도 쓴다
    return saved !== null && saved in SORTS ? (saved as Sort) : 'got';
  });
  const hand = sort === 'got' ? table.hand : [...table.hand].sort((a, b) => sortKey(sort, a) - sortKey(sort, b));
  const playable = new Set(table.playable);
  const play = (card: number) => (rankOf(card) === 7 ? setSeven(card) : onMove(card));
  const changed = rankOf(table.top) === 7 || table.top >= JOKER; // 무늬를 따로 보여줄 때
  const seated = room.me >= 0 && table.counts[room.me] > 0;
  return (
    <div className="stage one">
      {/* 외치면 누가 외쳤는지, 벌칙이면 누가 받는지 크게 */}
      <RoundFlash n={table.calls} mine={table.event?.seat === room.me} text={table.event ? `${room.players[table.event.seat] ?? ''} ${table.event.text}` : ''} />
      <div className="one-top">
        <span className="tag">{table.clockwise ? '↻ 정방향' : '↺ 역방향'}</span>
        <div className="stage-clock"><Clock room={room} auto={auto} /></div>
        {room.me >= 0 ? (
          <div className="hand-sort" role="radiogroup" aria-label="손패 정렬">
            {(Object.keys(SORTS) as Sort[]).map((s) => (
              <button key={s} type="button" role="radio" aria-checked={sort === s}
                onClick={() => { setSort(s); localStorage.setItem(SORT_KEY, s); }}>{SORTS[s]}</button>
            ))}
          </div>
        ) : <span />}
      </div>
      <div className="one-piles">
        <button type="button" className="one-deck" disabled={!canMove} onClick={() => onMove(DRAW)}>
          <span className="card back" />
          <span className="tag">{canMove ? (table.penalty > 0 ? `${table.penalty}장 먹기` : '한 장 뽑기') : '더미'} · {table.deck}장</span>
        </button>
        <div className="one-discard">
          {/* key로 카드가 바뀔 때마다 내려앉는 애니메이션을 다시 시작한다 */}
          <div key={table.top + ':' + room.moves.length}><Card card={table.top} /></div>
          {changed && <span className={`one-suit${table.suit === 1 || table.suit === 2 ? ' red' : ''}`}>{table.suit < 0 ? '아무 무늬' : <><Dots rows={PIPS[table.suit]} colors={PIP} />{SUIT_NAMES[table.suit]}</>}</span>}
        </div>
        {/* 원카드 버튼은 게임 중 늘 켜져 있어 눈치껏 누른다. 아무도 한 장이 아닐 때 누르면 내가 한 장 벌칙 */}
        {canCall && <button type="button" className="big-button" onClick={() => onMove(CALL)}><Coin tone="red" /><span>원카드!</span></button>}
      </div>
      <p className={`tag one-note${table.penalty > 0 ? ' attack' : canMove ? ' mine' : ''}`} role="status">
        {canMove ? wanted(table) : note ?? (table.penalty > 0 ? `공격 +${table.penalty}` : table.event ? `${room.players[table.event.seat] ?? ''} ${table.event.text}` : '')}
      </p>
      {seated ? (
        <div className={canMove ? 'hand my-turn' : 'hand'} aria-label="내 손패">
          {hand.map((card) => (
            <button key={card} type="button" className={playable.has(card) ? 'playable' : undefined}
              disabled={!canMove || !playable.has(card)} onClick={() => play(card)}>
              <Card card={card} />
            </button>
          ))}
        </div>
      ) : <p className="hand-note">{room.me < 0 && '관전 중에는 각자의 손패가 보이지 않아요'}</p>}

      {seven !== null && (
        <div className="suit-picker" role="dialog" aria-label="바꿀 무늬">
          <p>어떤 무늬로 바꿀까요?</p>
          <div>
            {SUIT_NAMES.map((name, i) => (
              <button key={name} type="button" className={i === 1 || i === 2 ? 'red' : undefined} aria-label={name}
                onClick={() => { onMove((i + 1) * 100 + seven); setSeven(null); }}><Dots rows={PIPS[i]} colors={PIP} /></button>
            ))}
          </div>
          <button type="button" className="plain" onClick={() => setSeven(null)}>취소</button>
        </div>
      )}
      {children}
    </div>
  );
}
