package com.arcade.room;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/**
 * 도트 앤 박스 한 판. 4x4 상자. 번갈아 선을 하나씩 긋고, 상자의 네 변을 완성하면 그 상자를 갖고 한 번 더 긋는다.
 * 선을 다 그으면 상자가 많은 쪽이 이긴다.
 * 판은 (2*BOXES+1)칸 정사각 격자: 짝수행 짝수열은 점, 행+열이 홀수면 선, 홀수행 홀수열은 상자. 칸 번호는 y * SIZE + x
 */
class DotsAndBoxes implements Game {

    static final int BOXES = 4;
    static final int SIZE = BOXES * 2 + 1;
    private static final int LINES = 2 * BOXES * (BOXES + 1);

    private final int[] board = new int[SIZE * SIZE]; // 선은 그은 사람, 상자는 가진 사람 (1 또는 2)
    private final List<Integer> moves = new ArrayList<>();
    private int turn;
    private boolean over;
    private Integer winner;

    @Override
    public void place(int player, int cell) {
        Game.validate(this, board, player, cell);
        int x = cell % SIZE;
        int y = cell / SIZE;
        if ((x + y) % 2 == 0) {
            throw new IllegalArgumentException("선을 그을 수 있는 자리가 아닙니다.");
        }
        board[cell] = player + 1;
        moves.add(cell);
        // 가로선이면 위아래, 세로선이면 좌우 상자
        int[][] sides = y % 2 == 0 ? new int[][] {{x, y - 1}, {x, y + 1}} : new int[][] {{x - 1, y}, {x + 1, y}};
        boolean scored = false;
        for (int[] box : sides) {
            if (closed(box[0], box[1])) {
                board[box[1] * SIZE + box[0]] = player + 1;
                scored = true;
            }
        }
        if (moves.size() == LINES) {
            finish();
        } else if (!scored) {
            turn = 1 - player;
        }
    }

    /** 아무 선이나 대신 긋는다 */
    @Override
    public void timeOut() {
        place(turn, Game.any(IntStream.range(0, board.length).filter(c -> board[c] == 0 && (c % SIZE + c / SIZE) % 2 == 1)));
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

    private boolean closed(int x, int y) {
        return x >= 0 && x < SIZE && y >= 0 && y < SIZE
                && line(x, y - 1) && line(x, y + 1) && line(x - 1, y) && line(x + 1, y);
    }

    private boolean line(int x, int y) {
        return board[y * SIZE + x] != 0;
    }

    private void finish() {
        over = true;
        int[] boxes = new int[3];
        for (int y = 1; y < SIZE; y += 2) {
            for (int x = 1; x < SIZE; x += 2) {
                boxes[board[y * SIZE + x]]++;
            }
        }
        winner = boxes[1] > boxes[2] ? Integer.valueOf(0) : boxes[2] > boxes[1] ? Integer.valueOf(1) : null;
    }
}
