import { useEffect, useRef } from "react";
import { useAlert } from "./hooks/useAlert";
import { GAMES, useChat } from "./hooks/useChat";
import MenuBar from "./components/MenuBar";
import RoomList from "./components/RoomList";
import GameRoom from "./components/GameRoom";
import ChatRoom from "./components/ChatRoom";

export default function App() {
  const { invite, closeInvite, error, status, messages, users, username, rooms, room, roomMessages, send, rename, sendRoom, onRemoteStroke, onRemotePointer } = useChat();

  const invited = invite && !room ? rooms.find((r) => r.id === invite.id) : undefined; // 그사이 없어진 방이면 초대도 숨긴다
  const canSit = !!invited && !invited.playing && invited.players < invited.seats;

  // 기권했거나 연결이 끊긴 동안은 알릴 것이 없다
  const seated = status === "connected" && !!room?.playing && room.me >= 0 && room.quit[room.me] === null;
  // 차례가 없는 게임(turn -1)은 시작할 때 한 번 알린다
  useAlert(invited ? "초대가 왔어요" : seated && room.turn === room.me ? "내 차례" : seated && room.turn < 0 ? "게임 중" : null);

  // 한 번이라도 연결됐으면 끊긴 것, 아니면 처음 여는 중. 처음 연결이 실패하면 error
  const everConnected = useRef(false);
  if (status === "connected") everConnected.current = true;
  const offline = status !== "connected";
  // 끊긴 동안 뒤 화면에 Tab으로 가지 못하게
  useEffect(() => {
    document.querySelectorAll<HTMLElement>("#root > :not(.offline-screen)").forEach((el) => { el.inert = offline; });
  }, [offline]);

  return (
    <>
      {/* 연결되기 전이나 끊긴 동안은 화면 전체를 흑백으로 덮는다. 빨리 연결되면 보이지 않게 CSS에서 잠깐 늦게 나타난다 */}
      {offline && (
        <div className="offline-screen" role="alert" aria-busy="true">
          <div>
            <span className="spinner" aria-hidden="true" />
            <strong>{everConnected.current ? "연결이 끊겼어요" : status === "error" ? "서버에 연결할 수 없어요" : "연결하는 중…"}</strong>
            {everConnected.current && <small>다시 연결하는 중… 게임 자리는 잠시 그대로 남아 있어요</small>}
            {!everConnected.current && status === "error" && <small>3초마다 다시 시도하고 있어요</small>}
          </div>
        </div>
      )}
      <MenuBar username={username} status={status} onRename={rename} />
      {error && <p className="toast" role="alert">{error}</p>}
      {invite && invited && (
        <div className="invite-card" role="alert" data-game={invited.game}>
          <p><strong>{invite.from}</strong>님이 초대했어요<small>{invited.title} · {GAMES[invited.game].label}{!canSit && (invited.playing ? ' · 게임중' : ' · 자리 없음')}</small></p>
          <button type="button" className="primary" onClick={() => { sendRoom("join", { id: invited.id, spectate: !canSit }); closeInvite(); }}>{canSit ? "참가" : "관전"}</button>
          <button type="button" className="plain" onClick={closeInvite}>닫기</button>
        </div>
      )}
      <main className="app">
        {room ? (
          <GameRoom
            room={room}
            chats={roomMessages}
            connected={status === "connected"}
            send={sendRoom}
            onRemoteStroke={onRemoteStroke}
            onRemotePointer={onRemotePointer}
          />
        ) : (
          <RoomList
            rooms={rooms}
            username={username}
            disabled={status !== "connected"}
            onCreate={(title, game) => sendRoom("create", { title, game })}
            onJoin={(id, spectate) => sendRoom("join", { id, spectate })}
          />
        )}
        <ChatRoom
          status={status}
          username={username}
          users={users}
          messages={messages}
          room={room}
          roomMessages={roomMessages}
          onSend={send}
          onInvite={(name) => sendRoom("invite", { name })}
          onSendRoom={(content) => sendRoom("chat", { type: "CHAT", content })}
        />
      </main>
    </>
  );
}
