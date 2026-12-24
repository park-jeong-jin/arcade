import { useEffect, useState } from 'react';
import { RoundFlash, type BoardProps } from './Board';
import { Cursors, useSharedPointer, type PointerProps } from './Pointer';

/**
 * 반응속도: 서버가 미리 보낸 시각(inMs)에 표적을 띄운다. 표적을 누르면 라운드 번호를 보낸다.
 * 빗나간 클릭(뜨기 전이나 빈 곳)은 보내지 않고 그 자리에 ✕만 잠깐 보여준다. 아웃은 없고 다시 누르면 된다.
 * 라운드마다 한 번만 보낸다. 시간 판정은 서버가 다시 한다(서버 Reaction)
 */
export default function ReactionBoard({ room, canMove, onMove, children, ...pointer }: BoardProps & PointerProps) {
  const t = room.reaction;
  const { share, fresh } = useSharedPointer(pointer);
  const [phase, setPhase] = useState<'wait' | 'go'>('wait');
  const [sent, setSent] = useState(0); // 이미 누른 라운드
  const [misses, setMisses] = useState<{ id: number; x: number; y: number }[]>([]); // 빗나간 자리(판 비율), 애니메이션이 끝나면 지운다
  // 상태가 올 때마다 남은 시간이 새로 오니 타이머도 새로 건다 (이미 지난 일은 바로 반영)
  useEffect(() => {
    if (!t) return setPhase('wait');
    setPhase(t.inMs <= 0 ? 'go' : 'wait');
    if (t.inMs <= 0) return;
    const id = window.setTimeout(() => setPhase('go'), t.inMs);
    return () => clearTimeout(id);
  }, [t]);
  const done = !!t && sent === t.round; // 이번 라운드에 이미 맞혀서 보냈다
  const spot = (x: number, y: number, size: number) => ({ left: `${x * 100}%`, top: `${y * 100}%`, width: `${size * 100}%` });
  const n = room.movers.length;
  const who = room.movers[n - 1];
  const ms = Number(room.results[n - 1]);
  return (
    <div className="reaction-area">
      <div className={`reaction-board ${t ? phase : 'idle'}`}
        onPointerDown={(e) => {
          if (!canMove || !t || done || e.button !== 0) return;
          const hit = phase === 'go' && (e.target as HTMLElement).classList.contains('real');
          if (!hit) {
            const r = e.currentTarget.getBoundingClientRect();
            const miss = { id: e.timeStamp, x: (e.clientX - r.left) / r.width, y: (e.clientY - r.top) / r.height };
            setMisses((list) => [...list.slice(-4), miss]);
            return;
          }
          setSent(t.round);
          onMove(t.round);
        }}
        onPointerMove={(e) => share(e)}
        onPointerLeave={(e) => share(e, null, false, true)}>
        {t && phase === 'go' && <i className="target real" style={spot(t.x, t.y, t.size)} />}
        {misses.map((m) => (
          <i key={m.id} className="miss" aria-hidden="true" style={{ left: `${m.x * 100}%`, top: `${m.y * 100}%` }}
            onAnimationEnd={() => setMisses((list) => list.filter((x) => x.id !== m.id))}>✕</i>
        ))}
        <span className="board-hint">{!t || phase === 'go' || done ? '' : '기다리세요…'}</span>
        <RoundFlash n={n} mine={who === room.me}
          text={who < 0 ? '아무도 못 맞혔어요' : `${room.players[who] ?? '(나감)'} +1점 · ${(ms / 1000).toFixed(3)}초`} />
        <Cursors fresh={fresh} names={room.players} />
      </div>
      {children}
    </div>
  );
}
