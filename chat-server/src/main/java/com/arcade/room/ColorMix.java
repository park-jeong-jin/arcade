package com.arcade.room;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.LongSupplier;
import java.util.stream.IntStream;

/**
 * 색 맞추기. 라운드마다 모두 같은 목표색을 보고 물감 다섯 가지(PAINTS)를 방울로 섞어 비슷하게 만든다. 섞은 색은 방울들의 RGB 평균.
 * 목표색도 같은 물감을 섞어 만들어서 늘 똑같이 만들 수 있다. 점수는 눈에 보이는 색 차이(CIELAB)로 0~100점.
 * 모두 완료했거나 ROUND_MS가 지나면 REVEAL_MS 동안 모두의 색을 공개하고 다음 라운드로 간다. 완료를 안 눌렀어도 그때까지 섞은 색으로 채점한다.
 * rounds라운드 뒤 점수로 승자(공동 1등이면 무승부). 차례가 없다(turn -1). 혼자서도 한다
 */
class ColorMix extends ScoreGame {

    static final int ROUND_MS = 30_000, REVEAL_MS = 5_000, MAX_DROPS = 20;
    /** 검정, 흰색, 빨강, 초록, 파랑. 클라이언트 ColorMix.tsx와 순서가 같아야 한다 */
    static final int[][] PAINTS = {{0, 0, 0}, {255, 255, 255}, {255, 0, 0}, {0, 255, 0}, {0, 0, 255}};
    /** 배합 하나를 수로 적을 때 한 물감의 자리(0~MAX_DROPS)와, 배합의 가짓수 */
    static final int BASE = MAX_DROPS + 1, MIXES = BASE * BASE * BASE * BASE * BASE;

    /**
     * 자리마다 보내는 이번 라운드. 배합은 PAINTS 순서의 방울 수. mine은 내 배합(관전자는 빈 배열), done은 자리마다 완료했는지.
     * recipe(목표 배합), mixes와 gains(자리마다 배합과 얻은 점수)는 공개하는 동안만 있고 그 전에는 null
     */
    record Card(int round, int[] target, int[] mine, List<Boolean> done, int[] recipe, int[][] mixes, int[] gains) {}

    private final int rounds;
    private final LongSupplier clock;
    private final Random random;
    private final int[] scores, gains;
    private final int[][] mixes;
    private final boolean[] ready; // 이번 라운드에 완료한 자리
    private int round; // 1부터
    private int[] recipe;
    private long until; // 라운드나 공개가 끝나는 시각
    private boolean revealing;

    ColorMix(int players, int rounds) {
        this(players, rounds, System::currentTimeMillis, new Random());
    }

    ColorMix(int players, int rounds, LongSupplier clock, Random random) {
        super(players);
        this.rounds = rounds;
        this.clock = clock;
        this.random = random;
        this.scores = new int[players];
        this.gains = new int[players];
        this.mixes = new int[players][PAINTS.length];
        this.ready = new boolean[players];
        nextRound();
    }

    private void nextRound() {
        round++;
        revealing = false;
        int[] before = recipe;
        do recipe = randomRecipe(random); while (Arrays.equals(recipe, before));
        for (int[] mix : mixes) Arrays.fill(mix, 0);
        Arrays.fill(ready, false);
        until = clock.getAsLong() + ROUND_MS;
    }

    /** 물감 2~4가지를 1~4방울씩. 흑백만 섞은 회색은 너무 쉬워서 뺀다. 방울 수는 가장 작은 비율로 줄인다 */
    static int[] randomRecipe(Random random) {
        List<Integer> paints = new ArrayList<>(IntStream.range(0, PAINTS.length).boxed().toList());
        int[] mix = new int[PAINTS.length];
        do {
            Arrays.fill(mix, 0);
            Collections.shuffle(paints, random);
            for (int p : paints.subList(0, 2 + random.nextInt(3))) mix[p] = 1 + random.nextInt(4);
        } while (mix[2] + mix[3] + mix[4] == 0);
        int gcd = Arrays.stream(mix).reduce(0, ColorMix::gcd);
        return Arrays.stream(mix).map(n -> n / gcd).toArray();
    }

    private static int gcd(int a, int b) {
        return b == 0 ? a : gcd(b, a % b);
    }

    /** 섞은 색 [R, G, B]. 방울이 하나는 있어야 한다. 클라이언트 mixColor와 같은 식 */
    static int[] color(int[] mix) {
        int drops = Arrays.stream(mix).sum();
        return IntStream.range(0, 3).map(c ->
                (int) Math.round(IntStream.range(0, mix.length).map(p -> mix[p] * PAINTS[p][c]).sum() / (double) drops)).toArray();
    }

    /** 두 색이 비슷한 정도. 같으면 100, CIELAB 거리 50부터 0 */
    static int similarity(int[] a, int[] b) {
        double[] x = lab(a), y = lab(b);
        double distance = Math.sqrt(IntStream.range(0, 3).mapToDouble(i -> (x[i] - y[i]) * (x[i] - y[i])).sum());
        return (int) Math.max(0, Math.round(100 - 2 * distance));
    }

    /** sRGB(D65) -> CIELAB */
    private static double[] lab(int[] rgb) {
        double[] v = Arrays.stream(rgb).mapToDouble(c -> c / 255.0)
                .map(c -> c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4)).toArray();
        double x = curve((0.4124564 * v[0] + 0.3575761 * v[1] + 0.1804375 * v[2]) / 0.95047);
        double y = curve(0.2126729 * v[0] + 0.7151522 * v[1] + 0.0721750 * v[2]);
        double z = curve((0.0193339 * v[0] + 0.1191920 * v[1] + 0.9503041 * v[2]) / 1.08883);
        return new double[] {116 * y - 16, 500 * (x - y), 200 * (y - z)};
    }

    private static double curve(double t) {
        return t > 216.0 / 24389 ? Math.cbrt(t) : (24389.0 / 27 * t + 16) / 116;
    }

    /** cell = (라운드 * 2 + 완료) * MIXES + 배합(첫 물감이 가장 낮은 자리인 BASE진수). 방울을 바꿀 때마다 온다 */
    static int encode(int round, boolean done, int... mix) {
        int code = 0;
        for (int p = mix.length - 1; p >= 0; p--) code = code * BASE + mix[p];
        return (round * 2 + (done ? 1 : 0)) * MIXES + code;
    }

    @Override
    public void place(int player, int cell) {
        requirePlaying();
        // 공개하는 중이거나 이미 완료했거나 지난 라운드에 보낸 것이 늦게 오면 조용히 무시한다
        if (cell < 0 || out[player] || revealing || ready[player] || cell / MIXES / 2 != round) return;
        int[] mix = new int[PAINTS.length];
        for (int p = 0, code = cell % MIXES; p < mix.length; p++, code /= BASE) mix[p] = code % BASE;
        int drops = Arrays.stream(mix).sum();
        boolean done = cell / MIXES % 2 == 1;
        if (drops > MAX_DROPS) throw new IllegalArgumentException("물감은 " + MAX_DROPS + "방울까지 넣을 수 있습니다.");
        if (done && drops == 0) throw new IllegalArgumentException("물감을 한 방울 이상 넣어주세요.");
        mixes[player] = mix;
        ready[player] = done;
        revealIfAllReady();
    }

    private void revealIfAllReady() {
        if (playing() && !revealing && Game.left(out).stream().allMatch(p -> ready[p])) reveal();
    }

    private void reveal() {
        revealing = true;
        until = clock.getAsLong() + REVEAL_MS;
        Arrays.fill(gains, 0);
        for (int p : Game.left(out)) {
            if (Arrays.stream(mixes[p]).sum() == 0) continue;
            gains[p] = similarity(color(recipe), color(mixes[p]));
            scores[p] += gains[p];
        }
    }

    /** 남은 사람이 모두 완료한 상태가 됐으면 바로 공개한다 */
    @Override
    public void resign(int player) {
        super.resign(player);
        if (playing()) revealIfAllReady();
    }

    @Override
    public void timeOut() {
        if (!revealing) reveal();
        else if (round >= rounds) finish();
        else nextRound();
    }

    @Override
    public long deadline() {
        return until;
    }

    /** seat이 -1이면 관전자 */
    Card card(int seat) {
        return new Card(round, color(recipe), seat < 0 ? new int[0] : mixes[seat],
                IntStream.range(0, ready.length).mapToObj(p -> ready[p]).toList(),
                revealing ? recipe : null, revealing ? mixes : null, revealing ? gains : null);
    }

    @Override
    public List<Integer> scores() {
        return Arrays.stream(scores).boxed().toList();
    }
}
