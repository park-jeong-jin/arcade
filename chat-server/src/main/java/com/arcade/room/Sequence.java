package com.arcade.room;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;
import java.util.stream.IntStream;

/**
 * 순서 외우기. 돌아가며 지금까지의 순서를 처음부터 그대로 누르고 마지막에 한 칸을 더한다. 누르는 칸은 모두에게 반짝이고, 순서를 다시 보여주지는 않는다.
 * 틀리거나 시간을 넘기면 탈락하고 SHOW_MS 동안 맞는 칸을 보여준 뒤 다음 사람이 같은 순서를 이어 간다. 마지막까지 남은 사람이 이긴다.
 * 점수는 성공한 차례 수(탈락한 사람들의 순위에 쓴다). 제한시간은 누를 때마다 다시 잰다
 */
class Sequence extends ScoreGame {

    static final int CELLS = 9, FIRST_MS = 10_000, STEP_MS = 5_000, SHOW_MS = 2_500;
    /** 화면에 보내는 최근 누름 수. 두 번 누른 것이 한꺼번에 도착해도 화면이 차례로 반짝일 수 있게 */
    static final int RECENT = 5;

    /**
     * length는 외울 칸 수, step은 이번 차례에 맞힌 칸 수, presses는 지금까지 누른 횟수, recent는 그중 최근 것.
     * missed는 방금 탈락한 자리(-1 없음), wrong은 그 사람이 누른 칸(-1 시간 초과), right는 눌러야 했던 칸(-1 새 칸을 더할 차례였음). out은 자리마다 빠졌는지
     */
    record Card(int length, int step, int presses, List<Integer> recent, int missed, int wrong, int right, List<Boolean> out) {}

    private final LongSupplier clock;
    private final int[] scores;
    private final List<Integer> cells = new ArrayList<>(), pressed = new ArrayList<>();
    private int turn, step, missed = -1, wrong = -1, right = -1;
    private boolean showing; // 틀린 칸을 보여주는 중
    private long until; // 이번 칸을 누르거나, 틀린 칸을 다 보여줄 시각

    Sequence(int players) {
        this(players, System::currentTimeMillis);
    }

    Sequence(int players, LongSupplier clock) {
        super(players);
        this.clock = clock;
        this.scores = new int[players];
        until = clock.getAsLong() + FIRST_MS;
    }

    @Override
    public void place(int player, int cell) {
        requirePlaying();
        if (cell < 0 || cell >= CELLS) throw new IllegalArgumentException("없는 칸입니다.");
        if (showing || player != turn) return; // 빠르게 누르다 차례가 끝난 뒤에 도착한 것
        pressed.add(cell);
        if (step == cells.size()) {
            cells.add(cell);
            scores[turn]++;
            pass();
        } else if (cells.get(step) == cell) {
            step++;
            until = clock.getAsLong() + STEP_MS;
        } else {
            miss(cell);
        }
    }

    private void miss(int cell) {
        missed = turn;
        wrong = cell;
        right = step < cells.size() ? cells.get(step) : -1;
        out[turn] = true;
        if (done()) {
            finish();
        } else {
            showing = true;
            until = clock.getAsLong() + SHOW_MS;
        }
    }

    private void pass() {
        showing = false;
        missed = wrong = right = -1;
        step = 0;
        turn = Game.next(turn, out);
        until = clock.getAsLong() + FIRST_MS;
    }

    @Override
    public void timeOut() {
        if (showing) pass();
        else miss(-1);
    }

    @Override
    public void resign(int player) {
        super.resign(player);
        if (playing() && !showing && turn == player) pass();
    }

    /** 틀린 칸을 보여주는 동안은 아무의 차례도 아니다(-1) */
    @Override
    public int turn() {
        return showing ? -1 : turn;
    }

    @Override
    public long deadline() {
        return until;
    }

    Card card() {
        return new Card(cells.size(), step, pressed.size(), List.copyOf(pressed.subList(Math.max(0, pressed.size() - RECENT), pressed.size())),
                missed, wrong, right, IntStream.range(0, out.length).mapToObj(p -> out[p]).toList());
    }

    @Override
    public List<Integer> scores() {
        return IntStream.of(scores).boxed().toList();
    }
}
