package com.arcade.room;

import java.util.List;
import java.util.stream.IntStream;

/** 방에서 고르는 게임. seats는 자리 이름이고 그 수가 최대 인원, minPlayers명 이상 앉으면 시작할 수 있다 */
public enum GameType {
    OMOK("오목", 2, "흑", "백"),
    TICTACTOE("틱택토", 2, "O", "X"),
    OTHELLO("리버시", 2, "흑", "백"),
    DOTS("도트 앤 박스", 2, "파랑", "빨강"),
    BASEBALL("숫자야구", 1, 4),
    UPDOWN("업다운", 1, 4),
    DRAW("그림 맞히기", 2, 6),
    BINGO("빙고", 2, 6),
    TYPING("타자 대결", 1, 6),
    MATH("암산 대결", 1, 6),
    ONECARD("원카드", 2, 6),
    SUM10("합 10", 1, 6),
    REACTION("반응속도", 1, 6),
    ARROWS("화살표", 1, 6),
    TERRITORY("땅따먹기", 2, 6),
    SHELL("도토리 찾기", 1, 6),
    ALKKAGI("알까기", 2, "흑", "백", "초록", "보라"),
    TOWER("탑 쌓기", 1, 6),
    PLANETS("공 합치기", 1, 6),
    SNAKES("뱀 사다리", 2, 6),
    YACHT("야추", 1, 4),
    SNOWBALL("눈싸움", 2, "파랑", "빨강"),
    QUIZ("퀴즈", 1, 6),
    COLORMIX("색 맞추기", 1, 6),
    PAIRS("짝 맞추기", 2, 4),
    TENSEC("10초 맞추기", 1, 6),
    SEQUENCE("순서 외우기", 2, 6),
    LIAR("라이어 게임", Liar.MIN_PLAYERS, 6),
    BLACKJACK("블랙잭", 1, 6),
    /** 여러 게임을 이어서 한다. 판은 Room이 Medley에서 뽑아 만든다 */
    RANDOM("랜덤 게임", 2, 6);

    final String label;
    final int minPlayers;
    final List<String> seats;

    GameType(String label, int minPlayers, String... seats) {
        this.label = label;
        this.minPlayers = minPlayers;
        this.seats = List.of(seats);
    }

    /** 자리 이름이 "1번"부터인 게임 */
    GameType(String label, int minPlayers, int maxPlayers) {
        this(label, minPlayers, IntStream.rangeClosed(1, maxPlayers).mapToObj(n -> n + "번").toArray(String[]::new));
    }

    Game create(Rules rules, int players) {
        return switch (this) {
            case OMOK -> new Omok(rules);
            case TICTACTOE -> new TicTacToe(rules.vanishing());
            case OTHELLO -> new Othello();
            case DOTS -> new DotsAndBoxes();
            case BASEBALL -> new Baseball(rules.digits(), players);
            case UPDOWN -> new UpDown(players);
            case DRAW -> new Drawing(players, rules.rounds());
            case BINGO -> new Bingo(players, rules.bingoLines(), rules.bingoRange());
            // 타자·암산 대결은 rounds를 목표 점수로 쓴다
            case TYPING -> Typing.sentences(players, rules.rounds());
            case MATH -> Typing.arithmetic(players, rules.rounds());
            case ONECARD -> OneCard.deal(players);
            case SUM10 -> new SumTen(players, rules.sumTarget());
            // 반응속도도 rounds를 목표 점수로 쓴다
            case REACTION -> new Reaction(players, rules.rounds());
            case ARROWS -> new Arrows(players, rules.sideways());
            case TERRITORY -> new Territory(players);
            case SHELL -> new Shell(players, rules.rounds(), rules.crowd(), rules.acorns());
            case ALKKAGI -> new Alkkagi(players, rules.alkkagiMode(), rules.turnSeconds(), rules.alkkagiBlocks());
            case TOWER -> new Tower(players);
            case PLANETS -> new Planets(players);
            case SNAKES -> new Snakes(players);
            case YACHT -> new Yacht(players);
            case SNOWBALL -> new Snowball();
            case QUIZ -> new Quiz(players, rules.rounds(), rules.quizKinds());
            case COLORMIX -> new ColorMix(players, rules.rounds());
            case PAIRS -> new Pairs(players, rules.pairs());
            case TENSEC -> new TenSeconds(players, rules.rounds());
            case SEQUENCE -> new Sequence(players);
            case LIAR -> new Liar(players, rules.rounds(), rules.foolLiar());
            case BLACKJACK -> new Blackjack(players, rules.rounds());
            case RANDOM -> throw new IllegalStateException("랜덤 게임은 Medley가 고른 게임으로 만든다");
        };
    }
}
