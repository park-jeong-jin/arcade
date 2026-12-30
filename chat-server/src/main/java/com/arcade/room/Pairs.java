package com.arcade.room;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.LongSupplier;
import java.util.stream.IntStream;

/**
 * 짝 맞추기. 차례마다 덮인 카드 두 장을 뒤집어 같은 그림이면 갖고 한 번 더 한다. 다르면 SHOW_MS 동안 모두에게 보여주고 덮은 뒤 다음 사람 차례.
 * 다 찾으면 많이 모은 사람이 이긴다. 짝이 홀수라 둘이 끝까지 하면 비기지 않는다. 제한시간을 넘기면 아무 카드나 대신 뒤집는다
 */
class Pairs extends ScoreGame {

    static final int SHOW_MS = 1_500;
    /** 고를 수 있는 짝 수. 그림은 클라이언트 Pairs.tsx의 FACES에 가장 큰 수만큼 있어야 한다 */
    static final List<Integer> SIZES = List.of(9, 15, 21);
    /** board에서 가진 사람(자리 + 1)을 적는 자리 */
    static final int OWNER = 100;

    private final int cards;
    private final int[] faces; // 그림 1~짝 수
    private final int[] owners; // 가진 자리 + 1. 아직이면 0
    private final int[] scores;
    private final List<Integer> open = new ArrayList<>(); // 지금 뒤집혀 있는, 아직 주인 없는 카드
    private final List<Integer> moves = new ArrayList<>();
    private final LongSupplier clock;
    private final Random random;
    private int turn;
    private long until; // 틀린 두 장을 덮을 시각. 보여주는 중이 아니면 0

    Pairs(int players, int pairs) {
        this(players, pairs, System::currentTimeMillis, new Random());
    }

    Pairs(int players, int pairs, LongSupplier clock, Random random) {
        super(players);
        this.scores = new int[players];
        this.clock = clock;
        this.random = random;
        cards = 2 * pairs;
        faces = new int[cards];
        owners = new int[cards];
        List<Integer> deck = new ArrayList<>(IntStream.range(0, cards).mapToObj(i -> i / 2 + 1).toList());
        Collections.shuffle(deck, random);
        for (int i = 0; i < cards; i++) faces[i] = deck.get(i);
    }

    @Override
    public void place(int player, int cell) {
        requirePlaying();
        if (until != 0) return; // 틀린 두 장을 보여주는 사이에 빠르게 누른 것
        if (player != turn) throw new IllegalArgumentException("상대방 차례입니다.");
        if (cell < 0 || cell >= cards || !closed(cell)) throw new IllegalArgumentException("뒤집을 수 없는 카드입니다.");
        flip(cell);
    }

    private boolean closed(int cell) {
        return owners[cell] == 0 && !open.contains(cell);
    }

    private void flip(int cell) {
        open.add(cell);
        moves.add(cell);
        if (open.size() < 2) return;
        if (faces[open.get(0)] != faces[cell]) {
            until = clock.getAsLong() + SHOW_MS;
            return;
        }
        for (int c : open) owners[c] = turn + 1;
        open.clear();
        scores[turn]++;
        if (Arrays.stream(owners).allMatch(o -> o != 0)) finish();
    }

    private void nextTurn() {
        until = 0;
        open.clear();
        turn = Game.next(turn, out);
    }

    /** 틀린 두 장을 다 보여줬으면 덮고 넘긴다. 아니면 제한시간을 넘긴 것이라 두 장이 될 때까지 대신 뒤집는다 */
    @Override
    public void timeOut() {
        if (until != 0) {
            nextTurn();
            return;
        }
        do {
            int[] rest = IntStream.range(0, cards).filter(this::closed).toArray();
            flip(rest[random.nextInt(rest.length)]);
        } while (open.size() == 1);
    }

    @Override
    public void resign(int player) {
        super.resign(player);
        if (playing() && until == 0 && turn == player) nextTurn();
    }

    /** 틀린 두 장을 보여주는 동안은 아무의 차례도 아니다(-1) */
    @Override
    public int turn() {
        return until != 0 ? -1 : turn;
    }

    /** 틀린 두 장을 보여주는 동안만 직접 정한다. 그 밖에는 규칙의 제한시간을 쓴다 */
    @Override
    public long deadline() {
        return until;
    }

    @Override
    public List<Integer> moves() {
        return List.copyOf(moves);
    }

    /** 카드마다 0이면 덮임, 짝 수까지는 뒤집혀 있는 그림, 주인이 있으면 (자리 + 1) * OWNER + 그림. 덮인 카드의 그림은 보내지 않는다 */
    @Override
    public int[] board() {
        return IntStream.range(0, cards).map(c -> closed(c) ? 0 : owners[c] * OWNER + faces[c]).toArray();
    }

    @Override
    public List<Integer> scores() {
        return Arrays.stream(scores).boxed().toList();
    }
}
