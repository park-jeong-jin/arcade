package com.arcade.chat;

import java.text.Normalizer;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Component;

/** 지금 사용 중인 닉네임 목록. 나가면 바로 풀리고, 서버를 재시작하면 비워진다. */
@Component
public class Nicknames {

    private static final int MAX_LENGTH = 20;

    private static final List<String> ADJECTIVES = List.of(
            "졸린", "용감한", "배고픈", "수줍은", "신나는", "엉뚱한", "느긋한", "씩씩한", "조용한", "반짝이는",
            "심심한", "똑똑한", "날쌘", "포근한", "당당한", "궁금한", "행복한", "새침한", "든든한", "명랑한");
    private static final List<String> NOUNS = List.of(
            "너구리", "수달", "고양이", "강아지", "펭귄", "다람쥐", "고슴도치", "부엉이", "돌고래", "토끼",
            "여우", "판다", "햄스터", "알파카", "거북이", "코알라", "호랑이", "오리", "미어캣", "카피바라");

    private final Set<String> inUse = ConcurrentHashMap.newKeySet();
    private final Map<String, Owner> owners = new ConcurrentHashMap<>();

    /**
     * 닉네임을 쓰는 연결. page(떠 있는 페이지마다)와 browser(브라우저마다)는 그 클라이언트만 아는 비밀 값이라 남에게 보내지 않는다.
     * held는 연결이 끊겨 방이 잡아두는 중인 것
     */
    private record Owner(String session, String page, String browser, boolean held) {
        /** 같은 페이지면 이전 연결은 죽은 것이고, 같은 브라우저면 끊긴 게 확실할 때만(다른 탭이 쓰는 중일 수 있다) 같은 사람으로 본다 */
        boolean isBack(String page, String browser) {
            return page != null && page.equals(this.page) || held && browser != null && browser.equals(this.browser);
        }
    }

    /** 입장. 쓰던 사람이 돌아왔으면 이전 연결이 아직 잡고 있어도 그 닉네임을 이어받고, 아니면 assign과 같다 */
    public synchronized String join(String wanted, String session, String page, String browser) {
        String name = normalize(wanted);
        Owner before = owners.get(name);
        if (before == null || !before.isBack(page, browser)) {
            name = assign(wanted);
        }
        owners.put(name, new Owner(session, page, browser, false));
        return name;
    }

    /** 원하는 닉네임을 쓸 수 있으면 그대로, 없거나 잘못됐거나 사용 중이면 랜덤으로 배정 */
    public synchronized String assign(String wanted) {
        String name = normalize(wanted);
        if (isValid(name) && inUse.add(name)) {
            return name;
        }
        for (int i = 0; i < 10; i++) {
            name = random();
            if (inUse.add(name)) {
                return name;
            }
        }
        // 계속 겹치면 숫자를 붙인다
        String base = name;
        for (int n = 2; !inUse.add(name); n++) {
            name = base + n;
        }
        return name;
    }

    /** 닉네임 변경. 쓸 수 없는 이름이면 예외를 던지고 기존 닉네임은 그대로 둔다 */
    public synchronized String change(String current, String wanted) {
        String name = normalize(wanted);
        if (!isValid(name)) {
            throw new IllegalArgumentException("닉네임은 1~" + MAX_LENGTH + "자로 입력하세요.");
        }
        if (!inUse.add(name)) {
            throw new IllegalArgumentException("이미 사용 중인 닉네임입니다.");
        }
        inUse.remove(current);
        Owner owner = owners.remove(current);
        if (owner != null) owners.put(name, owner);
        return name;
    }

    /** 이 닉네임을 쓰는 세션. 없으면 null. 초대를 그 사람에게 보내는 데 쓴다 */
    public String sessionOf(String name) {
        Owner owner = name == null ? null : owners.get(name);
        return owner == null ? null : owner.session;
    }

    /** 연결이 끊겼지만 방에 자리가 남아 있어 닉네임도 잡아둔다 */
    public synchronized void hold(String name) {
        owners.computeIfPresent(name, (n, o) -> new Owner(o.session, o.page, o.browser, true));
    }

    /** 이 세션이 쓰던 닉네임을 푼다. 그사이 다시 연결해 이어받았으면 그대로 둔다 */
    public synchronized void release(String name, String session) {
        if (Objects.equals(sessionOf(name), session)) {
            owners.remove(name);
            inUse.remove(name);
        }
    }

    /** 접속 중인 닉네임 (가나다순) */
    public List<String> list() {
        return inUse.stream().sorted().toList();
    }

    /** 이 세션이 입장할 때 배정받은 닉네임 */
    public static String current(SimpMessageHeaderAccessor accessor) {
        String name = (String) accessor.getSessionAttributes().get("username");
        if (name == null) {
            throw new IllegalArgumentException("아직 입장하지 않았습니다.");
        }
        return name;
    }

    /** 같은 한글이 다른 방식으로 조합돼 있어도 같은 닉네임으로 보이게 NFC로 맞춘다 */
    private static String normalize(String wanted) {
        return wanted == null ? "" : Normalizer.normalize(wanted, Normalizer.Form.NFC).strip();
    }

    /** 보이지 않는 글자(제어·서식 문자, 한글 채움 문자, 일반 공백이 아닌 공백)가 있으면 쓸 수 없다 */
    private static boolean isValid(String name) {
        return !name.isBlank() && name.length() <= MAX_LENGTH && name.codePoints().noneMatch(Nicknames::invisible);
    }

    private static boolean invisible(int c) {
        return switch (Character.getType(c)) {
            case Character.CONTROL, Character.FORMAT, Character.UNASSIGNED, Character.PRIVATE_USE,
                 Character.SURROGATE, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR -> true;
            case Character.SPACE_SEPARATOR -> c != ' ';
            default -> c == 0x115F || c == 0x1160 || c == 0x3164 || c == 0xFFA0 || c == 0x2800;
        };
    }

    private static String random() {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        return ADJECTIVES.get(r.nextInt(ADJECTIVES.size())) + " " + NOUNS.get(r.nextInt(NOUNS.size()));
    }
}
