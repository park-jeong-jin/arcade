package com.arcade.chat;

/**
 * 채팅 메시지 DTO
 * type: JOIN(입장) / CHAT(일반 메시지) / RENAME(닉네임 변경) / LEAVE(퇴장) / NOTICE(게임방 알림)
 */
public record ChatMessage(
        MessageType type,
        String sender,
        String content,
        long timestamp
) {
    public enum MessageType { JOIN, CHAT, RENAME, LEAVE, NOTICE }

    public static final int MAX_CONTENT = 1000;

    /** 사용자가 보낸 채팅 내용. 비었거나 너무 길면 거절한다 (전체/게임방 채팅 공통) */
    public static String content(String content) {
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("메시지를 입력하세요.");
        }
        if (content.length() > MAX_CONTENT) {
            throw new IllegalArgumentException("메시지는 " + MAX_CONTENT + "자까지 보낼 수 있습니다.");
        }
        return content;
    }

    public static ChatMessage of(MessageType type, String sender, String content) {
        return new ChatMessage(type, sender, content, System.currentTimeMillis());
    }
}
