package com.arcade.room;

import java.util.ArrayList;
import java.util.List;

/**
 * 틱택토 한 판. 3x3에서 한 줄 3개를 먼저 이으면 이긴다. 다 차면 무승부.
 * 무한 모드(vanishing)에서는 각자 3개까지만 남고, 4번째를 두면 자기 것 중 가장 오래된 것이 사라진다. 판이 차지 않아 무승부가 없다
 */
class TicTacToe implements Game {

    private static final int[][] LINES = {
            {0, 1, 2}, {3, 4, 5}, {6, 7, 8}, {0, 3, 6}, {1, 4, 7}, {2, 5, 8}, {0, 4, 8}, {2, 4, 6}};

    static final int KEEP = 3;

    private final boolean vanishing;
    private final int[] board = new int[9];
    private final List<Integer> moves = new ArrayList<>();
    private List<Integer> winLine = List.of();
    private Integer winner;

    TicTacToe(boolean vanishing) {
        this.vanishing = vanishing;
    }

    @Override
    public void place(int player, int cell) {
        Game.validate(this, board, player, cell);
        board[cell] = player + 1;
        moves.add(cell);
        // 번갈아 두니 내 수는 moves에서 하나 건너 하나. KEEP개를 넘으면 그 앞의 것이 사라진다
        int old = moves.size() - 1 - 2 * KEEP;
        if (vanishing && old >= 0) {
            board[moves.get(old)] = 0;
        }
        for (int[] line : LINES) {
            if (board[line[0]] == player + 1 && board[line[1]] == player + 1 && board[line[2]] == player + 1) {
                winner = player;
                winLine = List.of(line[0], line[1], line[2]);
            }
        }
    }

    @Override
    public void resign(int player) {
        if (playing()) {
            winner = 1 - player;
        }
    }

    @Override
    public boolean playing() {
        return winner == null && (vanishing || moves.size() < board.length);
    }

    @Override
    public Integer winner() {
        return winner;
    }

    @Override
    public int turn() {
        return moves.size() % 2;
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
    public List<Integer> winLine() {
        return winLine;
    }
}
