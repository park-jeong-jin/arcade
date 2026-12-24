package com.arcade.room;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 화살표 한 판. 모두 같은 화살표 줄(board, 0↑ 1→ 2↓ 3←)을 각자 자기 속도로 누른다. 맞으면 +1점 다음 칸, 틀리면 -1점 그 자리.
 * 수는 cell = 위치 * 4 + 방향. 위치가 지금 내 위치와 다르면(늦게 온 중복 입력) 무시한다.
 * moves()는 자리마다 지금 위치. 게임 전체에 시간 하나(Room이 rules.drawSeconds로 잰다), 끝나면 점수로 승자(공동 1등이면 무승부).
 * 차례가 없다(turn -1). 나간 사람은 빠지고, 모두 나가면 끝난다. 혼자서도 한다
 */
class Arrows extends ScoreGame {

    // ponytail: 줄이 끝나면 처음부터 다시 돈다. 60초에 1000개는 못 누르니 충분하다
    private static final int LENGTH = 1000;

    private final int[] seq;
    private final int[] pos;
    private final int[] scores;

    /** sideways면 좌우(1, 3)만 나온다 */
    Arrows(int players, boolean sideways) {
        this(players, ThreadLocalRandom.current().ints(LENGTH, 0, 4).map(d -> sideways ? d | 1 : d).toArray());
    }

    /** 검사 코드(RoomCheck)에서 줄을 정해 놓고 확인할 때 쓴다 */
    Arrows(int players, int[] seq) {
        super(players);
        this.seq = seq.clone();
        this.pos = new int[players];
        this.scores = new int[players];
    }

    @Override
    public void place(int player, int cell) {
        requirePlaying();
        if (out[player] || cell < 0 || cell / 4 != pos[player]) {
            return;
        }
        if (cell % 4 == seq[pos[player] % seq.length]) {
            scores[player]++;
            pos[player]++;
        } else {
            scores[player]--;
        }
    }

    @Override
    public List<Integer> scores() {
        return Arrays.stream(scores).boxed().toList();
    }

    @Override
    public List<Integer> moves() {
        return Arrays.stream(pos).boxed().toList();
    }

    @Override
    public int[] board() {
        return seq.clone();
    }
}
