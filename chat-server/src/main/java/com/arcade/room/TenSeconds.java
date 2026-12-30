package com.arcade.room;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.LongSupplier;
import java.util.stream.IntStream;

/**
 * 10초 맞추기. 다 같이 시작하는 시계를 처음 2초만 보고(그 뒤로는 화면이 가린다) 10초라고 생각할 때 누른다. 가장 가까운 사람이 1점(똑같으면 모두).
 * 혼자 하면 SOLO_MS 안에 들어야 1점. 모두 눌렀거나 LIMIT_MS가 지나면 REVEAL_MS 동안 모두의 시간을 공개한다. 그 전에는 누가 눌렀는지도 알리지 않는다(그게 힌트가 된다).
 * 시간은 화면이 재서 보낸다. 서버에 도착한 때로 재면 연결이 느린 사람이 손해다.
 * ponytail: 화면을 조작하면 10초로 보낼 수 있다. 실제로 도착한 때와 SLACK_MS 넘게 다른 값만 버린다.
 * 차례가 없다(turn -1). 혼자서도 한다
 */
class TenSeconds extends ScoreGame {

    static final int TARGET_MS = 10_000, READY_MS = 3_000, LIMIT_MS = 15_000, REVEAL_MS = 5_000, SOLO_MS = 300, SLACK_MS = 3_000;
    /** cell = 라운드 * ROUND + 누른 시간(ms) */
    static final int ROUND = 100_000;

    /** 자리마다 보내는 이번 라운드. inMs는 시계가 출발할 때까지 남은 시간(이미 출발했으면 음수), done은 내가 눌렀는지, times와 won은 공개하는 동안만(안 눌렀으면 -1), past는 끝난 라운드마다 점수를 얻은 자리들 */
    record Card(int round, long inMs, boolean done, int[] times, boolean[] won, List<List<Integer>> past) {}

    private final int rounds;
    private final LongSupplier clock;
    private final int[] scores, times;
    private final List<List<Integer>> past = new ArrayList<>();
    private boolean[] won;
    private int round; // 1부터
    private long startAt, until; // until은 라운드나 공개가 끝나는 시각
    private boolean revealing;

    TenSeconds(int players, int rounds) {
        this(players, rounds, System::currentTimeMillis);
    }

    TenSeconds(int players, int rounds, LongSupplier clock) {
        super(players);
        this.rounds = rounds;
        this.clock = clock;
        this.scores = new int[players];
        this.times = new int[players];
        nextRound();
    }

    private void nextRound() {
        round++;
        revealing = false;
        won = null;
        Arrays.fill(times, -1);
        startAt = clock.getAsLong() + READY_MS;
        until = startAt + LIMIT_MS;
    }

    @Override
    public void place(int player, int cell) {
        requirePlaying();
        long elapsed = clock.getAsLong() - startAt;
        // 이미 눌렀거나 공개하는 중이거나 지난 라운드에 보낸 것이 늦게 오면 조용히 무시한다
        if (out[player] || revealing || times[player] >= 0 || elapsed < 0 || cell / ROUND != round) return;
        int ms = cell % ROUND;
        times[player] = ms > elapsed || ms < elapsed - SLACK_MS ? (int) elapsed : ms;
        revealIfAllPressed();
    }

    private void revealIfAllPressed() {
        if (playing() && !revealing && Game.left(out).stream().allMatch(p -> times[p] >= 0)) reveal();
    }

    private void reveal() {
        revealing = true;
        until = clock.getAsLong() + REVEAL_MS;
        won = new boolean[times.length];
        List<Integer> pressed = Game.left(out).stream().filter(p -> times[p] >= 0).toList();
        int best = pressed.stream().mapToInt(this::error).min().orElse(0);
        for (int p : pressed) {
            won[p] = times.length == 1 ? error(p) <= SOLO_MS : error(p) == best;
            if (won[p]) scores[p]++;
        }
        past.add(IntStream.range(0, won.length).filter(p -> won[p]).boxed().toList());
    }

    private int error(int player) {
        return Math.abs(times[player] - TARGET_MS);
    }

    @Override
    public void timeOut() {
        if (!revealing) reveal();
        else if (round >= rounds) finish();
        else nextRound();
    }

    /** 남은 사람이 모두 누른 상태가 됐으면 바로 공개한다 */
    @Override
    public void resign(int player) {
        super.resign(player);
        revealIfAllPressed();
    }

    @Override
    public long deadline() {
        return until;
    }

    /** seat이 -1이면 관전자 */
    Card card(int seat) {
        return new Card(round, startAt - clock.getAsLong(), seat >= 0 && times[seat] >= 0, revealing ? times.clone() : null, won, List.copyOf(past));
    }

    @Override
    public List<Integer> scores() {
        return IntStream.of(scores).boxed().toList();
    }
}
