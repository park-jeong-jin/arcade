import { memo } from 'react';

/** 도트 그림. 칸마다 색이고 빈칸은 null */
export type Grid = (string | null)[][];

/** 도트 격자를 색마다 path 하나로. 가로로 이어진 칸은 합친다 */
export function toPaths(grid: Grid, left: number, top: number, px: number) {
  const d: Record<string, string> = {};
  grid.forEach((row, r) => {
    for (let c = 0; c < row.length;) {
      let end = c + 1;
      while (end < row.length && row[end] === row[c]) end++;
      const color = row[c];
      if (color) d[color] = (d[color] ?? '') + `M${left + c * px} ${top + r * px}h${(end - c) * px}v${px}h${(c - end) * px}z`;
      c = end;
    }
  });
  return Object.entries(d).map(([fill, path]) => <path key={fill} d={path} fill={fill} />);
}

/** 그림 바깥에 한 칸 테두리를 두른다 */
export const outline = (grid: Grid, ink: string): Grid => grid.map((row, r) => row.map((v, c) =>
  v ?? ([[1, 0], [-1, 0], [0, 1], [0, -1]].some(([a, b]) => grid[r + a]?.[c + b]) ? ink : null)));

/** 돌 색: 바탕, 왼쪽 위 밝은 면, 오른쪽 아래 어두운 면. b·w·g·p는 흑, 백, 초록, 보라 */
const TONES = {
  b: ['#343b46', '#78828f', '#232933'],
  w: ['#ffffff', '#ffffff', '#cdd3da'],
  g: ['#2f9e44', '#8ce99a', '#1f7032'],
  p: ['#7048e8', '#b197fc', '#4c2bb0'],
  block: ['#8a5a30', '#b98350', '#64401f'],
  red: ['#f03e3e', '#ff8787', '#c92a2a'], // 큰 버튼과 20칩
  blue: ['#4263eb', '#7f95f5', '#2f49b8'],
  gold: ['#ffd43b', '#ffe98a', '#e0a800'],
};
export type Tone = keyof typeof TONES;

/** 도트 원판. 중심이 (0, 0)이고 지름은 정확히 2r이라 서버가 원으로 계산하는 충돌과 눈에 보이는 크기가 맞는다 */
export const Disc = memo(function Disc({ r, tone }: { r: number; tone: Tone }) {
  const n = Math.round((2 * r) / 5); // 한 칸은 5쯤. 반지름 30이면 12칸
  const [fill, light, dark] = TONES[tone];
  const inside = (x: number, y: number) => Math.hypot(x + 0.5 - n / 2, y + 0.5 - n / 2) <= n / 2 + 0.1;
  const grid: Grid = Array.from({ length: n }, (_, y) => Array.from({ length: n }, (_, x) => {
    if (!inside(x, y)) return null;
    if (!inside(x - 1, y) || !inside(x + 1, y) || !inside(x, y - 1) || !inside(x, y + 1)) return '#191f28';
    return !inside(x - 2, y - 2) ? light : !inside(x + 2, y + 2) ? dark : fill;
  }));
  return <>{toPaths(grid, -r, -r, (2 * r) / n)}</>;
});

/** HTML 안에 놓는 돌. 크기는 CSS(.stone)가 정한다 */
export const Stone = ({ tone, className = '' }: { tone: Tone; className?: string }) => (
  <svg className={`stone${className}`} viewBox="-30 -30 60 60" aria-hidden="true"><Disc r={30} tone={tone} /></svg>
);

/** 돌과 같은 원판을 HTML 안에 크게. 버튼과 칩에 쓴다 */
export const Coin = ({ tone }: { tone: Tone }) => <svg viewBox="-58 -58 116 116" aria-hidden="true" shapeRendering="crispEdges"><Disc r={58} tone={tone} /></svg>;

/** 글자로 그린 도트 그림. colors에 없는 글자는 빈칸 */
export const Dots = memo(function Dots({ rows, colors, className }: { rows: string[]; colors: Record<string, string>; className?: string }) {
  return (
    <svg className={className} viewBox={`0 0 ${rows[0].length} ${rows.length}`} aria-hidden="true" shapeRendering="crispEdges">
      {toPaths(rows.map((row) => [...row].map((c) => colors[c] ?? null)), 0, 0, 1)}
    </svg>
  );
});

const HEAD = ['..KKKKKKKK..', '.KLCCCCCCCK.', 'KLCCCCCCCCCK', 'KCCCCCCCCCCK', 'KCCKKCCKKCCK', 'KCCKKCCKKCCK', 'KCCCCCCCCCCK'];
const CHIN = ['.KDDDDDDDDK.', '..KKKKKKKK..'];
const FACES = {
  smile: [...HEAD, 'KCCKCCCCKCCK', 'KDCCKKKKCCDK', ...CHIN],
  sad: [...HEAD, 'KCCCKKKKCCCK', 'KDCKCCCCKCDK', ...CHIN],
  mask: ['..KKKKKKKK..', '.KLCCCCCCCK.', 'KLCCCCCCCCCK', 'KKKKKKKKKKKK', 'KRRWWRRWWRRK', 'KRRRWRRWRRRK', 'KKRRRKKRRRKK', 'KCKKKCCKKKCK', 'KDCKKKKKKCDK', ...CHIN],
};
const SKIN = { K: '#191f28', C: 'currentColor', L: 'color-mix(in srgb, currentColor 60%, #fff)', D: 'color-mix(in srgb, currentColor 72%, #000)', W: '#fff', R: '#be123c' };
/** 자리 색(.m0~.m5) 얼굴. mask는 공개된 라이어 */
export const Face = ({ seat, mood = 'smile' }: { seat: number; mood?: keyof typeof FACES }) => <Dots className={`face-dots m${seat}`} rows={FACES[mood]} colors={SKIN} />;
