package com.arcade.room;

import java.util.ArrayList;
import java.util.List;

/**
 * 서버가 정한 같은 정답을 1~4명이 돌아가며 추측하는 게임(숫자야구, 업다운). 먼저 맞힌 사람이 이긴다.
 * 기권(나가기)한 사람은 빠지고 나머지가 계속한다. 여럿이 하다 한 명만 남으면 그 사람이 이긴다.
 * 제한시간을 넘기면 아직 안 나온 숫자를 아무거나 대신 부른다.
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

    /** 형식에 맞는 아무 추측. 시간을 넘긴 사람 대신 부른다 */
    abstract int anyGuess();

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

    /** 정답이 나오면 끝나니, 진행 중이면 안 나온 숫자가 늘 남아 있다 */
    @Override
    public void timeOut() {
        int guess;
        do guess = anyGuess(); while (moves.contains(guess));
        place(turn, guess);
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
