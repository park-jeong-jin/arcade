package com.arcade.room;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * 공 합치기 한 판. 각자 자기 통에 공을 떨어뜨리고, 같은 공끼리 닿으면 한 단계 큰 공으로 합쳐진다.
 * 물리는 각 클라이언트가 돌리고 서버는 통의 모습(남에게 보여 줄 공들)과 점수, 넘쳤는지만 받는다.
 * 점수는 줄지 않고 한 번에 MAX_GAIN보다 많이 오르지 않아야 받고, MIN_GAP_MS보다 잦게 온 것은 버린다(화면은 400ms마다 보낸다). 넘치면 그 사람은 끝이지만 점수는 남는다.
 * 게임 전체에 시간 하나(Room이 rules.drawSeconds로 잰다). 시간이 끝나거나 모두 끝나면 점수로 승자(공동 1등이면 무승부)
 */
class Planets extends ScoreGame {

    static final int KINDS = 11, MAX_ITEMS = 150, WIDTH = 600, HEIGHT = 800, MAX_GAIN = 2000, MIN_GAP_MS = 150;

    /** 자리마다 통. items는 [종류, x, y, ...], over는 넘쳐서 끝났는지 */
    record Jar(List<Integer> items, int score, boolean over) {}

    private final List<List<Integer>> items = new ArrayList<>();
    private final int[] score;
    private final boolean[] over;
    private final long[] reportedAt;
    private final LongSupplier clock;

    Planets(int players) {
        this(players, System::currentTimeMillis);
    }

    Planets(int players, LongSupplier clock) {
        super(players);
        this.clock = clock;
        reportedAt = new long[players];
        for (int p = 0; p < players; p++) items.add(List.of());
        score = new int[players];
        over = new boolean[players];
    }

    /** 통 모습과 점수를 받는다. 넘쳤으면 overflow */
    void report(int player, List<Integer> jar, int newScore, boolean overflow) {
        requirePlaying();
        if (over[player] || out[player]) {
            return;
        }
        if (jar == null || jar.size() % 3 != 0 || jar.size() > 3 * MAX_ITEMS) {
            throw new IllegalArgumentException("잘못된 통입니다.");
        }
        for (int i = 0; i < jar.size(); i += 3) {
            int k = jar.get(i), x = jar.get(i + 1), y = jar.get(i + 2);
            if (k < 0 || k >= KINDS || x < 0 || x > WIDTH || y < -HEIGHT || y > HEIGHT) {
                throw new IllegalArgumentException("잘못된 통입니다.");
            }
        }
        if (newScore < score[player] || newScore - score[player] > MAX_GAIN) {
            throw new IllegalArgumentException("잘못된 점수입니다.");
        }
        long now = clock.getAsLong();
        if (!overflow && now - reportedAt[player] < MIN_GAP_MS) return; // 점수는 합계라 다음 것이 따라잡는다
        reportedAt[player] = now;
        items.set(player, List.copyOf(jar));
        score[player] = newScore;
        if (overflow) {
            over[player] = true;
            if (done()) finish();
        }
    }

    /** 한 명만 남았거나 모두 넘쳤다 */
    @Override
    boolean done() {
        return super.done() || Game.left(out).stream().allMatch(p -> over[p]);
    }

    List<Jar> jars() {
        List<Jar> list = new ArrayList<>();
        for (int p = 0; p < score.length; p++) list.add(new Jar(items.get(p), score[p], over[p]));
        return list;
    }

    @Override
    public void place(int player, int cell) {
        throw new IllegalArgumentException("공 합치기는 통을 보냅니다.");
    }

    @Override
    public List<Integer> scores() {
        return Arrays.stream(score).boxed().toList();
    }
}
