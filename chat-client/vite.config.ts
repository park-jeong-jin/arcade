import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    host: true, // 같은 공유기의 다른 컴퓨터에서 http://내IP:5173 으로 들어올 수 있게
    allowedHosts: ['.trycloudflare.com'], // 외부 공개용 터널 주소 (README 참고)
    proxy: {
      // 채팅 서버(8080)는 이 개발 서버를 거쳐서만 쓴다. 서버는 localhost에서 온 연결만 받으니 Origin을 맞춰 넘긴다
      '/ws': {
        target: 'ws://localhost:8080',
        ws: true,
        configure: (proxy) => proxy.on('proxyReqWs', (req) => req.setHeader('origin', 'http://localhost:5173')),
      },
    },
  },
});
