import { useRef } from 'react';
import { GameIcon } from './GamePicker';
import { GAMES, LAST_GAME_KEY, type GameType, type RoomSummary } from '../hooks/useChat';

interface Props {
  rooms: RoomSummary[];
  username: string;
  disabled: boolean;
  onCreate: (title: string, game: GameType) => void;
  onJoin: (id: number, spectate: boolean) => void;
}

export default function RoomList({ rooms, username, disabled, onCreate, onJoin }: Props) {
  const dialogRef = useRef<HTMLDialogElement>(null);
  const titleRef = useRef<HTMLInputElement>(null);

  const open = () => {
    titleRef.current!.value = `${username}의 방`;
    dialogRef.current!.showModal();
    titleRef.current!.select();
  };

  return (
    <section className="rooms" aria-label="방 목록">
      <header>
        <strong>방 목록</strong>
        <button type="button" className="primary" disabled={disabled} onClick={open}>방 만들기</button>
      </header>

      <ul>
        {rooms.map((r) => (
          <li key={r.id} data-game={r.game}>
            <span className="icon" aria-hidden="true"><GameIcon type={r.game} /></span>
            <div className="info">
              <span className="title" title={r.title}>{r.title}</span>
              <span className="meta">
                {r.playing ? <span className="state playing">게임중</span>
                  : r.players >= r.seats ? <span className="state">자리 없음</span>
                  : <span className="state waiting">대기중</span>}
                {' '}{r.players}/{r.seats} · <span className="tag">{GAMES[r.game].label}</span>
                {r.spectators > 0 && ` · 관전 ${r.spectators}`}
              </span>
            </div>
            <button type="button" className="primary" disabled={disabled || r.playing || r.players >= r.seats} onClick={() => onJoin(r.id, false)}>참가</button>
            <button type="button" className="plain" disabled={disabled} onClick={() => onJoin(r.id, true)}>관전</button>
          </li>
        ))}
        <li className="new-room">
          <button type="button" disabled={disabled} onClick={open}>{rooms.length === 0 ? '아직 방이 없어요. 첫 방 만들기' : '+ 방 만들기'}</button>
        </li>
      </ul>

      <dialog
        ref={dialogRef}
        className="settings center"
        aria-label="방 만들기"
        onClick={(e) => e.target === e.currentTarget && e.currentTarget.close()}
      >
        <form
          method="dialog"
          onSubmit={() => {
            // 마지막으로 플레이한 게임으로 만든다. 처음이면 오목. 게임은 방 안에서 바꾼다
            const last = localStorage.getItem(LAST_GAME_KEY);
            onCreate(titleRef.current!.value, last && last in GAMES ? (last as GameType) : 'OMOK');
          }}
        >
          <label htmlFor="room-title">방 제목</label>
          <input id="room-title" ref={titleRef} required maxLength={30} autoComplete="off" />
          <p className="create-note">마지막으로 한 게임으로 만들어져요. 게임은 방에서 바꿀 수 있어요</p>
          <div className="actions">
            <button type="button" className="plain" onClick={() => dialogRef.current!.close()}>취소</button>
            <button type="submit" className="primary" disabled={disabled}>만들기</button>
          </div>
        </form>
      </dialog>
    </section>
  );
}
