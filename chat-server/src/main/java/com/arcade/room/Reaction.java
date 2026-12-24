package com.arcade.room;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.LongSupplier;

/**
 * 반응속도 대결 한 판. 라운드마다 1.5~4초 뒤 판의 무작위 자리에 표적이 뜨고, 먼저 누른 사람이 1점. 목표 점수(goal)에 먼저 닿으면 이긴다.
 * 표적은 동그라미이고 크기는 라운드마다 무작위(MIN_SIZE~MAX_SIZE).
 * 아웃은 없다. 빗나간 클릭(뜨기 전이나 빈 곳)은 화면이 보내지 않고 그 자리에 표시만 한다. 다시 누르면 된다.
 * 위치와 뜨는 시각은 라운드를 시작할 때 미리 보내고(target), 화면이 그 시각에 띄운다. 서버가 따로 시각을 맞춰 보낼 필요가 없다.
 * 수는 cell = 맞힌 라운드 번호. 지난 라운드의 클릭과, 뜨기 전에 도착한 맞힘(화면을 조작한 것)은 무시한다.
 * 맞혔는지(표적 안을 눌렀는지)는 화면을 믿는다. 먼저 도착한 맞힘이 이긴다.
 * ponytail: 위치를 미리 보내니 조작하면 어디 뜰지 알 수 있다. 뜨기 전 맞힘은 버리니 얻는 건 커서를 미리 갖다 놓는 정도라 막지 않는다.
 * 아무도 못 누른 라운드가 IDLE_LIMIT번 이어지면 그때 점수로 끝낸다. 차례가 없다(turn -1). 혼자서도 한다(연습)
 */
class Reaction extends ScoreGame {

    static final int IDLE_LIMIT = 3;
    static final double MIN_SIZE = 0.05, MAX_SIZE = 0.16; // 표적 지름, 판 가로 비율
    static final long WAIT_MS = 3_000; // 표적이 뜬 뒤 기다리는 시간
    static final double ASPECT = 1.5;  // 판의 가로:세로. 클라이언트 .reaction-board와 같게

    /**
     * 화면에 보낼 이번 라운드. x, y는 표적 가운데(판의 가로·세로 비율 0~1), size는 지름(판 가로 비율).
     * inMs는 표적이 뜰 때까지 남은 시간(이미 떴으면 0 이하)
     */
    record Target(int round, double x, double y, double size, long inMs) {}

    private final int goal;
    private final int[] scores;
    private final List<Integer> movers = new ArrayList<>();  // 라운드마다 맞힌 자리, 아무도 못 맞혔으면 -1
    private final List<String> results = new ArrayList<>();  // 라운드마다 반응 시간(ms), 못 맞혔으면 ""
    private final LongSupplier clock;
    private int round;
    private double x, y, size;
    private long appearAt;
    private int idle;

    Reaction(int players, int goal) {
        this(players, goal, System::currentTimeMillis);
    }

    /** 검사 코드(RoomCheck)에서 시계를 정해 놓고 확인할 때 쓴다 */
    Reaction(int players, int goal, LongSupplier clock) {
        super(players);
        this.goal = goal;
        this.scores = new int[players];
        this.clock = clock;
        nextRound();
    }

    @Override
    public void place(int player, int cell) {
        requirePlaying();
        if (out[player]) {
            throw new IllegalArgumentException("게임에서 빠졌습니다.");
        }
        long now = clock.getAsLong();
        if (cell != round || now < appearAt) {
            return; // 지난 라운드의 클릭이거나 뜨기 전에 온 맞힘
        }
        scores[player]++;
        idle = 0;
        endRound(player, String.valueOf(now - appearAt));
    }

    @Override
    public void timeOut() {
        idle++;
        endRound(-1, "");
    }

    /** 둘 이상이 하다 한 명만 남으면 그 사람이 이긴다. 혼자 하다 나가면 그냥 끝 */
    @Override
    boolean done() {
        return Game.left(out).size() < Math.min(2, out.length);
    }

    /** 이번 라운드가 끝나는 시각(ms). Room이 시간 제한으로 쓴다 */
    @Override
    public long deadline() {
        return appearAt + WAIT_MS;
    }

    Target target() {
        if (!playing()) return null;
        return new Target(round, x, y, size, appearAt - clock.getAsLong());
    }

    @Override
    public List<Integer> scores() {
        return Arrays.stream(scores).boxed().toList();
    }

    @Override
    public List<Integer> movers() {
        return List.copyOf(movers);
    }

    @Override
    public List<String> results() {
        return List.copyOf(results);
    }

    @Override
    public List<Integer> moves() {
        return movers();
    }

    private void endRound(int player, String ms) {
        movers.add(player);
        results.add(ms);
        if ((player >= 0 && scores[player] >= goal) || idle >= IDLE_LIMIT) {
            finish();
        } else {
            nextRound();
        }
    }

    private void nextRound() {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        round++;
        size = r.nextDouble(MIN_SIZE, MAX_SIZE);
        // 판 밖으로 나가지 않게. 세로는 판이 낮은 만큼 지름이 더 크게 차지한다
        double hx = size / 2, hy = size * ASPECT / 2;
        x = r.nextDouble(hx, 1 - hx);
        y = r.nextDouble(hy, 1 - hy);
        appearAt = clock.getAsLong() + r.nextLong(1_500, 4_001);
    }
}
