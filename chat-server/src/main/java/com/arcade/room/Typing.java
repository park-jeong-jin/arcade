package com.arcade.room;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntFunction;

/**
 * 타자 대결과 암산 대결 한 판. 라운드마다 모두에게 같은 문제를 보여주고, 게임판의 입력칸에 답을 먼저 친 사람이 1점을 받는다.
 * 타자 대결은 문장 자체가 답이고, 암산 대결은 "37 × 6" 같은 식을 보여주고 계산한 값이 답이다(Question).
 * 오타가 있으면 인정하지 않고 거절한다. 다시 쳐야 하니 그만큼 늦어지는 것이 벌칙이다.
 * 앞뒤 공백과 여러 칸 띄어쓰기만 봐준다.
 * 보여주는 문장은 단어 안 글자 사이에 보이지 않는 문자(HIDDEN)를 끼워 두어, 복사해서 붙여넣으면 서버가 알아챈다.
 * 목표 점수(target)에 먼저 닿은 사람이 이긴다. 시간 안에 아무도 못 치면 0점으로 넘어가고,
 * 그런 라운드가 IDLE_LIMIT번 이어지면 (모두 자리를 비웠다고 보고) 그때 점수로 끝낸다(공동 1등이면 무승부).
 * 모두 동시에 치므로 차례가 없다(turn은 -1). 나간 사람은 빠지고, 두 명 미만이 남으면 끝난다(혼자 하면 연습: 목표 점수까지 하거나 나가면 끝)
 */
class Typing extends ScoreGame {

    // 폭 없는 단어 결합 문자. 폭 없는 공백(U+200B)과 달리 단어 중간에서 줄이 바뀌지 않게 해 준다
    static final char HIDDEN = '\u2060';

    static final int IDLE_LIMIT = 3;

    private final int target;
    private final int[] scores;
    private final List<Integer> moves = new ArrayList<>(); // 끝난 라운드마다 먼저 친 자리, 못 쳤으면 -1
    private final IntFunction<Question> questions; // 라운드 번호(0부터) -> 문제
    private Question question;
    private Question last;
    private long started; // 이번 라운드가 시작된 시각(ms)
    private int idle;     // 아무도 못 치고 지나간 라운드가 몇 번 이어졌는지

    /** 한 라운드 문제. shown을 보여주고 answer를 똑같이 치면 맞는다. 타자 대결은 둘이 같다 */
    record Question(String shown, String answer) {}

    static Typing sentences(int players, int target) {
        return new Typing(players, target, shuffled());
    }

    static Typing arithmetic(int players, int target) {
        return new Typing(players, target, round -> arithmetic());
    }

    /** 검사 코드(RoomCheck)에서 문장 순서를 정해 놓고 확인할 때 쓴다. 라운드가 문장보다 많으면 처음부터 다시 쓴다 */
    Typing(int players, int target, List<String> sentences) {
        this(players, target, round -> {
            String line = sentences.get(round % sentences.size());
            return new Question(line, line);
        });
    }

    Typing(int players, int target, IntFunction<Question> questions) {
        super(players);
        this.target = target;
        this.scores = new int[players];
        this.questions = questions;
        nextRound();
    }

    static final String PLUS = "+", MINUS = "\u2212", TIMES = "\u00d7", DIVIDE = "\u00f7"; // + − × ÷

    /**
     * 암산 문제 하나. 답은 언제나 0 이상의 정수다.
     * 덧셈·뺄셈은 두 자리끼리, 곱셈은 두 자리 × 한 자리, 나눗셈은 나누어떨어지는 두 자리(이상) ÷ 한 자리
     */
    static Question arithmetic() {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        int a, b, answer;
        String op;
        switch (r.nextInt(4)) {
            case 0 -> { a = r.nextInt(10, 100); b = r.nextInt(10, 100); op = PLUS; answer = a + b; }
            case 1 -> { a = r.nextInt(20, 100); b = r.nextInt(10, a); op = MINUS; answer = a - b; }
            case 2 -> { a = r.nextInt(12, 100); b = r.nextInt(2, 10); op = TIMES; answer = a * b; }
            default -> { b = r.nextInt(2, 10); answer = r.nextInt(3, 26); a = b * answer; op = DIVIDE; }
        }
        return new Question(a + " " + op + " " + b, String.valueOf(answer));
    }

    @Override
    public void place(int player, int cell) {
        throw new IllegalArgumentException("게임판의 입력칸에 답을 입력해주세요.");
    }

    /** 이 사람이 답을 똑같이 쳤는지. 관전자와 빠진 사람은 안 된다 */
    boolean isAnswer(int player, String text) {
        return playing() && player >= 0 && !out[player] && clean(text).equals(question.answer());
    }

    /** 보여준 문장을 복사해서 붙여넣었는지 */
    boolean pasted(String text) {
        return playing() && text.indexOf(HIDDEN) >= 0;
    }

    /** 이번 라운드가 시작된 뒤 지난 시간(ms) */
    long elapsed() {
        return System.currentTimeMillis() - started;
    }

    void typed(int player) {
        scores[player]++;
        idle = 0;
        endRound(player, scores[player] >= target);
    }

    @Override
    public void timeOut() {
        endRound(-1, ++idle >= IDLE_LIMIT);
    }

    /** 두 명 미만이 남으면 끝난다 */
    @Override
    boolean done() {
        return Game.left(out).size() < 2;
    }

    @Override
    public List<Integer> moves() {
        return List.copyOf(moves);
    }

    /** 마지막으로 끝난 라운드의 문제. 암산은 "37 × 6 = 222"처럼 답까지 */
    @Override
    public String answer() {
        if (last == null) return null;
        return last.shown().equals(last.answer()) ? last.shown() : last.shown() + " = " + last.answer();
    }

    /** 이번 라운드의 답. 서버 안에서만 쓴다 */
    String sentence() {
        return question.answer();
    }

    /** 화면에 보여줄 문장. 띄어쓰기 옆을 빼고 글자 사이마다 HIDDEN이 들어 있다 (띄어쓰기에서는 줄이 바뀔 수 있게) */
    String prompt() {
        if (!playing()) return null;
        StringBuilder sb = new StringBuilder();
        for (char c : question.shown().toCharArray()) {
            if (!sb.isEmpty() && c != ' ' && sb.charAt(sb.length() - 1) != ' ') sb.append(HIDDEN);
            sb.append(c);
        }
        return sb.toString();
    }

    @Override
    public List<Integer> scores() {
        return Arrays.stream(scores).boxed().toList();
    }

    private void endRound(int typist, boolean last) {
        this.last = question;
        moves.add(typist);
        if (last) {
            finish();
        } else {
            nextRound();
        }
    }

    private void nextRound() {
        question = questions.apply(moves.size());
        started = System.currentTimeMillis();
    }

    private static String clean(String text) {
        return text.strip().replaceAll("\\s+", " ");
    }

    private static List<String> shuffled() {
        List<String> copy = new ArrayList<>(Arrays.asList(SENTENCES));
        Collections.shuffle(copy);
        return copy;
    }

    /** 문장부호 없이, 한 칸 띄어쓰기로만. 섞은 순서대로 쓰고, 다 쓰면 처음부터 다시 쓴다 */
    static final String[] SENTENCES = {
            "가는 말이 고와야 오는 말이 곱다",
            "낮말은 새가 듣고 밤말은 쥐가 듣는다",
            "원숭이도 나무에서 떨어질 때가 있다",
            "세 살 버릇 여든까지 간다",
            "천 리 길도 한 걸음부터",
            "고래 싸움에 새우 등 터진다",
            "윗물이 맑아야 아랫물이 맑다",
            "백지장도 맞들면 낫다",
            "티끌 모아 태산",
            "등잔 밑이 어둡다",
            "소 잃고 외양간 고친다",
            "콩 심은 데 콩 나고 팥 심은 데 팥 난다",
            "닭 쫓던 개 지붕 쳐다본다",
            "말 한마디로 천 냥 빚을 갚는다",
            "개구리 올챙이 적 생각 못 한다",
            "하늘이 무너져도 솟아날 구멍이 있다",
            "돌다리도 두들겨 보고 건너라",
            "빈 수레가 요란하다",
            "작은 고추가 더 맵다",
            "호랑이도 제 말 하면 온다",
            "오늘 점심은 김치찌개에 계란말이",
            "월요일 아침 알람은 왜 이렇게 빨리 울릴까",
            "퇴근길 지하철에서 졸다가 한 정거장 지나쳤다",
            "편의점 도시락 고르는 데 십 분 걸렸다",
            "고양이가 키보드 위를 지나가고 있습니다",
            "택배 기사님 문 앞에 놓아주세요",
            "회의는 짧게 결론은 명확하게",
            "비 오는 날에는 파전에 막걸리",
            "주말에 밀린 드라마 몰아보기",
            "냉장고에 넣어둔 케이크가 사라졌다",
            "와이파이 비밀번호 좀 알려주세요",
            "배터리가 일 퍼센트 남았습니다",
            "간장 공장 공장장은 강 공장장이다",
            "경찰청 철창살은 외철창살이냐 쌍철창살이냐",
            "내가 그린 기린 그림은 잘 그린 기린 그림이다",
            "저 콩깍지는 깐 콩깍지인가 안 깐 콩깍지인가",
            "들의 콩깍지는 깐 콩깍지인가 안 깐 콩깍지인가",
            "상표 붙인 큰 깡통은 깐 깡통인가 안 깐 깡통인가",
            "서울특별시 특허허가과 허가과장 허과장",
            "앞집 팥죽은 붉은 팥 풋팥죽이다",
            "같은 값이면 다홍치마",
            "발 없는 말이 천 리 간다",
            "바늘 도둑이 소도둑 된다",
            "우물 안 개구리",
            "꿩 먹고 알 먹는다",
            "남의 떡이 더 커 보인다",
            "될성부른 나무는 떡잎부터 알아본다",
            "금강산도 식후경",
            "믿는 도끼에 발등 찍힌다",
            "아니 땐 굴뚝에 연기 날까",
            "사공이 많으면 배가 산으로 간다",
            "가랑비에 옷 젖는 줄 모른다",
            "공든 탑이 무너지랴",
            "서당 개 삼 년이면 풍월을 읊는다",
            "누워서 떡 먹기",
            "쥐구멍에도 볕 들 날 있다",
            "열 번 찍어 안 넘어가는 나무 없다",
            "웃는 얼굴에 침 못 뱉는다",
            "출근하자마자 커피부터 한 잔",
            "점심 메뉴 정하는 게 제일 어렵다",
            "단톡방 알림이 삼백 개 쌓였다",
            "우산을 챙기면 비가 안 온다",
            "장바구니에 담아만 두고 결제는 안 했다",
            "엘리베이터 문이 닫히기 직전에 뛰어갔다",
            "강아지가 산책 가자고 현관에서 기다린다",
            "오늘따라 신호등이 전부 빨간불이다",
            "라면은 역시 밤 열한 시에 먹어야 맛있다",
            "이번 주말에는 꼭 대청소를 하겠다",
            "버스 정류장에 도착하니 버스가 막 떠났다",
            "휴대폰을 찾았는데 손에 들고 있었다",
            "다이어트는 내일부터 시작합니다",
            "마감 하루 전이 제일 집중이 잘 된다",
            "노트북 충전기를 집에 두고 왔다",
            "잠깐 누웠는데 눈 떠보니 아침이다",
            "한영 양장점 옆 한양 양장점",
            "철수 책상 철 책상",
            "신진 샹송 가수의 신춘 샹송 쇼",
            "저기 계신 저 분이 박 법학박사이고 여기 계신 이 분이 백 법학박사이다",
            "고려고 교복은 고급 교복이고 고려고 교복은 고급 원단을 사용했다",
            "작은 토끼 토끼 통 옆에는 큰 토끼 토끼 통이 있다",
    };
}
