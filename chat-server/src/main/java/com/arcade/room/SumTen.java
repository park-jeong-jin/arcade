package com.arcade.room;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntSupplier;

/**
 * 합 10 한 판. 17x10 판의 1~9 숫자를 모두 동시에 보고, 드래그한 사각형 안에 남은 숫자의 합이 target(10, 규칙으로 11·12)이면 지운다. 지운 개수가 점수.
 * 수는 사각형의 두 모서리 칸으로 cell = from * CELLS + to (순서 무관). 지운 칸(0)이 섞여도 남은 합만 맞으면 된다.
 * 서버가 지금 판에서 합을 다시 세니, 남이 먼저 지워 합이 바뀐 수는 거절된다. 그래서 동시에 둬도 따로 정리할 게 없다.
 * 지울 곳이 없어지면 남은 숫자의 자리만 섞고(SHUFFLES번까지), 그래도 없으면 새 판을 준다. 점수는 이어진다.
 * 게임 전체에 시간 하나(Room이 rules.drawSeconds로 잰다). 끝나면 점수로 승자를 정하고(공동 1등이면 무승부), 지울 수 있던 사각형을 legal로 보여준다.
 * 차례가 없다(turn -1). 나간 사람은 빠지고, 모두 나가면 끝난다. 혼자서도 한다
 */
class SumTen extends ScoreGame {

    static final int W = 17, H = 10, CELLS = W * H, SHUFFLES = 20, MIN_TARGET = 10, MAX_TARGET = 12;

    /** 지울 곳이 없어 판을 바꿨다. 알림을 보내려고 RoomController가 한 번 꺼내 간다 */
    enum Event { SHUFFLED, NEW_BOARD }

    private final int target; // 만들 합
    private final int[] board; // 0 지움, 1~9 숫자
    private final int[] scores;
    private final List<Integer> moves = new ArrayList<>(); // 받아들인 수
    private final IntSupplier digits;                      // 새 판의 숫자
    private Event event;

    SumTen(int players, int target) {
        this(players, target, new int[CELLS], () -> ThreadLocalRandom.current().nextInt(1, 10));
        refill();
    }

    /** 검사 코드(RoomCheck)에서 판과 새 판의 숫자를 정해 놓고 확인할 때 쓴다 */
    SumTen(int players, int target, int[] board, IntSupplier digits) {
        super(players);
        this.target = target;
        this.board = board.clone();
        this.scores = new int[players];
        this.digits = digits;
    }

    @Override
    public void place(int player, int cell) {
        requirePlaying();
        if (out[player]) {
            throw new IllegalArgumentException("게임에서 빠졌습니다.");
        }
        if (cell < 0 || cell >= CELLS * CELLS) {
            throw new IllegalArgumentException("판 밖입니다.");
        }
        int a = cell / CELLS, b = cell % CELLS;
        int x1 = Math.min(a % W, b % W), x2 = Math.max(a % W, b % W);
        int y1 = Math.min(a / W, b / W), y2 = Math.max(a / W, b / W);
        int sum = 0, count = 0;
        for (int y = y1; y <= y2; y++) {
            for (int x = x1; x <= x2; x++) {
                sum += board[y * W + x];
                if (board[y * W + x] > 0) count++;
            }
        }
        if (sum != target) {
            throw new IllegalArgumentException("지울 수 있는 합은 " + target + "입니다.");
        }
        for (int y = y1; y <= y2; y++) {
            Arrays.fill(board, y * W + x1, y * W + x2 + 1, 0);
        }
        scores[player] += count;
        moves.add(cell);
        if (!hasSum()) {
            unstick();
        }
    }

    /** 판을 바꿨으면 그 일을 한 번만 돌려준다 */
    Event takeEvent() {
        Event e = event;
        event = null;
        return e;
    }

    @Override
    public List<Integer> scores() {
        return Arrays.stream(scores).boxed().toList();
    }

    @Override
    public List<Integer> moves() {
        return List.copyOf(moves);
    }

    @Override
    public int[] board() {
        return board.clone();
    }

    /**
     * 끝난 뒤에만: 합이 target인 사각형들을 수와 같은 꼴(from * CELLS + to)로. 게임 중에 보내면 답을 알려주는 셈이라 비워 둔다.
     * 가장자리에 빈칸만 있는 사각형은 숫자에 딱 맞게 줄이면 같은 것이라 하나로 친다.
     * 전부 그리면 수십 개가 겹쳐 알아볼 수 없어서, 작은 것부터 서로 안 겹치게 고른다. 고른 것들은 모두 한꺼번에 지울 수 있었던 것이다
     */
    @Override
    public List<Integer> legal() {
        if (playing()) return List.of();
        Set<Integer> boxes = new LinkedHashSet<>();
        int[] p = prefix();
        for (int y1 = 0; y1 < H; y1++) for (int y2 = y1; y2 < H; y2++)
            for (int x1 = 0; x1 < W; x1++) for (int x2 = x1; x2 < W; x2++) {
                if (sum(p, x1, y1, x2, y2) != target) continue;
                int left = W, right = -1, top = H, bottom = -1;
                for (int y = y1; y <= y2; y++) for (int x = x1; x <= x2; x++) {
                    if (board[y * W + x] == 0) continue;
                    left = Math.min(left, x); right = Math.max(right, x);
                    top = Math.min(top, y); bottom = Math.max(bottom, y);
                }
                boxes.add((top * W + left) * CELLS + bottom * W + right);
            }
        List<Integer> sorted = new ArrayList<>(boxes);
        sorted.sort(Comparator.comparingInt(SumTen::area));
        boolean[] taken = new boolean[CELLS];
        List<Integer> picked = new ArrayList<>();
        for (int m : sorted) {
            int a = m / CELLS, b = m % CELLS;
            boolean free = true;
            for (int y = a / W; y <= b / W && free; y++) for (int x = a % W; x <= b % W; x++) free &= !taken[y * W + x];
            if (!free) continue;
            for (int y = a / W; y <= b / W; y++) for (int x = a % W; x <= b % W; x++) taken[y * W + x] = true;
            picked.add(m);
        }
        return picked;
    }

    /** 사각형(from * CELLS + to, from이 왼쪽 위)의 칸 수 */
    private static int area(int m) {
        int a = m / CELLS, b = m % CELLS;
        return (b % W - a % W + 1) * (b / W - a / W + 1);
    }

    /** 합이 target인 사각형이 하나라도 있는지. 누적합으로 사각형 8,415개를 하나씩 본다 */
    private boolean hasSum() {
        int[] p = prefix();
        for (int y1 = 0; y1 < H; y1++) for (int y2 = y1; y2 < H; y2++)
            for (int x1 = 0; x1 < W; x1++) for (int x2 = x1; x2 < W; x2++) {
                if (sum(p, x1, y1, x2, y2) == target) return true;
            }
        return false;
    }

    /** p[(y) * (W + 1) + x]는 (0,0)부터 (x-1,y-1)까지의 합 */
    private int[] prefix() {
        int[] p = new int[(W + 1) * (H + 1)];
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                p[(y + 1) * (W + 1) + x + 1] = board[y * W + x] + p[y * (W + 1) + x + 1] + p[(y + 1) * (W + 1) + x] - p[y * (W + 1) + x];
            }
        }
        return p;
    }

    private static int sum(int[] p, int x1, int y1, int x2, int y2) {
        return p[(y2 + 1) * (W + 1) + x2 + 1] - p[y1 * (W + 1) + x2 + 1] - p[(y2 + 1) * (W + 1) + x1] + p[y1 * (W + 1) + x1];
    }

    /** 막혔다: 남은 숫자의 자리만 섞어 보고, 안 되면 새 판 */
    private void unstick() {
        List<Integer> filled = new ArrayList<>();
        for (int i = 0; i < CELLS; i++) {
            if (board[i] > 0) filled.add(i);
        }
        int[] values = filled.stream().mapToInt(i -> board[i]).toArray();
        for (int n = 0; n < SHUFFLES && filled.size() > 1; n++) {
            // 피셔-예이츠로 값만 섞어 같은 자리에 다시 놓는다
            for (int i = values.length - 1; i > 0; i--) {
                int j = ThreadLocalRandom.current().nextInt(i + 1);
                int v = values[i]; values[i] = values[j]; values[j] = v;
            }
            for (int i = 0; i < values.length; i++) {
                board[filled.get(i)] = values[i];
            }
            if (hasSum()) {
                event = Event.SHUFFLED;
                return;
            }
        }
        refill();
        event = Event.NEW_BOARD;
    }

    /** 새 판. 무작위 170칸에 지울 곳이 없을 일은 사실상 없지만, 그래도 나올 때까지 다시 뽑는다 */
    private void refill() {
        do {
            for (int i = 0; i < CELLS; i++) {
                board[i] = digits.getAsInt();
            }
        } while (!hasSum());
    }
}
