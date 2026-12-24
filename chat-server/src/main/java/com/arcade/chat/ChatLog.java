package com.arcade.chat;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/** 최근 메시지 몇 개. 새로고침하거나 다시 연결한 사람에게 보내 준다. 서버를 재시작하면 비워진다 */
public class ChatLog {

    public static final int MAX = 50;

    private final Deque<ChatMessage> recent = new ArrayDeque<>();

    public synchronized void add(ChatMessage message) {
        recent.add(message);
        if (recent.size() > MAX) recent.remove();
    }

    /** 오래된 것부터 */
    public synchronized List<ChatMessage> list() {
        return List.copyOf(recent);
    }
}
