import { useState, type ReactNode } from 'react';
import { GAMES, type GameType } from '../hooks/useChat';

const W = '#fff';
/** 게임 아이콘. 24x24 SVG, 색은 currentColor(게임 고유색) */
const ICONS: Record<GameType, ReactNode> = {
  OMOK: <>
    <path d="M4 8h16M4 16h16M8 4v16M16 4v16" strokeWidth={1.2} opacity={0.5} />
    <circle cx={8} cy={8} r={3} fill="currentColor" />
    <circle cx={16} cy={8} r={3} fill="currentColor" />
    <circle cx={16} cy={16} r={3} fill={W} />
  </>,
  TICTACTOE: <>
    <path d="M9 3v18M15 3v18M3 9h18M3 15h18" strokeWidth={1.2} opacity={0.5} />
    <path d="M4.5 4.5l3 3M7.5 4.5l-3 3M16.5 16.5l3 3M19.5 16.5l-3 3" />
    <circle cx={12} cy={12} r={1.8} />
  </>,
  OTHELLO: <>
    <rect x={3} y={3} width={18} height={18} rx={2} strokeWidth={1.2} opacity={0.5} />
    <path d="M12 3v18M3 12h18" strokeWidth={1.2} opacity={0.5} />
    <circle cx={7.5} cy={7.5} r={2.8} fill="currentColor" />
    <circle cx={16.5} cy={16.5} r={2.8} fill="currentColor" />
    <circle cx={16.5} cy={7.5} r={2.8} fill={W} />
    <circle cx={7.5} cy={16.5} r={2.8} fill={W} />
  </>,
  DOTS: <>
    <path d="M5 5h7v7H5z" fill="currentColor" fillOpacity={0.25} />
    <path d="M12 12h7v7" />
    {[5, 12, 19].flatMap((y) => [5, 12, 19].map((x) => <circle key={`${x}${y}`} cx={x} cy={y} r={1.5} fill="currentColor" stroke="none" />))}
  </>,
  BASEBALL: <>
    <circle cx={12} cy={12} r={9} fill={W} />
    <path d="M7 4.6c2.4 2.4 2.4 12.4 0 14.8M17 4.6c-2.4 2.4-2.4 12.4 0 14.8" strokeWidth={1.4} />
  </>,
  UPDOWN: <path d="M8 20V5M4 9l4-4 4 4M16 4v15M12 15l4 4 4-4" />,
  DRAW: <>
    <path d="M15 4l5 5L10 19H5v-5z" fill={W} />
    <path d="M13 6l5 5" />
    <path d="M3 22h7" strokeWidth={1.4} opacity={0.5} />
  </>,
  BINGO: <>
    <rect x={3} y={3} width={18} height={18} rx={2} strokeWidth={1.2} opacity={0.5} />
    <path d="M9 3v18M15 3v18M3 9h18M3 15h18" strokeWidth={1.2} opacity={0.5} />
    <path d="M5 5l14 14" strokeWidth={2.2} />
  </>,
  TYPING: <>
    <rect x={2} y={6} width={20} height={12} rx={2} fill={W} />
    <path d="M6 10h.01M10 10h.01M14 10h.01M18 10h.01M8 14h8" strokeWidth={2.2} />
  </>,
  MATH: <path d="M7 4v6M4 7h6M14 7h6M4.5 14.5l5 5M9.5 14.5l-5 5M14 15.5h6M14 18.5h6" />,
  ONECARD: <>
    <rect x={3.5} y={5} width={10} height={14} rx={1.5} fill={W} transform="rotate(-12 8.5 12)" />
    <g transform="rotate(8 15 12)">
      <rect x={10} y={4.5} width={10} height={15} rx={1.5} fill={W} />
      <path d="M15 9l2.2 3-2.2 3-2.2-3z" fill="currentColor" stroke="none" />
    </g>
  </>,
  REACTION: <>
    <circle cx={12} cy={12} r={8.5} strokeWidth={1.4} opacity={0.5} />
    <circle cx={12} cy={12} r={4.5} fill="currentColor" fillOpacity={0.25} />
    <path d="M12 1.5v4M12 18.5v4M1.5 12h4M18.5 12h4" strokeWidth={1.4} />
  </>,
  SHELL: <>
    <path d="M5 10.5h14a7 7 0 0 1-14 0z" fill="currentColor" fillOpacity={0.25} />
    <path d="M4 10.5c0-3.5 3.6-5.5 8-5.5s8 2 8 5.5zM12 5V2.5" strokeWidth={1.4} />
  </>,
  TERRITORY: <>
    <rect x={3.5} y={3.5} width={17} height={17} rx={2} strokeWidth={1.4} />
    <path d="M3.5 12H12V3.5" strokeWidth={1.4} />
    <rect x={3.5} y={3.5} width={8.5} height={8.5} fill="currentColor" fillOpacity={0.25} stroke="none" />
    <path d="M12 20.5V15h8.5" strokeWidth={1.4} strokeDasharray="2 1.6" />
  </>,
  ALKKAGI: <>
    <rect x={3} y={3} width={18} height={18} rx={2} strokeWidth={1.2} opacity={0.5} />
    <circle cx={8} cy={15} r={3} fill="currentColor" />
    <circle cx={16} cy={8} r={3} fill={W} />
    <path d="M10.5 12.5l3-2.5" strokeWidth={1.4} strokeDasharray="1.5 1.5" />
  </>,
  TOWER: <>
    <rect x={5} y={16} width={14} height={4} rx={0.8} fill="currentColor" fillOpacity={0.25} />
    <rect x={7} y={11} width={11} height={4} rx={0.8} fill="currentColor" fillOpacity={0.25} />
    <rect x={8} y={6} width={9} height={4} rx={0.8} />
    <path d="M17 6l2.5-2" strokeWidth={1.4} />
  </>,
  YACHT: <>
    <rect x={2.5} y={8.5} width={12} height={12} rx={2.5} fill="currentColor" fillOpacity={0.25} />
    <path d="M9.5 5.5l2-2a1.5 1.5 0 0 1 2 0l7 7a1.5 1.5 0 0 1 0 2l-3 3" strokeWidth={1.4} />
    {[[5.8, 11.8], [8.5, 14.5], [11.2, 17.2]].map(([x, y]) => <circle key={x} cx={x} cy={y} r={1.1} fill="currentColor" stroke="none" />)}
  </>,
  SNOWBALL: <>
    <path d="M3 20h18M12 20v-6" strokeWidth={1.4} />
    <path d="M4 15C7 5 15 3 18 9" strokeWidth={1.4} strokeDasharray="2 2" />
    <circle cx={18.5} cy={12} r={3} fill="currentColor" fillOpacity={0.25} />
  </>,
  SNAKES: <>
    <path d="M4 20L8 5M9 21l4-15M5.2 16l4.8 1.2M6.4 11.5l4.8 1.2" strokeWidth={1.4} />
    <path d="M18 5c-4 2 3 4 0 7s2 4-1 8" />
    <circle cx={18} cy={4.5} r={1.6} fill="currentColor" />
  </>,
  PLANETS: <>
    <circle cx={9} cy={15} r={5} fill="currentColor" fillOpacity={0.25} />
    <circle cx={17} cy={8} r={3} />
    <path d="M7.5 14v1M11 14v1" />
  </>,
  RANDOM: <>
    <path d="M3 7h3.5c4.5 0 6.5 10 11 10H21M3 17h3.5c1.6 0 2.9-1.3 4-3M13.5 10c1.1-1.7 2.4-3 4-3H21" />
    <path d="M18.5 4.5L21 7l-2.5 2.5M18.5 14.5L21 17l-2.5 2.5" />
  </>,
  QUIZ: <>
    <path d="M12 2.5l8 4.5v10l-8 4.5L4 17V7z" fill="currentColor" fillOpacity={0.25} />
    <path d="M9.3 9.5a2.7 2.7 0 1 1 4 2.4c-.8.5-1.3 1-1.3 1.9M12 16.8v.1" />
  </>,
  COLORMIX: <>
    <path d="M12 3c3.5 4.5 5.5 7.4 5.5 10.5a5.5 5.5 0 0 1-11 0C6.5 10.4 8.5 7.5 12 3z" fill="currentColor" fillOpacity={0.25} />
    <path d="M9.5 14a2.5 2.5 0 0 0 2.5 2.5M4 21.5h16" strokeWidth={1.4} />
  </>,
  PAIRS: <>
    <rect x={2.5} y={5} width={8.5} height={14} rx={1.5} fill="currentColor" fillOpacity={0.25} />
    <rect x={13} y={5} width={8.5} height={14} rx={1.5} fill="currentColor" fillOpacity={0.25} />
    <path d="M6.75 9.5l1.9 2.5-1.9 2.5L4.85 12zM17.25 9.5l1.9 2.5-1.9 2.5-1.9-2.5z" fill="currentColor" stroke="none" />
  </>,
  TENSEC: <>
    <circle cx={12} cy={13.5} r={8} fill="currentColor" fillOpacity={0.25} />
    <path d="M12 13.5V9M9.5 2.5h5M12 2.5v3M18.5 6.5l1.5 1.5" />
  </>,
  SEQUENCE: <>
    {[4, 10, 16].flatMap((y) => [4, 10, 16].map((x) => (
      <rect key={`${x}${y}`} x={x} y={y} width={4} height={4} rx={0.8} strokeWidth={1.4} fill={['44', '1010', '1610'].includes(`${x}${y}`) ? 'currentColor' : 'none'} />)))}
  </>,
  LIAR: <>
    <path d="M3 6c3 1.5 6 1.5 9 0 3 1.5 6 1.5 9 0 0 8-3 13-9 15C6 19 3 14 3 6z" fill="currentColor" fillOpacity={0.25} />
    <path d="M7 11.5c1-1 2.4-1 3.4 0M13.6 11.5c1-1 2.4-1 3.4 0M9 16.5c2-1.4 4-1.4 6 0" strokeWidth={1.6} />
  </>,
  BLACKJACK: <>
    <rect x={3} y={4.5} width={10} height={14} rx={1.5} fill={W} transform="rotate(-8 8 11.5)" />
    <rect x={10.5} y={5.5} width={10} height={14} rx={1.5} fill={W} transform="rotate(6 15.5 12.5)" />
    <path d="M15.5 8.6c1.8 2 3 3 3 4.4a1.6 1.6 0 0 1-3 .8 1.6 1.6 0 0 1-3-.8c0-1.4 1.2-2.4 3-4.4zM15.5 13.5V16" fill="currentColor" strokeWidth={1} />
  </>,
  ARROWS: <>
    <path d="M12 3l5 5.5h-3V13h-4V8.5H7z" fill="currentColor" fillOpacity={0.25} />
    <path d="M7 16.5l-3 2.5 3 2.5M17 16.5l3 2.5-3 2.5M4 19h5M15 19h5" />
  </>,
  SUM10: <>
    <rect x={2.5} y={6} width={19} height={12} rx={2} strokeWidth={1.4} strokeDasharray="2.5 2" />
    <rect x={5.5} y={9} width={5.5} height={6} rx={1.2} fill="currentColor" fillOpacity={0.25} />
    <rect x={13} y={9} width={5.5} height={6} rx={1.2} fill="currentColor" fillOpacity={0.25} />
  </>,
};

/** 게임 분류. 고르는 창에 분류도 게임도 여기 적은 순서대로(재밌는 것부터) 보여준다. Record라서 게임을 추가하면 분류를 정하지 않으면 타입 오류가 난다 */
const CATEGORIES = ['파티', '아케이드', '순발력', '1:1 보드', '추리'] as const;
const CATEGORY: Record<GameType, (typeof CATEGORIES)[number]> = {
  RANDOM: '파티', DRAW: '파티', YACHT: '파티', ONECARD: '파티', QUIZ: '파티', LIAR: '파티', BLACKJACK: '파티', PAIRS: '파티', SEQUENCE: '파티', COLORMIX: '파티', SNAKES: '파티', BINGO: '파티',
  ALKKAGI: '아케이드', PLANETS: '아케이드', TERRITORY: '아케이드', SNOWBALL: '아케이드', TOWER: '아케이드', SHELL: '아케이드',
  SUM10: '순발력', TYPING: '순발력', ARROWS: '순발력', REACTION: '순발력', TENSEC: '순발력', MATH: '순발력',
  OMOK: '1:1 보드', OTHELLO: '1:1 보드', DOTS: '1:1 보드', TICTACTOE: '1:1 보드',
  BASEBALL: '추리', UPDOWN: '추리',
};

/** 게임 아이콘 하나. 색은 currentColor라 감싼 요소의 게임 색을 따른다 */
export function GameIcon({ type }: { type: GameType }) {
  return (
    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={1.8} strokeLinecap="round" strokeLinejoin="round">
      {ICONS[type]}
    </svg>
  );
}

/**
 * 게임 고르기. 분류마다 아이콘과 이름만 있는 작은 타일 4열(좁으면 2열). 고른 게임(마우스를 올리면 그 게임)의 인원과 설명은 아래 한 줄.
 * 안은 라디오 버튼 하나의 묶음이라 키보드 화살표로도 고른다
 */
export default function GamePicker({ value, onChange }: { value: GameType; onChange: (game: GameType) => void }) {
  const games = Object.keys(CATEGORY) as GameType[];
  const [hovered, setHovered] = useState<GameType | null>(null);
  const shown = hovered ?? value;
  return (
    <div className="game-picker" onMouseLeave={() => setHovered(null)}>
      {/* 목록만 스크롤된다. 아래 설명은 늘 보인다 */}
      <div className="game-list" role="radiogroup" aria-label="게임">
      {CATEGORIES.map((category) => (
        <section key={category} className="game-group" aria-label={category}>
          <h3>{category}</h3>
          <div className="game-grid">
            {games.filter((type) => CATEGORY[type] === category).map((type) => (
              <label key={type} className="game-card" data-game={type} onMouseEnter={() => setHovered(type)}>
                <input type="radio" name="game" value={type} checked={value === type} onChange={() => onChange(type)}
                  onClick={() => value === type && onChange(type)} /* 이미 고른 것을 눌러도 창이 닫히게 */
                  aria-description={`${GAMES[type].players}. ${GAMES[type].desc}`} />
                <span className="icon" aria-hidden="true"><GameIcon type={type} /></span>
                <span className="name">{GAMES[type].label}</span>
              </label>
            ))}
          </div>
        </section>
      ))}
      </div>
      <div className="game-detail" aria-hidden="true">
        <strong>{GAMES[shown].label}</strong>
        <span className="count">{GAMES[shown].players}</span>
        {shown !== value && <small>미리보기</small>}
        <p>{GAMES[shown].desc}</p>
      </div>
    </div>
  );
}
