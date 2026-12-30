package com.arcade.room;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 그림 맞히기 한 판. 그리는 사람만 제시어를 보고 그림을 그리고, 나머지는 방 채팅으로 맞힌다.
 * 처음 그리는 사람은 무작위다. 처음 맞힌 사람과 그린 사람이 1점씩 받고, 맞힌 사람이 다음에 그린다. 시간이 끝나면 다음 자리가 그린다.
 * rounds번 그리면 끝나고 점수가 가장 높은 사람이 이긴다(공동 1등이면 무승부).
 * 나간 사람은 빠지고, 두 명 미만이 남으면 그 자리에서 끝난다
 */
class Drawing extends ScoreGame {

    static final int COLORS = 12;   // 클라이언트 Sketch.tsx의 COLORS 수와 같아야 한다
    static final int WIDTHS = 5;    // Sketch.tsx의 WIDTHS 수와 같아야 한다
    static final int WIDTH = 1000;  // 그림 좌표 범위. 높이는 3/4
    static final int HEIGHT = 750;
    private static final int MAX_POINTS = 400;   // 한 조각의 숫자 수 (x, y 200쌍)
    // 한 라운드에 모아두는 좌표 숫자의 합. 90초를 쉬지 않고 그려도 1만 개 남짓이라 넉넉하고,
    // 중간에 들어온 사람에게 보내는 방 상태가 수백 KB를 넘지 않게 막는다
    private static final int MAX_TOTAL = 60_000;

    /** 선 한 조각. points는 x, y가 번갈아 오는 좌표. clear면 판을 지운다 */
    record Stroke(int color, int width, int[] points, boolean clear) {}

    private final int rounds;
    private final int[] scores;
    private final List<Integer> moves = new ArrayList<>(); // 끝난 라운드마다 맞힌 자리, 못 맞혔으면 -1
    private final List<Stroke> strokes = new ArrayList<>(); // 이번 라운드 그림. 중간에 들어온 사람에게 보낸다
    private int total; // strokes의 좌표 숫자 합
    private final List<String> pool;
    private final Deque<String> words = new ArrayDeque<>();
    private int drawer;
    private String word;
    private String lastWord;

    Drawing(int players, int rounds) {
        this(players, rounds, shuffled(WORDS.values().stream().flatMap(List::stream).toList()), ThreadLocalRandom.current().nextInt(players));
    }

    /** 검사 코드(RoomCheck)에서 제시어 순서와 처음 그릴 사람을 정해 놓고 확인할 때 쓴다 */
    Drawing(int players, int rounds, List<String> words, int firstDrawer) {
        super(players);
        this.drawer = firstDrawer;
        this.rounds = rounds;
        this.scores = new int[players];
        this.pool = words;
        this.words.addAll(words);
        this.word = nextWord();
    }

    @Override
    public void place(int player, int cell) {
        throw new IllegalArgumentException("그림 맞히기는 채팅으로 맞혀주세요.");
    }

    /** 이 사람이 이 채팅으로 맞혔는지. 그리는 사람과 빠진 사람은 맞힐 수 없다 */
    boolean isAnswer(int player, String text) {
        return playing() && player >= 0 && player != drawer && !out[player] && normalize(text).equals(normalize(word));
    }

    /**
     * 채팅에 제시어가 들어 있는지. 제시어를 아는 사람(그리는 사람)이 흘리지 못하게 막는 데 쓴다.
     * 한 글자 제시어("해", "게")는 흔한 글자라 낱말 하나로 쓴 경우만 막는다
     */
    boolean mentions(String text) {
        return playing() && mentions(text, word);
    }

    static boolean mentions(String text, String word) {
        String w = normalize(word);
        if (w.length() > 1) return normalize(text).contains(w);
        return Arrays.stream(text.split("\\s+")).anyMatch(t -> normalize(t).equals(w));
    }

    void guessed(int player) {
        scores[player]++;
        scores[drawer]++;
        endRound(player, player);
    }

    /** 그리는 사람의 선 한 조각을 검사해서 모아둔다. 좌표는 판 안으로 자른 사본을 돌려준다 */
    Stroke draw(int player, Stroke stroke) {
        if (!playing() || player != drawer) {
            throw new IllegalArgumentException("그리는 사람만 그릴 수 있습니다.");
        }
        if (stroke.clear()) {
            strokes.clear();
            total = 0;
            return new Stroke(0, 0, new int[0], true);
        }
        int[] p = stroke.points();
        if (stroke.color() < 0 || stroke.color() >= COLORS || stroke.width() < 0 || stroke.width() >= WIDTHS
                || p == null || p.length < 2 || p.length > MAX_POINTS || p.length % 2 != 0) {
            throw new IllegalArgumentException("그릴 수 없는 선입니다.");
        }
        if (total + p.length > MAX_TOTAL) {
            throw new IllegalArgumentException("더 그릴 수 없습니다. 지우고 다시 그려주세요.");
        }
        int[] clamped = new int[p.length];
        for (int i = 0; i < p.length; i++) {
            clamped[i] = Math.max(0, Math.min(i % 2 == 0 ? WIDTH : HEIGHT, p[i]));
        }
        Stroke clean = new Stroke(stroke.color(), stroke.width(), clamped, false);
        strokes.add(clean);
        total += clamped.length;
        return clean;
    }

    /** 시간이 끝나면 아무도 못 맞힌 채 다음 자리가 그린다 (그리는 사람이 지는 게 아니다) */
    @Override
    public void timeOut() {
        endRound(-1, Game.next(drawer, out));
    }

    @Override
    public void resign(int player) {
        super.resign(player);
        if (playing() && player == drawer) endRound(-1, Game.next(drawer, out));
    }

    /** 지금 그리는 자리 */
    @Override
    public int turn() {
        return drawer;
    }

    @Override
    public List<Integer> moves() {
        return List.copyOf(moves);
    }

    /** 마지막으로 끝난 라운드의 제시어 */
    @Override
    public String answer() {
        return lastWord;
    }

    /** 이번 라운드 제시어. 서버 안에서만 쓴다 */
    String word() {
        return word;
    }

    /** 자리마다 보여줄 제시어: 그리는 사람은 제시어, 나머지는 글자 수만 */
    String prompt(int seat) {
        if (!playing()) return null;
        return seat == drawer ? word : word.length() + "글자";
    }

    @Override
    public List<Integer> scores() {
        return Arrays.stream(scores).boxed().toList();
    }

    List<Stroke> strokes() {
        return List.copyOf(strokes);
    }

    private void endRound(int guesser, int nextDrawer) {
        lastWord = word;
        moves.add(guesser);
        strokes.clear();
        total = 0;
        if (moves.size() >= rounds) {
            finish();
        } else {
            drawer = nextDrawer;
            word = nextWord();
        }
    }

    /**
     * 판을 시작할 때 섞어 둔 목록에서 차례로 꺼내므로 한 판 안에서는 같은 단어가 다시 나오지 않는다.
     * 라운드는 최대 30(Room.changeRules)이고 목록이 그보다 훨씬 길어서, 아래 다시 채우기는 실제로는 일어나지 않는다
     */
    private String nextWord() {
        if (words.isEmpty()) {
            words.addAll(shuffled(pool));
        }
        return words.poll();
    }

    private static List<String> shuffled(List<String> list) {
        List<String> copy = new ArrayList<>(list);
        Collections.shuffle(copy);
        return copy;
    }

    /** 띄어쓰기, 문장부호, 대소문자를 무시하고 비교한다 */
    static String normalize(String text) {
        return text.replaceAll("[^\\p{L}\\p{N}]", "").toLowerCase();
    }

    /** 주제마다 그리기 쉬운 제시어. 한 판 안에서는 같은 단어가 다시 나오지 않는다 (nextWord 참고). 라이어 게임도 쓴다 */
    static final Map<String, List<String>> WORDS = Map.of(
            "동물", List.of(
                    "고양이", "강아지", "토끼", "코끼리", "기린", "사자", "호랑이", "펭귄", "돼지", "닭",
                    "오리", "거북이", "뱀", "물고기", "상어", "고래", "문어", "게", "나비", "벌",
                    "개미", "달팽이", "부엉이", "원숭이", "곰", "여우", "말", "소", "양", "공룡",
                    "판다", "고슴도치", "다람쥐", "개구리", "악어", "하마", "얼룩말", "홍학", "공작", "앵무새",
                    "해파리", "불가사리", "오징어", "거미", "무당벌레"),
            "음식", List.of(
                    "사과", "바나나", "수박", "포도", "딸기", "당근", "피자", "햄버거", "라면", "김밥",
                    "아이스크림", "케이크", "도넛", "치킨", "계란후라이", "떡볶이", "핫도그", "쿠키", "우유", "커피",
                    "주먹밥", "만두", "초밥", "감자튀김", "팝콘", "솜사탕", "막대사탕", "와플", "샌드위치", "파인애플",
                    "체리", "옥수수", "브로콜리", "고구마"),
            "물건", List.of(
                    "우산", "안경", "시계", "가위", "연필", "책", "의자", "침대", "냉장고", "텔레비전",
                    "컴퓨터", "휴대폰", "카메라", "열쇠", "자물쇠", "전구", "양초", "선풍기", "모자", "신발",
                    "양말", "장갑", "가방", "왕관", "반지", "칫솔", "거울", "빗자루", "풍선", "선물",
                    "망원경", "돋보기", "나침반", "지구본", "망치", "사다리", "바구니", "주전자", "프라이팬", "숟가락",
                    "컵", "그네", "미끄럼틀", "텐트", "낚싯대", "볼링공", "축구공", "야구방망이", "썰매", "튜브",
                    "크리스마스트리", "피아노", "기타", "드럼", "트럼펫", "다이아몬드", "보물상자"),
            "탈것", List.of(
                    "자동차", "버스", "기차", "비행기", "배", "자전거", "로켓", "헬리콥터", "트럭", "오토바이",
                    "잠수함", "열기구", "소방차", "구급차", "지하철", "요트"),
            "자연과 풍경", List.of(
                    "해", "달", "별", "구름", "비", "눈사람", "무지개", "번개", "산", "바다",
                    "섬", "나무", "꽃", "선인장", "버섯", "화산", "집", "성", "다리", "등대",
                    "폭포", "사막", "피라미드", "회오리", "해바라기", "장미", "야자수", "눈송이"),
            "사람과 괴물", List.of(
                    "유령", "로봇", "외계인", "해적", "마법사", "공주", "닌자", "경찰", "의사", "요리사",
                    "소방관", "허수아비", "미라", "천사", "악마", "산타클로스", "인어", "드래곤", "좀비", "피에로"),
            "요즘 것", List.of(
                    "노트북", "태블릿", "스마트워치", "무선이어폰", "헤드셋", "게임기", "드론", "전동킥보드", "전기차", "로봇청소기",
                    "셀카봉", "충전기", "배터리", "와이파이", "QR코드", "택배상자", "마스크", "에어컨", "신호등", "엘리베이터",
                    "편의점", "버블티", "탕후루", "마라탕", "붕어빵", "인형뽑기", "노래방", "이모티콘", "좋아요", "하트"),
            "브랜드", List.of(
                    "아이폰", "에어팟", "갤럭시", "유튜브", "인스타그램", "카카오톡", "넷플릭스", "구글", "맥도날드", "스타벅스",
                    "코카콜라", "나이키", "레고", "테슬라", "당근마켓", "배달의민족"),
            "캐릭터", List.of(
                    "포켓몬", "피카츄", "마리오", "미키마우스", "헬로키티", "스폰지밥", "짱구", "뽀로로", "도라에몽", "펭수",
                    "라이언", "스누피", "슈퍼맨", "스파이더맨", "배트맨", "엘사"));
}
