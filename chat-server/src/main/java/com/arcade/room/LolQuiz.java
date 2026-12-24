package com.arcade.room;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.LongSupplier;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * 롤 퀴즈. 문제마다 모두가 게임판 입력칸(채팅도 된다)에 답을 치고, 먼저 맞힌 한 명이 1점을 받는다.
 * BLANKS_MS까지 못 맞히면 글자 수를 밑줄로 보여주고, 그 뒤로 QUESTION_MS까지 고르게 나눠 아무 글자나 하나씩 연다(셋 중 둘까지).
 * 누가 맞혔거나 시간이 끝나면 정답을 REVEAL_MS 동안 보여주고 다음 문제로 간다. 힌트가 열리는 때를 모두 마감(deadline)으로 삼는다.
 * 답은 정식 이름만 받고(줄임말은 오답) 띄어쓰기와 문장부호만 봐준다.
 * rounds문제 뒤 점수로 승자(공동 1등이면 무승부). 차례가 없다(turn -1). 혼자서도 한다
 */
class LolQuiz extends ScoreGame {

    /** 문제 종류. 규칙(Rules.quizKinds)에서는 더해서 쓴다 */
    static final int SKILL = 1, TITLE = 2, ITEM = 4, ALL = SKILL | TITLE | ITEM;
    static final int QUESTION_MS = 30_000, BLANKS_MS = 8_000, REVEAL_MS = 4_000;

    record Question(int kind, String text, String answer) {}

    /**
     * 자리마다 보내는 이번 문제. blanks는 글자 수 힌트(안 열린 글자는 _, 아직이면 null), answer는 정답을 공개하는 동안만.
     * leftMs는 이 문제의 남은 시간, solver는 맞힌 자리(-1 없음), misses는 내가 이번 문제에서 틀린 횟수
     */
    record Card(int round, int kind, String question, String blanks, String answer, long leftMs,
                int solver, int misses) {}

    /** 문제 목록. scripts/lol-quiz.py가 만든다 */
    static final List<Question> QUESTIONS = load();

    private final List<Question> questions; // 이번 판에 낼 문제들
    private final LongSupplier clock;
    private final Random random;
    private final int[] scores, misses;
    private int solver; // 이번 문제를 맞힌 자리. 아직이면 -1
    private int round; // 0부터
    private long startAt, revealUntil; // revealUntil은 정답을 공개하는 중이 아니면 0
    private int step; // 다음에 열 힌트. 0은 밑줄, 그 뒤로 한 글자씩, hints+1은 시간 끝
    private int hints; // 이번 문제에서 열 글자 수
    private char[] blanks;

    LolQuiz(int players, int rounds, int kinds) {
        this(players, pick(rounds, kinds, new Random()), System::currentTimeMillis, new Random());
    }

    LolQuiz(int players, List<Question> questions, LongSupplier clock, Random random) {
        super(players);
        this.questions = questions;
        this.clock = clock;
        this.random = random;
        this.scores = new int[players];
        this.misses = new int[players];
        ask();
    }

    /** 종류를 먼저 고르고 그 안에서 뽑는다. 스킬 문제가 훨씬 많아서 한데 섞으면 스킬만 나온다 */
    static List<Question> pick(int rounds, int kinds, Random random) {
        List<List<Question>> pools = new ArrayList<>();
        for (int kind : new int[] {SKILL, TITLE, ITEM}) {
            if ((kinds & kind) == 0) continue;
            List<Question> pool = new ArrayList<>(QUESTIONS.stream().filter(q -> q.kind() == kind).toList());
            Collections.shuffle(pool, random);
            pools.add(pool);
        }
        // 라운드는 최대 30이고 종류마다 문제가 그보다 훨씬 많아서 모자라지 않는다
        return IntStream.range(0, rounds).mapToObj(i -> pools.get(random.nextInt(pools.size())).removeLast()).toList();
    }

    private Question question() {
        return questions.get(round);
    }

    private void ask() {
        startAt = clock.getAsLong();
        revealUntil = 0;
        step = 0;
        blanks = question().answer().toCharArray();
        for (int i = 0; i < blanks.length; i++) {
            if (Character.isLetterOrDigit(blanks[i])) blanks[i] = '_';
        }
        hints = hidden().size() * 2 / 3;
        solver = -1;
        Arrays.fill(misses, 0);
    }

    private List<Integer> hidden() {
        return IntStream.range(0, blanks.length).filter(i -> blanks[i] == '_').boxed().toList();
    }

    /** 다음 힌트가 열리거나, 문제가 끝나거나, 다음 문제로 넘어가는 시각 */
    @Override
    public long deadline() {
        if (revealUntil != 0) return revealUntil;
        return startAt + BLANKS_MS + (long) (QUESTION_MS - BLANKS_MS) * step / (hints + 1);
    }

    @Override
    public void timeOut() {
        if (revealUntil != 0) {
            if (round + 1 >= questions.size()) {
                finish();
            } else {
                round++;
                ask();
            }
        } else if (step > hints) {
            reveal();
        } else {
            if (step > 0) {
                List<Integer> hidden = hidden();
                int at = hidden.get(random.nextInt(hidden.size()));
                blanks[at] = question().answer().charAt(at);
            }
            step++;
        }
    }

    private void reveal() {
        revealUntil = clock.getAsLong() + REVEAL_MS;
    }

    /** 이 사람이 이 글로 맞혔는지. 입력칸과 채팅에서 같이 쓴다. 정답을 공개하는 중이면 늘 false */
    boolean isAnswer(int player, String text) {
        return playing() && player >= 0 && !out[player] && revealUntil == 0 && answers().contains(plain(text));
    }

    /** 먼저 맞혔다. 바로 정답을 공개한다 */
    void solved(int player) {
        scores[player]++;
        solver = player;
        reveal();
    }

    /** 입력칸에 답을 친다. 정답을 공개하는 중에 온 것은 조용히 무시한다 */
    void answer(int player, String text) {
        requirePlaying();
        if (isAnswer(player, text)) solved(player);
        else if (revealUntil == 0) misses[player]++;
    }

    /** 받아주는 답. 변신하는 챔피언의 "음파 / 공명의 일격"은 둘 중 하나만 쳐도 된다 */
    private List<String> answers() {
        String answer = question().answer();
        return Stream.concat(Stream.of(answer), Arrays.stream(answer.split("[/|]"))).map(LolQuiz::plain).toList();
    }

    /** 띄어쓰기, 문장부호, 대소문자를 무시하고 비교한다 */
    private static String plain(String text) {
        return text.replaceAll("[^\\p{L}\\p{N}]", "").toLowerCase();
    }

    /** 이번 문제의 답. 서버 안에서만 쓴다 */
    String answerText() {
        return question().answer();
    }

    @Override
    public void place(int player, int cell) {
        throw new IllegalArgumentException("답을 입력해주세요.");
    }

    /** seat이 -1이면 관전자 */
    Card card(int seat) {
        boolean revealing = revealUntil != 0;
        return new Card(round + 1, question().kind(), question().text(), step > 0 ? new String(blanks) : null,
                revealing ? question().answer() : null, Math.max(0, startAt + QUESTION_MS - clock.getAsLong()),
                solver, seat < 0 ? 0 : misses[seat]);
    }

    @Override
    public List<Integer> scores() {
        return Arrays.stream(scores).boxed().toList();
    }

    private static List<Question> load() {
        try (InputStream in = LolQuiz.class.getResourceAsStream("/lol-quiz.tsv")) {
            if (in == null) throw new IllegalStateException("lol-quiz.tsv가 없습니다. scripts/lol-quiz.py로 만드세요.");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().map(line -> {
                String[] f = line.split("\t");
                return new Question(Integer.parseInt(f[0]), f[1], f[2]);
            }).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
