package com.arcade.room;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 뱀 사다리. 8x8, 1~64칸 판에서 모두 1에서 시작해 차례로 주사위를 굴린다(place의 칸 번호는 안 쓴다).
 * 주사위 눈은 서버가 정한다. 64를 넘치면 넘친 만큼 되돌아오고, 도착한 칸이 사다리 아래면 올라가고 뱀 머리면 꼬리로 내려간다.
 * 64에 먼저 닿으면 승리. moves()는 굴린 눈, movers()는 굴린 자리, board()는 자리마다 지금 칸.
 * 제한시간을 넘기면 대신 굴려 준다. 나간 사람은 건너뛰고, 한 명만 남으면 그 사람이 이긴다
 */
class Snakes implements Game {

    static final int GOAL = 64;

    /** 사다리(아래 → 위)와 뱀(머리 → 꼬리). 클라이언트 Snakes.tsx의 JUMPS와 같아야 한다. 그림끼리 겹치지 않게(중심선 사이 85 이상, 한 칸이 100) 고른 자리다 */
    static final Map<Integer, Integer> JUMPS = Map.ofEntries(
            Map.entry(4, 47), Map.entry(6, 44), Map.entry(24, 54), Map.entry(45, 60), Map.entry(46, 61),
            Map.entry(17, 2), Map.entry(23, 8), Map.entry(33, 3), Map.entry(36, 5), Map.entry(55, 40));

    private final int[] pos;
    private final boolean[] out;
    private final Random random;
    private final List<Integer> moves = new ArrayList<>();
    private final List<Integer> movers = new ArrayList<>();
    private int turn;
    private boolean over;
    private Integer winner;

    Snakes(int players) {
        this(players, new Random());
    }

    Snakes(int players, Random random) {
        this.pos = new int[players];
        Arrays.fill(pos, 1);
        this.out = new boolean[players];
        this.random = random;
    }

    /** 1~6 중 하나를 굴려 움직인 뒤의 칸. 굴린 눈과 상관없이 같은 규칙이라 확인 코드에서도 쓴다 */
    static int land(int from, int roll) {
        int to = from + roll;
        if (to > GOAL) to = 2 * GOAL - to;
        return JUMPS.getOrDefault(to, to);
    }

    @Override
    public void place(int player, int cell) {
        requirePlaying();
        if (player != turn) throw new IllegalArgumentException("상대방 차례입니다.");
        int roll = 1 + random.nextInt(6);
        pos[player] = land(pos[player], roll);
        moves.add(roll);
        movers.add(player);
        if (pos[player] == GOAL) {
            over = true;
            winner = player;
        } else {
            turn = Game.next(turn, out);
        }
    }

    /** 시간을 넘기면 대신 굴린다 */
    @Override
    public void timeOut() {
        place(turn, 0);
    }

    @Override
    public void resign(int player) {
        if (over || out[player]) return;
        out[player] = true;
        List<Integer> left = Game.left(out);
        if (left.size() < 2) {
            over = true;
            winner = left.isEmpty() ? null : left.get(0);
        } else if (turn == player) {
            turn = Game.next(turn, out);
        }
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
        return turn;
    }

    @Override
    public List<Integer> moves() {
        return moves;
    }

    @Override
    public List<Integer> movers() {
        return movers;
    }

    @Override
    public int[] board() {
        return pos.clone();
    }
}
