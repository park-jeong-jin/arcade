package com.arcade.room;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * 탑 쌓기 한 판. 각자 자기 탑을 쌓는다. 맨 아래(0층)는 폭 BASE인 바닥이고, 클라이언트가 좌우로 움직이는 블록을 멈춘 자리(왼쪽 끝 x)를 보낸다.
 * 바로 아래층과 겹치는 만큼만 남고 넘친 부분은 잘린다. 아래층과 PERFECT 안으로 맞추면 잘리지 않고 그대로 쌓인다.
 * 하나도 안 겹치면 그 사람은 거기서 끝(fell)이지만 쌓은 층수는 남는다. 점수는 쌓은 층수.
 * 게임 전체에 시간 하나(Room이 rules.drawSeconds로 잰다). 시간이 끝나거나 모두 끝나면 층수로 승자(공동 1등이면 무승부).
 * 차례가 없다(turn -1). 기권한 사람은 이길 수 없다. 혼자서도 한다
 */
class Tower extends ScoreGame {

    static final int WIDTH = 1000, BASE = 400, PERFECT = 8;
    /** 블록은 판 밖에서 출발해, 아무리 빨라도(클라이언트 speed) 탑에 닿기까지 이만큼은 걸린다. 더 빨리 쌓았으면 조작한 요청이다 */
    static final int MIN_GAP_MS = 60;

    /** 자리마다 탑. floors는 0층(바닥)부터 [왼쪽 끝, 폭, 왼쪽 끝, 폭, ...], fell은 빗나가서 끝났는지 */
    record Stack(List<Integer> floors, boolean fell) {}

    private final List<List<Integer>> floors = new ArrayList<>();
    private final boolean[] fell;
    private final long[] stackedAt;
    private final LongSupplier clock;

    Tower(int players) {
        this(players, System::currentTimeMillis);
    }

    Tower(int players, LongSupplier clock) {
        super(players);
        this.clock = clock;
        stackedAt = new long[players];
        for (int p = 0; p < players; p++) {
            floors.add(new ArrayList<>(List.of((WIDTH - BASE) / 2, BASE)));
        }
        fell = new boolean[players];
    }

    /** 블록을 왼쪽 끝이 cell인 자리에 놓는다 */
    @Override
    public void place(int player, int cell) {
        requirePlaying();
        if (fell[player] || out[player]) {
            return;
        }
        List<Integer> f = floors.get(player);
        int left = f.get(f.size() - 2), width = f.get(f.size() - 1);
        if (Math.abs(cell - left) <= PERFECT) {
            cell = left;
        }
        int from = Math.max(cell, left), to = Math.min(cell + width, left + width);
        if (to <= from) {
            fell[player] = true;
            if (done()) finish();
            return;
        }
        long now = clock.getAsLong();
        if (now - stackedAt[player] < MIN_GAP_MS) throw new IllegalArgumentException("너무 빨리 쌓았습니다.");
        stackedAt[player] = now;
        f.add(from);
        f.add(to - from);
    }

    /** 한 명만 남았거나 모두 빗나갔다 */
    @Override
    boolean done() {
        return super.done() || Game.left(out).stream().allMatch(p -> fell[p]);
    }

    List<Stack> stacks() {
        List<Stack> list = new ArrayList<>();
        for (int p = 0; p < fell.length; p++) list.add(new Stack(List.copyOf(floors.get(p)), fell[p]));
        return list;
    }

    /** 쌓은 층수 (바닥 빼고) */
    @Override
    public List<Integer> scores() {
        return floors.stream().map(f -> f.size() / 2 - 1).toList();
    }
}
