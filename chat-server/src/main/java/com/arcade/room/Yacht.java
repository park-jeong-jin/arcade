package com.arcade.room;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * 야추. 차례마다 주사위 5개를 최대 3번 굴리고(빼둔 것은 그대로) 점수표 12칸 중 빈칸 하나에 적는다. 모두 다 채우면 총점으로 승자.
 * 수(cell): 0~31은 굴리기(비트마다 빼둘 주사위), RECORD + 칸 번호는 적기.
 * 칸: 0~5는 1~6의 합, 6 초이스, 7 포카드, 8 풀하우스, 9 스몰 스트레이트, 10 라지 스트레이트, 11 야추. 위쪽 여섯 칸 합이 63 이상이면 +35.
 * 눈은 서버가 정한다. 제한시간을 넘기면 점수가 가장 높은 빈칸에 적는다.
 * 한 번도 안 굴렸으면 먼저 대신 굴려 SHOW_MS 동안 보여준다(그사이 돌아오면 이어서 할 수 있다). 혼자서도 한다
 */
class Yacht extends ScoreGame {

    static final int DICE = 5, ROLLS = 3, CATEGORIES = 12, RECORD = 100, BONUS_AT = 63, BONUS = 35;
    /** 대신 굴린 눈을 보여주는 시간. 화면에서 구르는 1.4초를 포함한다 */
    static final int SHOW_MS = 4_000;

    private final int[] dice = new int[DICE];
    private final int[][] card; // 자리마다 12칸. 빈칸은 -1
    private final Random random;
    private final List<Integer> moves = new ArrayList<>();
    private final List<Integer> movers = new ArrayList<>();
    private int rolls, kept, turn;
    private long until; // 대신 굴린 눈을 다 보여주고 적을 시각. 보여주는 중이 아니면 0

    Yacht(int players) {
        this(players, new Random());
    }

    Yacht(int players, Random random) {
        super(players);
        this.card = new int[players][CATEGORIES];
        for (int[] c : card) Arrays.fill(c, -1);
        this.random = random;
    }

    /** 이 눈을 그 칸에 적으면 몇 점인지 */
    static int score(int category, int[] dice) {
        int[] n = new int[7];
        for (int d : dice) n[d]++;
        int sum = Arrays.stream(dice).sum(), most = Arrays.stream(n).max().getAsInt();
        return switch (category) {
            case 6 -> sum;
            case 7 -> most >= 4 ? sum : 0;
            case 8 -> most == 5 || (most == 3 && Arrays.stream(n).anyMatch(c -> c == 2)) ? sum : 0;
            case 9 -> run(n) >= 4 ? 15 : 0;
            case 10 -> run(n) >= 5 ? 30 : 0;
            case 11 -> most == 5 ? 50 : 0;
            default -> n[category + 1] * (category + 1);
        };
    }

    /** 이어지는 눈의 최대 길이 */
    private static int run(int[] n) {
        int best = 0, now = 0;
        for (int d = 1; d <= 6; d++) best = Math.max(best, now = n[d] > 0 ? now + 1 : 0);
        return best;
    }

    @Override
    public void place(int player, int cell) {
        requirePlaying();
        if (player != turn) throw new IllegalArgumentException("상대방 차례입니다.");
        if (cell >= 0 && cell < 1 << DICE) roll(cell);
        else if (cell >= RECORD && cell < RECORD + CATEGORIES) record(cell - RECORD);
        else throw new IllegalArgumentException("할 수 없는 수입니다.");
    }

    private void roll(int keep) {
        if (rolls == ROLLS) throw new IllegalArgumentException("세 번 다 굴렸어요. 점수를 적어주세요.");
        if (rolls == 0) keep = 0;
        if (keep == (1 << DICE) - 1) throw new IllegalArgumentException("굴릴 주사위가 없어요.");
        for (int i = 0; i < DICE; i++) if ((keep >> i & 1) == 0) dice[i] = 1 + random.nextInt(6);
        kept = keep;
        until = 0;
        rolls++;
        moves.add(keep);
        movers.add(turn);
    }

    private void record(int category) {
        if (rolls == 0) throw new IllegalArgumentException("먼저 주사위를 굴려주세요.");
        if (card[turn][category] >= 0) throw new IllegalArgumentException("이미 적은 칸입니다.");
        card[turn][category] = score(category, dice);
        moves.add(RECORD + category);
        movers.add(turn);
        nextTurn();
    }

    /** 아직 칸이 남은 다음 사람에게. 아무도 없으면 끝 */
    private void nextTurn() {
        rolls = kept = 0;
        until = 0;
        for (int k = 1; k <= card.length; k++) {
            int p = (turn + k) % card.length;
            if (!out[p] && Arrays.stream(card[p]).anyMatch(s -> s < 0)) {
                turn = p;
                return;
            }
        }
        finish();
    }

    @Override
    public void timeOut() {
        if (rolls == 0) {
            roll(0);
            until = System.currentTimeMillis() + SHOW_MS;
            return;
        }
        int best = -1;
        for (int c = 0; c < CATEGORIES; c++) {
            if (card[turn][c] < 0 && (best < 0 || score(c, dice) > score(best, dice))) best = c;
        }
        record(best);
    }

    /** 대신 굴린 눈을 보여주는 동안만 직접 정한다. 그 밖에는 규칙의 제한시간을 쓴다 */
    @Override
    public long deadline() {
        return until;
    }

    /** 아직 한 번도 안 굴렸는지. 시간을 넘긴 알림 문구를 고르는 데 쓴다 */
    boolean unrolled() {
        return rolls == 0;
    }

    @Override
    public void resign(int player) {
        super.resign(player);
        if (playing() && turn == player) nextTurn();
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

    /** 자리마다 보너스까지 더한 총점 */
    @Override
    public List<Integer> scores() {
        return Arrays.stream(card).map(c -> {
            int upper = Arrays.stream(c, 0, 6).filter(s -> s > 0).sum();
            return Arrays.stream(c).filter(s -> s > 0).sum() + (upper >= BONUS_AT ? BONUS : 0);
        }).toList();
    }

    /** [주사위 5, 이번 차례에 굴린 수, 빼둔 비트, 지금 적으면 나오는 점수 12, 자리마다 점수표 12씩]. 클라이언트 Yacht.tsx가 이 순서로 읽는다 */
    @Override
    public int[] board() {
        IntStream now = IntStream.range(0, CATEGORIES).map(c -> rolls == 0 ? 0 : score(c, dice));
        return Stream.of(IntStream.of(dice), IntStream.of(rolls, kept), now, Arrays.stream(card).flatMapToInt(Arrays::stream))
                .flatMapToInt(part -> part).toArray();
    }
}
