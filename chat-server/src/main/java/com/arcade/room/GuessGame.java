package com.arcade.room;

import java.util.ArrayList;
import java.util.List;

/**
 * 서버가 정한 같은 정답을 1~4명이 돌아가며 추측하는 게임(숫자야구, 업다운). 먼저 맞힌 사람이 이긴다.
 * 기권(나가기, 시간 초과)한 사람은 빠지고 나머지가 계속한다. 여럿이 하다 한 명만 남으면 그 사람이 이긴다.
 * 단, 아무도 추측하지 않았는데 시간 초과로 한 명만 남으면 무승부다.
 * 추측은 cell 자리에 숫자로 받는다
 */
abstract class GuessGame implements Game {

    final String secret;
    private final boolean[] out;
    private final List<Integer> moves = new ArrayList<>();
    private final List<Integer> movers = new ArrayList<>();  // moves와 같은 순서로, 추측한 자리
    private final List<String> results = new ArrayList<>(); // moves와 같은 순서의 판정
    private int turn;
    private boolean over;
    private Integer winner;

    GuessGame(String secret, int players) {
        this.secret = secret;
        this.out = new boolean[players];
    }

    /** 추측을 판정한 문구. 형식이 틀리면 IllegalArgumentException */
    abstract String judge(String guess, String secret);

    /** 숫자로 받은 추측을 정답과 비교할 글자로. 숫자야구는 앞의 0을 다시 채운다 */
    String text(int guess) {
        return String.valueOf(guess);
    }

    @Override
    public void place(int player, int guess) {
        requirePlaying();
        if (player != turn) {
            throw new IllegalArgumentException("다른 사람 차례입니다.");
        }
        String g = text(guess);
        String result = judge(g, secret);
        moves.add(guess);
        movers.add(player);
        results.add(result);
        if (g.equals(secret)) {
            winner = player;
        } else {
            turn = Game.next(player, out);
        }
    }

    @Override
    public void resign(int player) {
        if (!playing() || out[player]) {
            return;
        }
        out[player] = true;
        List<Integer> left = Game.left(out);
        if (left.isEmpty()) {
            over = true; // 혼자 하다 그만뒀다
        } else if (left.size() == 1 && out.length > 1) {
            winner = left.get(0);
        } else if (player == turn) {
            turn = Game.next(player, out);
        }
    }

    /** 시간 초과는 기권이다. 다만 아무도 추측하지 않은 채 한 명만 남으면 이긴 게 아니라 무승부로 끝낸다 */
    @Override
    public void timeOut() {
        resign(turn);
        if (winner != null && moves.isEmpty()) {
            winner = null;
            over = true;
        }
    }

    @Override
    public boolean playing() {
        return winner == null && !over;
    }

    @Override
    public Integer winner() {
        return winner;
    }

    @Override
    public int turn() {
        return turn;
    }

    @Override
    public List<Integer> moves() {
        return List.copyOf(moves);
    }

    @Override
    public List<Integer> movers() {
        return List.copyOf(movers);
    }

    @Override
    public List<String> results() {
        return List.copyOf(results);
    }

    /** 끝나기 전에는 숨긴다 */
    @Override
    public String answer() {
        return playing() ? null : secret;
    }
}
