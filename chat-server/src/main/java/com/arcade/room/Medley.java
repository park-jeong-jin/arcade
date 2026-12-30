package com.arcade.room;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * 랜덤 게임: 지금 인원으로 할 수 있는 게임을 무작위로 rounds판 이어서 한다. 한 판마다 내가 이긴 사람 수만큼 점수를 받고, 마지막 판은 2배다.
 * 판과 판 사이에는 잠깐 쉬면서(BREAK_MS) 점수와 다음 게임을 보여준다. 한 바퀴 다 돌기 전에는 같은 게임이 다시 나오지 않는다.
 * 사람은 세션 id로 구분한다(판마다 자리가 바뀐다). 판을 만들고 자리를 채우는 것은 Room이 한다
 */
class Medley {

    static final int FIRST_BREAK_MS = 5_000, BREAK_MS = 8_000;

    /** 한 판이 대개 1~2분 안에 끝나는 게임. 규칙의 longGames를 켜면 나머지도 나온다 */
    static final Set<GameType> SHORT = EnumSet.of(GameType.TYPING, GameType.MATH, GameType.REACTION, GameType.ARROWS, GameType.SUM10,
            GameType.SHELL, GameType.TOWER, GameType.PLANETS, GameType.TERRITORY, GameType.QUIZ, GameType.COLORMIX, GameType.UPDOWN,
            GameType.TICTACTOE, GameType.SNOWBALL, GameType.ALKKAGI, GameType.TENSEC, GameType.SEQUENCE);

    /**
     * 클라이언트가 그릴 상태. round는 지금까지 시작한 판 수, next는 쉬는 동안만 다음 게임, totals와 gains는 자리마다 점수 합과 지난 판에 얻은 점수.
     * rules는 방장이 고른 랜덤 게임의 규칙(방 상태의 rules는 지금 하는 게임의 것이다)
     */
    record Card(int round, int rounds, GameType next, List<Integer> totals, List<Integer> gains, boolean over, Rules rules) {}

    private final int rounds;
    private final boolean longGames;
    private final Random random;
    private final Map<String, Integer> totals = new HashMap<>(), gains = new HashMap<>();
    private final Set<GameType> played = EnumSet.noneOf(GameType.class);
    private int round;
    private GameType current; // 지금 하거나 막 끝난 게임. 첫 판 전에는 null
    private GameType next;    // 쉬는 동안만
    private long breakUntil;
    private boolean over;

    Medley(Rules rules, int players, Random random) {
        this.rounds = rules.rounds();
        this.longGames = rules.longGames();
        this.random = random;
        rest(players, FIRST_BREAK_MS);
    }

    /** 이 인원이 할 수 있는 게임 */
    static List<GameType> fits(int players, boolean longGames) {
        return Arrays.stream(GameType.values())
                .filter(g -> g != GameType.RANDOM && (longGames || SHORT.contains(g)))
                .filter(g -> g.minPlayers <= players && players <= g.seats.size()).toList();
    }

    /** 랜덤 게임에서 쓰는 게임마다의 규칙. 한 판이 길어지지 않게 짧게 잡는다 */
    static Rules rulesFor(GameType game) {
        int seconds = switch (game) {
            case TYPING, MATH, ARROWS -> 30;
            default -> 60;
        };
        return new Rules(false, false, false, 20, 3, true, 3, seconds, 2, 25, 12, Alkkagi.TOGETHER, 1, false, Quiz.COMMON, false, false, 10, 1, 15, false);
    }

    /** 자리마다 이번 판의 점수: 나보다 못한 사람 수. 비기면 서로 세지 않고, 이긴 사람은 늘 1등(빙고는 줄이 적어도 부른 사람이 이긴다), 기권하거나 나간 사람은 꼴찌다 */
    static int[] points(Game match, int players, Set<Integer> quit) {
        List<Integer> scores = match.scores();
        List<Integer> ranks = match instanceof OneCard o ? o.table(-1).ranks() : List.of(); // 원카드는 꼴찌까지 순위가 나온다
        int[] value = new int[players];
        for (int p = 0; p < players; p++) {
            value[p] = quit.contains(p) ? Integer.MIN_VALUE
                    : match.winner() != null && match.winner() == p ? Integer.MAX_VALUE
                    : ranks.contains(p) ? -ranks.indexOf(p)
                    : !scores.isEmpty() ? scores.get(p) : 0;
        }
        return Arrays.stream(value).map(v -> (int) Arrays.stream(value).filter(other -> other < v).count()).toArray();
    }

    /** 판이 끝났다. seats는 그 판의 자리(나갔으면 null) */
    void award(String[] seats, int[] points) {
        gains.clear();
        for (int i = 0; i < points.length; i++) {
            if (seats[i] == null) continue;
            int gain = points[i] * (round == rounds ? 2 : 1);
            gains.put(seats[i], gain);
            totals.merge(seats[i], gain, Integer::sum);
        }
    }

    /** 다음 게임을 뽑고 쉰다 */
    void rest(int players, int ms) {
        next = pick(players);
        breakUntil = System.currentTimeMillis() + ms;
    }

    /** 쉬는 사이 누가 나가서 뽑아 둔 게임을 못 하게 됐으면 다시 뽑는다 */
    void recheck(int players) {
        if (!fits(players, longGames).contains(next)) next = pick(players);
    }

    private GameType pick(int players) {
        List<GameType> fits = fits(players, longGames);
        List<GameType> fresh = new ArrayList<>(fits);
        fresh.removeAll(played);
        if (fresh.isEmpty()) { // 한 바퀴 다 돌았다. 방금 한 것만 빼고 처음부터
            played.clear();
            fresh.addAll(fits);
            fresh.remove(current);
        }
        return fresh.get(random.nextInt(fresh.size()));
    }

    /** 뽑아 둔 게임을 시작한다 */
    GameType begin() {
        round++;
        current = next;
        next = null;
        played.add(current);
        return current;
    }

    /** 끝낸다. seated는 남은 사람들 */
    void end(List<String> seated) {
        next = null;
        over = true;
        if (seated.size() == 1) totals.putIfAbsent(seated.get(0), 0); // 첫 판 전에 혼자 남으면 아직 점수가 없다
    }

    /** 점수가 가장 높은 사람들. 혼자 남았으면 그 사람, 아무도 점수가 없으면 비어 있다 */
    List<String> top() {
        if (over && totals.size() == 1) return List.copyOf(totals.keySet());
        int best = totals.values().stream().mapToInt(t -> t).max().orElse(0);
        return best == 0 ? List.of() : totals.keySet().stream().filter(s -> totals.get(s) == best).toList();
    }

    void leave(String session) {
        totals.remove(session);
        gains.remove(session);
    }

    void resume(String oldSession, String session) {
        Integer total = totals.remove(oldSession), gain = gains.remove(oldSession);
        if (total != null) totals.put(session, total);
        if (gain != null) gains.put(session, gain);
    }

    GameType current() {
        return current;
    }

    boolean onBreak() {
        return next != null;
    }

    long breakUntil() {
        return breakUntil;
    }

    boolean lastRound() {
        return round >= rounds;
    }

    boolean over() {
        return over;
    }

    Card card(String[] seats, Rules rules) {
        return new Card(round, rounds, next, Arrays.stream(seats).map(s -> totals.getOrDefault(s, 0)).toList(),
                Arrays.stream(seats).map(s -> gains.getOrDefault(s, 0)).toList(), over, rules);
    }
}
