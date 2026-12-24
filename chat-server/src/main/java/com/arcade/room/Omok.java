package com.arcade.room;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * 오목 한 판. 흑(0)이 먼저 두고 번갈아 둔다. 5개 이상 이으면 승리하고, 금수는 Rules로 켠다.
 * 칸 번호는 y * SIZE + x
 */
class Omok implements Game {

    static final int SIZE = 15;
    private static final int[][] DIRECTIONS = {{1, 0}, {0, 1}, {1, 1}, {1, -1}};

    private final Rules rules;
    private final List<Integer> moves = new ArrayList<>();      // 수순. 짝수 번째는 흑, 홀수 번째는 백
    private final int[] board;                                  // 0 빈칸, 1 흑, 2 백
    private Map<Integer, String> forbidden = Map.of();          // 지금 둘 사람의 금수 자리 -> 걸린 규칙 ("3-3" 등)
    private final Set<Integer> winLine = new TreeSet<>();       // 이긴 돌들. 기권이나 시간 초과면 비어 있다
    private Integer winner;                                     // 0 흑, 1 백, null이면 진행 중이거나 무승부

    Omok(Rules rules) {
        this(rules, new int[SIZE * SIZE]);
    }

    /** 검사 코드(RoomCheck)에서 원하는 모양을 놓고 금수를 확인할 때 쓴다 */
    Omok(Rules rules, int[] board) {
        this.rules = rules;
        this.board = board;
    }

    @Override
    public void place(int player, int cell) {
        Game.validate(this, board, player, cell);
        if (forbidden.containsKey(cell)) {
            throw new IllegalArgumentException(forbidden.get(cell) + " 금지 자리입니다.");
        }
        int stone = player + 1;
        board[cell] = stone;
        moves.add(cell);
        for (int[] d : DIRECTIONS) {
            if (isFive(run(cell, d, stone))) {
                winner = player;
                addLine(cell, d, stone);
            }
        }
        forbidden = winner == null ? findForbidden(3 - stone) : Map.of();
    }

    @Override
    public void resign(int player) {
        if (playing()) {
            winner = 1 - player;
            forbidden = Map.of();
        }
    }

    /** 둘 곳이 없으면(모두 찼거나 금수뿐이면) 무승부로 끝난다 */
    @Override
    public boolean playing() {
        return winner == null && moves.size() + forbidden.size() < board.length;
    }

    @Override
    public Integer winner() {
        return winner;
    }

    @Override
    public List<Integer> moves() {
        return List.copyOf(moves);
    }

    @Override
    public int turn() {
        return moves.size() % 2;
    }

    @Override
    public List<Integer> winLine() {
        return List.copyOf(winLine);
    }

    @Override
    public Map<Integer, String> forbidden() {
        return forbidden;
    }

    @Override
    public int[] board() {
        return board.clone();
    }

    private Map<Integer, String> findForbidden(int stone) {
        Map<Integer, String> cells = new HashMap<>();
        for (int cell = 0; cell < board.length; cell++) {
            String rule = board[cell] == 0 ? brokenRule(cell, stone) : null;
            if (rule != null) {
                cells.put(cell, rule);
            }
        }
        return cells;
    }

    /** 빈칸 cell에 두면 걸리는 규칙. 둘 수 있으면 null */
    String brokenRule(int cell, int stone) {
        board[cell] = stone;
        try {
            if (wins(cell, stone)) {
                return null;
            }
            int threes = 0;
            int fours = 0;
            for (int[] d : DIRECTIONS) {
                if (rules.noOverline() && run(cell, d, stone) > 5) {
                    return "6목 이상";
                }
                int n = fours(cell, d, stone);
                fours += n;
                if (n == 0 && rules.noThreeThree() && isOpenThree(cell, d, stone)) {
                    threes++;
                }
            }
            if (rules.noFourFour() && fours >= 2) {
                return "4-4";
            }
            return threes >= 2 ? "3-3" : null;
        } finally {
            board[cell] = 0;
        }
    }

    private boolean wins(int cell, int stone) {
        for (int[] d : DIRECTIONS) {
            if (isFive(run(cell, d, stone))) {
                return true;
            }
        }
        return false;
    }

    private boolean isFive(int run) {
        return run == 5 || (run > 5 && !rules.noOverline());
    }

    private void addLine(int cell, int[] d, int stone) {
        int step = d[1] * SIZE + d[0];
        for (int i = 0; at(cell, d, i) == stone; i++) {
            winLine.add(cell + i * step);
        }
        for (int i = -1; at(cell, d, i) == stone; i--) {
            winLine.add(cell + i * step);
        }
    }

    /** 이 방향에서 cell을 포함해, 한 수만 더 두면 5목이 되는 "4"의 수. 한 줄에 2개일 수도 있다 (●_●●●_●) */
    private int fours(int cell, int[] d, int stone) {
        Set<Integer> gaps = new HashSet<>();
        Set<Integer> shapes = new HashSet<>();
        for (int start = -4; start <= 0; start++) {
            int stones = 0;
            int shape = 0;
            int gap = 0;
            int empty = 0;
            for (int i = start; i < start + 5; i++) {
                int s = at(cell, d, i);
                if (s == stone) {
                    stones++;
                    shape |= 1 << (i + 4);
                } else if (s == 0) {
                    empty++;
                    gap = i;
                }
            }
            boolean tooLong = rules.noOverline()
                    && (at(cell, d, start - 1) == stone || at(cell, d, start + 5) == stone);
            if (stones == 4 && empty == 1 && !tooLong) {
                gaps.add(gap);
                shapes.add(shape);
            }
        }
        // 양쪽이 열린 4는 채울 곳이 둘이어도 4 하나다
        int count = Math.min(gaps.size(), shapes.size());
        return run(cell, d, stone) == 4 ? Math.min(count, 1) : count;
    }

    /** 한 수를 더 두면 양쪽이 열린 4가 되는 "열린 3"인지. 그 한 수가 금수면 3으로 치지 않는다 */
    private boolean isOpenThree(int cell, int[] d, int stone) {
        for (int i = -3; i <= 3; i++) {
            if (at(cell, d, i) != 0) {
                continue;
            }
            int next = cell + i * (d[1] * SIZE + d[0]);
            board[next] = stone;
            boolean openFour = isOpenFour(cell, d, stone);
            board[next] = 0;
            if (openFour && brokenRule(next, stone) == null) {
                return true;
            }
        }
        return false;
    }

    private boolean isOpenFour(int cell, int[] d, int stone) {
        int end = 1;
        while (at(cell, d, end) == stone) {
            end++;
        }
        int start = end - 5; // 4개가 이어졌다면 그 바로 앞 칸
        return run(cell, d, stone) == 4 && at(cell, d, start) == 0 && at(cell, d, end) == 0
                && !(rules.noOverline()
                && (at(cell, d, start - 1) == stone || at(cell, d, end + 1) == stone));
    }

    /** cell을 포함해 이 방향으로 이어진 돌의 수 */
    private int run(int cell, int[] d, int stone) {
        int n = 1;
        for (int i = 1; at(cell, d, i) == stone; i++) {
            n++;
        }
        for (int i = -1; at(cell, d, i) == stone; i--) {
            n++;
        }
        return n;
    }

    /** cell에서 d 방향으로 i칸 떨어진 곳의 돌. 판 밖이면 -1 */
    private int at(int cell, int[] d, int i) {
        int x = cell % SIZE + d[0] * i;
        int y = cell / SIZE + d[1] * i;
        return x < 0 || x >= SIZE || y < 0 || y >= SIZE ? -1 : board[y * SIZE + x];
    }
}
