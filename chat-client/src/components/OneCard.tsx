import { useEffect, useState } from 'react';
import type { OneCardTable } from '../hooks/useChat';
import type { BoardProps } from './Board';

/** 원카드: 서버 OneCard의 뽑기·원카드 외치기 동작과 무늬 */
const DRAW = -1;
const CALL = -2;
const SUITS = ['♠', '♥', '♦', '♣'];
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

/** 카드 앞면: 왼쪽 위·오른쪽 아래에 무늬, 가운데에 숫자. 조커(52 흑백, 53 컬러)는 모서리에 별, 가운데에 JOKER */
function Card({ card }: { card: number }) {
  if (card >= JOKER) {
    return (
      <span className={`card joker ${card === JOKER ? 'mono' : 'color'}`} aria-label={card === JOKER ? '흑백 조커' : '컬러 조커'}>
        <span className="corner">★</span>
        <span className="pip">JOKER</span>
        <span className="corner end">★</span>
      </span>
    );
  }
  const suit = Math.floor(card / 13);
  const rank = RANKS[rankOf(card)];
  return (
    <span className={`card${suit === 1 || suit === 2 ? ' red' : ''}`} aria-label={`${SUIT_NAMES[suit]} ${rank}`}>
      <span className="corner">{SUITS[suit]}</span>
      <span className="pip">{rank}</span>
      <span className="corner end">{SUITS[suit]}</span>
    </span>
  );
}

/** 원카드 판: 가운데 더미와 바닥, 아래 내 손패. 낼 수 있는 카드만 떠오르고, 7을 내면 바꿀 무늬를 고른다 */
export default function CardTable({ room, table, canMove, canCall, onMove, children }: BoardProps & { table: OneCardTable; canCall: boolean }) {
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
  return (
    <div className="card-table">
      <div className="felt">
        <div className="piles">
          <div className="pile" aria-label={`남은 카드 ${table.deck}장`}>
            <span className="card back" />
            <small>{table.deck}</small>
          </div>
          {/* key로 카드가 바뀔 때마다 내려앉는 애니메이션을 다시 시작한다 */}
          <div key={table.top + ':' + room.moves.length} className="pile discard"><Card card={table.top} /></div>
        </div>
        <div className="status">
          {changed && (
            <span className={`chip suit${table.suit === 1 || table.suit === 2 ? ' red' : ''}`}>
              {table.suit < 0 ? '아무 무늬' : `${SUITS[table.suit]} ${SUIT_NAMES[table.suit]}`}
            </span>
          )}
          {table.penalty > 0 && <span className="chip attack">공격 +{table.penalty}</span>}
          <span className="chip" title="진행 방향">{table.clockwise ? '↻ 정방향' : '↺ 역방향'}</span>
        </div>
        {table.event && (
          <p className="event"><i className={`swatch m${table.event.seat}`} />{room.players[table.event.seat]} {table.event.text}</p>
        )}
      </div>

      {/* 원카드 버튼은 게임 중 늘 켜져 있어 눈치껏 누른다. 아무도 한 장이 아닐 때 누르면 내가 한 장 벌칙 */}
      {canCall && <button type="button" className="one-call" onClick={() => onMove(CALL)}>원카드!</button>}

      {room.me >= 0 && (
        <div className="hand-sort" role="radiogroup" aria-label="손패 정렬">
          {(Object.keys(SORTS) as Sort[]).map((s) => (
            <button key={s} type="button" role="radio" aria-checked={sort === s}
              onClick={() => { setSort(s); localStorage.setItem(SORT_KEY, s); }}>{SORTS[s]}</button>
          ))}
        </div>
      )}
      {room.me >= 0 ? (
        <div className={canMove ? 'hand my-turn' : 'hand'} aria-label="내 손패">
          {hand.map((card) => (
            <button key={card} type="button" className={playable.has(card) ? 'playable' : undefined}
              disabled={!canMove || !playable.has(card)} onClick={() => play(card)}>
              <Card card={card} />
            </button>
          ))}
        </div>
      ) : (
        <p className="hand-note">관전 중에는 각자의 손패가 보이지 않아요</p>
      )}
      {room.me >= 0 && room.playing && table.counts[room.me] > 0 && (
        <button type="button" className="draw primary" disabled={!canMove} onClick={() => onMove(DRAW)}>
          {table.penalty > 0 ? `${table.penalty}장 먹기` : '한 장 뽑기'}
        </button>
      )}

      {seven !== null && (
        <div className="suit-picker" role="dialog" aria-label="바꿀 무늬">
          <p>어떤 무늬로 바꿀까요?</p>
          <div>
            {SUITS.map((s, i) => (
              <button key={s} type="button" className={i === 1 || i === 2 ? 'red' : undefined} aria-label={SUIT_NAMES[i]}
                onClick={() => { onMove((i + 1) * 100 + seven); setSeven(null); }}>{s}</button>
            ))}
          </div>
          <button type="button" className="plain" onClick={() => setSeven(null)}>취소</button>
        </div>
      )}
      {children}
    </div>
  );
}
