package com.arcade.room;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.IntStream;

/**
 * 빙고 한 판. 각자 1~range 중 25개를 무작위로 고른 5x5 판을 받는다(자기 판은 자기만 본다).
 * range가 25면 모두 같은 숫자를 배치만 다르게 갖고, 그보다 크면 부른 숫자가 내 판에 없을 수도 있다.
 * 준비 단계: 마음에 들 때까지 섞고(SHUFFLE) 준비(READY)한다. 모두 준비하면 시작한다.
 * 부르기 단계: 돌아가며 자기 판의 칸을 눌러 그 숫자를 부르고, 모두의 판에서 그 숫자가 지워진다.
 * 가로·세로·대각선으로 target줄을 먼저 만든 사람이 이긴다. 한 번에 여럿이 만들면 부른 사람이 우선이고,
 * 부른 사람이 아니면 공동 우승(무승부)이다. 시간 안에 못 부르면 내 판에 남은 숫자 중 하나를 대신 불러준다.
 * 나간 사람은 빠지고, 한 명만 남으면 그 사람이 이긴다
 */
class Bingo implements Game {

    static final int SIZE = 5;
    static final int CELLS = SIZE * SIZE;
    static final int MAX_TARGET = 5;
    static final List<Integer> RANGES = List.of(25, 50, 75);
    /** 준비 단계에서 place로 받는 동작. 부르기 단계의 칸 번호(0~24)와 겹치지 않게 음수로 둔다 */
    static final int SHUFFLE = -1;
    static final int READY = -2;
    private static final int[][] LINES = lines();

    private final int players;
    private final int target;
    private final int range;
    private final int[][] boards; // [자리][칸] = 숫자
    private final boolean[] ready;
    private final boolean[] out;
    private final List<Integer> calls = new ArrayList<>();
    private final Set<Integer> called = new HashSet<>();
    private boolean started;
    private int turn;
    private boolean over;
    private Integer winner;

    Bingo(int players, int target, int range) {
        this.players = players;
        this.target = target;
        this.range = range;
        this.boards = new int[players][];
        this.ready = new boolean[players];
        this.out = new boolean[players];
        for (int p = 0; p < players; p++) {
            boards[p] = shuffled(range);
        }
    }

    /** 검사 코드(RoomCheck)에서 판을 정해 놓고 확인할 때 쓴다 */
    Bingo(int target, int[][] boards) {
        this(boards.length, target, Arrays.stream(boards).flatMapToInt(Arrays::stream).max().orElse(CELLS));
        for (int p = 0; p < boards.length; p++) {
            this.boards[p] = boards[p].clone();
        }
    }

    @Override
    public void place(int player, int cell) {
        requirePlaying();
        if (out[player]) {
            throw new IllegalArgumentException("이 판에서 빠졌습니다.");
        }
        if (!started) {
            if (ready[player]) {
                throw new IllegalArgumentException("이미 준비했습니다. 다른 사람을 기다려주세요.");
            }
            if (cell == SHUFFLE) {
                boards[player] = shuffled(range);
            } else if (cell == READY) {
                ready[player] = true;
                startIfAllReady();
            } else {
                throw new IllegalArgumentException("모두 준비하면 시작합니다.");
            }
            return;
        }
        if (player != turn) {
            throw new IllegalArgumentException("다른 사람 차례입니다.");
        }
        if (cell < 0 || cell >= CELLS) {
            throw new IllegalArgumentException("판 밖입니다.");
        }
        call(player, boards[player][cell]);
    }

    /** 시간 안에 못 불렀으면 내 판에 남은 숫자 중 하나를 대신 불러준다 (빠지게 하지 않는다) */
    @Override
    public void timeOut() {
        if (!started || !playing()) return;
        // 내 숫자를 다 불렀다면 이미 12줄이라 끝났을 테니, 남은 숫자는 늘 있다
        List<Integer> left = Arrays.stream(boards[turn]).filter(n -> !called.contains(n)).boxed().toList();
        call(turn, left.get(ThreadLocalRandom.current().nextInt(left.size())));
    }

    @Override
    public void resign(int player) {
        if (!playing() || out[player]) {
            return;
        }
        out[player] = true;
        List<Integer> left = Game.left(out);
        if (left.size() < 2) {
            over = true;
            winner = left.size() == 1 ? left.get(0) : null;
        } else if (!started) {
            startIfAllReady();
        } else if (player == turn) {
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

    /** 지금 부를 자리. 준비 단계에서는 -1 */
    @Override
    public int turn() {
        return started ? turn : -1;
    }

    /** 부른 숫자들, 부른 순서대로 */
    @Override
    public List<Integer> moves() {
        return List.copyOf(calls);
    }

    /** 준비 단계에는 시간 제한이 없다 */
    @Override
    public boolean timed() {
        return started;
    }

    /** 이 자리의 판. 관전자(-1)에게는 보여주지 않는다 */
    int[] boardFor(int seat) {
        return seat >= 0 && seat < players ? boards[seat].clone() : new int[0];
    }

    List<Boolean> ready() {
        List<Boolean> list = new ArrayList<>();
        for (boolean r : ready) list.add(r);
        return list;
    }

    /** 자리마다 완성한 줄 수 */
    @Override
    public List<Integer> scores() {
        return IntStream.range(0, players).map(this::lines).boxed().toList();
    }

    private void call(int caller, int number) {
        if (called.contains(number)) {
            throw new IllegalArgumentException("이미 부른 숫자입니다.");
        }
        called.add(number);
        calls.add(number);
        List<Integer> done = Game.left(out).stream().filter(p -> lines(p) >= target).toList();
        if (!done.isEmpty()) {
            over = true;
            winner = done.contains(caller) ? Integer.valueOf(caller) : done.size() == 1 ? done.get(0) : null;
        } else {
            turn = Game.next(caller, out);
        }
    }

    private int lines(int player) {
        int n = 0;
        for (int[] line : LINES) {
            if (Arrays.stream(line).allMatch(c -> called.contains(boards[player][c]))) n++;
        }
        return n;
    }

    private void startIfAllReady() {
        List<Integer> left = Game.left(out);
        if (left.stream().allMatch(p -> ready[p])) {
            started = true;
            turn = left.get(0);
        }
    }

    /** 1~range 중 25개를 골라 섞는다 */
    private static int[] shuffled(int range) {
        List<Integer> numbers = new ArrayList<>(IntStream.rangeClosed(1, range).boxed().toList());
        Collections.shuffle(numbers);
        return numbers.subList(0, CELLS).stream().mapToInt(Integer::intValue).toArray();
    }

    /** 가로 5, 세로 5, 대각선 2 = 12줄 */
    private static int[][] lines() {
        List<int[]> lines = new ArrayList<>();
        for (int i = 0; i < SIZE; i++) {
            int row = i;
            int col = i;
            lines.add(IntStream.range(0, SIZE).map(x -> row * SIZE + x).toArray());
            lines.add(IntStream.range(0, SIZE).map(y -> y * SIZE + col).toArray());
        }
        lines.add(IntStream.range(0, SIZE).map(i -> i * SIZE + i).toArray());
        lines.add(IntStream.range(0, SIZE).map(i -> i * SIZE + SIZE - 1 - i).toArray());
        return lines.toArray(new int[0][]);
    }
}
