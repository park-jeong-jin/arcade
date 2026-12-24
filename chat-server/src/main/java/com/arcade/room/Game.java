package com.arcade.room;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.IntStream;

/** 돌아가며 두는 게임 한 판. 자리 0이 먼저 둔다. 판 게임의 칸 번호는 y * 판크기 + x */
interface Game {

    void place(int player, int cell);

    void resign(int player);

    /** 지금 차례에 제한시간을 거는지. 빙고의 준비 단계처럼 모두가 동시에 하는 동안은 false */
    default boolean timed() {
        return true;
    }

    /** 제한시간을 넘겼다. 지게 하지 않고 대신 둔다. 기본은 둘 수 있는 빈칸 아무 데나 */
    default void timeOut() {
        int[] board = board();
        place(turn(), any(legal().isEmpty()
                ? IntStream.range(0, board.length).filter(c -> board[c] == 0 && !forbidden().containsKey(c))
                : legal().stream().mapToInt(c -> c)));
    }

    /** 이 중 아무거나 하나 */
    static int any(IntStream choices) {
        int[] all = choices.toArray();
        return all[ThreadLocalRandom.current().nextInt(all.length)];
    }

    boolean playing();

    /** 이긴 자리. 진행 중이거나 무승부면 null */
    Integer winner();

    /** 지금 둘 자리. 리버시는 상대가 둘 곳이 없으면 같은 사람이 이어서 둔다 */
    int turn();

    default List<Integer> moves() {
        return List.of();
    }

    /** 칸마다 0 빈칸, 1 흑, 2 백. 판이 없는 게임은 비어 있다 */
    default int[] board() {
        return new int[0];
    }

    default Map<Integer, String> forbidden() {
        return Map.of();
    }

    default List<Integer> winLine() {
        return List.of();
    }

    /** 추측 게임에서 moves와 같은 순서로, 그 수를 둔 자리 */
    default List<Integer> movers() {
        return List.of();
    }

    /** 숫자야구처럼 칸이 없는 게임에서 moves와 같은 순서의 판정 */
    default List<String> results() {
        return List.of();
    }

    /** 끝난 뒤 보여줄 정답. 추측 게임만 쓴다 */
    default String answer() {
        return null;
    }

    /** 지금 둘 수 있는 칸. 미리 보여줄 필요가 있는 게임(리버시)만 채운다 */
    default List<Integer> legal() {
        return List.of();
    }

    /** 점수로 겨루는 게임의 자리마다 점수. 그 밖의 게임은 비어 있다 */
    default List<Integer> scores() {
        return List.of();
    }

    /** 게임이 라운드마다 직접 정하는 마감 시각(반응속도, 도토리 찾기, 롤 퀴즈, 색 맞추기, 틀린 카드를 보여주는 짝 맞추기, 대신 굴린 눈을 보여주는 야추). 0이면 Room이 규칙의 제한시간으로 잰다 */
    default long deadline() {
        return 0;
    }

    /** 아직 남은 자리들 */
    static List<Integer> left(boolean[] out) {
        return IntStream.range(0, out.length).filter(p -> !out[p]).boxed().toList();
    }

    /** from 다음으로 남은 자리. 혼자 남았으면 자기 자신 */
    static int next(int from, boolean[] out) {
        for (int i = 1; i <= out.length; i++) {
            int p = (from + i) % out.length;
            if (!out[p]) return p;
        }
        return from;
    }

    default void requirePlaying() {
        if (!playing()) {
            throw new IllegalArgumentException("이미 끝난 게임입니다.");
        }
    }

    static void validate(Game game, int[] board, int player, int cell) {
        game.requirePlaying();
        if (player != game.turn()) {
            throw new IllegalArgumentException("상대방 차례입니다.");
        }
        if (cell < 0 || cell >= board.length || board[cell] != 0) {
            throw new IllegalArgumentException("둘 수 없는 자리입니다.");
        }
    }
}
