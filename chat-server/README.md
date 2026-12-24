# chat-server (Spring Boot + WebSocket/STOMP)

## 실행
요구사항: JDK 21, Maven 3.9 이상 (또는 IntelliJ에서 pom.xml 열기)

```bash
mvn spring-boot:run
```
`ws://localhost:8080/ws` 에서 대기합니다.

## 구조
```
config/WebSocketConfig.java          엔드포인트(/ws)와 브로커 경로 설정
chat/ChatController.java             /app/chat.join, /app/chat.send, /app/chat.rename 처리 -> /topic/public 으로 브로드캐스트
chat/Nicknames.java                  랜덤 닉네임 배정, 중복 검사
chat/ChatLog.java                    최근 메시지 50개 (전체 채팅과 방마다 하나)
chat/WebSocketEventListener.java     연결/끊김 감지, 끊기면 퇴장 메시지 전송
room/RoomController.java             /app/room.* 처리, 방 목록과 방 상태 전송
room/Room.java                       방 하나 (자리, 방장, 관전자, 준비·예약, 게임 시작/기권)
room/GameType.java                   게임 종류와 자리, 최소 인원. 게임을 추가하면 여기에 넣는다
room/Game.java                       게임 한 판의 공통 인터페이스. 점수로 겨루는 게임은 ScoreGame.java를 잇는다
room/Rules.java                      방장이 고르는 규칙과 범위 검사 (모든 게임 공용)
room/Medley.java                     랜덤 게임 (인원에 맞는 게임 뽑기, 판마다 점수). 판을 이어 가는 것은 Room.settle
room/<게임>.java                     게임마다 하나 (Omok, Bingo, Alkkagi, Yacht …)
config/ErrorAdvice.java              잘못된 요청을 /user/queue/errors 로 거절
chat/ChatMessage.java                메시지 형식 (type, sender, content, timestamp)
../resources/quiz.tsv                퀴즈의 상식(32)·사자성어(8)·신조어(16) 문제. 한 줄은 탭으로 나눈 종류, 문제, 정답, 받아줄 다른 답(|로 구분, 없어도 됨)
../resources/lol-quiz.tsv            퀴즈의 롤 문제. 패치로 가격이 바뀌면 python3 scripts/lol-quiz.py 로 다시 만든다 (라이엇 공개 데이터)
```

## 메시지 경로
| 방향 | 경로 | 내용 |
|---|---|---|
| 클라이언트 → 서버 | `/app/chat.join` | `{ "type":"JOIN", "sender":"희망 닉네임 (없으면 랜덤)" }` |
| 클라이언트 → 서버 | `/app/chat.send` | `{ "type":"CHAT", "content":"내용" }` |
| 클라이언트 → 서버 | `/app/chat.rename` | `{ "type":"RENAME", "sender":"새 닉네임" }` |
| 클라이언트 → 서버 | `/app/room.create` | `{ "title":"제목", "game":"OMOK" }` |
| 클라이언트 → 서버 | `/app/room.join` | `{ "id":1, "spectate":false }` 관전은 true |
| 클라이언트 → 서버 | `/app/room.resume` | `{ "session":"예전 세션 id", "newTab":false }` 자리가 남아 있으면 되찾음 (대기실에서 탭을 닫았으면 3초, 그 밖에는 30초, 탑 쌓기처럼 각자 하는 게임은 끝날 때까지). `newTab`이 true면 다른 탭에서 하는 중일 때 뺏지 않음. 늦었으면 `/user/queue/room`으로 `null` |
| 클라이언트 → 서버 | `/app/room.seat` | `{ "seat":0 }` 자리 이동. 0 흑, 1 백, -1 관전 |
| 클라이언트 → 서버 | `/app/room.move` | `{ "cell":112 }` (y * 15 + x) |
| 클라이언트 → 서버 | `/app/room.rules` | `{ "noThreeThree":true, "noFourFour":false, "noOverline":false, "turnSeconds":30 }` 방장만, 게임 중이 아닐 때 |
| 클라이언트 → 서버 | `/app/room.start`, `/app/room.leave` | 시작(방장만, 이어서 하면 흑백 교대), 나가기 |
| 클라이언트 → 서버 | `/app/room.chat` | `{ "type":"CHAT", "content":"내용" }` 같은 방 사람에게만 |
| 서버 → 본인 | `/user/queue/room-chat` | 내가 있는 방의 CHAT / NOTICE(참가, 퇴장, 결과 등 알림) 메시지 |
| 서버 → 본인 | `/app/chat.history` 구독 | 최근 전체 채팅 배열 (구독할 때 한 번) |
| 서버 → 본인 | `/user/queue/room-history` | 방에 다시 연결했을 때 최근 게임방 채팅 배열 |
| 서버 → 본인 | `/user/queue/room` | 내가 있는 방의 전체 상태. 나가면 `null` |
| 서버 → 전체 | `/topic/rooms` | 방 목록. 바뀔 때마다 전체 전송 |
| 서버 → 본인 | `/user/queue/joined` | 입장 완료. `sender`가 배정된 닉네임 |
| 서버 → 본인 | `/user/queue/renamed` | 변경 완료. `sender`가 새 닉네임 |
| 서버 → 본인 | `/user/queue/errors` | 거절 사유 (텍스트) |
| 서버 → 전체 | `/topic/users` | 접속 중인 닉네임 배열. 입장/변경/퇴장 때마다 전체 목록 전송 |
| 서버 → 전체 | `/topic/public` | JOIN / CHAT / RENAME / LEAVE 메시지 |

## 다음에 붙여볼 것
- 서버 여러 대: `enableStompBrokerRelay`로 RabbitMQ 연결, 또는 Redis Pub/Sub
