package com.arcade.room;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.function.LongSupplier;
import java.util.stream.IntStream;

/**
 * 도토리 찾기(야바위). 라운드마다 똑같은 다람쥐 count마리 중 ball 자리의 다람쥐가 도토리를 보여주고(SHOW_MS), 숨기고(LOWER_MS),
 * steps대로 섞는다. 섞기가 끝나면 PICK_MS 안에 자리(0~count-1)를 하나 고른다.
 * 맞힌 사람은 먼저 고른 순서대로 3, 2, 1점(넷째부터 1점). 모두 골랐거나 시간이 끝나면 정답을 공개하고 REVEAL_MS 뒤 다음 라운드.
 * 긴장감은 많이 움직이는 것보다 박자로 낸다: 한 라운드 안에서 점점 빨라진다(마지막 RUSH번은 rush. 대신 적게, 가까운 자리끼리).
 * 눈으로 쫓을 수 있게 멀리 가는 섞기에는 시간을 더 준다.
 * 섞기는 쉬지 않고 이어진다. 도토리를 가진 다람쥐는 대부분 움직이고, 다가갔다 돌아오는 페이크(fake)가 섞인다.
 * rounds판 뒤 점수로 승자(공동 1등이면 무승부). 차례가 없다(turn -1). 혼자서도 한다
 */
class Shell extends ScoreGame {

    static final int SHOW_MS = 1800, LOWER_MS = 700, PICK_MS = 5000, REVEAL_MS = 3000, FIRST_MS = 800;
    static final int MIN_COUNT = 3, MAX_COUNT = 30, RUSH = 3;
    private static final double NEAR = 3.2;
    static final int[] POINTS = {3, 2, 1};

    /** 섞기 한 번. swap은 동시에 자리를 바꾸는 무리들([a, b]면 서로, [a, b, c]면 a→b→c→a), fake는 다가갔다 돌아오는 쌍들.
     * moveMs 동안 움직이고 바로 다음 섞기로 넘어간다 */
    record Step(List<List<Integer>> swap, List<List<Integer>> fake, int moveMs, boolean rush) {}

    /**
     * 클라이언트가 그릴 이번 라운드. inMs 뒤에 도토리를 보여주기 시작한다.
     * 지난 라운드의 정답(lastBall, -1 없음), 자리마다 고른 곳(lastPicks, -1 안 고름)과 얻은 점수(lastGains)도 같이
     */
    record Cups(int round, int count, int ball, List<Step> steps, long inMs, List<Boolean> picked,
                int lastBall, List<Integer> lastPicks, List<Integer> lastGains) {}

    private final int rounds, count;
    private final int[] scores, picks, order;
    private final LongSupplier clock;
    private final Random random;
    private int round, ball, picked, lastBall = -1;
    private List<Step> steps;
    private int[] lastPicks, lastGains;
    private long startAt;

    Shell(int players, int rounds, int count) {
        this(players, rounds, count, System::currentTimeMillis, new Random());
    }

    Shell(int players, int rounds, int count, LongSupplier clock, Random random) {
        super(players);
        this.rounds = rounds;
        this.count = count;
        this.scores = new int[players];
        this.picks = new int[players];
        this.order = new int[players];
        this.lastPicks = new int[players];
        this.lastGains = new int[players];
        Arrays.fill(lastPicks, -1);
        this.clock = clock;
        this.random = random;
        nextRound(FIRST_MS);
    }

    private void nextRound(long delay) {
        round++;
        ball = random.nextInt(count);
        steps = new ArrayList<>();
        int n = Math.min(13, 8 + round), at = ball;
        int base = Math.max(560, 700 - 20 * round);
        int leapAt = -4;
        for (int i = 0; i < n; i++) {
            boolean rush = i >= n - RUSH;
            int move = (int) (base * (rush ? 0.75 : 0.95 - 0.2 * i / (n - RUSH)));
            boolean leap = !rush && i - leapAt >= 4 && random.nextInt(100) < 25; // 끝에서 끝은 가끔, 잇달아 나오지 않게
            Step step = mix(at, rush, leap, move);
            if (leap) leapAt = i;
            steps.add(step);
            at = move(at, step);
        }
        startAt = clock.getAsLong() + delay;
        Arrays.fill(picks, -1);
        picked = 0;
    }

    /** 몇 무리만 자리를 바꾼다. 한 번에 움직이는 건 많아야 셋 중 둘(그래야 눈으로 따라간다). at은 지금 도토리 자리 */
    private Step mix(int at, boolean rush, boolean leap, int moveMs) {
        int groups = Math.max(1, Math.min(count / 3, 1 + count / 6 + (round + 1) / 3));
        if (rush) groups = Math.max(1, groups * 2 / 3);
        List<Integer> free = new ArrayList<>(IntStream.range(0, count).boxed().toList());
        Collections.shuffle(free, random);
        if (random.nextInt(100) < 75) Collections.swap(free, 0, free.indexOf(at));
        List<List<Integer>> swap = new ArrayList<>(), fake = new ArrayList<>();
        double longest = 0;
        for (int g = 0; g < groups && free.size() >= 2; g++) {
            int a = free.remove(0);
            // 보통은 NEAR칸 안에서 아무나. 멀리 가는 건(leap) 한 번에 한 쌍만
            boolean away = leap && g == 0;
            List<Integer> fit = free.stream().filter(x -> dist(a, x) > NEAR == away).toList();
            Integer b = fit.isEmpty() ? Collections.min(free, Comparator.comparingDouble(x -> dist(a, x))) : fit.get(0);
            free.remove(b);
            (random.nextInt(100) < 18 ? fake : swap).add(List.of(a, b));
            longest = Math.max(longest, dist(a, b));
        }
        // 두 칸 남짓까지는 moveMs, 더 멀면 거리만큼 길게
        return new Step(swap, fake, (int) (moveMs * Math.clamp(longest / 2.3, 1, 1.9)), rush);
    }

    /** 한 줄에 서는 수. 클라이언트 shellLayout과 같은 식이어야 한다 */
    private int cols() {
        return (int) Math.ceil(Math.sqrt(count * 1.9));
    }

    /** 두 자리가 몇 칸 떨어졌는지. 줄 사이는 조금 더 멀다 */
    private double dist(int a, int b) {
        return Math.hypot(a % cols() - b % cols(), 1.3 * (a / cols() - b / cols()));
    }

    /** 고를 수 있게 되는 시각 */
    private long pickAt() {
        return startAt + SHOW_MS + LOWER_MS + steps.stream().mapToLong(Step::moveMs).sum();
    }

    @Override
    public long deadline() {
        return pickAt() + PICK_MS;
    }

    /** 섞은 뒤 도토리를 가진 다람쥐의 자리 */
    int finalBall() {
        int at = ball;
        for (Step s : steps) at = move(at, s);
        return at;
    }

    /** 섞기 한 번 뒤 자리 at에 있던 다람쥐의 자리 */
    static int move(int at, Step s) {
        for (List<Integer> group : s.swap()) {
            int i = group.indexOf(at);
            if (i >= 0) return group.get((i + 1) % group.size());
        }
        return at;
    }

    @Override
    public void place(int player, int cell) {
        requirePlaying();
        // 섞기 전이나 이미 고른 뒤에 온 것은 조용히 무시한다
        if (out[player] || cell < 0 || cell >= count || picks[player] >= 0 || clock.getAsLong() < pickAt()) {
            return;
        }
        picks[player] = cell;
        order[player] = picked++;
        if (Game.left(out).stream().allMatch(p -> picks[p] >= 0)) endRound();
    }

    @Override
    public void timeOut() {
        endRound();
    }

    private void endRound() {
        int at = finalBall();
        // 맞힌 사람끼리 고른 순서. 틀린 사람이 먼저 골랐어도 순위는 맞힌 사람 사이에서만 센다
        Integer[] right = IntStream.range(0, picks.length).filter(p -> picks[p] == at).boxed()
                .sorted((a, b) -> order[a] - order[b]).toArray(Integer[]::new);
        lastGains = new int[picks.length];
        for (int i = 0; i < right.length; i++) {
            lastGains[right[i]] = POINTS[Math.min(i, POINTS.length - 1)];
            scores[right[i]] += lastGains[right[i]];
        }
        lastBall = at;
        lastPicks = picks.clone();
        if (round >= rounds) {
            finish();
        } else {
            nextRound(REVEAL_MS);
        }
    }

    Cups cups() {
        return new Cups(round, count, ball, steps, startAt - clock.getAsLong(),
                Arrays.stream(picks).mapToObj(p -> p >= 0).toList(), lastBall,
                Arrays.stream(lastPicks).boxed().toList(), Arrays.stream(lastGains).boxed().toList());
    }

    @Override
    public List<Integer> scores() {
        return Arrays.stream(scores).boxed().toList();
    }
}
