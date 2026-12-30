# 아케이드

친구들과 브라우저에서 바로 하는 실시간 미니게임과 채팅. 가입 없이 주소만 열면 됩니다.

- [chat-client](chat-client/README.md): 화면 (React + Vite)
- [chat-server](chat-server/README.md): 서버 (Spring Boot + WebSocket)

## 배포
`Dockerfile` 하나로 화면과 서버를 같이 띄웁니다. 방과 채팅은 메모리에만 있어서 다시 시작하면 사라지고, 서버는 한 대만 띄워야 합니다.

```bash
docker build -t arcade . && docker run -p 8080:8080 arcade   # http://localhost:8080
```

Render: New → Web Service → 저장소 선택 → Language `Docker`, Region `Singapore`, Instance Type `Free`. 환경변수는 필요 없습니다.

직접 운영하는 서버: HTTPS를 풀어 주는 프록시를 앞에 둡니다. 프록시가 `Host`, `X-Forwarded-Proto`, 웹소켓 업그레이드를 넘겨주지 않으면 화면은 떠도 `/ws` 연결이 403으로 거절됩니다. Caddy는 셋 다 알아서 넘깁니다.

```bash
docker run -d --name arcade --restart unless-stopped --log-opt max-size=10m --log-opt max-file=3 -p 127.0.0.1:8080:8080 arcade
```
```
# Caddyfile
내주소.example.com {
    reverse_proxy 127.0.0.1:8080
}
```

## 저작권 고지
퀴즈에 나오는 리그 오브 레전드의 챔피언·스킬·아이템 이름은 Riot Games의 것입니다.
This project was created under Riot Games' "Legal Jibber Jabber" policy using assets owned by Riot Games. Riot Games does not endorse or sponsor this project.
