# chat-client (React + Vite + @stomp/stompjs)

## 실행
요구사항: Node.js 18 이상. 서버(chat-server)를 먼저 켜두세요.

```bash
npm install
npm run dev
```
타입 검사만 하려면 `npm run typecheck` (`npm run build` 때도 실행됨)

http://localhost:5173 접속. 브라우저 창 2개를 열면 서로 대화가 보입니다.

채팅 서버(8080)에는 개발 서버가 `/ws`를 넘겨주는 식으로 연결합니다. 다른 서버에 붙으려면 `.env` 파일에 `VITE_WS_URL=ws://서버주소:8080/ws`

### 다른 사람이 접속하게 하기
- 같은 공유기(와이파이): `npm run dev`가 보여주는 `Network: http://192.168.x.x:5173` 주소로 접속
- 외부(공유기 설정 없이): `brew install cloudflared` 후 `cloudflared tunnel --url http://localhost:5173`.
  출력되는 `https://….trycloudflare.com` 주소를 알려주면 됩니다. 터널을 끄면 주소도 사라집니다

## 화면 흐름
1. 페이지가 열리면 `useChat`이 STOMP 연결 후 바로 `/app/chat.join` 전송 (저장된 닉네임이 있으면 같이 보냄)
2. 서버가 닉네임을 배정해 `/user/queue/joined`로 응답하면 `/topic/public`을 구독하고, `/app/chat.history`로 최근 메시지 50개를 받음
3. 메시지 입력 → `/app/chat.send` → 모든 접속자 화면에 표시
4. 메뉴바 톱니바퀴 → 닉네임 변경 → `/app/chat.rename`. 중복이면 `/user/queue/errors`로 거절되고 기존 닉네임 유지
5. 창 닫기 → 서버가 퇴장 메시지 전송

닉네임은 `localStorage`에 저장합니다. 다시 왔을 때 다른 사람이나 다른 탭이 쓰고 있으면 랜덤 닉네임으로 입장하고, 저장된 닉네임은 그대로 둡니다. 끊긴 내 이전 연결이 잡고 있는 것이면 바로 이어받습니다.

연결이 끊기면 3초마다 자동 재연결해 같은 닉네임으로 다시 입장을 시도하고, 끊긴 동안의 채팅(최근 50개까지)을 받아 채웁니다. 방에 있었다면 자리가 남아 있는 동안 돌아왔을 때(새로고침, 새 탭 포함) 자리를 되찾습니다. 자리는 대기실에서 탭을 닫았으면 3초, 그 밖에는 30초, 탑 쌓기처럼 각자 하는 게임은 끝날 때까지 남아 있습니다. 10초마다 하트비트를 주고받아 조용히 끊긴 연결도 감지합니다.

## 구조
```
src/hooks/useChat.ts          소켓 연결/구독/전송 로직 전부 (여기만 보면 흐름 이해 가능)
src/hooks/useAlert.ts         내 차례·초대를 탭 제목과 소리로 알리기, 짧은 효과음 play (소리는 설정에서 끔)
src/components/MenuBar.tsx    맨 위 메뉴바 (연결 상태, 내 닉네임, 설정)
src/components/RoomList.tsx   방 목록, 방 만들기
src/components/GameRoom.tsx   게임방 (자리, 준비·시작, 순위, 결과, 오목처럼 칸을 누르는 판)
src/components/Rules.tsx      방장이 고르는 규칙과 헤더의 규칙 요약
src/components/Board.tsx      게임판들이 같이 쓰는 것 (남은 시간, 라운드 결과, 스페이스 키). Pointer.tsx는 포인터 나누기, pixels.tsx는 도트 그림
src/components/<게임>.tsx     게임마다 판 하나 (Bingo, Typing, OneCard, Alkkagi, Yacht …)
src/components/ChatRoom.tsx   채팅방 화면 (게임방/전체 탭, 말풍선, 시스템 메시지, 자동 스크롤)
src/components/UserList.tsx   채팅 탭 안의 참여자 목록 (게임방 / 전체 접속자)
src/App.tsx                   메뉴바 + 방 목록(방에 들어가면 게임 화면) + 채팅창
```
