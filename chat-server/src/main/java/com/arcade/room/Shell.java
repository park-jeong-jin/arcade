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
 * 도토리 찾기(야바위). 라운드마다 똑같은 다람쥐 count마리 중 balls 자리의 다람쥐들이 도토리를 보여주고(SHOW_MS), 숨기고(LOWER_MS),
 * steps대로 섞는다. 섞기가 끝나면 PICK_MS 안에 자리(0~count-1)를 도토리 수만큼 고른다. 고른 것은 바꿀 수 없다.
 * 도토리마다 맞힌 사람은 먼저 고른 순서대로 3, 2, 1점(넷째부터 1점). 모두 골랐거나 시간이 끝나면 정답을 공개하고 REVEAL_MS 뒤 다음 라운드.
 * 긴장감은 많이 움직이는 것보다 박자로 낸다: 한 라운드 안에서 점점 빨라진다(마지막 RUSH번은 rush. 대신 적게, 가까운 자리끼리).
 * 눈으로 쫓을 수 있게 멀리 가는 섞기에는 시간을 더 준다.
 * 섞기는 쉬지 않고 이어진다. 도토리를 가진 다람쥐는 대부분 움직이고, 다가갔다 돌아오는 페이크(fake)가 섞인다.
 * rounds판 뒤 점수로 승자(공동 1등이면 무승부). 차례가 없다(turn -1). 혼자서도 한다
 */
class Shell extends ScoreGame {

    static final int SHOW_MS = 1800, LOWER_MS = 700, PICK_MS = 5000, REVEAL_MS = 3000, FIRST_MS = 800;
    static final int MIN_COUNT = 3, MAX_COUNT = 30, MAX_ACORNS = 3, RUSH = 3;
    private static final double NEAR = 3.2;
    static final int[] POINTS = {3, 2, 1};

    /** 섞기 한 번. swap은 동시에 자리를 바꾸는 무리들([a, b]면 서로, [a, b, c]면 a→b→c→a), fake는 다가갔다 돌아오는 쌍들.
     * moveMs 동안 움직이고 바로 다음 섞기로 넘어간다 */
    record Step(List<List<Integer>> swap, List<List<Integer>> fake, int moveMs, boolean rush) {}

    /**
     * 클라이언트가 그릴 이번 라운드. inMs 뒤에 도토리를 보여주기 시작한다.
     * picked는 자리마다 도토리 수만큼 다 골랐는지. 지난 라운드의 정답(lastBalls, 첫 라운드면 비어 있음), 자리마다 고른 곳들(lastPicks)과 고른 것마다 얻은 점수(lastGains)도 같이
     */
    record Cups(int round, int count, List<Integer> balls, List<Step> steps, long inMs, List<Boolean> picked,
                List<Integer> lastBalls, List<List<Integer>> lastPicks, List<List<Integer>> lastGains) {}

    private record Pick(int player, int cell) {}

    private final int rounds, count, acorns;
    private final int[] scores;
    private final List<Pick> picks = new ArrayList<>(); // 이번 라운드에 고른 것들을 고른 순서대로
    private final LongSupplier clock;
    private final Random random;
    private int round;
    private List<Integer> balls, lastBalls = List.of();
    private List<Step> steps;
    private List<List<Integer>> lastPicks = List.of(), lastGains = List.of();
    private long startAt;

    Shell(int players, int rounds, int count, int acorns) {
        this(players, rounds, count, acorns, System::currentTimeMillis, new Random());
    }

    Shell(int players, int rounds, int count, int acorns, LongSupplier clock, Random random) {
        super(players);
        this.rounds = rounds;
        this.count = count;
        this.acorns = acorns;
        this.scores = new int[players];
        this.clock = clock;
        this.random = random;
        nextRound(FIRST_MS);
    }

    private void nextRound(long delay) {
        round++;
        balls = random.ints(0, count).distinct().limit(acorns).boxed().toList();
        steps = new ArrayList<>();
        int n = Math.min(14, 8 + level());
        List<Integer> at = balls;
        int base = Math.max(540, 700 - 20 * level());
        int leapAt = -4;
        for (int i = 0; i < n; i++) {
            boolean rush = i >= n - RUSH;
            int move = (int) (base * (rush ? 0.75 : 0.95 - 0.2 * i / (n - RUSH)));
            boolean leap = !rush && i - leapAt >= 4 && random.nextInt(100) < 25; // 끝에서 끝은 가끔, 잇달아 나오지 않게
            Step step = mix(at, rush, leap, move);
            if (leap) leapAt = i;
            steps.add(step);
            at = moveAll(at, step);
        }
        startAt = clock.getAsLong() + delay;
        picks.clear();
    }

    /** 섞는 횟수·속도·무리 수를 정하는 난이도. 1라운드가 6에서 시작해 천천히 오른다. 8이면 가장 빠르다 */
    private int level() {
        return Math.max(round, (round + 12) / 2);
    }

    /** 몇 무리만 자리를 바꾼다. 한 번에 움직이는 건 많아야 셋 중 둘(그래야 눈으로 따라간다). at은 지금 도토리 자리들 */
    private Step mix(List<Integer> at, boolean rush, boolean leap, int moveMs) {
        int groups = Math.max(1, Math.min(count / 3, 1 + count / 6 + (level() + 1) / 3));
        if (rush) groups = Math.max(1, groups * 2 / 3);
        List<Integer> free = new ArrayList<>(IntStream.range(0, count).boxed().toList());
        Collections.shuffle(free, random);
        if (random.nextInt(100) < 75) Collections.swap(free, 0, free.indexOf(at.get(random.nextInt(at.size()))));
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

    /** 섞은 뒤 도토리를 가진 다람쥐들의 자리 */
    List<Integer> finalBalls() {
        List<Integer> at = balls;
        for (Step s : steps) at = moveAll(at, s);
        return at;
    }

    private static List<Integer> moveAll(List<Integer> at, Step s) {
        return at.stream().map(a -> move(a, s)).toList();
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
        // 섞기 전이나 다 고른 뒤에 온 것, 이미 고른 다람쥐는 조용히 무시한다
        if (out[player] || cell < 0 || cell >= count || donePicking(player) || cellsOf(player).contains(cell) || clock.getAsLong() < pickAt()) {
            return;
        }
        picks.add(new Pick(player, cell));
        endIfAllPicked();
    }

    /** 이번 라운드에 그 사람이 고른 자리들 */
    private List<Integer> cellsOf(int player) {
        return picks.stream().filter(p -> p.player() == player).map(Pick::cell).toList();
    }

    private boolean donePicking(int player) {
        return cellsOf(player).size() >= acorns;
    }

    private void endIfAllPicked() {
        if (playing() && Game.left(out).stream().allMatch(this::donePicking)) endRound();
    }

    /** 아직 안 고른 마지막 사람이 나갔으면 기다리지 않고 공개한다 */
    @Override
    public void resign(int player) {
        super.resign(player);
        endIfAllPicked();
    }

    @Override
    public void timeOut() {
        endRound();
    }

    private void endRound() {
        lastBalls = finalBalls();
        lastPicks = IntStream.range(0, scores.length).mapToObj(this::cellsOf).toList();
        lastGains = IntStream.range(0, scores.length)
                .mapToObj(p -> picks.stream().filter(k -> k.player() == p).map(this::gain).toList()).toList();
        for (int p = 0; p < scores.length; p++) {
            scores[p] += lastGains.get(p).stream().mapToInt(Integer::intValue).sum();
        }
        if (round >= rounds) {
            finish();
        } else {
            nextRound(REVEAL_MS);
        }
    }

    /** 그 다람쥐가 도토리를 가졌으면 같은 다람쥐를 먼저 고른 사람 수에 따라 3, 2, 1점 */
    private int gain(Pick pick) {
        if (!lastBalls.contains(pick.cell())) return 0;
        long ahead = picks.stream().takeWhile(p -> p != pick).filter(p -> p.cell() == pick.cell()).count();
        return POINTS[(int) Math.min(ahead, POINTS.length - 1)];
    }

    Cups cups() {
        return new Cups(round, count, balls, steps, startAt - clock.getAsLong(),
                IntStream.range(0, scores.length).mapToObj(this::donePicking).toList(), lastBalls, lastPicks, lastGains);
    }

    @Override
    public List<Integer> scores() {
        return Arrays.stream(scores).boxed().toList();
    }
}
