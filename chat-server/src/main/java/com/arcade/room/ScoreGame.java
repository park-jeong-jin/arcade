package com.arcade.room;

import java.util.List;

/**
 * 점수로 겨루는 게임의 공통 부분. 끝나면 점수가 가장 높은 사람이 이기고(공동 1등이면 무승부), 나간 사람은 이길 수 없다.
 * 기본은 차례가 없고(turn -1), 시간이 끝나거나 한 명만 남으면 게임이 끝난다. 다른 게임만 덮어쓴다
 */
abstract class ScoreGame implements Game {

    final boolean[] out; // 나간 자리
    private boolean over;
    private Integer winner;

    ScoreGame(int players) {
        this.out = new boolean[players];
    }

    /** 누가 나가거나 탈락한 뒤, 이제 끝낼 때인지. 둘 이상이 하다 한 명만 남으면 그 사람이 이긴다. 혼자 하다 나가면 그냥 끝 */
    boolean done() {
        return Game.left(out).size() < Math.min(2, out.length);
    }

    void finish() {
        over = true;
        winner = topScorer(scores());
    }

    /** 점수가 가장 높은 자리. 공동 1등이면 null (점수는 음수도 된다) */
    private Integer topScorer(List<Integer> scores) {
        int best = Integer.MIN_VALUE;
        Integer top = null;
        for (int p : Game.left(out)) {
            if (scores.get(p) < best) continue;
            top = scores.get(p) > best ? Integer.valueOf(p) : null;
            best = scores.get(p);
        }
        return top;
    }

    @Override
    public void resign(int player) {
        if (over || out[player]) return;
        out[player] = true;
        if (done()) finish();
    }

    @Override
    public void timeOut() {
        finish();
    }

    @Override
    public boolean playing() {
        return !over;
    }

    @Override
    public Integer winner() {
        return winner;
    }

    @Override
    public int turn() {
        return -1;
    }
}
