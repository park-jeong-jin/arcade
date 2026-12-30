package com.arcade.room;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.IntStream;

/**
 * 원카드 한 판. 트럼프 52장과 조커 2장으로, 각자 HAND장씩 받고 바닥 카드와 같은 숫자나 같은 무늬를 낸다. 먼저 다 털면 이긴다.
 * <ul>
 * <li>공격: A 3장(♠A 5장), 2 2장, 흑백 조커 5장, 컬러 조커 7장. 공격을 받는 중에는 공격 카드로만 막을 수 있고, 막으면 장수가 쌓여 넘어간다.
 *     못 막으면(뽑기) 쌓인 장수를 모두 먹는다</li>
 * <li>조커는 언제든 낼 수 있고, 조커 다음에는 아무 카드나 낼 수 있다 (공격 중이면 공격 카드만)</li>
 * <li>J 다음 사람 건너뛰기, Q 방향 바꾸기, K 한 번 더, 7 무늬 바꾸기</li>
 * <li>낼 수 있어도 뽑을 수 있다. 뽑으면 차례가 넘어간다. 시간을 넘기면 뽑은 것으로 친다</li>
 * <li>한 장이 남으면 누구나 "원카드"를 외칠 수 있다(CALL). 본인이 먼저면 안전, 남이 먼저면 본인이 한 장 벌칙. 아무도 한 장이 아닐 때 외치면 외친 사람이 한 장 벌칙.
 *     아무도 안 외치고 다음 카드가 나오면 넘어간다</li>
 * <li>다 턴 사람은 털어낸 순서대로 1등, 2등… 이 되어 빠지고, 남은 사람끼리 계속한다. 한 명만 남으면 그 사람이 꼴찌로 끝난다.
 *     다 털면서 낸 카드의 효과(공격, J, Q)는 다음 사람에게 그대로 간다</li>
 * <li>손패가 MAX_HAND장을 넘으면 파산해서 빠진다. 나간 사람과 파산한 사람의 카드는 더미 밑으로 돌아가고,
 *     순위는 남아서 끝까지 한 사람보다 아래다(먼저 빠진 사람이 더 아래)</li>
 * </ul>
 * 카드 번호: 0~51은 무늬(번호 / 13: 0 ♠, 1 ♥, 2 ♦, 3 ♣)와 숫자(번호 % 13 + 1: 1 A … 13 K), 52 흑백 조커, 53 컬러 조커.
 * place의 cell은 낼 카드 번호이고, 7을 낼 때는 바꿀 무늬를 함께 (무늬 + 1) * 100 + 카드 번호로 보낸다
 */
class OneCard implements Game {

    static final int DRAW = -1;
    static final int CALL = -2;
    static final int BLACK_JOKER = 52;
    static final int COLOR_JOKER = 53;
    static final int HAND = 7;
    static final int MAX_HAND = 20;
    private static final String[] SUITS = {"♠", "♥", "♦", "♣"};
    private static final String[] RANKS = {"", "A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K"};

    /** 마지막으로 일어난 일. 화면에는 seat 자리의 닉네임 뒤에 text를 붙여 보여준다 */
    record Event(int seat, String text) {}

    /**
     * 자리마다 보여줄 판. top은 바닥 맨 위 카드, suit는 지금 맞춰야 할 무늬(-1 아무거나), penalty는 쌓인 공격 장수,
     * deck은 남은 카드 수, counts는 자리마다 손패 수(다 털었으면 0, 파산하거나 나갔으면 -1), hand와 playable은 내 손패와 지금 낼 수 있는 카드,
     * oneCard는 원카드를 외칠 수 있는 자리, called는 원카드를 외치고 아직 한 장인 자리들, calls는 지금까지 누구든 외친 횟수(잘못 외친 것도. 늘면 화면에 크게 띄운다),
     * ranks는 다 턴 자리를 순위대로(끝나면 꼴찌까지). hand는 받은 순서다
     */
    record Table(int top, int suit, int penalty, boolean clockwise, int deck, List<Integer> counts,
                 List<Integer> hand, List<Integer> playable, Integer oneCard, List<Integer> called, int calls, Event event, List<Integer> ranks) {}

    private final List<List<Integer>> hands;
    private final Deque<Integer> deck;                    // 맨 앞이 맨 위
    private final List<Integer> pile = new ArrayList<>(); // 낸 카드. 마지막이 맨 위
    private final List<Integer> moves = new ArrayList<>();
    private final boolean[] out;
    private int turn;
    private int dir = 1;
    private int suit;
    private int penalty;
    private Integer oneCard;
    private final Set<Integer> called = new TreeSet<>(); // 원카드를 외치고 아직 한 장인 자리
    private int calls;
    private Event event;
    private final List<Integer> ranks = new ArrayList<>();   // 다 턴 순서. 끝나면 남은 사람과 빠진 사람까지 붙여 최종 순위가 된다
    private final List<Integer> dropped = new ArrayList<>(); // 파산하거나 나간 순서
    private boolean over;

    static OneCard deal(int players) {
        List<Integer> cards = new ArrayList<>(IntStream.range(0, 54).boxed().toList());
        Collections.shuffle(cards);
        List<List<Integer>> hands = new ArrayList<>();
        for (int p = 0; p < players; p++) {
            hands.add(new ArrayList<>(cards.subList(p * HAND, (p + 1) * HAND)));
        }
        List<Integer> rest = new ArrayList<>(cards.subList(players * HAND, cards.size()));
        // 처음 펼치는 카드는 특수 카드가 아닌 것으로. 6명이면 남은 12장이 모두 특수 카드일 수도 있어서
        // 그때는 무늬가 있어야 하니 조커가 아닌 첫 카드 (조커는 2장뿐이라 반드시 있다)
        int top = rest.stream().filter(OneCard::plain).findFirst()
                .orElseGet(() -> rest.stream().filter(c -> c < BLACK_JOKER).findFirst().orElseThrow());
        rest.remove(Integer.valueOf(top));
        return new OneCard(hands, top, rest);
    }

    /** 검사 코드(RoomCheck)에서 손패와 바닥, 더미 순서를 정해 놓고 확인할 때 쓴다. 0번 자리부터 시작한다 */
    OneCard(List<List<Integer>> hands, int top, List<Integer> deck) {
        this.hands = new ArrayList<>();
        hands.forEach(h -> this.hands.add(new ArrayList<>(h)));
        this.deck = new ArrayDeque<>(deck);
        this.out = new boolean[hands.size()];
        pile.add(top);
        suit = suitOf(top);
    }

    @Override
    public void place(int player, int cell) {
        requirePlaying();
        if (out[player]) {
            throw new IllegalArgumentException("이미 빠졌습니다.");
        }
        if (cell == CALL) {
            call(player);
            return;
        }
        if (player != turn) {
            throw new IllegalArgumentException("차례가 아닙니다.");
        }
        if (cell == DRAW) {
            draw();
            return;
        }
        int card = cell % 100;
        int chosen = cell / 100 - 1; // 7이 아니면 쓰지 않는다
        List<Integer> hand = hands.get(player);
        if (cell < 0 || !hand.contains(card)) {
            throw new IllegalArgumentException("가지고 있지 않은 카드입니다.");
        }
        if (!canPlay(card)) {
            throw new IllegalArgumentException(penalty > 0 ? "공격 카드로만 막을 수 있습니다." : "숫자나 무늬가 맞지 않습니다.");
        }
        if (rankOf(card) == 7 && (chosen < 0 || chosen > 3)) {
            throw new IllegalArgumentException("바꿀 무늬를 골라주세요.");
        }
        hand.remove(Integer.valueOf(card));
        called.remove(player);
        pile.add(card);
        moves.add(card);
        suit = rankOf(card) == 7 ? chosen : suitOf(card);
        penalty += attack(card);
        oneCard = hand.size() == 1 ? player : null; // 앞 사람의 원카드는 아무도 안 외쳤으면 넘어간다
        event = new Event(player, label(card) + effect(card));
        if (hand.isEmpty()) {
            out[player] = true;
            ranks.add(player);
            event = new Event(player, label(card) + effect(card) + " · 다 털고 " + ranks.size() + "등!");
            if (oneCard != null && oneCard == player) oneCard = null;
            if (endIfLast()) return;
        }
        switch (rankOf(card)) {
            case 11 -> turn = next(next(turn));
            case 12 -> {
                dir = -dir;
                turn = next(turn);
            }
            case 13 -> {
                if (out[turn]) turn = next(turn); // 다 털었으면 한 번 더 낼 수 없다
            }
            default -> turn = next(turn);
        }
    }

    /** 뽑기. 공격을 받는 중이면 쌓인 장수를 모두 먹는다 */
    private void draw() {
        int n = Math.max(1, penalty);
        penalty = 0;
        int got = take(turn, n);
        event = new Event(turn, got == 0 ? "뽑을 카드가 없어 넘어갔어요" : n == 1 ? "한 장 뽑았어요" : got + "장 먹었어요");
        if (oneCard != null && oneCard == turn) oneCard = null;
        int me = turn;
        turn = next(turn);
        bust(me);
    }

    private void call(int player) {
        calls++;
        if (oneCard == null) {
            // 버튼은 늘 켜져 있어 눈치껏 누른다. 아무도 한 장이 아닐 때 누르면 누른 사람이 한 장 벌칙
            take(player, 1);
            event = new Event(player, "원카드를 잘못 외쳐 한 장 벌칙");
            bust(player);
            return;
        }
        int target = oneCard;
        oneCard = null;
        if (player == target) {
            called.add(player);
            event = new Event(player, "원카드!");
        } else {
            take(target, 1);
            event = new Event(target, "원카드를 못 외쳐 한 장 벌칙");
            bust(target);
        }
    }

    /** 더미에서 n장 가져간다. 더미가 비면 바닥 맨 위만 남기고 섞어 채운다. 그래도 모자라면 있는 만큼만 */
    private int take(int player, int n) {
        int got = 0;
        for (; got < n; got++) {
            if (deck.isEmpty()) {
                List<Integer> used = new ArrayList<>(pile.subList(0, pile.size() - 1));
                pile.subList(0, pile.size() - 1).clear();
                Collections.shuffle(used);
                deck.addAll(used);
            }
            if (deck.isEmpty()) break;
            hands.get(player).add(deck.poll());
            called.remove(player);
        }
        return got;
    }

    private void bust(int player) {
        if (hands.get(player).size() > MAX_HAND) {
            event = new Event(player, "카드가 " + MAX_HAND + "장을 넘어 파산");
            leave(player);
        }
    }

    @Override
    public void timeOut() {
        draw();
    }

    @Override
    public void resign(int player) {
        if (playing() && !out[player]) {
            leave(player);
        }
    }

    private void leave(int player) {
        out[player] = true;
        dropped.add(player);
        deck.addAll(hands.get(player));
        hands.get(player).clear();
        called.remove(player);
        if (oneCard != null && oneCard == player) oneCard = null;
        if (!endIfLast() && turn == player) {
            turn = next(turn);
        }
    }

    /** 한 명 이하만 남았으면 끝낸다. 남은 사람이 다 턴 사람 다음, 빠진 사람은 나중에 빠진 사람부터 그 아래 */
    private boolean endIfLast() {
        List<Integer> left = Game.left(out);
        if (left.size() >= 2) return false;
        over = true;
        ranks.addAll(left);
        for (int i = dropped.size() - 1; i >= 0; i--) ranks.add(dropped.get(i));
        return true;
    }

    boolean canPlay(int card) {
        if (card >= BLACK_JOKER) return true;
        if (penalty > 0 && attack(card) == 0) return false;
        int top = top();
        if (top >= BLACK_JOKER) return true;
        return suitOf(card) == suit || rankOf(card) == rankOf(top);
    }

    @Override
    public boolean playing() {
        return !over;
    }

    @Override
    public Integer winner() {
        return over && !ranks.isEmpty() ? ranks.get(0) : null;
    }

    @Override
    public int turn() {
        return turn;
    }

    @Override
    public List<Integer> moves() {
        return List.copyOf(moves);
    }

    Table table(int seat) {
        boolean mine = seat >= 0 && seat < hands.size();
        List<Integer> hand = mine ? List.copyOf(hands.get(seat)) : List.of(); // 받은 순서. 정렬은 화면에서 고른다
        List<Integer> playable = playing() && seat == turn ? hand.stream().filter(this::canPlay).sorted().toList() : List.of();
        // 빠진 사람은 -1, 다 턴 사람은 0
        List<Integer> counts = IntStream.range(0, hands.size()).mapToObj(p -> dropped.contains(p) ? -1 : hands.get(p).size()).toList();
        return new Table(top(), suit, penalty, dir == 1, deck.size(), counts, hand, playable, oneCard, List.copyOf(called), calls, event, List.copyOf(ranks));
    }

    List<Integer> hand(int seat) {
        return List.copyOf(hands.get(seat));
    }

    int top() {
        return pile.get(pile.size() - 1);
    }

    int penalty() {
        return penalty;
    }

    int suit() {
        return suit;
    }

    static int suitOf(int card) {
        return card >= BLACK_JOKER ? -1 : card / 13;
    }

    static int rankOf(int card) {
        return card >= BLACK_JOKER ? 0 : card % 13 + 1;
    }

    /** 공격 장수. 공격 카드가 아니면 0 */
    static int attack(int card) {
        if (card == BLACK_JOKER) return 5;
        if (card == COLOR_JOKER) return 7;
        return switch (rankOf(card)) {
            case 1 -> card == 0 ? 5 : 3; // ♠A는 5장
            case 2 -> 2;
            default -> 0;
        };
    }

    /** 효과가 없는 카드: 3~6, 8~10 */
    private static boolean plain(int card) {
        int rank = rankOf(card);
        return rank >= 3 && rank <= 10 && rank != 7;
    }

    private static String label(int card) {
        if (card == BLACK_JOKER) return "흑백 조커";
        if (card == COLOR_JOKER) return "컬러 조커";
        return SUITS[suitOf(card)] + RANKS[rankOf(card)];
    }

    private String effect(int card) {
        int attack = attack(card);
        if (attack > 0) return " · 공격 +" + attack;
        return switch (rankOf(card)) {
            case 7 -> " · 무늬를 " + SUITS[suit] + "로";
            case 11 -> " · 건너뛰기";
            case 12 -> " · 방향 바꾸기";
            case 13 -> " · 한 번 더";
            default -> "";
        };
    }

    private int next(int player) {
        int n = out.length;
        for (int i = 1; i <= n; i++) {
            int p = ((player + dir * i) % n + n) % n;
            if (!out[p]) return p;
        }
        return player;
    }
}
