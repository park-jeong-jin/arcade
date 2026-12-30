package com.arcade.room;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.stream.IntStream;

/**
 * 블랙잭. 모두 칩 START개로 시작해 rounds판 동안 딜러(서버)와 겨루고, 끝에 칩이 가장 많은 사람이 이긴다. 판마다 카드 한 벌을 새로 섞는다.
 * 원래 규칙과 달리 첫 장을 보고 칩을 건다. 모두 걸면 둘째 장과 딜러 카드가 나온다.
 * 베팅(BET)과 받기·멈추기·더블(PLAY)은 모두 동시에 한다. 시간을 넘기면 MIN_BET(모자라면 가진 만큼)을 걸고, 받던 중이면 멈춘다.
 * 딜러는 17 이상이면 멈춘다. 처음 두 장이 21이면 블랙잭으로 베팅의 1.5배. 딜러가 블랙잭이면 받을 것 없이 바로 끝난다. 스플릿과 보험은 없다.
 * 칩이 다 떨어지면 탈락하고, 한 명만 남으면 그 사람이 이긴다. 남은 사람이 한꺼번에 다 잃으면 비긴다. 차례가 없다(turn -1). 혼자서도 한다
 */
class Blackjack extends ScoreGame {

    static final int START = 100, MIN_BET = 10, BET_MS = 20_000, PLAY_MS = 30_000, SETTLE_MS = 6_000, DRAW_MS = 600;
    /** 걸 수 있는 칩. 가진 칩을 모두 거는 것(올인)도 된다. 클라이언트 Blackjack.tsx의 BETS와 같다 */
    static final List<Integer> BETS = List.of(10, 20, 50);
    /** PLAY에서 두는 수. 베팅은 양수(거는 칩)라 겹치지 않는다 */
    static final int HIT = -1, STAND = -2, DOUBLE = -3;
    /** 딜러의 덮인 카드 */
    static final int HIDDEN = -1;

    enum Phase { BET, PLAY, SETTLE }

    enum Outcome { BLACKJACK, WIN, PUSH, LOSE, BUST }

    /** 자리마다 이번 판. bet은 건 칩(아직이면 0), done은 더 받지 않는지, outcome과 gain은 결과를 보여주는 동안만(그 전에는 null, 0), out은 빠졌는지(탈락이나 기권) */
    record Hand(int bet, List<Integer> cards, int total, boolean done, Outcome outcome, int gain, boolean out) {}

    /** 카드 번호는 원카드와 같다(무늬 = 번호 / 13, 숫자 = 번호 % 13 + 1). dealerTotal은 보이는 카드만 센 것 */
    record Table(int round, Phase phase, List<Integer> dealer, int dealerTotal, List<Hand> hands) {}

    private final int rounds;
    private final LongSupplier clock;
    private final Supplier<List<Integer>> shuffled;
    private final int[] chips, bets, gains;
    private final boolean[] done;
    private final Outcome[] outcomes;
    private final List<List<Integer>> cards = new ArrayList<>();
    private final List<Integer> dealer = new ArrayList<>();
    private Deque<Integer> deck;
    private int round; // 1부터
    private Phase phase;
    private long until;

    Blackjack(int players, int rounds) {
        this(players, rounds, System::currentTimeMillis, () -> {
            List<Integer> all = new ArrayList<>(IntStream.range(0, 52).boxed().toList());
            Collections.shuffle(all);
            return all;
        });
    }

    Blackjack(int players, int rounds, LongSupplier clock, Supplier<List<Integer>> shuffled) {
        super(players);
        this.rounds = rounds;
        this.clock = clock;
        this.shuffled = shuffled;
        chips = new int[players];
        bets = new int[players];
        gains = new int[players];
        done = new boolean[players];
        outcomes = new Outcome[players];
        for (int p = 0; p < players; p++) cards.add(new ArrayList<>());
        Arrays.fill(chips, START);
        nextRound();
    }

    private void nextRound() {
        round++;
        phase = Phase.BET;
        until = clock.getAsLong() + BET_MS;
        dealer.clear();
        cards.forEach(List::clear);
        deck = new ArrayDeque<>(shuffled.get()); // 여섯 명이 모두 21을 넘겨도 한 벌이면 남는다
        for (int p : Game.left(out)) cards.get(p).add(deck.poll());
        Arrays.fill(bets, 0);
        Arrays.fill(gains, 0);
        Arrays.fill(done, false);
        Arrays.fill(outcomes, null);
    }

    /** 칩이 다 떨어진 사람을 빼고 다음 판으로 간다. 마지막 판이었거나 겨룰 사람이 없으면 끝낸다 */
    private void nextOrFinish() {
        List<Integer> left = Game.left(out), broke = left.stream().filter(p -> chips[p] == 0).toList();
        if (broke.size() < left.size()) broke.forEach(p -> out[p] = true); // 모두 한꺼번에 떨어졌으면 아무도 빼지 않고 비긴다
        if (round >= rounds || broke.size() == left.size() || done()) finish();
        else nextRound();
    }

    /** 카드 합. A는 11로 세다가 21을 넘으면 1로 센다 */
    static int total(List<Integer> cards) {
        int sum = cards.stream().mapToInt(c -> Math.min(10, c % 13 + 1)).sum();
        return sum <= 11 && cards.stream().anyMatch(c -> c % 13 == 0) ? sum + 10 : sum;
    }

    private static boolean natural(List<Integer> cards) {
        return cards.size() == 2 && total(cards) == 21;
    }

    @Override
    public void place(int player, int cell) {
        requirePlaying();
        if (out[player]) return;
        // 단계가 넘어간 뒤 늦게 도착한 것은 조용히 무시한다
        if (phase == Phase.BET && cell > 0 && bets[player] == 0) {
            if (cell > chips[player] || cell != chips[player] && !BETS.contains(cell)) throw new IllegalArgumentException("걸 수 없는 칩입니다.");
            bets[player] = cell;
            dealIfAllBet();
        } else if (phase == Phase.PLAY && cell < 0 && !done[player]) {
            act(player, cell);
            settleIfAllDone();
        }
    }

    private void act(int player, int move) {
        List<Integer> hand = cards.get(player);
        switch (move) {
            case HIT -> {
                hand.add(deck.poll());
                done[player] = total(hand) >= 21;
            }
            case STAND -> done[player] = true;
            case DOUBLE -> {
                if (hand.size() != 2 || bets[player] * 2 > chips[player]) throw new IllegalArgumentException("더블할 수 없습니다.");
                bets[player] *= 2;
                hand.add(deck.poll());
                done[player] = true;
            }
            default -> throw new IllegalArgumentException("없는 수입니다.");
        }
    }

    private void dealIfAllBet() {
        if (Game.left(out).stream().allMatch(p -> bets[p] > 0)) deal();
    }

    private void deal() {
        phase = Phase.PLAY;
        until = clock.getAsLong() + PLAY_MS;
        for (int p : Game.left(out)) {
            cards.get(p).add(deck.poll());
            done[p] = natural(cards.get(p));
        }
        dealer.add(deck.poll());
        dealer.add(deck.poll());
        if (natural(dealer)) settle();
        else settleIfAllDone();
    }

    private void settleIfAllDone() {
        if (Game.left(out).stream().allMatch(p -> done[p])) settle();
    }

    private void settle() {
        phase = Phase.SETTLE;
        // 모두 넘겼거나 블랙잭이면 딜러가 더 받아도 결과가 같다
        if (Game.left(out).stream().map(cards::get).anyMatch(c -> total(c) <= 21 && !natural(c))) {
            while (total(dealer) < 17) dealer.add(deck.poll());
        }
        until = clock.getAsLong() + SETTLE_MS + (dealer.size() - 2) * DRAW_MS;
        for (int p : Game.left(out)) {
            done[p] = true;
            outcomes[p] = outcome(cards.get(p));
            gains[p] = switch (outcomes[p]) {
                case BLACKJACK -> bets[p] * 3 / 2;
                case WIN -> bets[p];
                case PUSH -> 0;
                case LOSE, BUST -> -bets[p];
            };
            chips[p] += gains[p];
        }
    }

    private Outcome outcome(List<Integer> hand) {
        int mine = total(hand), theirs = total(dealer);
        if (mine > 21) return Outcome.BUST;
        if (natural(hand) != natural(dealer)) return natural(hand) ? Outcome.BLACKJACK : Outcome.LOSE;
        if (theirs > 21 || mine > theirs) return Outcome.WIN;
        return mine == theirs ? Outcome.PUSH : Outcome.LOSE;
    }

    @Override
    public void timeOut() {
        switch (phase) {
            case BET -> {
                for (int p : Game.left(out)) if (bets[p] == 0) bets[p] = Math.min(MIN_BET, chips[p]);
                deal();
            }
            case PLAY -> settle();
            case SETTLE -> nextOrFinish();
        }
    }

    @Override
    public void resign(int player) {
        super.resign(player);
        if (!playing()) return;
        if (phase == Phase.BET) dealIfAllBet();
        else if (phase == Phase.PLAY) settleIfAllDone();
    }

    @Override
    public long deadline() {
        return until;
    }

    Table table() {
        List<Integer> shown = phase == Phase.PLAY ? dealer.subList(0, 1) : dealer;
        List<Integer> sent = new ArrayList<>(shown);
        if (phase == Phase.PLAY) sent.add(HIDDEN);
        return new Table(round, phase, sent, total(shown), IntStream.range(0, chips.length)
                .mapToObj(p -> new Hand(bets[p], List.copyOf(cards.get(p)), total(cards.get(p)), done[p], outcomes[p], gains[p], out[p])).toList());
    }

    @Override
    public List<Integer> scores() {
        return IntStream.of(chips).boxed().toList();
    }
}
