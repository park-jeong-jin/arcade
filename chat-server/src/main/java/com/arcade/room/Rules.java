package com.arcade.room;

/**
 * 방장이 고르는 규칙. 모든 게임이 같이 쓴다. turnSeconds는 한 수 제한시간(0이면 없음), digits는 숫자야구 자릿수,
 * vanishing은 무한 틱택토(각자 3개까지, 4번째를 두면 가장 오래된 것이 사라짐),
 * rounds는 라운드 수(타자·암산·반응속도는 목표 점수), drawSeconds는 한 라운드 시간(합 10·화살표처럼 시간 하나로 겨루는 게임은 게임 전체 시간),
 * bingoLines와 bingoRange는 빙고 목표 줄 수와 숫자 범위(1~bingoRange), crowd와 acorns는 도토리 찾기의 다람쥐 수와 도토리 수,
 * alkkagiMode는 알까기 모드(Alkkagi.TURN 번갈아, REALTIME 실시간, TOGETHER 동시), alkkagiBlocks는 장애물 설정(Alkkagi.BLOCK_PAIRS의 번호),
 * sideways는 화살표에서 좌우만 나오는지, quizKinds는 퀴즈에서 낼 문제 종류(Quiz.SKILL, TITLE, ITEM, IDIOM, SLANG, TRIVIA, LINE을 더한 값),
 * longGames는 랜덤 게임에서 오래 걸리는 게임도 나오는지(Medley.SHORT). 랜덤 게임은 rounds를 판 수로 쓴다.
 * hideMix는 색 맞추기에서 섞는 동안 내 색을 가리고 채점할 때 보여주는지(화면에서만 가린다). sumTarget은 합 10에서 만들 합(10~12), pairs는 짝 맞추기의 짝 수(Pairs.SIZES). foolLiar는 라이어 게임의 바보 모드(라이어도 다른 제시어를 받아 자기가 라이어인 줄 모른다).
 * 오목 금수(noThreeThree, noFourFour, noOverline)는 흑백 모두에게 적용하고, 5목을 완성하는 수는 언제나 둘 수 있다
 */
record Rules(boolean noThreeThree, boolean noFourFour, boolean noOverline, int turnSeconds, int digits,
             boolean vanishing, int rounds, int drawSeconds, int bingoLines, int bingoRange, int crowd,
             int alkkagiMode, int alkkagiBlocks, boolean sideways, int quizKinds, boolean longGames, boolean hideMix, int sumTarget, int acorns, int pairs, boolean foolLiar) {

    static final Rules DEFAULT = new Rules(false, false, false, 30, 3, false, 5, 90, 3, 50, 12, 0, 1, false, Quiz.ALL, false, false, 10, 1, 15, false);

    /** 클라이언트가 보낸 값이 범위를 벗어나면 거절한다 */
    void validate() {
        require(turnSeconds, 0, 600, "제한시간은 0~600초로 정하세요.");
        require(rounds, 1, 30, "라운드는 1~30으로 정하세요.");
        require(drawSeconds, 20, 600, "라운드 시간은 20~600초로 정하세요.");
        require(bingoLines, 1, Bingo.MAX_TARGET, "빙고 목표는 1~" + Bingo.MAX_TARGET + "줄로 정하세요.");
        if (!Bingo.RANGES.contains(bingoRange)) {
            throw new IllegalArgumentException("빙고 숫자 범위는 " + Bingo.RANGES + " 중에서 고르세요.");
        }
        if (!Pairs.SIZES.contains(pairs)) {
            throw new IllegalArgumentException("짝은 " + Pairs.SIZES + " 중에서 고르세요.");
        }
        require(alkkagiMode, Alkkagi.TURN, Alkkagi.TOGETHER, "없는 알까기 모드입니다.");
        require(alkkagiBlocks, 0, Alkkagi.BLOCK_PAIRS.length - 1, "없는 장애물 설정입니다.");
        require(quizKinds, 1, Quiz.ALL, "문제 종류를 하나 이상 고르세요.");
        require(sumTarget, SumTen.MIN_TARGET, SumTen.MAX_TARGET, "만들 합은 " + SumTen.MIN_TARGET + "~" + SumTen.MAX_TARGET + "로 정하세요.");
        require(crowd, Shell.MIN_COUNT, Shell.MAX_COUNT, "다람쥐는 " + Shell.MIN_COUNT + "~" + Shell.MAX_COUNT + "마리로 정하세요.");
        require(acorns, 1, Shell.MAX_ACORNS, "도토리는 1~" + Shell.MAX_ACORNS + "개로 정하세요.");
        require(digits, Baseball.MIN_DIGITS, Baseball.MAX_DIGITS, "자릿수는 " + Baseball.MIN_DIGITS + "~" + Baseball.MAX_DIGITS + "로 정하세요.");
    }

    private static void require(int value, int min, int max, String message) {
        if (value < min || value > max) {
            throw new IllegalArgumentException(message);
        }
    }
}
