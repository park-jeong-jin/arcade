package com.arcade.room;

import java.util.ArrayList;
import java.util.List;

/**
 * 리버시 한 판. 8x8, 상대 돌을 내 돌 사이에 끼우면 뒤집는다. 뒤집을 수 있는 칸에만 둘 수 있다.
 * 둘 곳이 없으면 차례를 넘기고, 둘 다 둘 곳이 없으면 돌이 많은 쪽이 이긴다
 */
class Othello implements Game {

    static final int SIZE = 8;
    private static final int[][] DIRECTIONS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    private final int[] board;
    private final List<Integer> moves = new ArrayList<>();
    private int turn;
    private boolean over;
    private Integer winner;

    Othello() {
        this(new int[SIZE * SIZE]);
        board[3 * SIZE + 3] = 2;
        board[3 * SIZE + 4] = 1;
        board[4 * SIZE + 3] = 1;
        board[4 * SIZE + 4] = 2;
    }

    /** 검사 코드(RoomCheck)에서 원하는 모양을 놓고 확인할 때 쓴다. 흑 차례로 시작한다 */
    Othello(int[] board) {
        this.board = board;
    }

    @Override
    public void place(int player, int cell) {
        Game.validate(this, board, player, cell);
        List<Integer> flips = flips(cell, player + 1);
        if (flips.isEmpty()) {
            throw new IllegalArgumentException("뒤집을 돌이 없는 자리입니다.");
        }
        board[cell] = player + 1;
        for (int c : flips) {
            board[c] = player + 1;
        }
        moves.add(cell);
        if (!legal(1 - player).isEmpty()) {
            turn = 1 - player;
        } else if (legal(player).isEmpty()) {
            finish();
        } // 상대가 둘 곳이 없으면 내가 한 번 더 둔다
    }

    @Override
    public void resign(int player) {
        if (playing()) {
            winner = 1 - player;
        }
    }

    @Override
    public boolean playing() {
        return !over && winner == null;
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
    public int[] board() {
        return board.clone();
    }

    @Override
    public List<Integer> legal() {
        return playing() ? legal(turn) : List.of();
    }

    private void finish() {
        over = true;
        int black = 0;
        int white = 0;
        for (int s : board) {
            if (s == 1) black++;
            if (s == 2) white++;
        }
        winner = black > white ? Integer.valueOf(0) : white > black ? Integer.valueOf(1) : null;
    }

    private List<Integer> legal(int player) {
        List<Integer> cells = new ArrayList<>();
        for (int cell = 0; cell < board.length; cell++) {
            if (board[cell] == 0 && !flips(cell, player + 1).isEmpty()) {
                cells.add(cell);
            }
        }
        return cells;
    }

    /** 빈칸 cell에 stone을 두면 뒤집히는 돌들 */
    private List<Integer> flips(int cell, int stone) {
        List<Integer> all = new ArrayList<>();
        for (int[] d : DIRECTIONS) {
            List<Integer> line = new ArrayList<>();
            int x = cell % SIZE + d[0];
            int y = cell / SIZE + d[1];
            while (inside(x, y) && board[y * SIZE + x] == 3 - stone) {
                line.add(y * SIZE + x);
                x += d[0];
                y += d[1];
            }
            if (inside(x, y) && board[y * SIZE + x] == stone) {
                all.addAll(line);
            }
        }
        return all;
    }

    private static boolean inside(int x, int y) {
        return x >= 0 && x < SIZE && y >= 0 && y < SIZE;
    }
}
