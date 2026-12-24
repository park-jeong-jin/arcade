import { useState } from 'react';
import type { MixCard } from '../hooks/useChat';
import { Countdown, type BoardProps } from './Board';

/** 물감 (서버 ColorMix.PAINTS와 같은 순서) */
const PAINTS: { name: string; rgb: number[] }[] = [
  { name: '검정', rgb: [0, 0, 0] }, { name: '흰색', rgb: [255, 255, 255] },
  { name: '빨강', rgb: [255, 0, 0] }, { name: '초록', rgb: [0, 255, 0] }, { name: '파랑', rgb: [0, 0, 255] },
];
const MAX_DROPS = 20; // 서버 ColorMix.MAX_DROPS
const BASE = MAX_DROPS + 1;
const EMPTY = PAINTS.map(() => 0);

const total = (mix: number[]) => mix.reduce((a, n) => a + n, 0);
const css = (rgb: number[]) => `rgb(${rgb.join(' ')})`;
/** 섞은 색: 방울들의 RGB 평균. 서버 ColorMix.color와 같은 식. 비었으면 undefined */
const mixColor = (mix: number[]) => (total(mix) === 0 ? undefined
  : css([0, 1, 2].map((c) => Math.round(mix.reduce((a, n, p) => a + n * PAINTS[p].rgb[c], 0) / total(mix)))));

/** 배합을 "● 3 ● 2"처럼 */
function Recipe({ mix }: { mix: number[] }) {
  return (
    <span className="mix-recipe">
      {mix.map((n, p) => n > 0 && (
        <span key={p}><i style={{ background: css(PAINTS[p].rgb) }} role="img" aria-label={PAINTS[p].name} />{n}</span>
      ))}
    </span>
  );
}

/**
 * 색 맞추기: 물감을 한 방울씩 넣고 빼서 목표색을 만든다. 시간이 끝나면 그때의 색으로 채점하니 바꿀 때마다 서버로 보낸다.
 * 채점은 서버 ColorMix가 하고, 모두의 색은 공개하는 동안만 온다
 */
export default function ColorMixBoard({ room, mix: c, canMove, onMove, children }: BoardProps & { mix: MixCard }) {
  const id = `${c.round} ${c.target.join()}`; // 라운드마다, 새 판에서도 다르다
  // 서버 응답을 기다리지 않고 바로 보여준다. 새로 들어왔으면 서버가 가진 내 배합(mine)부터
  const [local, setLocal] = useState({ id, drops: c.mine });
  const drops = local.id === id ? local.drops : c.mine;
  const { recipe, mixes, gains } = c;
  const seated = room.me >= 0 && c.mine.length > 0;
  const done = seated && c.done[room.me];
  const open = canMove && seated && !done && !recipe;
  const count = total(drops);
  const hidden = room.rules.hideMix && !recipe; // 채점할 때까지 내 색을 가린다

  const send = (next: number[], finish: boolean) => {
    setLocal({ id, drops: next });
    onMove((c.round * 2 + (finish ? 1 : 0)) * BASE ** PAINTS.length + next.reduceRight((a, n) => a * BASE + n, 0));
  };
  const add = (paint: number, by: number) => send(drops.map((n, p) => (p === paint ? n + by : n)), false);

  const players = room.players.flatMap((name, i) => (name === null ? [] : [{ name, i }]));
  const status = recipe ? '정답 공개' : !seated ? '모두 섞는 중…' : done ? '다른 사람을 기다리는 중…' : '목표색과 비슷하게 섞어보세요';
  return (
    <div className="mix-area">
      <div className="mix-bar">
        <span role="status"><small>{c.round}/{room.rules.rounds} 라운드 · </small>{status}</span>
        {room.playing && room.turnMs !== null && <Countdown room={room} ms={room.turnMs} />}
      </div>
      <div className="mix-colors">
        <div style={{ background: css(c.target) }}><span>목표{recipe && <Recipe mix={recipe} />}</span></div>
        {seated && (
          <div className={hidden || count === 0 ? 'empty' : undefined} style={{ background: hidden ? undefined : mixColor(drops) }}>
            <span>내 색{gains ? ` ${gains[room.me]}점` : hidden ? ' · 채점 때 공개' : ''}</span>
          </div>
        )}
      </div>
      {recipe && mixes && gains ? (
        <ol className="mix-results" aria-label="이번 라운드 결과">
          {[...players].sort((a, b) => gains[b.i] - gains[a.i]).map(({ name, i }) => (
            <li key={i} className={i === room.me ? 'mine' : undefined}>
              <i className={total(mixes[i]) === 0 ? 'empty' : undefined} style={{ background: mixColor(mixes[i]) }} />
              <span className="who">{name}</span>
              {total(mixes[i]) === 0 ? <span className="mix-recipe">안 섞음</span> : <Recipe mix={mixes[i]} />}
              <b>+{gains[i]}점</b>
            </li>
          ))}
        </ol>
      ) : (
        <>
          {seated && (
            <div className="mix-paints">
              {PAINTS.map(({ name, rgb }, p) => (
                <div key={name}>
                  <button type="button" className="paint" style={{ background: css(rgb), color: p === 0 || p === 4 ? '#fff' : '#191f28' }}
                    disabled={!open || count >= MAX_DROPS} aria-label={`${name} 넣기, 지금 ${drops[p]}방울`} onClick={() => add(p, 1)}>{drops[p]}</button>
                  <button type="button" className="plain" disabled={!open || drops[p] === 0} aria-label={`${name} 빼기`} onClick={() => add(p, -1)}>−</button>
                </div>
              ))}
            </div>
          )}
          <div className="mix-actions">
            <span>{seated && `${count}/${MAX_DROPS}방울 · `}완료 {players.filter(({ i }) => c.done[i]).length}/{players.length}명</span>
            {seated && <button type="button" className="plain" disabled={!open || count === 0} onClick={() => send(EMPTY, false)}>비우기</button>}
            {seated && <button type="button" className="primary" disabled={!open || count === 0} onClick={() => send(drops, true)}>완료</button>}
          </div>
        </>
      )}
      {children}
    </div>
  );
}
