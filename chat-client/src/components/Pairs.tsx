import { SEAT_COLORS, type BoardProps } from './Board';

/** 카드 그림 (서버 Pairs.faces, 1부터). 가장 많은 짝 수(21)만큼 있어야 한다. 작은 화면에서도 헷갈리지 않게 색과 모양이 뚜렷이 다른 것만 */
const FACES: [string, string][] = [
  ['🍎', '사과'], ['🍌', '바나나'], ['🍇', '포도'], ['🥕', '당근'], ['🍄', '버섯'],
  ['🐸', '개구리'], ['🐧', '펭귄'], ['🦊', '여우'], ['🐙', '문어'], ['🌵', '선인장'],
  ['⚽', '축구공'], ['🚀', '로켓'], ['🎸', '기타'], ['⭐', '별'], ['🐳', '고래'],
  ['🌈', '무지개'], ['🍩', '도넛'], ['🦋', '나비'], ['🎁', '선물'], ['🐰', '토끼'], ['🔑', '열쇠'],
];
const OWNER = 100; // 서버 Pairs.OWNER

/** 짝 맞추기: 두 장을 뒤집어 같은 그림 찾기. 덮인 카드의 그림은 서버가 보내지 않는다 */
export default function PairsBoard({ room, canMove, onMove, children }: BoardProps) {
  const missed = room.playing && room.turn < 0; // 틀린 두 장을 보여주는 중
  // 줄이 딱 맞게 나누어떨어지는 칸 수. 휴대폰은 좁아서 따로 정한다
  const count = room.board.length, cols = count === 42 ? 7 : 6;
  return (
    <div className="pairs" style={{ '--cols': cols, '--rows': count / cols, '--phone-cols': count === 30 ? 5 : 6 } as React.CSSProperties}>
      {room.board.map((v, cell) => {
        const face = FACES[(v % OWNER) - 1];
        const owner = Math.floor(v / OWNER) - 1; // -1 아직 주인 없음
        const state = !face ? '' : owner >= 0 ? ' found' : missed ? ' open miss' : ' open';
        return (
          <button key={cell} type="button" className={`pair-card${state}`} disabled={!canMove || !!face} onClick={() => onMove(cell)}
            style={owner >= 0 ? { '--seat': SEAT_COLORS[owner] } as React.CSSProperties : undefined}
            aria-label={`${cell + 1}번 카드 ${face ? face[1] : '덮임'}${owner >= 0 ? `, ${room.players[owner] ?? room.seatNames[owner]}` : ''}`}>
            {face && <span>{face[0]}</span>}
          </button>
        );
      })}
      {children}
    </div>
  );
}
