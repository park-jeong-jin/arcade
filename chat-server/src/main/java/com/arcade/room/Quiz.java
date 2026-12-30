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
 * 퀴즈. 문제마다 모두가 게임판 입력칸(채팅도 된다)에 답을 치고, 먼저 맞힌 한 명이 1점을 받는다.
 * BLANKS_MS까지 못 맞히면 글자 수를 밑줄로 보여주고, 그 뒤로 QUESTION_MS까지 고르게 나눠 아무 자리나 하나씩 초성을 연다.
 * 숫자나 영어가 섞인 답은 초성이 없어 글자를 그대로 열되 셋 중 둘까지만 연다.
 * 누가 맞혔거나 시간이 끝나면 정답을 REVEAL_MS 동안 보여주고 다음 문제로 간다. 힌트가 열리는 때를 모두 마감(deadline)으로 삼는다.
 * 답은 띄어쓰기와 문장부호만 봐주고, 다르게 불러도 되는 답은 문제마다 also에 적어 둔다.
 * rounds문제 뒤 점수로 승자(공동 1등이면 무승부). 차례가 없다(turn -1). 혼자서도 한다
 */
class Quiz extends ScoreGame {

    /** 문제 종류. 규칙(Rules.quizKinds)에서는 더해서 쓴다 */
    static final int SKILL = 1, TITLE = 2, ITEM = 4, IDIOM = 8, SLANG = 16, TRIVIA = 32, LINE = 64, ALL = 127;
    /** 화면에서는 한 종류로 고르는 롤 문제: 스킬·칭호·대사를 보고 챔피언 맞히기, 아이템 이름의 가린 단어 */
    static final int LOL = SKILL | TITLE | ITEM | LINE;
    /** 랜덤 게임에서 내는 종류. 종류를 고를 수 없으니, 아는 사람만 재밌는 롤은 뺀다 */
    static final int COMMON = IDIOM | SLANG | TRIVIA;
    static final int QUESTION_MS = 30_000, BLANKS_MS = 8_000, REVEAL_MS = 2_500;

    /** also는 정답 말고도 받아주는 답. 화면에는 answer만 보인다 */
    record Question(int kind, String text, String answer, List<String> also) {
        Question(int kind, String text, String answer) {
            this(kind, text, answer, List.of());
        }
    }

    /**
     * 자리마다 보내는 이번 문제. blanks는 글자 수 힌트(안 열린 글자는 _, 아직이면 null), answer는 정답을 공개하는 동안만.
     * leftMs는 이 문제의 남은 시간, solver는 맞힌 자리(-1 없음), misses는 내가 이번 문제에서 틀린 횟수
     */
    record Card(int round, int kind, String question, String blanks, String answer, long leftMs,
                int solver, int misses) {}

    /** 문제 목록. 상식·사자성어·신조어는 직접 쓴 quiz.tsv, 롤은 scripts/lol-quiz.py가 만든 lol-quiz.tsv */
    static final List<Question> QUESTIONS = Stream.of("/quiz.tsv", "/lol-quiz.tsv").flatMap(Quiz::load).toList();

    private final List<Question> questions; // 이번 판에 낼 문제들
    private final LongSupplier clock;
    private final Random random;
    private final int[] scores, misses;
    private int solver; // 이번 문제를 맞힌 자리. 아직이면 -1
    private int round; // 0부터
    private long startAt, revealUntil; // revealUntil은 정답을 공개하는 중이 아니면 0
    private int step; // 다음에 열 힌트. 0은 밑줄, 그 뒤로 한 자리씩, hints+1은 시간 끝
    private int hints; // 이번 문제에서 열 자리 수
    private char[] blanks;

    Quiz(int players, int rounds, int kinds) {
        this(players, pick(rounds, kinds, new Random()), System::currentTimeMillis, new Random());
    }

    Quiz(int players, List<Question> questions, LongSupplier clock, Random random) {
        super(players);
        this.questions = questions;
        this.clock = clock;
        this.random = random;
        this.scores = new int[players];
        this.misses = new int[players];
        ask();
    }

    /** 종류를 먼저 고르고(롤은 통틀어 하나로 치고, 뽑히면 그 안에서 다시 고른다) 그 안에서 뽑는다. 스킬 문제가 훨씬 많아서 한데 섞으면 스킬만 나온다 */
    static List<Question> pick(int rounds, int kinds, Random random) {
        List<List<List<Question>>> groups = new ArrayList<>();
        for (int[] group : new int[][] {{SKILL, TITLE, ITEM, LINE}, {IDIOM}, {SLANG}, {TRIVIA}}) {
            List<List<Question>> pools = new ArrayList<>();
            for (int kind : group) {
                if ((kinds & kind) == 0) continue;
                List<Question> pool = new ArrayList<>(QUESTIONS.stream().filter(q -> q.kind() == kind).toList());
                Collections.shuffle(pool, random);
                pools.add(pool);
            }
            if (!pools.isEmpty()) groups.add(pools);
        }
        // 라운드는 최대 30이고 종류마다 문제가 그보다 훨씬 많아서 모자라지 않는다
        return IntStream.range(0, rounds).mapToObj(i -> {
            List<List<Question>> pools = groups.get(random.nextInt(groups.size()));
            return pools.get(random.nextInt(pools.size())).removeLast();
        }).toList();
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
        hints = hidden().stream().allMatch(i -> isSyllable(question().answer().charAt(i))) ? hidden().size() : hidden().size() * 2 / 3;
        solver = -1;
        Arrays.fill(misses, 0);
    }

    private List<Integer> hidden() {
        return IntStream.range(0, blanks.length).filter(i -> blanks[i] == '_').boxed().toList();
    }

    private static boolean isSyllable(char c) {
        return c >= '가' && c <= '힣';
    }

    /** 초성. 한글이 아니면 그 글자 그대로. 초성 하나마다 중성 21 x 종성 28 = 588글자가 이어진다 */
    static char initial(char c) {
        return isSyllable(c) ? "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ".charAt((c - '가') / 588) : c;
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
                blanks[at] = initial(question().answer().charAt(at));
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

    /** 입력칸에 친 글을 채팅으로도 보여줄지. 맞혔으면 false, 오답이거나 정답을 공개하는 중에 친 말이면 true */
    boolean answer(int player, String text) {
        requirePlaying();
        if (out[player]) throw new IllegalArgumentException("기권해서 답할 수 없습니다."); // 오답으로 치면 정답이 채팅에 공개된다
        if (revealUntil != 0) return true;
        if (isAnswer(player, text)) {
            solved(player);
            return false;
        }
        misses[player]++;
        return true;
    }

    /** 받아주는 답 */
    private List<String> answers() {
        return Stream.concat(Stream.of(question().answer()), question().also().stream()).map(Quiz::plain).toList();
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

    /** 한 줄은 탭으로 나눈 종류, 문제, 정답, (있으면) 받아줄 다른 답들을 |로 이은 것 */
    private static Stream<Question> load(String file) {
        try (InputStream in = Quiz.class.getResourceAsStream(file)) {
            if (in == null) throw new IllegalStateException(file + "가 없습니다.");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().map(line -> {
                String[] f = line.split("\t");
                return new Question(Integer.parseInt(f[0]), f[1], f[2], f.length > 3 ? List.of(f[3].split("\\|")) : List.of());
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
