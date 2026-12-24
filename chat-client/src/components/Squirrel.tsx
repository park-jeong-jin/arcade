import { outline, toPaths, type Grid } from './pixels';

const INK = '#4a2a1a';
const COLORS: Record<string, string> = { b: '#c9783f', d: '#a85d28', l: '#e8a56a', c: '#ffe9cf', p: '#f0a08c', k: '#1f1a17', w: '#ffffff', y: '#f5a80f', h: '#ffdf80', s: '#7a4a24' };

/** 글자로 찍은 그림을 cols x rows 격자의 (left, top)에 놓고 바깥에 한 칸 테두리를 두른다 */
function sprite(cols: number, rows: number, left: number, top: number, art: string[], ink = INK): Grid {
  const grid: Grid = Array.from({ length: rows }, (_, r) => Array.from({ length: cols }, (_, c) => COLORS[art[r - top]?.[c - left]] ?? null));
  return outline(grid, ink);
}

const TAIL = [
  '....dddd..', '...dddddd.', '...ddlldd.', '...ddllddd', '...ddllddd', '...ddllddd', '...ddllddd', '...ddllddd', '...ddllddd', '...ddllddd',
  '...ddllddd', '...ddllddd', '..dddllddd', '.dddllddd.', '.dddlddd..', '.ddddddd..', 'dddddddd..', 'ddddddd...', 'dddddd....', 'ddddd.....',
];
const BODY = [
  '..b...........b..',
  '..bb.........bb..',
  '..bpb.......bpb..',
  '..bppbbbbbbbppb..',
  '..bbbbbbbbbbbbb..',
  '.bbbbbbbbbbbbbbb.',
  '.bbbbbbbbbbbbbbb.',
  'bbbbbbbbbbbbbbbbb',
  'bbbbwkbbbbbwkbbbb',
  'bbbbkkbbbbbkkbbbb',
  'bbppbbcckccbbppbb',
  'bbbbbcccccccbbbbb',
  '.bbbbbcccccbbbbb.',
  '..bbbbbbbbbbbbb..',
  '...bbbbbbbbbbb...',
  '..bbbcccccccbbb..',
  '.bbbcccccccccbbb.',
  '.bbbccddcddccbbb.',
  '.bbbcccccccccbbb.',
  '.bbbcccccccccbbb.',
  '.bbbcccccccccbbb.',
  '.bbbcccccccccbbb.',
  '.bbbbcccccccbbbb.',
  '..bbbbbcccbbbbb..',
  '.dddddbbbbbddddd.',
  '.ddddd.....ddddd.',
];
const ACORN = [
  '......s....', '.....ss....', '..sssssss..', '.sssssssss.', 'sssssssssss', 'sssssssssss',
  '.yyyyyyyyy.', '.yhyyyyyyy.', '.yhyyyyyyy.', '.yhyyyyyyy.', '..yyyyyyy..', '...yyyyy...', '.....y.....',
];

const PX = 4;
/** 꼬리 위에 몸. 도토리를 들 때는 배에 모은 앞발이 없다 */
const squirrel = (art: string[]) => {
  const body = sprite(28, 28, 3, 1, art);
  return toPaths(sprite(28, 28, 17, 4, TAIL).map((row, r) => row.map((v, c) => body[r][c] ?? v)), 0, 0, PX);
};
const PAWS_DOWN = squirrel(BODY), PAWS_UP = squirrel(BODY.map((row) => row.replace('ddcdd', 'ccccc')));
const PAWS = toPaths(sprite(28, 8, 4, 1, ['ddd.........ddd', 'ddd.........ddd']), 0, 8, PX);
const NUT = toPaths(outline(sprite(15, 17, 2, 2, ACORN), '#ffffff'), -15, -17, 2);

/** 다람쥐 한 마리. 도토리를 든 동안만 모습이 다르고, 섞일 때는 모두 똑같다 */
export const Squirrel = ({ acorn }: { acorn: boolean }) => (
  <svg viewBox="0 0 100 112" shapeRendering="crispEdges" aria-hidden>
    <rect x={14} y={106} width={72} height={6} fill="#2f4a1f" opacity={0.18} />
    {acorn ? PAWS_UP : PAWS_DOWN}
    {acorn && <><g className="acorn" transform="translate(46 -12) scale(2)">{NUT}</g>{PAWS}</>}
  </svg>
);

/** 숲 배경: 하늘, 해, 언덕, 나무, 풀밭. 160x90칸에 한 번만 찍어 둔다 */
const FOREST = (() => {
  const W = 160, H = 90;
  const grid: Grid = Array.from({ length: H }, () => Array<string | null>(W).fill('#e6f1e1'));
  const paint = (hit: (x: number, y: number) => boolean, fill: string) => grid.forEach((row, y) => row.forEach((_, x) => { if (hit(x, y)) row[x] = fill; }));
  const disc = (cx: number, cy: number, r: number, fill: string) => paint((x, y) => Math.hypot(x + 0.5 - cx, y + 0.5 - cy) < r, fill);
  const box = (x0: number, y0: number, w: number, h: number, fill: string) => paint((x, y) => x >= x0 && x < x0 + w && y >= y0 && y < y0 + h, fill);
  disc(135, 11, 6, '#ffe28a');
  paint((x, y) => y > 27 + 3 * Math.sin(x / 13), '#cfe3c2');
  for (const [x, y, s] of [[9, 22, 1.1], [33, 24, 0.85], [60, 21, 1], [101, 23, 0.9], [126, 21, 1.15], [151, 24, 0.9]]) {
    box(x - 1, y, 3, Math.round(14 * s), '#8a5a3b');
    disc(x, y, 8 * s, '#7fb36d');
    disc(x - 5 * s, y + 3, 5 * s, '#7fb36d');
    disc(x + 5 * s, y + 3, 5 * s, '#7fb36d');
    disc(x - 2, y - 3, 3.5 * s, '#93c381');
  }
  paint((x, y) => y > 35 + 1.5 * Math.sin(x / 17), '#b5d79c');
  paint((x, y) => y > 63 + 2 * Math.sin(x / 21), '#a8cf8d');
  for (const [x, y] of [[14, 46], [47, 75], [82, 51], [118, 79], [146, 59], [30, 85], [100, 68]]) {
    box(x, y - 3, 1, 4, '#86b96e'); box(x - 2, y - 2, 1, 2, '#86b96e'); box(x + 2, y - 2, 1, 2, '#86b96e');
  }
  for (const [x, y, fill] of [[26, 60, '#f6c453'], [70, 83, '#f3a6b8'], [133, 47, '#ffffff'], [110, 59, '#f6c453'], [6, 80, '#f3a6b8']] as const) {
    box(x - 1, y, 3, 1, fill); box(x, y - 1, 1, 3, fill); box(x, y, 1, 1, '#e59a3a');
  }
  box(147, 81, 2, 3, '#f5ead8'); box(145, 79, 6, 2, '#d2553f'); box(146, 78, 4, 1, '#d2553f'); box(147, 79, 1, 1, '#ffffff');
  return toPaths(grid, 0, 0, 10);
})();
export const Forest = () => <svg className="forest" viewBox="0 0 1600 900" preserveAspectRatio="xMidYMid slice" shapeRendering="crispEdges" aria-hidden>{FOREST}</svg>;
