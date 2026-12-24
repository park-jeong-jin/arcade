import type { BoardProps } from './Board';

// 빙고 판의 12줄 (가로 5, 세로 5, 대각선 2). 칸 번호는 y * 5 + x
const BINGO_LINES = [
  ...[0, 1, 2, 3, 4].map((y) => [0, 1, 2, 3, 4].map((x) => y * 5 + x)),
  ...[0, 1, 2, 3, 4].map((x) => [0, 1, 2, 3, 4].map((y) => y * 5 + x)),
  [0, 6, 12, 18, 24],
  [4, 8, 12, 16, 20],
];
/** 빙고 준비 단계에서 서버에 보내는 동작 (서버 Bingo.SHUFFLE, Bingo.READY) */
const SHUFFLE = -1;
const READY = -2;

/** 빙고: 내 판과 부른 숫자. 다른 사람의 판은 보이지 않는다 */
export default function BingoBoard({ room, canMove, setup, onMove, children }: BoardProps & { setup: boolean }) {
  const { board, moves, me } = room;
  const called = new Set(moves);
  const last = moves.at(-1);
  const done = new Set(BINGO_LINES.filter((line) => line.every((c) => called.has(board[c]))).flat());
  return (
    <div className="bingo-area">
      {board.length === 25 ? (
        <div className="bingo-board">
          {board.map((n, cell) => (
            <button
              key={cell}
              type="button"
              className={[called.has(n) && 'marked', done.has(cell) && 'line', n === last && 'last'].filter(Boolean).join(' ')}
              aria-label={`${n}${called.has(n) ? ' (부름)' : ''}`}
              disabled={!canMove || called.has(n)}
              onClick={() => onMove(cell)}
            >
              {n}
            </button>
          ))}
          {children}
        </div>
      ) : (
        <div className="bingo-spectate">관전 중에는 각자의 판이 보이지 않아요{children}</div>
      )}
      {setup && me >= 0 && (
        <div className="bingo-setup">
          <button type="button" className="plain" disabled={room.ready[me]} onClick={() => onMove(SHUFFLE)}>다시 섞기</button>
          <button type="button" className="primary" disabled={room.ready[me]} onClick={() => onMove(READY)}>{room.ready[me] ? '준비 완료' : '준비'}</button>
        </div>
      )}
      {moves.length > 0 && (
        <ol className="bingo-calls" aria-label="부른 숫자">
          {moves.map((n) => {
            const missing = board.length === 25 && !board.includes(n); // 내 판에 없는 숫자
            return (
              <li key={n} className={[n === last && 'last', missing && 'missing'].filter(Boolean).join(' ')}
                title={missing ? '내 판에 없는 숫자' : undefined}>{n}</li>
            );
          })}
        </ol>
      )}
    </div>
  );
}
