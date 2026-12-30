package com.arcade.room;

/** 테스트 라이브러리 없이 main으로 실행하는 확인용 코드. 문제가 있으면 예외로 끝난다 */
public class RoomCheck {
    public static void main(String[] args) {
        // 가로, 세로, 대각선 두 방향. 마지막에 가운데를 채워도 이긴다
        for (int step : new int[] {1, 15, 16, 14}) {
            check(win(step, 7 * 15 + 7).winner() == 0, "5목 승리, 간격 " + step);
            int center = 7 * 15 + 7;
            check(win(step, center).winLine().equals(java.util.List.of(
                    center - 2 * step, center - step, center, center + step, center + 2 * step)), "이긴 돌 5개");
        }
        // 줄 끝에서 다음 줄로 넘어가는 다섯 칸은 5목이 아니다
        check(win(1, 2 * 15).winner() == null, "줄바꿈은 이어진 게 아님");

        checkForbidden();
        checkTicTacToe();
        checkOthello();
        checkVanishing();
        checkDots();
        checkBaseball();
        checkGuessGroup();
        checkChangeGame();
        checkDrawing();
        checkBingo();
        checkTyping();
        checkMath();
        checkOneCard();
        checkSumTen();
        checkReaction();
        checkSolo();
        checkRename();
        checkArrows();
        checkTerritory();
        checkShell();
        checkQuiz();
        checkColorMix();
        checkPairs();
        checkTenSeconds();
        checkSequence();
        checkLiar();
        checkBlackjack();
        checkStreak();
        checkMedley();
        checkAlkkagi();
        checkTower();
        checkPlanets();
        checkSnakes();
        checkSnowball();
        checkYacht();
        checkAutoPlay();
        checkReady();
        checkPassHost();
        checkAlkkagiRealtime();
        checkAlkkagiBlocks();
        checkAlkkagiTogether();

        Omok omok = new Omok(Rules.DEFAULT);
        rejects(() -> omok.place(1, 0), "흑이 먼저");
        omok.place(0, 0);
        rejects(() -> omok.place(0, 1), "연속으로 둘 수 없음");
        rejects(() -> omok.place(1, 0), "이미 돌이 있음");
        rejects(() -> omok.place(1, -1), "판 밖");
        rejects(() -> omok.place(1, 225), "판 밖");

        Room room = new Room(1, "방", GameType.OMOK);
        room.enter("a", "철수", false);
        rejects(() -> room.place("a", 0), "혼자서는 시작 안 됨");
        rejects(() -> room.start("a"), "혼자서는 시작 버튼도 안 됨");
        room.enter("c", "관전자", true);
        room.enter("b", "영희", false);
        check(!room.playing(), "두 명이 차도 시작 버튼을 눌러야 함");
        rejects(() -> room.start("b"), "방장이 아니면 시작 못 함");
        rejects(() -> room.changeRules("b", Rules.DEFAULT), "방장이 아니면 규칙 못 바꿈");
        rejects(() -> room.moveTo("a", 1), "사람이 있는 자리로는 못 옮김");
        rejects(() -> room.moveTo("a", 2), "없는 자리");
        go(room, "a");
        check(room.playing() && room.view("a").me() == 0, "시작, 방장이 흑");
        room.enter("d", "관전자2", true);
        check(room.view("d").me() == -1 && room.view("d").spectators().size() == 2, "게임 중 관전");
        rejects(() -> room.enter("e", "늦은이", false), "세 번째 플레이어 거절");
        check(!room.sessions().contains("e"), "거절되면 방에 남지 않음");
        rejects(() -> room.moveTo("c", 0), "게임 중 자리 뺏기 안 됨");
        rejects(() -> room.moveTo("a", -1), "게임 중 관전으로 못 감");
        rejects(() -> room.place("c", 0), "관전자는 둘 수 없음");
        rejects(() -> room.start("a"), "게임 중 시작 안 됨");
        rejects(() -> room.changeRules("a", Rules.DEFAULT), "게임 중 규칙 변경 안 됨");
        room.leave("c");
        check(room.playing(), "관전자가 나가도 계속 진행");

        room.leave("a");
        check("영희".equals(room.winner()) && !room.playing(), "나가면 상대 승리");
        check(room.view("b").resigned(), "기권으로 끝난 판 표시");
        check("b".equals(room.host()), "방장이 나가면 남은 플레이어가 방장");
        rejects(() -> room.start("b"), "상대가 없으면 시작 안 됨");
        room.moveTo("b", -1);
        check("영희".equals(room.winner()) && room.view("b").isHost(), "관전으로 가도 결과와 방장은 유지");
        room.moveTo("b", 1);
        room.moveTo("b", 0);
        check(room.view("b").me() == 0 && room.winner() == null, "빈자리끼리 이동, 새로 앉으면 지난 판은 치움");
        room.moveTo("d", 1);
        go(room, "b");
        for (int i = 0; i < 4; i++) {
            room.place("b", i);
            room.place("d", 15 + i);
        }
        room.place("b", 4);
        check("영희".equals(room.winner()), "방에서도 승리 판정");
        go(room, "b");
        check(room.view("b").me() == 1 && room.view("b").moves().isEmpty(), "다시 하면 흑백 교대");
        room.leave("b");
        room.moveTo("d", -1);
        room.enter("f", "새사람", true);
        room.leave("d");
        check("f".equals(room.host()), "플레이어가 없으면 관전자가 방장");
        room.leave("f");
        check(room.isEmpty() && room.host() == null, "모두 나가면 빈 방");
        checkReconnect();
        checkKeysAndAbort();
        checkWaiting();
        checkFinish();
        lastOneWins();
        chatLog();
        System.out.println("OK");
    }

    private static void checkReconnect() {
        Room room = new Room(1, "방", GameType.OMOK);
        room.enter("a", "철수", false);
        room.enter("b", "영희", false);
        room.disconnect("b");
        rejects(() -> room.start("a"), "상대가 끊겨 있으면 시작 안 됨");
        room.resume("b", "b2", "영희");
        rejects(() -> room.changeRules("a", new Rules(false, false, false, -1, 3, false, 5, 90, 3, 50, 12, 0, 1, false, Quiz.ALL, false, false, 10, 1, 15, false)), "잘못된 제한시간");
        go(room, "a");
        check(room.deadline() > 0 && room.view("a").turnMs() <= 30_000, "기본 제한시간 30초");
        room.place("a", 0);

        room.disconnect("a");
        check(room.playing() && "a".equals(room.host()), "끊겨도 게임과 방장은 유지");
        check(room.sessions().equals(java.util.List.of("b2")), "끊긴 사람에게는 보내지 않음");
        check(room.view("b2").offline().equals(java.util.List.of("철수")), "끊긴 사람 표시");
        room.resume("a", "a2", "철수2");
        Room.View view = room.view("a2");
        check(view.me() == 0 && view.isHost() && view.moves().size() == 1 && view.offline().isEmpty()
                && "철수2".equals(view.players().get(0)), "자리와 방장, 판을 되찾음");

        room.timeOut();
        check(room.playing() && room.view("a2").moves().size() == 2 && room.view("a2").turn() == 0 && room.deadline() > 0, "백 차례에 시간 초과면 대신 두고 흑 차례");
        room.resign("b2");
        room.changeRules("a2", new Rules(false, false, false, 0, 3, false, 5, 90, 3, 50, 12, 0, 1, false, Quiz.ALL, false, false, 10, 1, 15, false));
        go(room, "a2");
        check(room.view("a2").turnMs() == null, "제한시간 없음");

        // 방장이 나갈 때 끊긴 플레이어보다 연결된 관전자가 먼저 이어받는다
        room.enter("c", "관전자", true);
        room.disconnect("b2");
        room.leave("a2");
        check("c".equals(room.host()), "끊긴 사람은 방장을 이어받지 않음");
        room.leave("c");
        check("b2".equals(room.host()), "모두 끊겼으면 끊긴 사람이 방장");
    }

    /** 끊긴 사람의 자리를 언제까지 비워두는지 */
    private static void checkKeysAndAbort() {
        Room room = new Room(1, "방", GameType.ONECARD);
        room.enter("a", "철수", false);
        room.enter("b", "영희", false);
        String key = room.view("b").session();
        check(!key.equals("b") && !key.equals(room.view("a").session()) && "b".equals(room.sessionOf(key)) && room.sessionOf("b") == null && room.sessionOf(null) == null, "세션 id로는 자리를 못 찾음");
        room.setReady("b", true);
        room.disconnect("b");
        room.resume("b", "b2", "영희");
        check(room.sessionOf(key) == null && "b2".equals(room.sessionOf(room.view("b2").session())), "되찾으면 비밀 값이 바뀜");
        check(room.view("a").standby().get(1), "다시 연결해도 준비 유지");
        room.start("a");
        long before = room.deadline();
        try {
            Thread.sleep(5);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        room.place(room.view("a").turn() == 0 ? "b2" : "a", OneCard.CALL);
        check(room.deadline() == before, "차례가 아닌 사람이 외쳐도 제한시간은 그대로");
        room.abort();
        check(!room.playing() && room.deadline() == 0 && room.nobodyLeft() && room.winner() == null, "오류가 난 판은 치움");
        go(room, "a");
        check(room.playing(), "다시 시작할 수 있음");
        room.leave("b2");
        check(room.sessionOf(room.view("a").session()).equals("a") && !room.nobodyLeft(), "한 명 이겼으면 그냥 끝난 게 아님");

        Room solo = new Room(2, "방", GameType.TOWER);
        solo.enter("a", "철수", false);
        solo.start("a");
        solo.resign("a");
        check(!solo.playing() && solo.winner() == null && solo.nobodyLeft(), "혼자 하다 기권하면 공동 1등이 아님");
    }

    private static void checkWaiting() {
        Room omok = new Room(1, "방", GameType.OMOK);
        omok.enter("a", "철수", false);
        omok.enter("b", "영희", false);
        omok.enter("c", "관전자", true);
        check(!omok.waitsFor("b", false), "대기실에서는 기다리지 않음");
        go(omok, "a");
        omok.disconnect("b");
        omok.disconnect("c");
        check(omok.waitsFor("b", false) && !omok.waitsFor("b", true), "차례가 있는 게임은 기본 시간만 기다림");
        check(!omok.waitsFor("c", false), "관전자는 기다리지 않음");

        Room tower = new Room(2, "방", GameType.TOWER);
        tower.enter("a", "철수", false);
        tower.enter("b", "영희", false);
        go(tower, "a");
        tower.disconnect("b");
        check(tower.waitsFor("b", true), "각자 하는 게임은 끝날 때까지 기다림");
        tower.disconnect("a");
        check(tower.waitsFor("b", false) && !tower.waitsFor("b", true), "모두 끊기면 기본 시간만 기다림");
        tower.timeOut();
        check(!tower.playing() && !tower.waitsFor("b", false), "게임이 끝나면 더 기다리지 않음");
    }

    private static void checkForbidden() {
        Rules none = Rules.DEFAULT;
        Rules no33 = new Rules(true, false, false, 0, 3, false, 5, 90, 3, 50, 12, 0, 1, false, Quiz.ALL, false, false, 10, 1, 15, false);
        Rules no44 = new Rules(false, true, false, 0, 3, false, 5, 90, 3, 50, 12, 0, 1, false, Quiz.ALL, false, false, 10, 1, 15, false);
        Rules no6 = new Rules(false, false, true, 0, 3, false, 5, 90, 3, 50, 12, 0, 1, false, Quiz.ALL, false, false, 10, 1, 15, false);
        Rules all = new Rules(true, true, true, 0, 3, false, 5, 90, 3, 50, 12, 0, 1, false, Quiz.ALL, false, false, 10, 1, 15, false);

        // . 빈칸, X 흑, O 백, * 검사할 자리
        String three = "....... ...X... ...X... .XX*... ....... ....... .......";
        forbidden(no33, three, "3-3", "3-3");
        forbidden(none, three, null, "3-3 허용");
        forbidden(no44, three, null, "4-4만 켜면 3-3은 허용");
        forbidden(no33, "....... ...X... ...X... OXX*... ....... ....... .......", null, "한쪽이 막힌 3은 3이 아님");
        forbidden(no33, "....... ...X... ....... .XX*... ...X... ....... .......", "3-3", "띈 3도 3");
        forbidden(no33, "...X... ...X... ...X... .XX*... ....... ....... .......", null, "4-3은 허용");
        forbidden(no44, "...X... ...X... ...X... XXX*... ....... ....... .......", "4-4", "4-4");
        forbidden(no33, "...X... ...X... ...X... XXX*... ....... ....... .......", null, "3-3만 켜면 4-4는 허용");
        forbidden(no44, "X.X*X.X", "4-4", "한 줄에 4가 둘");
        forbidden(no44, ".XX*X..", null, "열린 4는 하나");
        forbidden(no44, "X.XX*X.", null, "장목 허용일 때 열린 4 옆의 돌");
        forbidden(no6, "XXX*XX.", "6목 이상", "장목");
        forbidden(none, "XXX*XX.", null, "장목 허용");
        forbidden(all, "...X... ...X... ...X... XXX*X.. ....... ....... .......", null, "5목이 되면 금수가 아님");
        // 세로 3을 열린 4로 만들 자리(위아래)가 모두 장목이면 진짜 3이 아니다
        forbidden(new Rules(true, false, true, 0, 3, false, 5, 90, 3, 50, 12, 0, 1, false, Quiz.ALL, false, false, 10, 1, 15, false),
                "......... XXX.XXX.. ...X..... .XX*..... ...X..... XXX.XXX.. .........", null, "거짓 3-3");
        forbidden(no33,
                "......... XXX.XXX.. ...X..... .XX*..... ...X..... XXX.XXX.. .........", "3-3", "장목이 허용이면 진짜 3-3");

        forbidden(no33, three.replace('X', 'O'), "3-3", "백에게도 똑같이 적용");
    }

    /** 줄마다 띄어 쓴 모양을 판 가운데 놓고 * 자리가 금수인지 본다. 흑백 중 * 주위에 쓰인 쪽(많은 쪽)이 둘 차례 */
    private static void forbidden(Rules rules, String shape, String expected, String what) {
        int[] board = new int[15 * 15];
        int target = -1;
        long blacks = shape.chars().filter(c -> c == 'X').count();
        long whites = shape.chars().filter(c -> c == 'O').count();
        String[] rows = shape.split(" ");
        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < rows[y].length(); x++) {
                int cell = (y + 3) * 15 + x + 3;
                switch (rows[y].charAt(x)) {
                    case 'X' -> board[cell] = 1;
                    case 'O' -> board[cell] = 2;
                    case '*' -> target = cell;
                    default -> { }
                }
            }
        }
        check(java.util.Objects.equals(new Omok(rules, board).brokenRule(target, blacks > whites ? 1 : 2), expected), what);
    }

    /** 흑이 center 기준 -2..2칸(step 간격)에 두되 center를 마지막에 둔다 */
    private static Omok win(int step, int center) {
        Omok omok = new Omok(Rules.DEFAULT);
        int white = 210; // 맨 아랫줄에 띄엄띄엄
        for (int i : new int[] {-2, -1, 1, 2}) {
            omok.place(0, center + i * step);
            omok.place(1, white);
            white += 2;
        }
        check(omok.playing(), "4개로는 안 끝남");
        omok.place(0, center);
        return omok;
    }

    private static void checkTicTacToe() {
        TicTacToe t = new TicTacToe(false);
        for (int cell : new int[] {0, 3, 1, 4}) t.place(t.turn(), cell);
        t.place(0, 2);
        check(t.winner() == 0 && t.winLine().equals(java.util.List.of(0, 1, 2)) && !t.playing(), "틱택토 가로 승리");
        TicTacToe draw = new TicTacToe(false);
        for (int cell : new int[] {0, 1, 2, 4, 3, 5, 7, 6, 8}) draw.place(draw.turn(), cell);
        check(draw.winner() == null && !draw.playing(), "틱택토 무승부");
    }

    private static void checkVanishing() {
        TicTacToe t = new TicTacToe(true);
        // O: 0, 1, 5 / X: 3, 4, 8 — 아무도 못 이은 채 각자 3개
        for (int cell : new int[] {0, 3, 1, 4, 5, 8}) t.place(t.turn(), cell);
        check(t.playing() && t.board()[0] == 1, "3개까지는 그대로");
        t.place(0, 2); // O 4번째: 0이 사라지고 1, 2, 5만 남음 — 0이 있었다면 0-1-2 줄이 됐을 것
        check(t.board()[0] == 0 && t.board()[2] == 1 && t.winner() == null, "4번째를 두면 가장 오래된 것이 사라짐, 사라진 것으로는 못 이김");
        t.place(1, 0); // X가 빈 0에 둠: 3이 사라짐
        check(t.board()[3] == 0 && t.board()[0] == 2, "상대도 마찬가지");
        TicTacToe full = new TicTacToe(true);
        for (int cell : new int[] {0, 1, 2, 4, 3, 5, 7, 6}) full.place(full.turn(), cell);
        check(full.playing(), "무한 모드는 판이 안 참");
    }

    private static void checkOthello() {
        Othello o = new Othello();
        check(o.legal().equals(java.util.List.of(19, 26, 37, 44)), "흑의 첫 수 4곳");
        rejects(() -> o.place(0, 0), "뒤집을 돌이 없는 자리");
        o.place(0, 19);
        check(o.board()[27] == 1 && o.turn() == 1, "끼운 돌 뒤집기, 백 차례");

        // 흑 ● 백 ○ 빈칸 .  첫 줄 "●○.." : 흑이 2에 두면 백이 둘 곳이 없고 흑도 없어서 끝난다
        int[] board = new int[64];
        board[0] = 1;
        board[1] = 2;
        Othello end = new Othello(board);
        end.place(0, 2);
        check(!end.playing() && end.winner() == 0, "둘 다 둘 곳이 없으면 돌이 많은 흑 승");

        // "●○.○" : 흑이 2에 두면 1이 뒤집히고, 백(3)은 둘 곳이 없어 흑이 이어서 둔다(4 자리에 3을 끼울 수 있음)
        int[] pass = new int[64];
        pass[0] = 1;
        pass[1] = 2;
        pass[3] = 2;
        Othello p = new Othello(pass);
        p.place(0, 2);
        check(p.playing() && p.turn() == 0 && p.legal().equals(java.util.List.of(4)), "백 패스, 흑 연속");
    }

    private static void checkDots() {
        DotsAndBoxes d = new DotsAndBoxes();
        rejects(() -> d.place(0, 0), "점에는 못 그음");
        rejects(() -> d.place(0, 10), "상자에는 못 그음");
        d.place(0, 1);
        d.place(1, 9);
        d.place(0, 11);
        check(d.turn() == 1, "상자를 못 채우면 차례가 넘어감");
        d.place(1, 19);
        check(d.board()[10] == 2 && d.turn() == 1, "네 변을 채운 사람이 상자를 갖고 한 번 더");
        for (int cell = 0; cell < 81; cell++) {
            if ((cell % 9 + cell / 9) % 2 == 1 && d.board()[cell] == 0) d.place(d.turn(), cell);
        }
        int[] boxes = new int[3];
        for (int y = 1; y < 9; y += 2) for (int x = 1; x < 9; x += 2) boxes[d.board()[y * 9 + x]]++;
        check(!d.playing() && boxes[0] == 0 && boxes[1] + boxes[2] == 16, "선을 다 그으면 끝, 상자 16개 모두 주인 있음");
        check(java.util.Objects.equals(d.winner(), boxes[1] > boxes[2] ? Integer.valueOf(0) : boxes[2] > boxes[1] ? Integer.valueOf(1) : null), "상자가 많은 쪽 승");
    }

    private static void checkBaseball() {
        Baseball b = new Baseball("427", 2);
        rejects(() -> b.place(0, 1234), "네 자리");
        rejects(() -> b.place(0, 112), "같은 숫자");
        rejects(() -> b.place(0, 1), "001은 같은 숫자");
        rejects(() -> b.place(1, 123), "선공 먼저");
        check(b.answer() == null, "게임 중엔 정답 숨김");
        b.place(0, 472);
        b.place(1, 135);
        b.place(0, 247);
        check(b.results().equals(java.util.List.of("1S 2B", "OUT", "1S 2B")) && b.turn() == 1, "스트라이크/볼 판정");
        b.place(1, 427);
        check(b.winner() == 1 && !b.playing() && b.results().get(3).equals("3S") && b.answer().equals("427"), "3S 승리, 정답 공개");
        check(new Baseball(4, 2).answer() == null, "새 게임 정답 숨김");
        Baseball zero = new Baseball("012", 1);
        zero.place(0, 120); // 자리는 모두 다르고 숫자는 모두 있다
        zero.place(0, 12); // 012로 받는다
        check(zero.results().equals(java.util.List.of("0S 3B", "3S")) && zero.winner() == 0, "0으로 시작하는 정답");
        Baseball four = new Baseball("1234", 1);
        rejects(() -> four.place(0, 12345), "4자리 게임에 5자리");
        four.place(0, 1234);
        check(four.winner() == 0 && four.results().get(0).equals("4S"), "4자리 4S 승리");
        Room room = new Room(1, "방", GameType.BASEBALL);
        room.enter("a", "가", false);
        rejects(() -> room.changeRules("a", new Rules(false, false, false, 30, 6, false, 5, 90, 3, 50, 12, 0, 1, false, Quiz.ALL, false, false, 10, 1, 15, false)), "자릿수 범위");
        room.changeRules("a", new Rules(false, false, false, 30, 5, false, 5, 90, 3, 50, 12, 0, 1, false, Quiz.ALL, false, false, 10, 1, 15, false));
    }

    /** 여럿이 하는 추측 게임: 돌아가며 두고, 빠진 사람은 건너뛰고, 혼자 남으면 이긴다 */
    private static void checkGuessGroup() {
        UpDown u = new UpDown(42, 3);
        rejects(() -> u.place(0, 0), "범위 밖");
        rejects(() -> u.place(0, 101), "범위 밖");
        u.place(0, 50);
        u.place(1, 20);
        rejects(() -> u.place(1, 30), "연속으로 못 둠");
        u.place(2, 40);
        check(u.results().equals(java.util.List.of("DOWN", "UP", "UP")) && u.movers().equals(java.util.List.of(0, 1, 2))
                && u.turn() == 0, "업다운 판정, 세 명 돌아가며");
        u.resign(1);
        u.place(0, 45);
        check(u.turn() == 2 && u.playing(), "빠진 사람은 건너뜀");
        u.resign(2);
        check(u.winner() == 0 && "42".equals(u.answer()), "혼자 남으면 이김, 정답 공개");

        UpDown solo = new UpDown(7, 1);
        solo.place(0, 3);
        check(solo.turn() == 0 && solo.playing(), "혼자 하면 계속 내 차례");
        solo.resign(0);
        check(!solo.playing() && solo.winner() == null && "7".equals(solo.answer()), "혼자 하다 그만두면 승자 없이 끝");

        UpDown idle = new UpDown(7, 2);
        while (idle.playing()) idle.timeOut();
        check(idle.winner() != null && idle.moves().stream().distinct().count() == idle.moves().size(), "시간 초과면 안 나온 숫자를 대신 부름");
        Baseball ball = new Baseball("0123", 2);
        ball.timeOut();
        check(ball.moves().size() == 1, "숫자야구도 형식에 맞게 대신 부름");

        Room room = new Room(1, "방", GameType.UPDOWN);
        room.enter("a", "가", false);
        room.enter("b", "나", false);
        room.enter("c", "다", false);
        room.enter("d", "라", false);
        rejects(() -> room.enter("e", "마", false), "다섯 번째는 자리 없음");
        room.moveTo("b", -1);
        go(room, "a");
        check(room.view("c").me() == 1 && room.view("d").me() == 2 && room.view("a").players().get(3) == null,
                "시작하면 앞자리부터 채움");
        rejects(() -> room.moveTo("b", 3), "게임 중 빈자리에 못 앉음");
        room.leave("c");
        check(room.playing() && room.deadline() > 0, "여럿이면 한 명 나가도 계속");
        check("다".equals(room.view("a").quit().get(1)) && room.view("a").players().get(1) == null, "나간 사람 이름이 남음");
        room.resign("d");
        check(!room.playing() && "가".equals(room.winner()) && room.deadline() == 0, "한 명 남으면 끝");
        go(room, "a");
        check(room.view("d").me() == 0 && room.view("a").me() == 1, "같은 사람끼리 다시 하면 순서가 돌아감");
        check(room.view("a").quit().stream().allMatch(java.util.Objects::isNull), "새 판이면 나간 표시를 지움");

        Room three = new Room(3, "셋", GameType.UPDOWN);
        three.enter("a", "가", false);
        three.enter("b", "나", false);
        three.enter("c", "다", false);
        go(three, "a");
        long before = three.deadline();
        three.timeOut();
        check(!three.playing() || three.view("a").turn() == 1 && three.deadline() >= before, "셋 중 시간 초과면 다음 사람 차례, 시간 다시");

        Room alone = new Room(2, "혼자", GameType.BASEBALL);
        alone.enter("a", "가", false);
        go(alone, "a");
        check(alone.playing(), "숫자야구는 혼자서도 시작");
    }

    private static void checkChangeGame() {
        Room room = new Room(1, "방", GameType.BASEBALL);
        room.enter("a", "가", false);
        room.enter("b", "나", false);
        room.enter("c", "다", false);
        rejects(() -> room.changeGame("b", GameType.OMOK), "방장만 바꿈");
        go(room, "a");
        rejects(() -> room.changeGame("a", GameType.OMOK), "게임 중엔 못 바꿈");
        room.leave("b");
        room.leave("c");
        room.changeGame("a", GameType.TICTACTOE);
        check(room.view("a").game() == GameType.TICTACTOE && room.view("a").moves().isEmpty()
                && room.view("a").players().size() == 2, "게임 바꾸면 판 치우고 자리 수 바뀜");
        room.changeGame("a", GameType.UPDOWN);
        room.enter("b", "나", false);
        room.enter("c", "다", false);
        room.changeGame("a", GameType.OMOK);
        Room.View v = room.view("c");
        check(v.me() == -1 && v.spectators().equals(java.util.List.of("다")) && room.view("b").me() == 1,
                "자리가 줄면 넘치는 사람은 관전으로");
    }

    private static void checkDrawing() {
        Drawing d = new Drawing(3, 4, java.util.List.of("사과", "해", "고양이", "별"), 0);
        check(d.turn() == 0 && "사과".equals(d.prompt(0)) && "2글자".equals(d.prompt(1)), "그리는 사람만 제시어를 봄");
        rejects(() -> d.draw(1, new Drawing.Stroke(0, 0, new int[] {0, 0}, false)), "그리는 사람만 그림");
        rejects(() -> d.draw(0, new Drawing.Stroke(12, 0, new int[] {0, 0}, false)), "없는 색");
        rejects(() -> d.draw(0, new Drawing.Stroke(0, 0, new int[] {1, 2, 3}, false)), "좌표는 짝수 개");
        Drawing.Stroke s = d.draw(0, new Drawing.Stroke(3, 2, new int[] {-5, 10, 2000, 900}, false));
        check(java.util.Arrays.equals(s.points(), new int[] {0, 10, 1000, 750}) && d.strokes().size() == 1, "좌표는 판 안으로");
        check(!d.isAnswer(0, "사과") && d.isAnswer(1, "사 과?") && !d.isAnswer(1, "사과나무"), "그리는 사람은 못 맞힘, 띄어쓰기·부호 무시, 정확히 같아야");
        check(d.mentions("사과 그리는 중") && !d.mentions("사"), "제시어가 들어간 채팅 감지");
        d.guessed(2);
        check(d.scores().equals(java.util.List.of(1, 0, 1)) && d.turn() == 2 && d.strokes().isEmpty()
                && "사과".equals(d.answer()) && "해".equals(d.prompt(2)), "맞히면 둘 다 1점, 맞힌 사람이 다음에 그림, 그림 지움");
        check(d.mentions("해") && !d.mentions("해봐") && !d.mentions("이게 뭐게"), "한 글자 제시어는 낱말로 쓸 때만 막음");
        d.timeOut();
        check(d.turn() == 0 && d.playing() && d.moves().equals(java.util.List.of(2, -1)), "시간 끝나면 다음 자리가 그림");
        d.resign(0);
        check(d.turn() == 1 && d.playing(), "그리던 사람이 나가면 다음 사람");
        d.guessed(2);
        check(!d.playing() && d.winner() == 2 && d.scores().equals(java.util.List.of(1, 1, 2)), "라운드를 다 하면 점수가 가장 높은 사람 승리");

        java.util.Set<Integer> firsts = new java.util.HashSet<>();
        for (int i = 0; i < 200; i++) firsts.add(new Drawing(3, 1).turn());
        check(firsts.equals(java.util.Set.of(0, 1, 2)), "처음 그리는 사람은 무작위");

        Drawing longest = new Drawing(2, 30);
        java.util.Set<String> seen = new java.util.HashSet<>();
        while (longest.playing()) {
            check(seen.add(longest.word()), "한 판 안에서 같은 제시어가 다시 나옴: " + longest.word());
            longest.timeOut();
        }
        check(seen.size() == 30, "30판 모두 다른 제시어");

        Drawing tie = new Drawing(2, 1, java.util.List.of("별"), 0);
        tie.guessed(1);
        check(!tie.playing() && tie.winner() == null, "공동 1등이면 무승부");
        Drawing two = new Drawing(2, 5, java.util.List.of("별"), 0);
        two.resign(1);
        check(!two.playing() && two.winner() == 0, "두 명 미만이면 끝, 남은 사람 승리");
        Drawing leaver = new Drawing(3, 5, java.util.List.of("별", "달"), 0);
        leaver.guessed(1);
        leaver.resign(0);
        leaver.resign(1);
        check(!leaver.playing() && leaver.winner() == 2, "앞서다 나가도 나간 사람은 못 이김");

        Room room = new Room(1, "방", GameType.DRAW);
        room.enter("a", "가", false);
        rejects(() -> room.start("a"), "혼자서는 못 함");
        room.enter("b", "나", false);
        room.enter("c", "관전", true);
        room.changeRules("a", new Rules(false, false, false, 30, 3, false, 2, 60, 3, 50, 12, 0, 1, false, Quiz.ALL, false, false, 10, 1, 15, false));
        go(room, "a");
        check(room.deadline() - System.currentTimeMillis() > 50_000, "라운드 시간은 그림 맞히기 설정을 씀");
        rejects(() -> room.enter("x", "늦은이", false), "게임 중에는 빈자리가 있어도 플레이어로 못 들어옴");
        check(!room.sessions().contains("x") && room.summary().spectators() == 1, "거절되면 방에 남지 않음");
        String painter = room.view("a").turn() == room.view("a").me() ? "a" : "b"; // 처음 그리는 사람은 무작위
        String guesser = painter.equals("a") ? "b" : "a";
        String word = room.view(painter).prompt();
        check(room.view(guesser).prompt().endsWith("글자") && room.view("c").prompt().endsWith("글자"), "다른 사람은 글자 수만");
        check(room.leaksAnswer(painter, word) && room.leaksAnswer("c", word) && !room.leaksAnswer(guesser, word), "그리는 사람·관전자는 제시어를 못 씀");
        check(room.leaksAnswer(guesser, word + " 인가?"), "맞히는 사람도 정답이 아닌 채팅으로 제시어를 흘리지 못함");
        check(word.equals(room.correctAnswer(guesser, word)) && room.correctAnswer("c", word) == null, "관전자는 못 맞힘");
        room.guessed(guesser);
        check(room.view(guesser).prompt().equals(room.currentWord()) && room.view("a").scores().equals(java.util.List.of(1, 1)), "맞힌 사람이 그림");
        room.timeOut();
        check(!room.playing() && room.winner() == null && room.deadline() == 0, "마지막 라운드가 시간 끝나면 게임 끝");
    }

    /** 카드 번호: ♠ 0~12, ♥ 13~25, ♦ 26~38, ♣ 39~51 (A, 2, …, K 순), 52 흑백 조커, 53 컬러 조커 */
    private static void checkOneCard() {
        java.util.List<Integer> p0 = java.util.List.of(0, 4, 17, 19, 51, 52, 27); // ♠A ♠5 ♥5 ♥7 ♣K 흑백조커 ♦2
        java.util.List<Integer> p1 = java.util.List.of(1, 41, 42, 34, 35, 23, 24); // ♠2 ♣3 ♣4 ♦9 ♦10 ♥J ♥Q
        java.util.List<Integer> rest = java.util.stream.IntStream.range(0, 54).boxed()
                .filter(c -> !p0.contains(c) && !p1.contains(c) && c != 8).toList();
        OneCard o = new OneCard(java.util.List.of(p0, p1), 8, rest); // 바닥 ♠9
        rejects(() -> o.place(1, 41), "차례가 아님");
        rejects(() -> o.place(0, 17), "♠9 위에 ♥5는 안 됨");
        rejects(() -> o.place(0, 41), "없는 카드");
        o.place(0, 4);
        check(o.top() == 4 && o.turn() == 1, "♠5는 무늬가 맞음");
        o.place(1, 1);
        check(o.penalty() == 2 && o.turn() == 0, "♠2 공격 +2");
        rejects(() -> o.place(0, 17), "공격 중에는 공격 카드만");
        check(o.table(0).playable().equals(java.util.List.of(0, 27, 52)), "♠A(무늬), ♦2(숫자), 조커로 막을 수 있음");
        check(o.table(1).playable().isEmpty() && o.table(1).hand().size() == 6, "내 차례가 아니면 낼 카드 없음");
        o.place(0, 0);
        check(o.penalty() == 7 && o.turn() == 1, "♠A는 +5라서 쌓여 7");
        o.place(1, OneCard.DRAW);
        check(o.penalty() == 0 && o.hand(1).size() == 13 && o.turn() == 0 && o.table(0).event().text().equals("7장 먹었어요"),
                "못 막으면 쌓인 만큼 먹음");
        o.place(0, 52);
        check(o.penalty() == 5 && o.suit() == -1, "흑백 조커 +5");
        o.place(1, OneCard.DRAW);
        rejects(() -> o.place(0, 19), "7은 바꿀 무늬를 함께");
        o.place(0, (3 + 1) * 100 + 19);
        check(o.suit() == 3 && o.turn() == 1, "조커 다음은 아무 카드, 7로 ♣ 선택");
        rejects(() -> o.place(1, 34), "바뀐 무늬(♣)가 아니면 안 됨");
        o.place(1, 41);
        o.place(0, 51);
        check(o.turn() == 0, "K는 한 번 더");
        o.place(0, OneCard.DRAW);
        check(o.turn() == 1 && o.hand(0).size() == 3, "낼 게 없으면 한 장 뽑고 넘김");

        // 원카드 외치기, Q 방향 바꾸기 (3명)
        OneCard c = new OneCard(java.util.List.of(
                java.util.List.of(17, 18), java.util.List.of(20, 30), java.util.List.of(24, 21)), 16, java.util.List.of(40, 43, 44, 45, 46));
        c.place(0, 17);
        check(c.table(2).oneCard() == 0, "한 장 남으면 원카드를 외칠 수 있음");
        c.place(1, OneCard.CALL);
        check(c.hand(0).size() == 2 && c.table(0).oneCard() == null && c.table(0).event().seat() == 0, "남이 먼저 외치면 한 장 벌칙");
        check(c.table(0).called().isEmpty() && c.table(0).calls() == 1, "남이 외친 것은 내가 외친 게 아님");
        c.place(2, OneCard.CALL);
        check(c.hand(2).size() == 3 && c.table(0).event().seat() == 2, "외칠 때가 아닌데 외치면 외친 사람이 한 장 벌칙");
        c.place(1, 20);
        c.place(1, OneCard.CALL);
        check(c.hand(1).size() == 1 && c.table(0).oneCard() == null, "본인이 먼저 외치면 안전");
        check(c.table(0).called().equals(java.util.List.of(1)) && c.table(0).calls() == 3, "외쳤다고 모두에게 보임");
        c.place(2, 24);
        check(c.table(0).called().equals(java.util.List.of(1)), "다음 카드가 나와도 한 장인 동안은 남음");
        check(c.turn() == 1 && !c.table(0).clockwise(), "Q는 방향을 바꿔 앞사람에게");
        c.place(1, OneCard.DRAW);
        check(c.turn() == 0, "거꾸로 돈다");
        check(c.table(0).called().isEmpty(), "카드를 뽑아 두 장이 되면 사라짐");
        c.place(0, 18);
        c.place(2, OneCard.DRAW);
        c.place(1, 44);
        check(c.table(0).counts().get(1) == 1 && c.table(0).called().isEmpty(), "다시 한 장이 되면 다시 외쳐야 함");

        // J 건너뛰기
        OneCard j = new OneCard(java.util.List.of(java.util.List.of(23, 13), java.util.List.of(14), java.util.List.of(15)), 16, java.util.List.of(40));
        j.place(0, 23);
        check(j.turn() == 2, "J는 다음 사람 건너뛰기");

        // 파산, 다 털면 승리
        OneCard bust = new OneCard(java.util.List.of(
                java.util.stream.IntStream.rangeClosed(1, 20).boxed().toList(), java.util.List.of(30)), 40, java.util.List.of(41, 42));
        bust.place(0, OneCard.DRAW);
        check(!bust.playing() && bust.winner() == 1 && bust.table(1).counts().get(0) == -1
                && bust.table(1).ranks().equals(java.util.List.of(1, 0)), "20장을 넘으면 파산, 혼자 남으면 1등");
        OneCard win = new OneCard(java.util.List.of(java.util.List.of(17), java.util.List.of(30)), 16, java.util.List.of(40));
        win.place(0, 17);
        check(!win.playing() && win.winner() == 0 && win.table(0).ranks().equals(java.util.List.of(0, 1)), "둘이면 다 털면 끝");
        // 셋 이상이면 꼴찌가 나올 때까지: 0번이 K로 다 털면 한 번 더 없이 다음 사람, 2번이 파산하면 그 아래
        OneCard rank = new OneCard(java.util.List.of(java.util.List.of(25), java.util.List.of(18, 22), java.util.List.of(20, 30),
                java.util.List.of(21, 31)), 16, java.util.List.of(40, 41, 42));
        rank.place(0, 25);
        check(rank.playing() && rank.winner() == null && rank.turn() == 1 && rank.table(0).ranks().equals(java.util.List.of(0))
                && rank.table(0).counts().get(0) == 0, "다 턴 사람은 1등으로 빠지고 계속");
        rejects(() -> rank.place(0, OneCard.CALL), "다 턴 사람은 못 함");
        rank.resign(2);
        rank.place(1, 18);
        rank.place(3, 21);
        rank.place(1, 22);
        check(!rank.playing() && rank.winner() == 0 && rank.table(3).ranks().equals(java.util.List.of(0, 1, 3, 2)),
                "1등, 2등, 남은 사람이 꼴찌 앞, 먼저 빠진 사람이 맨 아래");
        OneCard empty = new OneCard(java.util.List.of(java.util.List.of(17, 18), java.util.List.of(30)), 16, java.util.List.of());
        empty.place(0, OneCard.DRAW);
        check(empty.hand(0).isEmpty() == false && empty.hand(0).size() == 2, "더미도 바닥도 비면 못 뽑고 넘어감");

        for (int n = 2; n <= 6; n++) {
            OneCard d = OneCard.deal(n);
            java.util.Set<Integer> all = new java.util.HashSet<>();
            for (int p = 0; p < n; p++) {
                check(d.hand(p).size() == OneCard.HAND, "7장씩");
                all.addAll(d.hand(p));
            }
            int r = OneCard.rankOf(d.top());
            check(r >= 3 && r <= 10 && r != 7, "처음 바닥은 특수 카드가 아님");
            all.add(d.top());
            check(all.size() == n * OneCard.HAND + 1 && d.table(0).deck() == 54 - all.size(), "카드가 겹치지 않고 54장");
        }

        Room room = new Room(1, "방", GameType.ONECARD);
        room.enter("a", "가", false);
        room.enter("b", "나", false);
        room.enter("c", "관전", true);
        go(room, "a");
        check(room.view("a").table().hand().size() == 7 && room.view("c").table().hand().isEmpty()
                && room.view("c").table().counts().equals(java.util.List.of(7, 7)), "자기 손패만 보이고 관전자는 장수만");
        room.timeOut();
        check(room.playing() && room.view("a").table().counts().equals(java.util.List.of(8, 7)) && room.view("a").turn() == 1,
                "시간을 넘기면 한 장 뽑고 넘김");
    }

    private static void checkMath() {
        for (int i = 0; i < 2000; i++) {
            Typing.Question q = Typing.arithmetic();
            String[] p = q.shown().split(" ");
            int a = Integer.parseInt(p[0]), b = Integer.parseInt(p[2]);
            int want = switch (p[1]) {
                case Typing.PLUS -> a + b;
                case Typing.MINUS -> a - b;
                case Typing.TIMES -> a * b;
                case Typing.DIVIDE -> { check(a % b == 0, "나누어떨어짐: " + q); yield a / b; }
                default -> throw new IllegalStateException("모르는 연산: " + q);
            };
            check(want >= 0 && q.answer().equals(String.valueOf(want)), "암산 답이 맞고 0 이상: " + q);
        }
        Typing m = new Typing(2, 1, round -> new Typing.Question("6 " + Typing.TIMES + " 7", "42"));
        check(!m.isAnswer(0, "6 " + Typing.TIMES + " 7") && m.isAnswer(0, " 42 "), "식이 아니라 답을 쳐야 함");
        m.typed(0);
        check(!m.playing() && m.winner() == 0 && ("6 " + Typing.TIMES + " 7 = 42").equals(m.answer()), "지난 문제는 답까지 보여줌");
    }

    private static void checkSumTen() {
        int w = SumTen.W, c = SumTen.CELLS;
        // 쓸 숫자만 넣고 나머지는 빈칸(0). 가로 1+9, 첫 열 아래로 4+6
        int[] b = new int[c];
        b[0] = 1; b[1] = 9; b[w] = 4; b[2 * w] = 6;
        SumTen s = new SumTen(2, 10, b, () -> 5);
        check(s.turn() == -1 && s.timed() && s.takeEvent() == null, "모두 동시에, 처음엔 섞지 않음");
        rejects(() -> s.place(0, 0 * c + 0), "합 1");
        rejects(() -> s.place(0, 0 * c + (w + 1)), "1+9+4 = 14");
        rejects(() -> s.place(0, -1), "판 밖");
        rejects(() -> s.place(0, c * c), "판 밖");
        check(s.legal().isEmpty(), "게임 중에는 남은 조합을 알려주지 않음");
        s.place(0, 0 * c + 1);
        check(s.board()[0] == 0 && s.board()[1] == 0 && s.scores().equals(java.util.List.of(2, 0)), "1+9 지우고 2점");
        // 지운 칸이 섞여도 남은 합이 10이면 된다. 끝 칸을 먼저 줘도 같다
        s.place(1, 2 * w * c + 0);
        check(s.scores().equals(java.util.List.of(2, 2)), "빈칸 섞인 4+6");
        // 판이 비어 막혔다: 섞어도 소용없으니 새 판(전부 5), 점수는 이어진다
        check(s.takeEvent() == SumTen.Event.NEW_BOARD && s.takeEvent() == null, "새 판 알림은 한 번");
        check(java.util.Arrays.stream(s.board()).allMatch(v -> v == 5) && s.scores().equals(java.util.List.of(2, 2)), "새 판, 점수 유지");
        s.timeOut();
        check(!s.playing() && s.winner() == null, "동점이면 무승부");
        checkMissedBoxes(s.board(), s.legal(), "전부 5");
        check(s.legal().size() == c / 2, "전부 5면 두 칸씩 빈틈없이 85개");
        // 무작위 끝판 여러 개: 겹치지 않고, 합 10이고, 더 고를 수 있는 사각형이 남지 않음
        java.util.Random rnd = new java.util.Random(7);
        for (int n = 0; n < 50; n++) {
            int[] rb = new int[c];
            for (int i = 0; i < c; i++) rb[i] = rnd.nextDouble() < n / 60.0 ? 0 : 1 + rnd.nextInt(9);
            SumTen end = new SumTen(1, 10, rb, () -> 5);
            end.timeOut();
            checkMissedBoxes(end.board(), end.legal(), "무작위 끝판 " + n);
        }
        rejects(() -> s.place(0, 0 * c + 1), "끝난 게임");

        // 8 9 2 만 남으면 막힌다. 자리를 섞으면 8과 2가 붙어 풀린다
        int[] b2 = new int[c];
        b2[0] = 8; b2[1] = 9; b2[2] = 2; b2[3] = 1; b2[4] = 9;
        SumTen t = new SumTen(1, 10, b2, () -> 5);
        t.place(0, 3 * c + 4);
        check(t.takeEvent() == SumTen.Event.SHUFFLED, "막히면 섞음");
        int[] after = t.board();
        check(java.util.Arrays.stream(after, 3, c).allMatch(v -> v == 0)
                && java.util.Arrays.equals(java.util.Arrays.stream(after, 0, 3).sorted().toArray(), new int[] {2, 8, 9}), "빈칸은 그대로, 남은 숫자 자리만 섞음");
        int p8 = -1, p2 = -1;
        for (int i = 0; i < 3; i++) {
            if (after[i] == 8) p8 = i;
            if (after[i] == 2) p2 = i;
        }
        t.place(0, p8 * c + p2);
        check(t.scores().equals(java.util.List.of(4)), "섞은 판에서 8+2");
        t.timeOut();
        check(t.winner() == 0, "혼자 하면 끝날 때 이긴 것으로");

        SumTen r = new SumTen(3, 10, b, () -> 5);
        r.resign(1);
        check(r.playing(), "둘이 남으면 계속");
        rejects(() -> r.place(1, 0 * c + 1), "나간 사람은 못 둠");
        r.resign(0);
        check(!r.playing() && r.winner() == 2, "한 명만 남으면 승리");

        // 합 11: 1+9는 거절되고 2+9는 지운다. 새 판과 끝난 뒤 답도 11로 찾는다
        int[] b11 = new int[c];
        b11[0] = 1; b11[1] = 9; b11[2] = 2;
        SumTen eleven = new SumTen(1, 11, b11, () -> 1);
        rejects(() -> eleven.place(0, 0 * c + 1), "합 10은 이제 안 됨");
        eleven.place(0, 1 * c + 2);
        check(eleven.scores().get(0) == 2 && eleven.takeEvent() == SumTen.Event.NEW_BOARD, "2+9, 남은 1로는 못 만드니 새 판");
        eleven.timeOut();
        check(!eleven.legal().isEmpty() && eleven.legal().stream().allMatch(m -> ((m % c) % w - (m / c) % w + 1) * ((m % c) / w - (m / c) / w + 1) == 11), "전부 1이면 답은 모두 11칸");

        // 방: 혼자 시작하고, 수를 둬도 게임 시간은 그대로
        Room room = new Room(7, "합", GameType.SUM10);
        room.enter("a", "철수", false);
        rejects(() -> room.changeRules("a", new Rules(false, false, false, 30, 3, false, 5, 60, 3, 50, 12, 0, 1, false, Quiz.ALL, false, false, 13, 1, 15, false)), "합은 10~12");
        room.changeRules("a", new Rules(false, false, false, 30, 3, false, 5, 60, 3, 50, 12, 0, 1, false, Quiz.ALL, false, false, 10, 1, 15, false));
        go(room, "a");
        long deadline = room.deadline(), left = deadline - System.currentTimeMillis();
        check(room.playing() && left > 59_000 && left <= 60_000, "혼자 시작, 고른 시간(60초)만큼: " + left);
        int move = findTen(room.view("a").board());
        try { Thread.sleep(5); } catch (InterruptedException e) { throw new RuntimeException(e); }
        room.place("a", move);
        check(room.deadline() == deadline && room.view("a").scores().get(0) > 0, "수를 둬도 시간이 다시 차지 않음, 점수 보임");
        room.timeOut();
        check(!room.playing() && room.deadline() == 0 && "철수".equals(room.winner()), "시간 끝");
    }

    /** 방 제목: 방장만, 게임 중에도 바꾼다. 앞뒤 공백은 떼고 1~30자 */
    private static void checkRename() {
        Room room = new Room(10, "처음", GameType.REACTION);
        room.enter("a", "철수", false);
        room.enter("b", "영희", false);
        rejects(() -> room.retitle("b", "내 방"), "방장만 바꿈");
        rejects(() -> room.retitle("a", "   "), "빈 제목");
        rejects(() -> room.retitle("a", "가".repeat(31)), "31자");
        go(room, "a");
        room.retitle("a", "  새 제목 ");
        check(room.view("b").title().equals("새 제목") && room.summary().title().equals("새 제목"), "게임 중에도 바뀌고 목록에도 보임");
    }

    /** 혼자 할 수 있는 게임: 한 명만 앉아도 시작된다 */
    private static void checkAlkkagiRealtime() {
        long[] now = {0};
        Alkkagi a = new Alkkagi(2, Alkkagi.REALTIME, 0, () -> now[0], 0, new java.util.Random());
        check(a.turn() == -1 && !a.timed() && !a.moving(), "실시간은 차례·제한시간 없음");
        a.shoot(1, 9, 0, -1000); // 백이 먼저 쏴도 된다. 아래로
        a.shoot(0, 0, 0, 1000);  // 흑도 동시에 위로. 가운데서 부딪힌다
        a.shoot(0, 1, 0, 1000);
        check(a.table().shot() == null && a.moves().equals(java.util.List.of(9, 0)), "쿨다운 중 연타는 무시");
        for (int i = 0; i < 4; i++) a.tick();
        check(a.moving() && a.table().stones().get(0).y() < 800 && a.table().stones().get(9).y() > 200, "틱마다 움직임");
        while (a.moving()) a.tick();
        check(a.table().stones().get(0).y() > 500 && a.table().stones().get(9).y() < 500, "가운데서 부딪혀 튕겨나감");
        now[0] = Alkkagi.COOLDOWN_MS;
        a.shoot(0, 1, 0, 1000);
        check(a.moves().size() == 3, "쿨다운 뒤에는 다시");
    }

    private static void checkAlkkagiTogether() {
        long[] now = {0};
        Alkkagi a = new Alkkagi(2, Alkkagi.TOGETHER, 20, () -> now[0], 0, new java.util.Random());
        check(a.turn() == -1 && a.deadline() == 20_000, "동시 모드는 라운드 마감");
        a.shoot(1, 9, 0, -1000);
        a.shoot(1, 8, 0, -1000);
        check(a.table().locked().equals(java.util.List.of(false, true)) && a.table().shot() == null && !a.moving(), "한 명만 정하면 기다림, 한 번만");
        a.shoot(0, 0, 0, 1000);
        Alkkagi.Table t = a.table();
        check(t.shot().id() == 1 && t.locked().equals(java.util.List.of(false, false)) && a.moves().equals(java.util.List.of(0, 9)), "둘 다 정하면 동시에 날아감");
        check(t.stones().get(0).y() > 500 && t.stones().get(9).y() < 500, "가운데서 부딪힘");
        check(a.deadline() == t.shot().frames().size() * 25L + 20_000, "재생이 끝난 뒤부터 다음 라운드 시간");
        a.shoot(0, 1, 0, 1000);
        a.timeOut();
        check(a.table().shot().id() == 2 && a.moves().size() == 3, "시간이 끝나면 정한 수만");
    }

    private static void checkTower() {
        long[] now = {1000};
        Tower t = new Tower(2, () -> now[0]);
        t.place(0, 400); // 바닥은 300~700. 100 넘쳐 잘린다
        check(t.stacks().get(0).floors().subList(2, 4).equals(java.util.List.of(400, 300)), "넘친 만큼 잘림");
        rejects(() -> t.place(0, 405), "블록이 탑에 닿을 수 없을 만큼 빠르면 거절");
        now[0] += Tower.MIN_GAP_MS;
        t.place(0, 405); // 8 안쪽이면 딱 맞춘 것으로
        check(t.stacks().get(0).floors().subList(4, 6).equals(java.util.List.of(400, 300)) && t.scores().equals(java.util.List.of(2, 0)), "딱 맞추면 안 잘림");
        t.place(1, 900);
        check(t.stacks().get(1).fell() && t.playing(), "안 겹치면 그 사람만 끝");
        t.place(1, 300);
        check(t.scores().get(1) == 0, "끝난 뒤에는 못 쌓음");
        t.place(0, 0);
        check(!t.playing() && t.winner() == 0 && t.scores().equals(java.util.List.of(2, 0)), "모두 끝나면 층수로 승자");
    }

    private static void checkYacht() {
        int[][] hands = {{1, 1, 3, 3, 3}, {5, 5, 5, 5, 2}, {6, 6, 6, 6, 6}, {1, 2, 3, 4, 6}, {2, 3, 4, 5, 6}, {3, 4, 3, 5, 6}, {1, 2, 3, 5, 6}};
        int[][] want = { // 초이스, 포카드, 풀하우스, 스몰, 라지, 야추
                {11, 0, 11, 0, 0, 0}, {22, 22, 0, 0, 0, 0}, {30, 30, 30, 0, 0, 50}, {16, 0, 0, 15, 0, 0}, {20, 0, 0, 15, 30, 0}, {21, 0, 0, 15, 0, 0}, {17, 0, 0, 0, 0, 0}};
        for (int h = 0; h < hands.length; h++) {
            for (int c = 0; c < 6; c++) check(Yacht.score(6 + c, hands[h]) == want[h][c], "족보 " + h + "," + c);
        }
        check(Yacht.score(2, hands[0]) == 9 && Yacht.score(3, hands[0]) == 0, "위쪽 칸은 그 눈의 합");

        Yacht y = new Yacht(2, new java.util.Random(1));
        rejects(() -> y.place(1, 0), "1번부터");
        rejects(() -> y.place(0, Yacht.RECORD), "굴리기 전에는 못 적음");
        y.place(0, 0);
        int[] a = y.board();
        y.place(0, 0b00101);
        int[] b = y.board();
        check(a[0] == b[0] && a[2] == b[2] && b[5] == 2 && b[6] == 0b00101, "빼둔 주사위는 그대로");
        rejects(() -> y.place(0, 31), "다 빼두면 못 굴림");
        y.place(0, 0);
        rejects(() -> y.place(0, 0), "세 번까지만");
        rejects(() -> y.place(0, Yacht.RECORD + 12), "없는 칸");
        int choice = y.board()[7 + 6];
        y.place(0, Yacht.RECORD + 6);
        check(y.turn() == 1 && y.scores().get(0) == choice && y.board()[7 + 12 + 6] == choice && y.board()[5] == 0, "적으면 차례가 넘어감");
        y.timeOut();
        check(y.turn() == 1 && y.board()[5] == 1 && y.deadline() > 0, "시간을 넘기면 대신 굴려서 보여줌");
        rejects(() -> y.place(0, 0), "보여주는 동안에도 남의 차례");
        check(y.deadline() > 0, "거절된 수는 보여주는 시간을 안 바꿈");
        y.timeOut();
        check(y.deadline() == 0 && y.turn() == 0 && y.moves().get(y.moves().size() - 1) >= Yacht.RECORD, "보여준 뒤 적음");
        y.place(0, 0);
        rejects(() -> y.place(0, Yacht.RECORD + 6), "한 칸은 한 번만");
        int turns = 0;
        while (y.playing()) { y.timeOut(); turns++; }
        check(turns == 43 && y.scores().get(y.winner() == null ? 0 : y.winner()) >= y.scores().get(0), "모두 채우면 총점으로 승자 " + turns);
        for (int p = 0; p < 2; p++) {
            int[] c = java.util.Arrays.copyOfRange(y.board(), 7 + 12 * (p + 1), 7 + 12 * (p + 2));
            int upper = java.util.Arrays.stream(c, 0, 6).sum();
            check(y.scores().get(p) == java.util.Arrays.stream(c).sum() + (upper >= 63 ? 35 : 0), "총점과 보너스");
        }

        Yacht three = new Yacht(3);
        three.resign(0);
        check(three.playing() && three.turn() == 1, "나간 사람은 건너뜀");
        three.resign(2);
        check(!three.playing() && three.winner() == 1, "한 명 남으면 승리");
        Yacht solo = new Yacht(1);
        solo.timeOut();
        solo.place(0, 0);
        check(solo.deadline() == 0 && solo.board()[5] == 2, "보여주는 사이 돌아오면 이어서 굴림");
        for (int i = 0; i < 23; i++) solo.timeOut();
        check(!solo.playing() && solo.winner() == 0, "혼자서도 끝까지");
    }

    /** 차례가 있는 게임은 시간을 넘겨도 지지 않고 대신 둔다. 둘 다 자리를 비워도 규칙에 어긋나지 않고 끝난다 */
    private static void checkAutoPlay() {
        for (int i = 0; i < 30; i++) {
            for (Game g : java.util.List.of(new Omok(new Rules(true, true, true, 30, 3, false, 5, 90, 3, 50, 12, 0, 1, false, Quiz.ALL, false, false, 10, 1, 15, false)),
                    new Othello(), new TicTacToe(false), new TicTacToe(true), new DotsAndBoxes(), new Baseball("012", 2), new UpDown(2), new Snowball(),
                    new Alkkagi(2, Alkkagi.TURN, 0, 2), new Alkkagi(4, Alkkagi.TURN, 0, 0))) {
                g.timeOut();
                check(g.moves().size() == 1, "대신 한 수: " + g.getClass());
                for (int n = 0; n < 5000 && g.playing(); n++) g.timeOut();
                check(!g.playing(), "끝까지 진행됨: " + g.getClass());
            }
        }
    }

    private static void checkSnowball() {
        // 어떤 바람이든 양쪽 다 맞힐 수 있는 세기가 있고, 바람이 다르면 떨어지는 곳도 다르다
        java.util.Set<Integer> winds = new java.util.HashSet<>(), lands = new java.util.HashSet<>(), parts = new java.util.HashSet<>();
        for (int seed = 0; seed < 300; seed++) {
            for (int seat = 0; seat < 2; seat++) {
                boolean hit = false;
                for (int pull = 100; pull <= 240; pull += 2) {
                    Snowball s = new Snowball(new java.util.Random(seed));
                    if (seat == 1) s.shoot(0, 1, 50); // 거의 위로 던져 차례만 넘긴다
                    double d = pull / Math.sqrt(2);
                    s.shoot(seat, seat == 0 ? -d : d, d);
                    Snowball.Shot shot = s.table().shot();
                    check(shot.damage() == (shot.part() < 0 ? 0 : Snowball.PARTS.get(shot.part()).damage()), "부위마다 정한 만큼, 빗나가면 0");
                    parts.add(shot.part());
                    hit |= shot.part() >= 0;
                }
                check(hit, "바람과 상관없이 맞힐 수 있음 " + seed + " " + seat);
            }
            Snowball s = new Snowball(new java.util.Random(seed));
            int wind = s.table().wind();
            check(Math.abs(wind) <= Snowball.MAX_WIND, "바람 범위");
            s.shoot(0, -100, 100);
            java.util.List<Integer> f = s.table().shot().frames();
            check(s.table().shot().wind() == wind && f.size() % 2 == 0, "던질 때의 바람을 기록");
            winds.add(wind);
            lands.add(f.get(f.size() - 2));
        }
        check(parts.equals(java.util.Set.of(-1, 0, 1, 2)), "모든 부위를 맞힐 수 있음");
        check(winds.size() == 21 && lands.size() > 10, "바람이 고루 불고 궤적을 바꿈");

        Snowball s = new Snowball(new java.util.Random(1));
        rejects(() -> s.shoot(1, 100, 100), "파랑부터");
        rejects(() -> s.shoot(0, Double.NaN, 0), "NaN");
        rejects(() -> s.shoot(0, Double.POSITIVE_INFINITY, 0), "무한대");
        rejects(() -> s.shoot(0, 1, 1), "너무 짧게 당김");
        rejects(() -> s.place(0, 0), "칸이 없는 게임");
        s.shoot(0, -240, 0); // 수평으로 세게: 언덕에 막힌다
        check(s.table().shot().damage() == 0 && s.turn() == 1 && s.table().hp().get(1) == Snowball.HP, "언덕에 막힘");

        // 파랑만 맞히고 빨강은 헛던지면 파랑이 이긴다. 체력은 음수가 되지 않는다
        Snowball g = new Snowball(new java.util.Random(7));
        while (g.playing()) {
            if (g.turn() == 1) {
                g.shoot(1, 1, 50);
                continue;
            }
            int before = g.table().hp().get(1);
            double aim = 173 - g.table().wind() * 1.7;
            g.shoot(0, -aim / Math.sqrt(2), aim / Math.sqrt(2));
            check(g.table().hp().get(1) == before - g.table().shot().damage() && g.moves().size() < 200, "맞은 만큼 깎임");
        }
        check(g.winner() == 0 && g.table().hp().get(1) == 0 && g.table().hp().get(0) == Snowball.HP, "체력을 다 깎으면 승리");
        rejects(() -> g.shoot(1, 100, 100), "끝난 뒤");

        Room room = new Room(1, "눈싸움", GameType.SNOWBALL);
        room.enter("a", "철수", false);
        room.enter("b", "영희", false);
        go(room, "a");
        room.shoot("a", 0, -100, 100);
        check(room.view("b").snowball().shot().seat() == 0 && room.view("b").turn() == 1, "방에서 던지면 차례가 넘어감");
        room.resign("b");
        check("철수".equals(room.winner()), "기권");
    }

    private static void checkSnakes() {
        check(Snakes.land(0, 6) == 44 && Snakes.land(18, 5) == 8 && Snakes.land(0, 1) == 1, "사다리는 위로, 뱀은 아래로");
        check(Snakes.land(62, 2) == 64 && Snakes.land(62, 4) == 62 && Snakes.land(63, 6) == 59, "64를 넘치면 되돌아옴");
        for (int to : Snakes.JUMPS.values()) check(!Snakes.JUMPS.containsKey(to), "도착한 칸에서 또 타지 않음 " + to);
        for (int seed = 0; seed < 50; seed++) {
            Snakes s = new Snakes(3, new java.util.Random(seed));
            rejects(() -> s.place(1, 0), "1번부터");
            s.place(0, 0);
            int roll = s.moves().get(0);
            check(roll >= 1 && roll <= 6 && s.board()[0] == Snakes.land(1, roll) && s.board()[1] == 1 && s.turn() == 1, "굴린 만큼 가고 차례가 넘어감");
            s.timeOut();
            check(s.playing() && s.movers().equals(java.util.List.of(0, 1)) && s.turn() == 2, "시간을 넘기면 대신 굴림");
            s.resign(2);
            check(s.playing() && s.turn() == 0, "나간 사람은 건너뜀");
            while (s.playing()) s.place(s.turn(), 0);
            check(s.board()[s.winner()] == Snakes.GOAL && !s.movers().contains(2), "끝 칸에 닿으면 승리");
        }
        Snakes two = new Snakes(2);
        two.resign(0);
        check(!two.playing() && two.winner() == 1, "한 명 남으면 승리");
    }

    private static void checkPlanets() {
        long[] now = {1000};
        Planets p = new Planets(2, () -> now[0]);
        p.report(0, java.util.List.of(0, 300, 700), 3, false);
        check(p.scores().equals(java.util.List.of(3, 0)) && p.jars().get(0).items().size() == 3, "통과 점수를 받음");
        rejects(() -> p.report(0, java.util.List.of(), 2, false), "점수가 줄면 거절");
        rejects(() -> p.report(0, java.util.List.of(), 3 + Planets.MAX_GAIN + 1, false), "한 번에 너무 많이 오르면 거절");
        rejects(() -> p.report(0, java.util.List.of(11, 0, 0), 3, false), "없는 행성");
        rejects(() -> p.report(1, java.util.List.of(0, 0), 0, false), "셋씩 아니면 거절");
        p.report(0, java.util.List.of(), 4, false);
        check(p.scores().get(0) == 3, "너무 잦으면 버림");
        now[0] += Planets.MIN_GAP_MS;
        p.report(0, java.util.List.of(), 4, false);
        check(p.scores().get(0) == 4, "다음 것이 따라잡음");
        p.report(1, java.util.List.of(), 5, true);
        check(p.jars().get(1).over() && p.playing(), "넘치면 그 사람만 끝");
        p.report(1, java.util.List.of(), 9, false);
        check(p.scores().get(1) == 5, "끝난 뒤에는 안 받음");
        p.timeOut();
        check(!p.playing() && p.winner() == 1, "시간이 끝나면 점수로 승자");
    }

    private static void checkAlkkagiBlocks() {
        Alkkagi a = new Alkkagi(2, Alkkagi.TURN, 0, () -> 0L, 2, new java.util.Random(5));
        java.util.List<Alkkagi.Block> b = a.table().blocks();
        check(b.size() == 6, "많이: 장애물 6개");
        for (int i = 0; i < b.size(); i += 2) {
            check(b.get(i).x() + b.get(i + 1).x() == Alkkagi.SIZE && b.get(i).y() + b.get(i + 1).y() == Alkkagi.SIZE, "판 중심 대칭");
        }
        check(new Alkkagi(2, Alkkagi.TURN, 0, 0).table().blocks().isEmpty(), "기본은 없음");
        // 장애물 하나를 정면으로 맞히면 튕겨 나온다: 아래쪽 장애물을 향해 흑 돌 하나를 세게 쏜다
        Alkkagi hit = new Alkkagi(2, Alkkagi.TURN, 0, () -> 0L, 1, new java.util.Random(5));
        Alkkagi.Block k = hit.table().blocks().get(1);
        int stone = 0; // 장애물 바로 아래에 가장 가까운 흑 돌
        for (int i = 0; i < Alkkagi.STONES; i++) {
            if (Math.abs(hit.table().stones().get(i).x() - k.x()) < Math.abs(hit.table().stones().get(stone).x() - k.x())) stone = i;
        }
        Alkkagi.Stone s0 = hit.table().stones().get(stone);
        double ax = k.x() - s0.x(), ay = k.y() - s0.y(), len = Math.hypot(ax, ay);
        hit.shoot(0, stone, -ax / len * 240, -ay / len * 240); // 반대로 당겨야 장애물 쪽으로 간다
        Alkkagi.Stone s1 = hit.table().stones().get(stone);
        check(!s1.alive() || Math.hypot(s1.x() - k.x(), s1.y() - k.y()) >= Alkkagi.R + k.r() - 1, "장애물과 겹치지 않음: " + s1);
        check(!(s1.alive() && s1.y() < k.y()), "장애물에 막혀 튕겨 나옴(너머로 못 감): " + s1 + " " + k);
    }

    private static void checkAlkkagi() {
        Alkkagi a = new Alkkagi(2, Alkkagi.TURN, 0, 0);
        rejects(() -> a.shoot(1, 9, 0, 100), "흑이 먼저");
        rejects(() -> a.shoot(0, 9, 0, 100), "남의 돌");
        rejects(() -> a.shoot(0, 0, Double.NaN, 0), "NaN");
        rejects(() -> a.shoot(0, 0, Double.POSITIVE_INFINITY, 0), "무한대"); // 1e999를 보내면 무한대로 읽힌다
        a.shoot(0, 0, 0, 1000); // 위로 세게. 같은 줄의 백 돌을 맞혀 떨어뜨린다
        Alkkagi.Table t = a.table();
        check(!t.stones().get(9).alive() && t.stones().get(0).alive() && a.turn() == 1 && a.playing(), "맞은 돌이 떨어지고 차례가 넘어감");
        java.util.List<int[]> f = t.shot().frames();
        check(t.shot().id() == 1 && f.size() > 10 && f.get(f.size() - 1)[0] == t.stones().get(0).x(), "움직임을 기록하고 마지막이 지금 자리");
        check(t.stones().stream().filter(Alkkagi.Stone::alive).count() == 9, "하나만 떨어짐");
        a.resign(1);
        check(!a.playing() && a.winner() == 0, "기권");
        check(t.stones().get(2).r() == Alkkagi.BIG_R && t.stones().get(1).r() == Alkkagi.R, "가운데 돌만 큼");

        // 가운데 돌은 무겁다: 작은 돌로 맞히면 덜 밀리고, 맞힌 작은 돌은 되튕긴다
        Alkkagi h = new Alkkagi(2, Alkkagi.TURN, 0, 0);
        h.shoot(0, 2, 0, 1000); // 흑 가운데 돌을 위로. 백 가운데(7)를 맞힌다
        check(!h.table().stones().get(7).alive() && h.table().stones().get(2).alive(), "무거운 돌끼리도 맞으면 떨어짐");

        for (int n = 3; n <= 4; n++) {
            Alkkagi m = new Alkkagi(n, Alkkagi.TURN, 0, () -> 0L, 2, new java.util.Random(7));
            java.util.List<Alkkagi.Stone> st = m.table().stones();
            check(st.size() == n * Alkkagi.STONES && m.table().locked().size() == n, n + "명: 돌과 자리 수");
            for (int seed = 0; seed < 300; seed++) check(new Alkkagi(n, Alkkagi.TURN, 0, () -> 0L, 2, new java.util.Random(seed)).table().blocks().size() == 3 * n, n + "명: 장애물이 다 놓임 " + seed);
            for (int i = 0; i < st.size(); i++) {
                for (int j = i + 1; j < st.size(); j++) {
                    Alkkagi.Stone p = st.get(i), q = st.get(j);
                    check(Math.hypot(p.x() - q.x(), p.y() - q.y()) > p.r() + q.r(), n + "명: 처음 돌끼리 안 겹침 " + i + "," + j);
                }
                for (Alkkagi.Block k : m.table().blocks()) {
                    check(Math.hypot(st.get(i).x() - k.x(), st.get(i).y() - k.y()) > st.get(i).r() + k.r(), n + "명: 돌과 장애물 안 겹침");
                }
            }
            check(m.table().blocks().size() % n == 0, n + "명: 장애물은 사람 수만큼 묶음");
            m.resign(1);
            check(m.playing() && m.turn() == 0 && m.table().stones().stream().noneMatch(s -> s.owner() == 1 && s.alive()), n + "명: 기권한 사람 돌만 빠지고 계속");
            m.shoot(0, 0, 0, 30);
            check(m.turn() == 2, n + "명: 기권한 자리는 건너뜀");
            for (int p = 2; p < n; p++) m.resign(p);
            check(!m.playing() && m.winner() == 0, n + "명: 하나 남으면 승리");
        }
    }

    private static void checkMedley() {
        for (int n = 2; n <= 6; n++) {
            int players = n;
            check(Medley.fits(n, false).size() >= 8 && Medley.fits(n, true).containsAll(Medley.fits(n, false)), n + "명이 할 짧은 게임이 넉넉함");
            check(Medley.fits(n, true).stream().allMatch(g -> g != GameType.RANDOM && g.minPlayers <= players && g.seats.size() >= players), n + "명이 할 수 있는 게임만");
        }
        check(!Medley.fits(6, true).contains(GameType.SNOWBALL) && Medley.fits(2, false).contains(GameType.SNOWBALL) && !Medley.fits(2, false).contains(GameType.YACHT), "2인용은 둘일 때만, 긴 게임은 켰을 때만");
        for (GameType g : Medley.fits(2, true)) {
            Medley.rulesFor(g).validate();
            check(g.create(Medley.rulesFor(g), 2).playing(), "정해 둔 규칙으로 시작됨: " + g);
        }

        // 점수: 나보다 못한 사람 수
        Arrows arrows = new Arrows(4, false);
        check(java.util.Arrays.equals(Medley.points(arrows, 4, java.util.Set.of()), new int[4]), "모두 비기면 0점");
        check(java.util.Arrays.equals(Medley.points(arrows, 4, java.util.Set.of(2)), new int[] {1, 1, 0, 1}), "나간 사람은 꼴찌");
        Snowball duel = new Snowball();
        duel.resign(0);
        check(java.util.Arrays.equals(Medley.points(duel, 2, java.util.Set.of(0)), new int[] {0, 1}), "1:1은 이긴 사람만");
        // 빙고는 줄이 적어도 부른 사람이 이긴다. 점수도 그 사람이 가장 많이 받는다
        Game called = new ScoreGame(3) {
            @Override public void place(int player, int cell) {}
            @Override public Integer winner() { return 1; }
            @Override public java.util.List<Integer> scores() { return java.util.List.of(3, 2, 0); }
        };
        check(java.util.Arrays.equals(Medley.points(called, 3, java.util.Set.of()), new int[] {1, 2, 0}), "이긴 사람이 단독 최고 점수");

        // 셋이 3판. 판마다 한 명씩 기권시켜 끝낸다
        Room room = new Room(1, "방", GameType.RANDOM);
        room.enter("a", "철수", false);
        rejects(() -> room.start("a"), "혼자서는 못 함");
        room.enter("b", "영희", false);
        room.enter("c", "민수", false);
        room.changeRules("a", new Rules(false, false, false, 30, 3, false, 3, 90, 3, 50, 12, 0, 1, false, Quiz.ALL, true, false, 10, 1, 15, false));
        go(room, "a");
        var first = room.view("a");
        check(room.playing() && room.resting() && !first.playing() && first.game() == GameType.RANDOM && first.medley().next() != null && first.medley().round() == 0 && room.deadline() > 0, "첫 게임을 알려주고 잠깐 기다림");
        rejects(() -> room.moveTo("a", -1), "쉬는 동안에도 자리를 못 옮김");
        rejects(() -> room.changeGame("a", GameType.OMOK), "쉬는 동안에도 게임을 못 바꿈");
        rejects(() -> room.resign("a"), "쉬는 동안에는 기권할 판이 없음");
        room.enter("w", "관전자", true);
        room.reserve("w", true);
        java.util.Set<GameType> seen = new java.util.HashSet<>();
        int total = 0;
        for (int round = 1; round <= 3; round++) {
            GameType next = room.view("a").medley().next();
            room.timeOut();
            room.settle();
            var v = room.view("a");
            check(v.playing() && v.game() == next && room.game() == next && v.medley().round() == round && v.medley().next() == null && seen.add(next), round + "번째 판은 예고한 게임, 겹치지 않음");
            check(room.summary().game() == GameType.RANDOM && v.medley().rules().rounds() == 3, "방 목록과 규칙은 랜덤 게임 그대로");
            room.resign("c");
            if (room.view("a").playing()) room.resign("b");
            for (int i = 0; i < 500 && room.view("a").playing(); i++) room.timeOut(); // 혼자 남아도 이어지는 게임
            check(!room.view("a").playing(), "판이 끝남: " + next);
            room.settle();
            var after = room.view("a");
            int gain = after.medley().gains().get(after.me());
            check(gain >= (round == 3 ? 4 : 2), "기권한 둘을 이겼으니 2점, 마지막 판은 2배: " + next + " " + gain);
            total += gain;
            check(after.medley().totals().get(after.me()) == total && room.playing() == (round < 3), "점수가 쌓이고, 3판 뒤에 끝남");
        }
        check("철수".equals(room.winner()) && room.deadline() == 0 && room.view("a").medley().over() && room.game() == GameType.RANDOM, "최종 우승자");
        room.finish();
        check(room.host().equals("a") && "철수".equals(room.winner()) && room.view("w").me() == 3, "우승자가 방장, 예약한 사람이 앉음");
        room.settle();
        check(!room.playing(), "끝난 뒤에는 다시 쉬지 않음");
        go(room, "a");
        check(room.resting() && room.view("a").medley().totals().equals(java.util.List.of(0, 0, 0, 0, 0, 0)), "다시 시작하면 0점부터");

        // 쉬는 사이 재접속하고, 나가서 혼자 남으면 끝난다
        Room two = new Room(2, "방", GameType.RANDOM);
        two.enter("a", "철수", false);
        two.enter("b", "영희", false);
        go(two, "a");
        two.timeOut();
        two.resign("b");
        for (int i = 0; i < 500 && two.view("a").playing(); i++) two.timeOut();
        two.settle();
        check(two.resting() && two.view("a").medley().totals().get(two.view("a").me()) == 1, "둘이면 이긴 사람 1점");
        two.disconnect("a");
        two.resume("a", "a2", "철수");
        check(two.view("a2").medley().totals().get(two.view("a2").me()) == 1, "다시 연결해도 점수 유지");
        two.leave("b");
        two.settle();
        check(!two.playing() && "철수".equals(two.winner()) && two.view("a2").medley().over(), "혼자 남으면 그대로 끝");
        two.changeGame("a2", GameType.OMOK);
        check(two.view("a2").medley() == null && two.view("a2").game() == GameType.OMOK, "게임을 바꾸면 치워짐");

        // 첫 판 전에 상대가 나가면 점수가 없어도 남은 사람이 이긴다
        Room early = new Room(4, "방", GameType.RANDOM);
        early.enter("a", "철수", false);
        early.enter("b", "영희", false);
        go(early, "a");
        early.leave("b");
        early.settle();
        check(!early.playing() && "철수".equals(early.winner()), "첫 판 전에 혼자 남아도 승리");

        // 넷이 쉬는데 둘이 나가도 할 수 있는 게임으로 시작한다
        for (int k = 0; k < 200; k++) {
            Room four = new Room(3, "방", GameType.RANDOM);
            for (String s : new String[] {"a", "b", "c", "d", "e", "f"}) four.enter(s, s, false);
            four.changeRules("a", new Rules(false, false, false, 30, 3, false, 10, 90, 3, 50, 12, 0, 1, false, Quiz.ALL, true, false, 10, 1, 15, false));
            go(four, "a");
            for (String s : new String[] {"b", "d", "e", "f"}) { four.leave(s); four.settle(); }
            GameType next = four.view("a").medley().next();
            check(Medley.fits(2, true).contains(next), "남은 둘이 할 수 있는 게임: " + next);
            four.timeOut();
            check(four.view("a").playing() && four.view("a").me() < 2 && four.view("c").me() < 2, "앞자리부터 다시 앉음");
        }
    }

    private static void checkQuiz() {
        long[] now = {1000};
        Quiz.Question sonic = new Quiz.Question(Quiz.SKILL, "음파 / 공명의 일격 (Q)", "리 신");
        Quiz.Question fate = new Quiz.Question(Quiz.TITLE, "카드의 달인", "트위스티드 페이트");
        Quiz.Question blade = new Quiz.Question(Quiz.ITEM, "□□의 양날 도끼", "칠흑", java.util.List.of("칠흑의 양날 도끼", "칠흑의"));
        Quiz q = new Quiz(3, java.util.List.of(fate, blade, sonic), () -> now[0], new java.util.Random(1));
        check(q.turn() == -1 && q.card(0).blanks() == null && q.card(0).answer() == null && q.deadline() == 1000 + Quiz.BLANKS_MS, "처음에는 글자 수도 안 보임");
        check(q.answer(0, "트페"), "틀리면 모두에게 보일 오답");
        check(q.card(0).misses() == 1 && q.card(0).solver() == -1 && q.scores().get(0) == 0, "줄임말은 오답");
        check(q.card(1).misses() == 0 && q.card(-1).misses() == 0, "틀린 횟수는 본인만");
        q.timeOut();
        check(q.card(0).blanks().equals("_____ ___"), "글자 수만 밑줄로: " + q.card(0).blanks());
        check(Quiz.initial('가') == 'ㄱ' && Quiz.initial('깋') == 'ㄱ' && Quiz.initial('까') == 'ㄲ' && Quiz.initial('힣') == 'ㅎ' && Quiz.initial('7') == '7', "초성");
        long before = q.deadline();
        for (int opened = 1; opened <= 8; opened++) {
            q.timeOut();
            String b = q.card(-1).blanks();
            check(b.chars().filter(c -> c == '_').count() == 8 - opened, "한 자리씩 열림: " + b);
            for (int i = 0; i < b.length(); i++) check(b.charAt(i) == '_' || b.charAt(i) == "ㅌㅇㅅㅌㄷ ㅍㅇㅌ".charAt(i), "제자리 초성이 열림: " + b);
            check(q.deadline() > before && q.deadline() <= 1000 + Quiz.QUESTION_MS, "힌트 시각은 뒤로만");
            before = q.deadline();
        }
        check(before == 1000 + Quiz.QUESTION_MS && q.card(0).answer() == null, "다 열리면 문제 시간 끝까지");
        now[0] = q.deadline();
        q.timeOut();
        check(fate.answer().equals(q.card(1).answer()) && q.card(1).solver() == -1 && q.deadline() == now[0] + Quiz.REVEAL_MS, "시간이 끝나면 정답 공개");
        check(q.answer(1, "아무거나") && q.card(1).misses() == 0, "공개한 뒤에 친 말은 채팅으로 가고 오답이 아님");
        q.answer(1, "트위스티드 페이트");
        check(q.scores().get(1) == 0 && !q.isAnswer(1, "트위스티드 페이트"), "공개한 뒤에는 점수 없음");
        q.timeOut();
        check(q.card(0).round() == 2 && q.card(0).answer() == null && q.card(0).misses() == 0, "다음 문제");
        q.answer(0, "양날 도끼");
        check(q.card(0).misses() == 1 && q.card(0).answer() == null, "보이는 부분만 치면 오답");
        check(q.isAnswer(0, "칠흑") && q.isAnswer(0, "칠흑의"), "가린 단어만 쳐도 맞음");
        check(!q.answer(1, "칠흑의 양날도끼"), "전체 이름을 쳐도 맞음");
        check(q.card(0).solver() == 1 && "칠흑".equals(q.card(0).answer()), "먼저 맞히면 바로 공개");
        q.answer(0, "칠흑");
        check(q.scores().equals(java.util.List.of(0, 1, 0)), "먼저 맞힌 한 명만 1점: " + q.scores());
        q.timeOut();
        check(!q.isAnswer(-1, "리 신") && q.isAnswer(0, "리 신") && !q.isAnswer(0, "음파"), "관전자는 못 맞힘");
        q.answer(1, "리신");
        q.timeOut();
        check(!q.playing() && q.winner() == 1 && q.scores().equals(java.util.List.of(0, 2, 0)), "마지막 문제 뒤 승자");

        for (int kind : new int[] {Quiz.SKILL, Quiz.TITLE, Quiz.ITEM, Quiz.LINE, Quiz.IDIOM, Quiz.SLANG, Quiz.TRIVIA}) {
            var picked = Quiz.pick(30, kind, new java.util.Random(7));
            check(picked.size() == 30 && picked.stream().distinct().count() == 30 && picked.stream().allMatch(x -> x.kind() == kind), "고른 종류만, 겹치지 않게");
        }
        int[] seen = new int[Quiz.ALL];
        for (int i = 0; i < 300; i++) for (Quiz.Question x : Quiz.pick(10, Quiz.ALL, new java.util.Random(i))) seen[x.kind()]++;
        int lols = seen[Quiz.SKILL] + seen[Quiz.TITLE] + seen[Quiz.ITEM] + seen[Quiz.LINE];
        check(lols > 600 && lols < 900 && seen[Quiz.SKILL] < 270 && seen[Quiz.LINE] > 110, "넷을 다 켜면 롤은 통틀어 4분의 1, 그 안에서는 고르게: " + lols);
        for (Quiz.Question x : Quiz.QUESTIONS) {
            Quiz one = new Quiz(1, java.util.List.of(x), () -> 0L, new java.util.Random(1));
            for (int i = 0; i < 60 && one.card(0).answer() == null; i++) one.timeOut();
            check(x.answer().equals(one.card(0).answer()) && !one.card(0).blanks().equals(x.answer()), "모든 문제가 끝까지 진행되고 힌트로 답이 다 나오지는 않음: " + x);
            Quiz two = new Quiz(1, java.util.List.of(x), () -> 0L, new java.util.Random(1));
            two.answer(0, x.answer());
            for (String also : x.also()) check(new Quiz(1, java.util.List.of(x), () -> 0L, new java.util.Random(1)).isAnswer(0, also), "다르게 불러도 맞음: " + x);
            check(x.kind() != Quiz.IDIOM || x.answer().length() == 4, "사자성어는 네 글자: " + x);
            check(two.scores().get(0) == 1 && (x.kind() != Quiz.ITEM || x.text().chars().filter(c -> c == '□').count() == x.answer().length()), "보여준 정답을 그대로 치면 맞음: " + x);
        }

        Quiz three = new Quiz(3, 1, Quiz.TRIVIA);
        three.resign(2);
        rejects(() -> three.answer(2, three.answerText()), "기권한 사람의 답은 오답으로도 공개하지 않음");

        Room room = new Room(1, "방", GameType.QUIZ);
        room.enter("a", "철수", false);
        rejects(() -> room.changeRules("a", new Rules(false, false, false, 30, 3, false, 1, 90, 3, 50, 12, 0, 1, false, 0, false, false, 10, 1, 15, false)), "문제 종류가 없음");
        room.changeRules("a", new Rules(false, false, false, 30, 3, false, 1, 90, 3, 50, 12, 0, 1, false, Quiz.ITEM, false, false, 10, 1, 15, false));
        room.enter("w", "관전자", true);
        room.start("a");
        check(room.view("a").quiz().kind() == Quiz.ITEM && room.deadline() > 0, "규칙대로 아이템 문제, 마감은 게임이 정함");
        rejects(() -> room.answerQuiz("w", "1"), "관전자는 못 맞힘");
        room.answerQuiz("a", "1");
        check(room.view("a").quiz().misses() == 1 && room.view("w").quiz().misses() == 0, "틀린 횟수는 본인만");
        String word = Quiz.QUESTIONS.stream().filter(x -> x.text().equals(room.view("a").quiz().question())).findFirst().orElseThrow().answer();
        check(room.correctAnswer("w", word) == null && word.equals(room.correctAnswer("a", word)) && !room.leaksAnswer("w", word), "채팅으로도 맞히고, 채팅을 막지 않음");
        room.guessed("a");
        check(room.view("a").scores().equals(java.util.List.of(1)) && word.equals(room.view("w").quiz().answer()), "채팅으로 맞혀도 1점");
        room.timeOut();
        check(!room.playing() && room.deadline() == 0 && "철수".equals(room.winner()) && room.view("a").quiz() != null, "혼자서도 끝까지");
    }

    private static void checkPairs() {
        long[] now = {1000};
        Pairs p = new Pairs(3, 15, () -> now[0], new java.util.Random(1));
        // 같은 씨앗으로 만든 판을 끝까지 대신 뒤집어 그림을 알아낸다
        Pairs peek = new Pairs(3, 15, () -> now[0], new java.util.Random(1));
        while (peek.playing()) peek.timeOut();
        int[] face = java.util.Arrays.stream(peek.board()).map(v -> v % Pairs.OWNER).toArray();
        check(java.util.Arrays.stream(face).distinct().count() == 15 && peek.scores().stream().mapToInt(s -> s).sum() == 15, "15쌍, 자리를 비워도 끝남");
        check(java.util.Arrays.stream(p.board()).allMatch(v -> v == 0), "덮인 카드의 그림은 안 보냄");
        int same = 1, other = 1;
        while (face[same] != face[0]) same++;
        while (face[other] == face[0]) other++;
        int s = same, o = other;
        rejects(() -> p.place(1, 0), "1번부터");
        rejects(() -> p.place(0, 30), "없는 카드");
        p.place(0, 0);
        rejects(() -> p.place(0, 0), "뒤집은 카드");
        check(p.board()[0] == face[0] && p.turn() == 0 && p.deadline() == 0, "한 장 뒤집음");
        p.place(0, s);
        check(p.board()[s] == Pairs.OWNER + face[0] && p.turn() == 0 && p.scores().get(0) == 1, "맞히면 갖고 한 번 더");
        rejects(() -> p.place(0, s), "가져간 카드");
        int[] rest = java.util.stream.IntStream.range(0, 30).filter(c -> c != 0 && c != s).toArray();
        int a = rest[0], b = java.util.Arrays.stream(rest).filter(c -> face[c] != face[a]).findFirst().getAsInt();
        p.place(0, a);
        p.place(0, b);
        check(p.turn() == -1 && p.deadline() == now[0] + Pairs.SHOW_MS && p.board()[a] == face[a] && p.board()[b] == face[b], "틀리면 잠깐 보여줌");
        p.place(1, rest[2]);
        check(p.moves().size() == 4, "보여주는 동안 누른 것은 무시");
        p.resign(1);
        check(p.turn() == -1, "보여주는 동안 나가도 그대로");
        p.timeOut();
        check(p.turn() == 2 && p.deadline() == 0 && p.board()[a] == 0 && p.board()[b] == 0, "덮고, 나간 사람은 건너뛰고 다음 차례");
        p.place(2, a);
        p.resign(2);
        check(!p.playing() && p.winner() == 0, "혼자 남으면 끝");

        // 짝 수를 고르면 그만큼 깔고, 다 찾으면 끝난다
        for (int n : Pairs.SIZES) {
            Pairs sized = new Pairs(2, n, () -> now[0], new java.util.Random(n));
            check(sized.board().length == 2 * n && n % 2 == 1, n + "쌍은 " + 2 * n + "장, 둘이 비기지 않게 홀수");
            while (sized.playing()) sized.timeOut();
            var found = java.util.Arrays.stream(sized.board()).map(v -> v % Pairs.OWNER).boxed().toList();
            check(found.stream().distinct().count() == n && found.stream().allMatch(f -> f >= 1 && f <= n && java.util.Collections.frequency(found, f) == 2)
                    && sized.scores().stream().mapToInt(v -> v).sum() == n && sized.winner() != null, n + "쌍을 다 찾으면 끝");
        }
        Room few = new Room(18, "적게", GameType.PAIRS);
        few.enter("a", "가", false);
        few.enter("b", "나", false);
        rejects(() -> few.changeRules("a", new Rules(false, false, false, 30, 3, false, 5, 90, 3, 50, 12, 0, 1, false, Quiz.ALL, false, false, 10, 1, 10, false)), "없는 짝 수");
        few.changeRules("a", new Rules(false, false, false, 30, 3, false, 5, 90, 3, 50, 12, 0, 1, false, Quiz.ALL, false, false, 10, 1, 9, false));
        go(few, "a");
        check(few.view("a").board().length == 18, "규칙대로 9쌍");

        // 방에서: 틀린 카드를 보여주는 동안은 게임의 마감, 덮은 뒤에는 제한시간
        Room room = new Room(1, "방", GameType.PAIRS);
        room.enter("a", "철수", false);
        rejects(() -> room.start("a"), "혼자서는 못 함");
        room.enter("b", "영희", false);
        go(room, "a");
        while (room.view("a").turn() >= 0) room.timeOut();
        long left = room.deadline() - System.currentTimeMillis();
        check(room.turnName() == null && left <= Pairs.SHOW_MS && left > 0, "보여주는 시간: " + left);
        room.timeOut();
        left = room.deadline() - System.currentTimeMillis();
        check(room.turnName() != null && left > 25_000, "덮은 뒤에는 제한시간: " + left);
    }

    private static void checkTenSeconds() {
        long[] now = {1000};
        TenSeconds t = new TenSeconds(3, 2, () -> now[0]);
        long start = 1000 + TenSeconds.READY_MS;
        check(t.turn() == -1 && t.card(0).inMs() == TenSeconds.READY_MS && t.deadline() == start + TenSeconds.LIMIT_MS, "준비하고 출발");
        t.place(0, TenSeconds.ROUND + 1);
        check(!t.card(0).done(), "출발 전에 누른 것은 무시");
        now[0] = start + 9_900;
        t.place(0, TenSeconds.ROUND + 9_800);
        t.place(0, TenSeconds.ROUND + 9_850);
        check(t.card(0).done() && !t.card(1).done() && t.card(1).times() == null && t.card(-1).times() == null, "누가 눌렀는지는 본인만 안다");
        now[0] = start + 10_400;
        t.place(1, 2 * TenSeconds.ROUND + 10_000);
        check(!t.card(1).done(), "다른 라운드에 보낸 것은 무시");
        t.place(1, TenSeconds.ROUND + 10_300);
        now[0] = start + 14_000;
        t.place(2, TenSeconds.ROUND + 10_000);
        check(java.util.Arrays.equals(t.card(0).times(), new int[] {9_800, 10_300, 14_000}), "모두 누르면 공개. 도착한 때와 너무 다른 값은 도착한 때로");
        check(t.scores().equals(java.util.List.of(1, 0, 0)) && t.card(0).won()[0] && t.deadline() == now[0] + TenSeconds.REVEAL_MS, "가장 가까운 사람이 1점");
        now[0] = t.deadline();
        t.timeOut();
        check(t.card(0).round() == 2 && t.card(0).times() == null && !t.card(0).done(), "다음 라운드");
        now[0] += TenSeconds.READY_MS + 11_000;
        t.place(0, 2 * TenSeconds.ROUND + 9_500);
        t.place(1, 2 * TenSeconds.ROUND + 10_500);
        check(t.card(0).times() == null, "한 명 남음");
        t.resign(2);
        check(t.scores().equals(java.util.List.of(2, 1, 0)), "나가면 바로 공개, 똑같이 가까우면 모두 1점");
        check(t.card(-1).past().equals(java.util.List.of(java.util.List.of(0), java.util.List.of(0, 1))), "라운드마다 점수를 얻은 사람: " + t.card(-1).past());
        t.timeOut();
        check(!t.playing() && t.winner() == 0, "마지막 라운드 공개 뒤 끝");

        TenSeconds solo = new TenSeconds(1, 1, () -> now[0]);
        now[0] += TenSeconds.READY_MS + 10_400;
        solo.place(0, TenSeconds.ROUND + 10_301);
        check(solo.scores().equals(java.util.List.of(0)), "혼자면 0.3초 안에 들어야 1점");
        TenSeconds idle = new TenSeconds(2, 1);
        idle.timeOut();
        idle.timeOut();
        check(!idle.playing() && idle.winner() == null && idle.scores().equals(java.util.List.of(0, 0)), "아무도 안 누르면 0점");
    }

    private static void checkSequence() {
        long[] now = {0};
        Sequence s = new Sequence(3, () -> now[0]);
        rejects(() -> s.place(0, 9), "없는 칸");
        s.place(1, 3);
        check(s.card().presses() == 0 && s.turn() == 0, "차례가 아니면 무시");
        s.place(0, 4);
        check(s.turn() == 1 && s.card().length() == 1 && s.scores().equals(java.util.List.of(1, 0, 0)), "첫 사람은 하나만 누르고 넘긴다");
        s.place(1, 4);
        check(s.turn() == 1 && s.card().step() == 1 && s.deadline() == Sequence.STEP_MS, "따라 누르면 이어서");
        s.place(1, 4);
        check(s.turn() == 2 && s.card().length() == 2 && s.card().recent().equals(java.util.List.of(4, 4, 4)), "같은 칸을 더해도 된다");
        s.place(2, 4);
        s.place(2, 8);
        var miss = s.card();
        check(s.turn() == -1 && miss.missed() == 2 && miss.wrong() == 8 && miss.right() == 4 && miss.out().get(2) && s.playing(), "틀리면 탈락, 맞는 칸을 보여준다");
        s.place(0, 4);
        check(s.card().presses() == 5, "보여주는 동안 누른 것은 무시");
        s.timeOut();
        check(s.turn() == 0 && s.card().missed() == -1 && s.card().step() == 0 && s.card().length() == 2, "다음 사람이 같은 순서를 이어 간다");
        s.place(0, 4);
        s.place(0, 4);
        s.place(0, 1);
        s.timeOut();
        check(!s.playing() && s.winner() == 0 && s.card().missed() == 1 && s.card().wrong() == -1 && s.card().right() == 4, "시간을 넘겨도 탈락, 마지막 한 명이 승리");
        Sequence left = new Sequence(3, () -> now[0]);
        left.resign(0);
        check(left.turn() == 1 && left.playing(), "차례인 사람이 나가면 다음 사람");
        left.resign(2);
        check(left.winner() == 1, "혼자 남으면 승리");
    }

    private static int liarOf(Liar l, int players) {
        return java.util.stream.IntStream.range(0, players).filter(p -> l.card(p).liar()).findFirst().orElseThrow();
    }

    private static void speakAll(Liar l) {
        while (l.card(-1).phase() == Liar.Phase.SPEAK) l.speak(l.turn(), "음…");
    }

    private static void checkLiar() {
        check(Liar.TOPICS.values().stream().allMatch(w -> w.size() >= 16 && w.stream().distinct().count() == w.size()), "라운드를 최대로 해도 제시어가 모자라지 않음");
        for (int seed = 0; seed < 50; seed++) {
            Liar l = new Liar(3, 3, false, () -> 0, new java.util.Random(seed));
            int liar = liarOf(l, 3), a = (liar + 1) % 3, b = (liar + 2) % 3;
            String word = l.card(a).word();
            check(word != null && word.equals(l.card(b).word()) && l.card(liar).word() == null && l.card(-1).word() == null && !l.card(a).liar(), "라이어와 관전자는 제시어를 모른다");
            check(Liar.TOPICS.get(l.card(liar).topic()).contains(word), "주제는 모두 본다");
            check(l.leaks(a, "혹시 " + word + " 인가") && !l.leaks(liar, word) && !l.leaks(-1, word), "아는 사람의 채팅만 막는다. 라이어를 막으면 정답을 알려주는 셈");
            int first = l.turn();
            rejects(() -> l.speak((first + 1) % 3, "안녕"), "차례가 아님");
            if (first != liar) rejects(() -> l.speak(first, word), "제시어를 그대로 말함");
            rejects(() -> l.speak(first, "가".repeat(Liar.MAX_LINE + 1)), "너무 긴 설명");
            l.timeOut();
            check(l.card(0).lines().equals(java.util.List.of(new Liar.Line(first, ""))) && l.turn() == (first + 1) % 3, "시간을 넘기면 말 없이 넘어간다");
            speakAll(l);
            check(l.card(0).lines().size() == 6 && l.card(0).phase() == Liar.Phase.VOTE && l.turn() == -1, "셋이면 두 바퀴 설명하고 투표");
            rejects(() -> l.place(a, a), "자기에게 투표");
            l.place(a, b);
            check(l.card(a).vote() == b && l.card(b).vote() == -1 && l.card(b).voted().get(a) && l.card(b).reveal() == null, "투표한 것만 알리고 누구인지는 숨긴다");
            l.place(b, liar);
            l.place(liar, a);
            check(l.card(0).again() && l.card(0).phase() == Liar.Phase.SPEAK && l.card(a).vote() == -1, "동점이면 한 바퀴 더");
            speakAll(l);
            check(l.card(0).lines().size() == 9, "다시 한 바퀴만");
            l.place(a, liar);
            l.place(a, b);
            l.place(a, liar);
            l.place(b, liar);
            l.place(liar, a);
            check(l.card(0).phase() == Liar.Phase.GUESS && l.turn() == liar && l.card(liar).word() == null, "잡히면 제시어를 맞혀 본다");
            rejects(() -> l.speak(a, word), "라이어만 맞힌다");
            check(l.leaks(a, word), "맞히는 동안에도 흘리지 못한다");
            l.speak(liar, seed % 2 == 0 ? " " + word + "! " : "모르겠다");
            var r = l.card(-1).reveal();
            check(r.caught() && r.liar() == liar && r.word().equals(word) && r.votes().get(a) == liar, "공개");
            check(l.scores().get(liar) == (seed % 2 == 0 ? 1 : 0) && l.scores().get(a) == (seed % 2 == 0 ? 0 : 1) && l.scores().get(b).equals(l.scores().get(a)), "맞히면 라이어 1점, 틀리면 나머지 1점씩");
            check(!l.leaks(a, word), "공개한 뒤에는 말해도 된다");
            check(l.card(a).past().equals(java.util.List.of(liar)), "지난 라이어는 공개한 뒤에만");
            l.timeOut();
            check(l.card(0).past().size() == 1 && l.card(0).round() == 2 && l.card(0).lines().isEmpty() && !l.card(0).again() && l.card(0).reveal() == null, "다음 라운드");
            // 둘째 라운드: 두 번 다 동점이면 못 잡은 것
            int second = liarOf(l, 3), before = l.scores().get(second);
            speakAll(l);
            l.timeOut();
            speakAll(l);
            l.timeOut();
            check(!l.card(0).reveal().caught() && l.scores().get(second) == before + 2, "못 잡으면 라이어 2점");
            l.timeOut();
            l.resign(0);
            check(!l.playing(), "셋보다 적어지면 끝");
        }

        Liar fool = new Liar(4, 1, true, () -> 0, new java.util.Random(5));
        java.util.List<String> words = java.util.stream.IntStream.range(0, 4).mapToObj(p -> fool.card(p).word()).toList();
        int odd = java.util.stream.IntStream.range(0, 4).filter(p -> java.util.Collections.frequency(words, words.get(p)) == 1).findFirst().orElseThrow();
        check(java.util.stream.IntStream.range(0, 4).noneMatch(p -> fool.card(p).liar()) && words.stream().distinct().count() == 2, "바보 모드: 한 명만 다른 제시어를 받고, 아무에게도 알리지 않는다");
        check(Liar.TOPICS.get(fool.card(0).topic()).containsAll(words) && fool.leaks(odd, words.get(odd)), "같은 주제의 제시어");
        speakAll(fool);
        check(fool.card(0).lines().size() == 4, "넷이면 한 바퀴");
        for (int p = 0; p < 4; p++) fool.place(p, p == odd ? (odd + 1) % 4 : odd);
        check(fool.card(0).phase() == Liar.Phase.REVEAL && fool.card(0).reveal().caught() && fool.scores().get(odd) == 0 && fool.scores().get((odd + 1) % 4) == 1, "잡히면 맞히기 없이 끝");
        fool.timeOut();
        check(!fool.playing(), "마지막 라운드 뒤 끝");

        // 누가 언제 나가도 멈추지 않는다
        for (int seed = 0; seed < 300; seed++) {
            java.util.Random r = new java.util.Random(seed);
            Liar l = new Liar(5, 2, seed % 2 == 0, () -> 0, r);
            for (int i = 0; i < 200 && l.playing(); i++) {
                int p = r.nextInt(5), phase = l.card(0).phase().ordinal();
                if (r.nextInt(12) == 0) {
                    boolean liarLeft = l.card(p).liar() && l.card(0).phase() != Liar.Phase.REVEAL;
                    var scores = l.scores();
                    l.resign(p);
                    check(!liarLeft || l.scores().equals(scores), "라이어가 나가면 무효");
                } else if (phase == 1 && r.nextBoolean()) {
                    try { l.place(p, r.nextInt(5)); } catch (IllegalArgumentException e) { /* 자기나 나간 사람 */ }
                } else {
                    l.timeOut();
                }
            }
            check(!l.playing(), "끝까지 진행됨");
        }

        Room room = new Room(1, "방", GameType.LIAR);
        room.enter("a", "철수", false);
        room.enter("b", "영희", false);
        room.setReady("b", true);
        rejects(() -> room.start("a"), "셋부터");
        room.enter("c", "민수", false);
        go(room, "a");
        String turn = java.util.stream.Stream.of("a", "b", "c").filter(x -> room.view(x).me() == room.view(x).turn()).findFirst().orElseThrow();
        room.speak(turn, "설명");
        check(room.view("a").liar().lines().get(0).text().equals("설명") && room.deadline() > 0, "방에서 설명");
        String knows = java.util.stream.Stream.of("a", "b", "c").filter(x -> !room.view(x).liar().liar()).findFirst().orElseThrow();
        check(room.leaksAnswer(knows, room.view(knows).liar().word()), "방 채팅으로도 못 흘린다");
    }

    /** 숫자들로 카드 한 벌을 만든다. 사람마다 두 장, 딜러 두 장, 그 뒤로 뽑는 순서대로 적는다. 첫 장을 모두 돌린 뒤 둘째 장이 나오는 순서로 바꿔 준다 */
    private static java.util.List<Integer> deck(int players, int... ranks) {
        java.util.List<Integer> cards = new java.util.ArrayList<>();
        for (int k = 0; k < 2; k++) for (int p = 0; p < players; p++) cards.add(ranks[2 * p + k] - 1);
        for (int i = 2 * players; i < ranks.length; i++) cards.add(ranks[i] - 1);
        for (int i = 0; i < 20; i++) cards.add(1);
        return cards;
    }

    private static void checkBlackjack() {
        check(Blackjack.total(java.util.List.of(0, 12)) == 21 && Blackjack.total(java.util.List.of(0, 13, 8)) == 21 && Blackjack.total(java.util.List.of(0, 12, 11)) == 21
                && Blackjack.total(java.util.List.of(9, 10, 1)) == 22, "A는 1이나 11, 그림은 10");
        java.util.Deque<java.util.List<Integer>> decks = new java.util.ArrayDeque<>(java.util.List.of(
                deck(3, 1, 13, 10, 6, 10, 9, 10, 6, 5, 10), // 0 블랙잭, 1은 16에서 5를 받아 21, 2는 19. 딜러 16에서 10을 받아 넘김
                deck(3, 10, 5, 10, 9, 10, 8, 10, 10, 10), // 0은 15에서 10을 받아 넘김, 1은 19, 2는 18. 딜러 20
                deck(3, 5, 6, 10, 10, 10, 7, 10, 7, 10), // 0은 11에서 더블로 21, 1은 20, 2는 17. 딜러 17
                deck(2, 10, 10, 1, 13, 1, 12))); // 셋째가 나간 뒤. 1과 딜러가 블랙잭
        long[] now = {0};
        Blackjack b = new Blackjack(3, 4, () -> now[0], decks::poll);
        check(b.table().hands().stream().map(h -> h.cards()).toList().equals(java.util.List.of(java.util.List.of(0), java.util.List.of(9), java.util.List.of(9))) && b.table().dealer().isEmpty(), "걸기 전에는 각자 첫 장만. 딜러 카드는 아직");
        rejects(() -> b.place(0, 30), "없는 베팅");
        rejects(() -> b.place(0, 110), "가진 것보다 많이");
        b.place(0, Blackjack.HIT);
        b.place(0, 50);
        b.place(0, 10);
        b.place(1, 100);
        check(b.table().phase() == Blackjack.Phase.BET && b.table().hands().get(0).bet() == 50 && b.table().dealer().isEmpty(), "한 번 걸면 못 바꾸고, 모두 걸 때까지 기다림");
        b.timeOut();
        var t = b.table();
        check(t.hands().get(2).bet() == Blackjack.MIN_BET && t.phase() == Blackjack.Phase.PLAY && t.dealer().equals(java.util.List.of(9, Blackjack.HIDDEN)) && t.dealerTotal() == 10, "안 걸면 10개, 딜러의 둘째 카드는 숨김");
        check(t.hands().get(0).done() && t.hands().get(0).outcome() == null, "블랙잭이면 더 받지 않는다");
        b.place(0, Blackjack.HIT);
        check(b.table().hands().get(0).cards().size() == 2, "멈춘 뒤에는 못 받음");
        b.place(1, Blackjack.HIT);
        check(b.table().hands().get(1).total() == 21 && b.table().hands().get(1).done(), "21이면 저절로 멈춤");
        b.place(2, Blackjack.STAND);
        t = b.table();
        check(t.phase() == Blackjack.Phase.SETTLE && t.dealerTotal() == 26 && t.dealer().size() == 3, "모두 멈추면 딜러가 17까지 받는다");
        check(b.scores().equals(java.util.List.of(175, 200, 110)) && t.hands().get(0).outcome() == Blackjack.Outcome.BLACKJACK, "블랙잭은 1.5배: " + b.scores());
        b.timeOut();
        check(b.table().round() == 2 && b.table().hands().get(0).cards().size() == 1, "다음 판도 첫 장부터");
        b.place(0, 50);
        b.place(1, 50);
        b.place(2, 10);
        b.place(0, Blackjack.HIT);
        check(b.table().hands().get(0).total() == 25 && b.table().hands().get(0).done(), "넘기면 끝");
        b.timeOut();
        check(b.scores().equals(java.util.List.of(125, 150, 100)), "시간이 끝나면 멈춘 것으로: " + b.scores());
        b.timeOut();
        b.place(0, 50);
        b.place(1, 50);
        b.place(2, 100);
        rejects(() -> b.place(2, Blackjack.DOUBLE), "칩이 모자라면 더블 못 함");
        b.place(0, Blackjack.DOUBLE);
        check(b.table().hands().get(0).bet() == 100 && b.table().hands().get(0).done(), "더블은 한 장만");
        b.place(1, Blackjack.STAND);
        b.resign(2);
        check(b.scores().equals(java.util.List.of(225, 200, 100)) && b.table().phase() == Blackjack.Phase.SETTLE, "기다리던 사람이 나가면 바로 정산: " + b.scores());
        b.timeOut();
        b.place(0, 50);
        b.place(1, 20);
        check(b.table().phase() == Blackjack.Phase.SETTLE && b.scores().get(0) == 175 && b.scores().get(1) == 200, "딜러 블랙잭이면 바로 끝, 같이 블랙잭이면 비김: " + b.scores());
        b.timeOut();
        check(!b.playing() && b.winner() == 1, "마지막 판 뒤 칩이 많은 사람이 승리");

        // 칩이 다 떨어지면 탈락. 0은 첫 판에 다 잃고, 1과 2가 이어서 한다
        java.util.Deque<java.util.List<Integer>> more = new java.util.ArrayDeque<>(java.util.List.of(
                deck(3, 10, 5, 10, 9, 10, 9, 10, 8), deck(2, 10, 5, 10, 9, 10, 8)));
        Blackjack broke = new Blackjack(3, 5, () -> now[0], more::poll);
        broke.place(0, 100);
        broke.place(1, 10);
        broke.place(2, 10);
        broke.timeOut();
        check(broke.scores().equals(java.util.List.of(0, 110, 110)) && !broke.table().hands().get(0).out(), "결과를 보는 동안은 아직 탈락 아님: " + broke.scores());
        broke.timeOut();
        check(broke.playing() && broke.table().hands().get(0).out() && broke.table().round() == 2, "칩이 다 떨어지면 탈락");
        broke.place(0, 10);
        broke.place(1, 110);
        broke.place(2, 10);
        check(broke.table().hands().get(0).bet() == 0 && broke.table().hands().get(0).cards().isEmpty() && broke.table().phase() == Blackjack.Phase.PLAY, "탈락한 사람은 기다리지 않는다");
        broke.timeOut();
        broke.timeOut();
        check(!broke.playing() && broke.winner() == 2, "한 명만 남으면 승리");
        Blackjack all = new Blackjack(2, 5, () -> now[0], () -> deck(2, 10, 5, 10, 5, 10, 8));
        all.place(0, 100);
        all.place(1, 100);
        all.timeOut();
        all.timeOut();
        check(!all.playing() && all.winner() == null && all.scores().equals(java.util.List.of(0, 0)), "한꺼번에 다 잃으면 비김");
        // 열 개보다 적게 남아도 가진 만큼 건다
        Blackjack few = new Blackjack(1, 9, () -> now[0], new java.util.ArrayDeque<>(java.util.List.of(
                deck(1, 1, 13, 10, 8), deck(1, 10, 5, 10, 8), deck(1, 10, 5, 10, 8), deck(1, 10, 5, 10, 8), deck(1, 10, 5, 10, 8)))::poll);
        few.place(0, 10); // 블랙잭 +15 -> 115
        few.timeOut();
        few.place(0, 50); // -> 65
        few.place(0, Blackjack.STAND);
        few.timeOut();
        few.place(0, 50); // -> 15
        few.place(0, Blackjack.STAND);
        few.timeOut();
        few.place(0, 10); // -> 5
        few.place(0, Blackjack.STAND);
        few.timeOut();
        check(few.playing() && few.scores().equals(java.util.List.of(5)), "열 개보다 적게 남아도 계속: " + few.scores());
        few.timeOut();
        check(few.table().hands().get(0).bet() == 5, "시간을 넘기면 가진 만큼 건다");
        few.timeOut();
        few.timeOut();
        check(!few.playing() && few.scores().equals(java.util.List.of(0)), "혼자 다 잃으면 끝");

        for (int i = 0; i < 200; i++) { // 여섯 명이 끝까지 받아도 카드가 모자라지 않는다
            Blackjack six = new Blackjack(6, 3);
            for (int n = 0; n < 50 && six.playing(); n++) {
                six.timeOut();
                for (int k = 0; k < 12 && six.playing(); k++) for (int p = 0; p < 6; p++) six.place(p, Blackjack.HIT);
            }
            check(!six.playing(), "끝까지 진행됨");
        }
    }

    private static void checkStreak() {
        Room room = new Room(1, "방", GameType.OMOK);
        room.enter("a", "철수", false);
        room.enter("b", "영희", false);
        java.util.function.BiConsumer<String, String> lose = (host, loser) -> {
            go(room, host);
            room.resign(loser);
            room.finish();
        };
        lose.accept("a", "b");
        check(room.streak() == null, "1승은 연승이 아님");
        lose.accept("a", "b");
        check(room.streak().equals(new Room.Streak("철수", 2)) && room.view("b").streak().count() == 2, "2연승");
        room.changeGame("a", GameType.PAIRS);
        room.disconnect("a");
        room.resume("a", "a2", "철수2");
        lose.accept("a2", "b");
        check(room.streak().equals(new Room.Streak("철수2", 3)), "게임을 바꾸거나 다시 연결해도 이어짐");
        room.moveTo("b", -1);
        room.changeGame("a2", GameType.TYPING);
        room.start("a2");
        room.resign("a2");
        room.finish();
        check(room.streak().count() == 3, "혼자 한 판은 세지 않음");
        room.moveTo("b", 1);
        lose.accept("a2", "a2");
        check(room.streak() == null, "지면 끊김");
        lose.accept("b", "a2");
        check(room.streak().equals(new Room.Streak("영희", 2)), "이긴 사람의 연승이 시작됨");
        room.leave("b");
        check(room.streak() == null, "나가면 사라짐");
    }

    private static void checkColorMix() {
        check(java.util.Arrays.equals(ColorMix.color(new int[] {0, 1, 1, 0, 0}), new int[] {255, 128, 128}), "빨강 + 흰색 = 분홍");
        int[] red = {255, 0, 0}, pink = {255, 128, 128}, blue = {0, 0, 255};
        check(ColorMix.similarity(red, red) == 100 && ColorMix.similarity(red, blue) == 0, "같으면 100, 딴판이면 0");
        check(ColorMix.similarity(pink, new int[] {250, 135, 130}) > ColorMix.similarity(pink, red), "비슷할수록 높음");
        java.util.Random random = new java.util.Random(3);
        for (int i = 0; i < 1000; i++) {
            int[] r = ColorMix.randomRecipe(random);
            int drops = java.util.Arrays.stream(r).sum();
            check(drops >= 2 && drops <= ColorMix.MAX_DROPS && r[2] + r[3] + r[4] > 0, "만들 수 있고 회색이 아닌 배합");
        }

        long[] now = {1000};
        ColorMix m = new ColorMix(3, 2, () -> now[0], new java.util.Random(1));
        check(m.turn() == -1 && m.deadline() == 1000 + ColorMix.ROUND_MS && m.card(0).recipe() == null && m.card(0).mixes() == null, "목표 배합과 남의 색은 숨김");
        rejects(() -> m.place(0, ColorMix.encode(1, false, 20, 1, 0, 0, 0)), "20방울 넘음");
        rejects(() -> m.place(0, ColorMix.encode(1, true, 0, 0, 0, 0, 0)), "빈 채로 완료");
        m.place(0, ColorMix.encode(2, true, 1, 0, 0, 0, 0));
        m.place(0, -1);
        check(!m.card(0).done().get(0) && m.card(0).mine()[0] == 0, "다른 라운드에 보낸 것과 이상한 값은 무시");
        m.place(1, ColorMix.encode(1, false, 0, 2, 3, 0, 1));
        check(java.util.Arrays.equals(m.card(1).mine(), new int[] {0, 2, 3, 0, 1}) && m.card(0).mixes() == null && m.card(-1).mine().length == 0, "내 배합만 보임");
        now[0] = m.deadline();
        m.timeOut();
        int[] recipe = m.card(0).recipe();
        check(java.util.Arrays.equals(ColorMix.color(recipe), m.card(0).target()) && m.deadline() == now[0] + ColorMix.REVEAL_MS, "시간이 끝나면 공개");
        int gain = ColorMix.similarity(m.card(0).target(), ColorMix.color(new int[] {0, 2, 3, 0, 1}));
        check(m.scores().equals(java.util.List.of(0, gain, 0)), "완료를 안 눌러도 섞은 만큼, 안 섞었으면 0점: " + m.scores());
        m.place(0, ColorMix.encode(1, true, recipe));
        check(m.scores().get(0) == 0, "공개한 뒤에는 점수 없음");
        m.timeOut();
        check(m.card(1).round() == 2 && m.card(1).mine()[2] == 0 && m.card(1).recipe() == null && m.playing(), "다음 라운드는 빈 채로");
        m.place(0, ColorMix.encode(2, true, 1, 0, 0, 0, 0));
        m.place(0, ColorMix.encode(2, false, 0, 1, 0, 0, 0));
        check(m.card(0).mine()[0] == 1 && m.card(1).done().equals(java.util.List.of(true, false, false)), "완료하면 못 바꿈");
        m.place(1, ColorMix.encode(2, true, 0, 0, 1, 0, 0));
        check(m.card(0).recipe() == null, "한 명 남음");
        m.resign(2);
        check(m.card(0).recipe() != null && m.playing(), "남은 한 명이 나가면 바로 공개");
        m.timeOut();
        check(!m.playing(), "마지막 라운드 공개 뒤 끝");

        Room room = new Room(1, "방", GameType.COLORMIX);
        room.enter("a", "철수", false);
        room.enter("b", "영희", false);
        room.enter("c", "민수", false);
        go(room, "a");
        long before = room.deadline();
        room.place("a", ColorMix.encode(1, true, 1, 0, 0, 0, 0));
        room.place("b", ColorMix.encode(1, true, 1, 0, 0, 0, 0));
        room.resign("c");
        check(room.playing() && room.view("a").mix().recipe() != null && room.deadline() < before, "기권으로 공개되면 방의 마감도 당겨짐");
        room.resign("b");
        check(!room.playing() && room.deadline() == 0 && "철수".equals(room.winner()) && room.view("a").mix() != null, "한 명만 남으면 승리");
    }

    private static void checkShell() {
        long[] now = {0};
        Shell s = new Shell(3, 2, 12, 1, () -> now[0], new java.util.Random(3));
        Shell.Cups c = s.cups();
        check(s.turn() == -1 && c.round() == 1 && c.count() == 12 && c.steps().size() == 14 && c.inMs() == Shell.FIRST_MS, "1라운드부터 섞기 14번");
        check(c.steps().stream().allMatch(st -> st.swap().size() + st.fake().size() == (st.rush() ? 2 : 4)), "1라운드부터 4쌍씩, 끝에는 2쌍");
        Shell.Step first = c.steps().get(0), end = c.steps().get(13);
        check(!first.rush() && end.rush() && c.steps().stream().filter(Shell.Step::rush).count() == Shell.RUSH, "마지막 3번은 rush");
        // 3마리면 거리로 늘어나는 시간이 없어 속도만 비교할 수 있다
        Shell near = new Shell(1, 2, 3, 1, () -> 0L, new java.util.Random(1));
        var speed = near.cups().steps().stream().map(Shell.Step::moveMs).toList();
        near.timeOut();
        check(speed.equals(speed.stream().sorted(java.util.Comparator.reverseOrder()).toList()) && speed.get(8) < speed.get(0), "점점 빨라짐");
        check(near.cups().steps().get(0).moveMs() < speed.get(0), "다음 라운드는 더 빨리");
        Shell.Step ring = new Shell.Step(java.util.List.of(java.util.List.of(4, 7, 1)), java.util.List.of(), 1, false);
        check(Shell.move(4, ring) == 7 && Shell.move(7, ring) == 1 && Shell.move(1, ring) == 4 && Shell.move(2, ring) == 2, "줄은 돌아가며 한 칸씩");
        int at = c.balls().get(0);
        for (Shell.Step st : c.steps()) at = Shell.move(at, st);
        check(s.finalBalls().equals(java.util.List.of(at)), "섞은 뒤 도토리 자리");
        int wrong = (at + 1) % 12;
        s.place(0, at);
        check(!s.cups().picked().get(0), "섞는 중에는 못 고름");
        now[0] = s.deadline() - Shell.PICK_MS;
        s.place(1, wrong);
        s.place(2, at);
        s.place(2, wrong);
        s.place(0, 12);
        check(s.cups().picked().equals(java.util.List.of(false, true, true)), "섞은 뒤 한 번만, 범위 안에서만 고름");
        s.place(0, at);
        Shell.Cups c2 = s.cups();
        check(c2.round() == 2 && c2.lastBalls().equals(java.util.List.of(at)) && c2.lastPicks().equals(java.util.List.of(java.util.List.of(at), java.util.List.of(wrong), java.util.List.of(at)))
                && c2.lastGains().equals(java.util.List.of(java.util.List.of(2), java.util.List.of(0), java.util.List.of(3))) && s.scores().equals(java.util.List.of(2, 0, 3)), "먼저 맞힌 사람 3점, 다음 2점");
        check(c2.steps().size() == 14 && c2.inMs() == Shell.REVEAL_MS, "2라운드");
        long[] later = {0};
        Shell slow = new Shell(3, 1, 12, 1, () -> later[0], new java.util.Random(3));
        later[0] = slow.deadline() - Shell.PICK_MS;
        slow.place(0, 0);
        slow.place(1, 0);
        check(slow.playing(), "한 명이 아직 안 고름");
        slow.resign(2);
        check(!slow.playing(), "안 고른 마지막 사람이 나가면 기다리지 않고 공개");
        Shell many = new Shell(1, 10, 30, 1, () -> 0L, new java.util.Random(5));
        for (int n : new int[] {3, 6, 12, 20, 30}) {
            Shell all = new Shell(1, 30, n, 1 + n % 3, () -> 0L, new java.util.Random(n));
            boolean fakes = false;
            for (int r = 1; r < 30; r++) {
                var steps = all.cups().steps();
                for (Shell.Step st : steps) {
                    var who = java.util.stream.Stream.concat(st.swap().stream(), st.fake().stream()).flatMap(java.util.List::stream).toList();
                    check(who.stream().distinct().count() == who.size() && !who.isEmpty(), "한 번에 한 무리에만");
                    check(who.size() <= Math.max(2, n * 2 / 3), n + "마리 " + r + "라운드에 움직이는 수: " + who.size());
                    check(st.moveMs() >= 400, "너무 빠르지 않게: " + st.moveMs());
                    fakes |= !st.fake().isEmpty();
                }
                int cols = (int) Math.ceil(Math.sqrt(n * 1.9)), last = -9;
                for (int i = 0; i < steps.size(); i++) {
                    long far = java.util.stream.Stream.concat(steps.get(i).swap().stream(), steps.get(i).fake().stream()).filter(g -> g.size() == 2
                            && Math.hypot(g.get(0) % cols - g.get(1) % cols, 1.3 * (g.get(0) / cols - g.get(1) / cols)) > 4.2).count();
                    if (far == 0) continue;
                    check(far == 1 && i - last >= 2, n + "마리: 멀리 가는 건 한 번에 한 쌍, 잇달아 안 나옴");
                    last = i;
                }
                all.timeOut();
            }
            check(fakes, "페이크도 섞임");
        }
        check(near.cups().steps().stream().allMatch(st -> st.swap().size() + st.fake().size() == 1), "3마리면 한 쌍씩");
        s.timeOut();
        check(!s.playing() && s.winner() == 2 && s.cups().lastPicks().equals(java.util.List.of(java.util.List.of(), java.util.List.of(), java.util.List.of())), "시간 끝나 안 고른 채로 마지막 라운드 끝");

        // 도토리가 여럿이면 그만큼 고른다. 도토리마다 먼저 찾은 순서대로 점수
        long[] t = {0};
        Shell two = new Shell(2, 2, 12, 2, () -> t[0], new java.util.Random(4));
        var hidden = two.finalBalls();
        check(two.cups().balls().size() == 2 && hidden.stream().distinct().count() == 2, "서로 다른 다람쥐 둘에게");
        int x = hidden.get(0), y = hidden.get(1);
        int miss = java.util.stream.IntStream.range(0, 12).filter(i -> !hidden.contains(i)).findFirst().orElseThrow();
        t[0] = two.deadline() - Shell.PICK_MS;
        two.place(0, x);
        two.place(0, x);
        two.place(1, y);
        two.place(1, x);
        two.place(1, miss);
        check(two.cups().round() == 1 && two.cups().picked().equals(java.util.List.of(false, true)), "같은 다람쥐는 한 번만, 둘 다 골라야 끝");
        two.place(0, miss);
        Shell.Cups done = two.cups();
        check(done.round() == 2 && done.lastBalls().equals(hidden)
                && done.lastPicks().equals(java.util.List.of(java.util.List.of(x, miss), java.util.List.of(y, x)))
                && done.lastGains().equals(java.util.List.of(java.util.List.of(3, 0), java.util.List.of(3, 2)))
                && two.scores().equals(java.util.List.of(3, 5)), "도토리마다 3점, 2점");
        Room acorns = new Room(17, "도토리", GameType.SHELL);
        acorns.enter("a", "가", false);
        rejects(() -> acorns.changeRules("a", new Rules(false, false, false, 30, 3, false, 5, 90, 3, 50, 12, 0, 1, false, Quiz.ALL, false, false, 10, 4, 15, false)), "도토리는 1~3개");
        acorns.changeRules("a", new Rules(false, false, false, 30, 3, false, 5, 90, 3, 50, 12, 0, 1, false, Quiz.ALL, false, false, 10, 3, 15, false));
        acorns.start("a");
        check(acorns.view("a").cups().balls().size() == 3, "규칙대로 세 개");
    }

    private static void checkTerritory() {
        int vw = Territory.VW;
        java.util.function.BiFunction<Integer, Integer, Integer> v = (x, y) -> y * vw + x;
        // keys: 누를 방향, 숫자만큼 틱. {2, 3}이면 아래를 누르고 3틱
        java.util.function.BiConsumer<Territory, int[][]> play = (game, keys) -> {
            for (int[] k : keys) {
                game.place(0, k[0]);
                for (int i = 0; i < k[1]; i++) game.tick();
            }
        };
        // 위쪽 벽 (5,0)에서 안쪽으로. 움직이는 대로 선이 그어진다
        Territory t = new Territory(1, new int[][] {{5, 0, 2}}, new java.util.Random(1));
        check(t.scores().equals(java.util.List.of(0)), "땅 없이 시작");
        play.accept(t, new int[][] {{2, 3}});
        check(t.lines().get(0).equals(java.util.List.of(v.apply(5, 0), v.apply(5, 1), v.apply(5, 2), v.apply(5, 3))), "시작하면 안쪽으로 선을 그으며 간다");
        play.accept(t, new int[][] {{1, 4}, {0, 3}});
        check(t.scores().get(0) == 0 && t.lines().get(0).size() == 11, "벽에 닿기만 해서는 내 땅이 아님");
        play.accept(t, new int[][] {{3, 3}});
        check(t.scores().get(0) == 0, "테두리도 끝까지 그어야 함");
        t.tick();
        check(t.scores().get(0) == 12 && t.lines().get(0).isEmpty(), "테두리까지 그어 한 바퀴를 완성하면 내 땅: " + t.scores());
        for (int i = 0; i < 100; i++) t.tick();
        check(t.lines().get(0).isEmpty() && t.scores().get(0) == 12, "안 누르면 내 땅 가장자리만 돈다");
        // 내 땅에서 나가 내 땅으로 돌아오면 그 사이가 내 땅
        Territory grow = new Territory(1, new int[][] {{5, 0, 2}}, new java.util.Random(1));
        play.accept(grow, new int[][] {{2, 3}, {1, 4}, {0, 3}, {3, 4}, {2, 3}, {1, 1}});
        play.accept(grow, new int[][] {{2, 2}, {1, 2}, {0, 2}});
        check(grow.scores().get(0) == 12 + 4 && grow.lines().get(0).isEmpty(), "내 땅에 닿으면 둘러싼 곳이 내 땅: " + grow.scores());
        // 판 안쪽에서 내 선에 닿아도 한 바퀴. 꼬리는 지워진다
        Territory knot = new Territory(1, new int[][] {{5, 0, 2}}, new java.util.Random(1));
        play.accept(knot, new int[][] {{2, 8}, {1, 3}, {0, 3}, {3, 3}});
        check(knot.scores().get(0) == 9 && knot.lines().get(0).isEmpty() && knot.moves().get(0).equals(v.apply(5, 5)), "내 선에 닿으면 고리 안이 내 땅: " + knot.scores());
        // 벽에 막히면 멈추지 않고 꺾는다
        Territory wall = new Territory(1, new int[][] {{5, 0, 2}}, new java.util.Random(1));
        for (int i = 0; i < 22; i++) wall.tick();
        check(wall.moves().get(0).equals(v.apply(3, 20)) && wall.lines().get(0).size() == 23, "벽에 막히면 오른쪽으로 꺾어 계속 긋는다");
        Territory back = new Territory(1, new int[][] {{15, 20, 0}}, new java.util.Random(1));
        play.accept(back, new int[][] {{0, 4}, {3, 5}, {2, 4 + 5}});
        check(back.scores().get(0) == 20, "벽에 닿으면 출발점 쪽으로 꺾어 저절로 완성된다: " + back.scores());
        // 내 땅 가장자리에서 가던 쪽을 누르면 모퉁이에서 돌지 않고 곧장 나간다
        int[][] box = {{2, 3}, {1, 4}, {0, 3}, {3, 4}, {2, 1}}; // (5,0)~(9,3)을 두르고 왼쪽 변 (5,1)까지
        Territory straight = new Territory(1, new int[][] {{5, 0, 2}}, new java.util.Random(1));
        play.accept(straight, box);
        play.accept(straight, new int[][] {{2, 3}});
        check(straight.lines().get(0).equals(java.util.List.of(v.apply(5, 3), v.apply(5, 4))), "가던 쪽을 누르면 모퉁이에서 곧장 나간다: " + straight.moves());
        Territory change = new Territory(1, new int[][] {{5, 0, 2}}, new java.util.Random(1));
        play.accept(change, box);
        change.place(0, 2);
        play.accept(change, new int[][] {{3, 1}});
        check(change.moves().get(0).equals(v.apply(4, 1)), "그사이 다른 쪽을 누르면 그쪽으로");
        // 모퉁이를 막 지나서 눌러도(LATE) 그 모퉁이에서 꺾인다
        Territory late = new Territory(1, new int[][] {{5, 0, 2}}, new java.util.Random(1));
        play.accept(late, new int[][] {{2, 3}});
        late.place(0, Territory.LATE + 1);
        check(late.lines().get(0).equals(java.util.List.of(v.apply(5, 0), v.apply(5, 1), v.apply(5, 2), v.apply(6, 2))), "늦게 눌러도 지나온 모퉁이에서 꺾는다: " + late.lines());
        late.place(0, Territory.LATE + 2);
        check(late.moves().get(0).equals(v.apply(6, 2)), "한 틱에 한 번만 무른다");
        late.tick();
        check(late.moves().get(0).equals(v.apply(6, 3)), "무르지 못하면 다음 모퉁이에서");
        late.place(0, Territory.LATE + 3);
        check(late.moves().get(0).equals(v.apply(6, 3)), "직접 꺾은 걸음은 무르지 않는다");
        late.tick();
        check(late.moves().get(0).equals(v.apply(5, 3)), "그 대신 다음 모퉁이에서 꺾인다");
        Territory turned = new Territory(1, new int[][] {{5, 0, 2}}, new java.util.Random(1));
        play.accept(turned, new int[][] {{2, 21}});
        turned.place(0, Territory.LATE);
        check(turned.moves().get(0).equals(v.apply(4, 20)), "선을 긋는 중에는 늦게 눌러도 뒤로 못 돈다");
        turned.place(0, Territory.LATE + 1);
        check(turned.moves().get(0).equals(v.apply(6, 20)), "벽에서 저절로 꺾인 것도 무르고 누른 쪽으로: " + turned.moves());
        Territory corner = new Territory(1, new int[][] {{5, 0, 2}}, new java.util.Random(1));
        play.accept(corner, box);
        for (int i = 0; i < 3; i++) corner.tick(); // 모퉁이 (5,3)을 돌아 (6,3)
        corner.place(0, Territory.LATE + 2);
        check(corner.lines().get(0).equals(java.util.List.of(v.apply(5, 3), v.apply(5, 4))), "땅 모퉁이를 막 돌았어도 곧장 나간다: " + corner.moves());
        Territory closed = new Territory(1, new int[][] {{5, 0, 2}}, new java.util.Random(1));
        play.accept(closed, new int[][] {{2, 3}, {1, 4}, {0, 3}, {3, 4}});
        closed.place(0, Territory.LATE + 2);
        check(closed.moves().get(0).equals(v.apply(5, 0)) && closed.scores().get(0) == 12, "땅을 완성한 걸음은 무르지 않는다");
        // 남의 땅도 먹는다: 1번의 2x2 땅을 0번이 둘러싼다
        Territory eat = new Territory(3, new int[][] {{5, 0, 2}, {8, 0, 2}, {30, 10, 2}}, new java.util.Random(1));
        int[][] small = {{2, 2}, {1, 2}, {0, 2}, {3, 2}};
        for (int[] k : small) { eat.place(1, k[0]); eat.tick(); eat.tick(); }
        check(eat.scores().get(1) == 4, "1번 땅: " + eat.scores());
        eat.resign(1);
        play.accept(eat, new int[][] {{1, 8}, {0, 8}, {3, 8}});
        check(eat.scores().equals(java.util.List.of(64, 0, 0)), "둘러싸면 남의 땅도 내 땅: " + eat.scores());
        // 선 끊기: 0번이 아래로 긋는 선을 1번이 왼쪽에서 밟는다
        Territory cut = new Territory(3, new int[][] {{3, 0, 2}, {0, 2, 1}, {30, 10, 2}}, new java.util.Random(3));
        cut.tick(); cut.tick(); cut.tick();
        int at = cut.moves().get(0), x = at % vw, y = at / vw;
        check(cut.lines().get(0).equals(java.util.List.of(at)) && (x == 0 || y == 0 || x == Territory.W || y == Territory.H) && cut.lines().get(1).size() == 4,
                "선을 밟히면 지워지고, 땅이 없으면 테두리에서 다시: " + x + "," + y);
        cut.resign(1);
        check(cut.moves().get(1) == -1 && cut.lines().get(1).isEmpty() && cut.playing(), "나가면 판에서 빠지고 게임은 계속");
        cut.tick();
        check(cut.moves().get(1) == -1, "나간 사람은 안 움직임");
        cut.resign(2);
        check(!cut.playing() && cut.winner() == 0, "한 명만 남으면 승리");
        // 시작 자리: 판 테두리 아무 데나, 서로 떨어져서, 첫 틱부터 테두리를 따라
        java.util.Set<Integer> starts = new java.util.HashSet<>();
        for (int i = 0; i < 2000; i++) {
            Territory fresh = new Territory(2 + i % 5);
            java.util.List<Integer> s = fresh.moves();
            starts.addAll(s);
            for (int m : s) {
                check(m % vw == 0 || m % vw == Territory.W || m / vw == 0 || m / vw == Territory.H, "테두리에서 시작");
                for (int n : s) check(m == n || Math.abs(m % vw - n % vw) + Math.abs(m / vw - n / vw) >= 3, "붙어서 시작하지 않음");
            }
            check(new java.util.HashSet<>(s).size() == s.size(), "같은 곳에서 시작하지 않음");
            fresh.tick();
            check(fresh.moves().stream().noneMatch(m -> m % vw == 0 || m % vw == Territory.W || m / vw == 0 || m / vw == Territory.H), "첫걸음은 판 안쪽으로");
        }
        check(starts.size() == 2 * (Territory.W + Territory.H) - 4, "모서리 빼고 테두리 모든 곳이 나옴: " + starts.size());
        // 여섯이 마구 눌러도: 한 칸씩만 움직이고(다시 나올 때 빼고), 점수는 판을 넘지 않고, 멈추지 않는다
        java.util.Random keys = new java.util.Random(7);
        Territory wild = new Territory(6);
        int[] still = new int[6];
        for (int i = 0; i < 5000; i++) {
            for (int p = 0; p < 6; p++) if (keys.nextInt(5) == 0) wild.place(p, keys.nextInt(8));
            java.util.List<Integer> was = wild.moves();
            wild.tick();
            for (int p = 0; p < 6; p++) {
                still[p] = was.get(p).equals(wild.moves().get(p)) ? still[p] + 1 : 0;
                check(still[p] < 3, "멈추지 않음");
                java.util.List<Integer> line = wild.lines().get(p);
                check(line.isEmpty() || line.get(line.size() - 1).equals(wild.moves().get(p)) && new java.util.HashSet<>(line).size() == line.size(), "선 끝이 말, 겹치지 않음");
            }
        }
        // 빼앗겼던 구멍을 메워도 제 땅 속에 갇히지 않는다: 선을 긋지 않는 말은 늘 내 땅 가장자리에 있다
        for (int seed = 0; seed < 300; seed++) {
            java.util.Random press = new java.util.Random(seed);
            Territory held = new Territory(3, new int[][] {{3, 0, 2}, {0, 9, 1}, {25, 0, 2}}, new java.util.Random(seed)); // 고치기 전에는 시드 120, 241, 290에서 갇혔다
            for (int i = 0; i < 600; i++) {
                for (int p = 0; p < 3; p++) if (press.nextInt(4) == 0) held.place(p, press.nextInt(8));
                held.tick();
                int[] land = held.board();
                for (int p = 0; p < 3; p++) {
                    if (!held.lines().get(p).isEmpty()) continue;
                    int px = held.moves().get(p) % vw, py = held.moves().get(p) / vw, own = 0;
                    for (int[] d : new int[][] {{-1, -1}, {0, -1}, {-1, 0}, {0, 0}}) {
                        int cx = px + d[0], cy = py + d[1];
                        if (cx >= 0 && cy >= 0 && cx < Territory.W && cy < Territory.H && land[cy * Territory.W + cx] == p + 1) own++;
                    }
                    check(own > 0 && own < 4, "내 땅 가장자리에 있음: " + own);
                }
            }
        }
        check(wild.scores().stream().mapToInt(n -> n).sum() <= Territory.CELLS && wild.scores().stream().anyMatch(n -> n > 0), "점수: " + wild.scores());
        Room room = new Room(9, "땅", GameType.TERRITORY);
        room.enter("a", "철수", false);
        rejects(() -> room.start("a"), "땅따먹기는 2명부터");
        room.enter("b", "영희", false);
        go(room, "a");
        check(room.tick() && room.view("a").board().length == Territory.CELLS && room.view("a").lines().size() == 2, "방에서 틱");
    }

    private static void checkArrows() {
        Arrows a = new Arrows(2, new int[] {0, 1, 2});
        check(a.turn() == -1 && a.timed() && a.moves().equals(java.util.List.of(0, 0)), "모두 동시에, 처음 위치 0");
        a.place(0, 0 * 4 + 0);
        a.place(0, 0 * 4 + 0);
        check(a.moves().get(0) == 1 && a.scores().get(0) == 1, "맞으면 +1 다음 칸, 지난 위치의 중복 입력은 무시");
        a.place(0, 1 * 4 + 3);
        check(a.moves().get(0) == 1 && a.scores().get(0) == 0, "틀리면 -1, 그 자리");
        a.place(1, 0 * 4 + 2);
        check(a.scores().equals(java.util.List.of(0, -1)), "점수는 음수도 됨");
        a.place(0, 1 * 4 + 1); a.place(0, 2 * 4 + 2); a.place(0, 3 * 4 + 0);
        check(a.moves().get(0) == 4 && a.scores().get(0) == 3, "줄 끝나면 처음부터 다시");
        a.timeOut();
        check(!a.playing() && a.winner() == 0, "시간 끝, 점수 높은 사람 승");
        Arrows tie = new Arrows(2, new int[] {0});
        tie.resign(1);
        check(!tie.playing() && tie.winner() == 0, "한 명 남으면 0점이어도 승리");
        check(java.util.Arrays.stream(new Arrows(1, true).board()).distinct().sorted().boxed().toList().equals(java.util.List.of(1, 3)), "좌우만");
        check(java.util.Arrays.stream(new Arrows(1, false).board()).distinct().count() == 4, "상하좌우");
        Room room = new Room(9, "화살표", GameType.ARROWS);
        room.enter("a", "철수", false);
        go(room, "a");
        long left = room.deadline() - System.currentTimeMillis();
        check(left > 89_000 && left <= 90_000, "시간은 drawSeconds 한 번: " + left);
        room.place("a", 0 * 4 + room.view("a").board()[0]);
        check(room.deadline() - System.currentTimeMillis() <= left, "눌러도 시간은 그대로");
    }

    private static void checkSolo() {
        for (GameType type : new GameType[] {GameType.TYPING, GameType.MATH, GameType.BASEBALL, GameType.UPDOWN, GameType.SUM10, GameType.REACTION, GameType.ARROWS, GameType.SHELL, GameType.COLORMIX, GameType.TENSEC, GameType.BLACKJACK}) {
            Room room = new Room(9, "혼자", type);
            room.enter("a", "철수", false);
            go(room, "a");
            check(room.playing(), "혼자 시작: " + type);
        }
        Typing t = Typing.sentences(1, 2);
        t.typed(0);
        t.typed(0);
        check(!t.playing() && t.winner() == 0, "혼자 타자 대결, 목표 점수에 닿으면 끝");
    }

    private static void checkReaction() {
        long[] now = {1_000};
        Reaction r = new Reaction(2, 2, () -> now[0]);
        Reaction.Target t = r.target();
        check(r.turn() == -1 && r.timed() && t.round() == 1, "모두 동시에, 1라운드");
        check(t.inMs() >= 1_500 && t.inMs() <= 4_000, "1.5~4초 뒤에 뜸: " + t.inMs());
        check(t.x() >= t.size() / 2 && t.x() <= 1 - t.size() / 2, "표적이 판 안에");
        r.place(0, t.round());
        check(r.scores().equals(java.util.List.of(0, 0)) && r.target().round() == 1, "뜨기 전에 온 맞힘은 무시, 아웃도 없음");
        now[0] += t.inMs() + 250;
        r.place(1, t.round());
        check(r.scores().equals(java.util.List.of(0, 1)) && r.results().equals(java.util.List.of("250"))
                && r.movers().equals(java.util.List.of(1)), "뜬 뒤 먼저 누른 사람 1점, 반응 시간 기록");
        r.place(0, t.round());
        check(r.scores().equals(java.util.List.of(0, 1)) && r.target().round() == 2, "지난 라운드 클릭은 무시");
        for (int n = 0; n < 200; n++) {
            Reaction.Target any = new Reaction(1, 5, () -> now[0]).target();
            check(any.size() >= Reaction.MIN_SIZE && any.size() <= Reaction.MAX_SIZE
                    && any.y() >= any.size() * Reaction.ASPECT / 2 && any.y() <= 1 - any.size() * Reaction.ASPECT / 2, "크기는 무작위, 판 안에");
        }
        r.timeOut();
        r.timeOut();
        check(r.playing() && r.movers().get(1) == -1, "아무도 안 누른 라운드 2번까지는 계속");
        r.timeOut();
        check(!r.playing() && r.winner() == 1 && r.target() == null, "3번 이어지면 점수로 끝");
        rejects(() -> r.place(0, 4), "끝난 게임");

        Reaction solo = new Reaction(1, 1, () -> now[0]);
        now[0] += solo.target().inMs();
        solo.place(0, solo.target().round());
        check(!solo.playing() && solo.winner() == 0, "혼자, 목표 점수");

        Reaction pair = new Reaction(2, 5, () -> now[0]);
        pair.resign(0);
        check(!pair.playing() && pair.winner() == 1, "둘이 하다 한 명 나가면 남은 사람이 이김");

        Room room = new Room(8, "반응", GameType.REACTION);
        room.enter("a", "철수", false);
        go(room, "a");
        long deadline = room.deadline();
        check(room.playing() && room.view("a").reaction() != null && deadline > System.currentTimeMillis(), "혼자 시작");
        room.timeOut();
        long second = room.deadline();
        room.timeOut();
        // 표적이 뜨는 시각은 무작위라 한 번은 우연히 같을 수 있어 두 번 본다
        check(room.view("a").reaction().round() == 3 && (second != deadline || room.deadline() != deadline), "라운드마다 시간이 새로");
    }

    /** 끝난 뒤 보여줄 사각형: 합 10, 숫자에 딱 맞음, 서로 안 겹침, 남은 칸에 합 10 사각형이 더 없음 */
    private static void checkMissedBoxes(int[] board, java.util.List<Integer> boxes, String what) {
        int w = SumTen.W, h = SumTen.H, c = SumTen.CELLS;
        boolean[] taken = new boolean[c];
        for (int m : boxes) {
            int x1 = m / c % w, y1 = m / c / w, x2 = m % c % w, y2 = m % c / w, sum = 0;
            boolean l = false, r = false, t = false, b = false;
            for (int y = y1; y <= y2; y++) for (int x = x1; x <= x2; x++) {
                check(!taken[y * w + x], "겹침: " + what);
                taken[y * w + x] = true;
                sum += board[y * w + x];
            }
            for (int y = y1; y <= y2; y++) { l |= board[y * w + x1] > 0; r |= board[y * w + x2] > 0; }
            for (int x = x1; x <= x2; x++) { t |= board[y1 * w + x] > 0; b |= board[y2 * w + x] > 0; }
            check(sum == 10 && l && r && t && b, "합 10, 숫자에 딱 맞음: " + what);
        }
        // 고른 칸을 빼고 남은 칸만으로 된(숫자에 딱 맞는) 합 10 사각형이 없어야 한다
        for (int y1 = 0; y1 < h; y1++) for (int y2 = y1; y2 < h; y2++)
            for (int x1 = 0; x1 < w; x1++) for (int x2 = x1; x2 < w; x2++) {
                int sum = 0;
                boolean free = true;
                for (int y = y1; y <= y2; y++) for (int x = x1; x <= x2; x++) {
                    sum += board[y * w + x];
                    free &= !taken[y * w + x];
                }
                check(!(free && sum == 10), "더 고를 수 있는 사각형이 남음: " + what);
            }
    }

    /** 판에서 합이 10인 사각형 하나를 수(from * CELLS + to)로 */
    private static int findTen(int[] board) {
        int w = SumTen.W, h = SumTen.H;
        for (int y1 = 0; y1 < h; y1++) for (int x1 = 0; x1 < w; x1++)
            for (int y2 = y1; y2 < h; y2++) for (int x2 = x1; x2 < w; x2++) {
                int sum = 0;
                for (int y = y1; y <= y2; y++) for (int x = x1; x <= x2; x++) sum += board[y * w + x];
                if (sum == 10) return (y1 * w + x1) * SumTen.CELLS + y2 * w + x2;
            }
        throw new AssertionError("새 판에 합 10이 없음");
    }

    private static void checkTyping() {
        check(java.util.Set.of(Typing.SENTENCES).size() == Typing.SENTENCES.length, "문장 중복 없음"); // Set.of는 중복이면 예외
        for (String line : Typing.SENTENCES) {
            check(line.matches("[가-힣0-9]+( [가-힣0-9]+)*"), "문장부호·겹친 공백 없음: " + line);
        }
        Typing t = new Typing(3, 2, java.util.List.of("티끌 모아 태산", "등잔 밑이 어둡다"));
        check(t.turn() == -1 && t.timed(), "모두 동시에, 라운드 시간 제한");
        check(t.prompt().replace(String.valueOf(Typing.HIDDEN), "").equals("티끌 모아 태산"), "보여주는 문장은 숨은 문자만 빼면 같음");
        check(t.pasted(t.prompt()) && !t.pasted("티끌 모아 태산"), "복사해서 붙여넣으면 알아챔");
        check(t.isAnswer(1, "  티끌  모아 태산 ") && !t.isAnswer(1, "티끌 모아 태싼") && !t.isAnswer(1, "티끌모아 태산")
                && !t.isAnswer(-1, "티끌 모아 태산"), "공백 정리만 봐주고 오타·붙여쓰기는 안 됨, 관전자 안 됨");
        t.typed(1);
        check(t.scores().equals(java.util.List.of(0, 1, 0)) && "티끌 모아 태산".equals(t.answer())
                && t.sentence().equals("등잔 밑이 어둡다"), "먼저 치면 1점, 다음 문장");
        t.timeOut();
        t.timeOut();
        check(t.playing() && t.moves().equals(java.util.List.of(1, -1, -1)) && t.sentence().equals("등잔 밑이 어둡다"),
                "시간 끝나면 0점, 문장이 모자라면 처음부터");
        t.typed(0);
        t.timeOut();
        t.timeOut();
        check(t.playing(), "누가 치면 빈 라운드 수를 다시 셈");
        t.resign(2);
        check(t.playing() && !t.isAnswer(2, t.sentence()), "나간 사람은 못 침");
        t.typed(1);
        check(!t.playing() && t.winner() == 1 && t.prompt() == null, "목표 점수에 먼저 닿으면 승리");
        Typing idle = new Typing(2, 5, java.util.List.of("별"));
        idle.typed(0);
        for (int i = 0; i < Typing.IDLE_LIMIT; i++) idle.timeOut();
        check(!idle.playing() && idle.winner() == 0, "아무도 안 치는 라운드가 이어지면 그때 점수로 끝");
        Typing two = Typing.sentences(2, 5);
        two.resign(0);
        check(!two.playing() && two.winner() == 1, "두 명 미만이면 끝, 남은 사람 승리");
        Typing leaver = new Typing(3, 5, java.util.List.of("별"));
        leaver.typed(0);
        leaver.resign(0);
        leaver.resign(1);
        check(!leaver.playing() && leaver.winner() == 2, "앞서다 나가도 나간 사람은 못 이김");

        Room room = new Room(1, "방", GameType.TYPING);
        room.enter("a", "가", false);
        room.enter("b", "나", false);
        room.enter("c", "관전", true);
        room.changeRules("a", new Rules(false, false, false, 30, 3, false, 1, 20, 3, 50, 12, 0, 1, false, Quiz.ALL, false, false, 10, 1, 15, false)); // 목표 1점
        go(room, "a");
        check(room.deadline() - System.currentTimeMillis() > 15_000 && room.view("c").turn() == -1, "라운드 시간 설정을 씀");
        String sentence = room.currentWord();
        check(room.view("c").prompt().equals(room.view("a").prompt()), "관전자도 같은 문장을 봄");
        rejects(() -> room.typedSentence("b", room.view("b").prompt()), "붙여넣기 거절");
        check(!room.typedSentence("c", sentence) && !room.typedSentence("b", sentence + "ㅋ") && room.typedSentence("b", sentence),
                "관전자·오타는 아님");
        room.guessed("b");
        check(!room.playing() && "나".equals(room.winner()) && room.deadline() == 0, "목표 점수를 먼저 채우면 승리");
    }

    private static void checkBingo() {
        int[] plain = java.util.stream.IntStream.rangeClosed(1, 25).toArray(); // 1 2 3 4 5 / 6 7 8 9 10 / ...
        int[] flipped = java.util.stream.IntStream.rangeClosed(1, 25).map(n -> 26 - n).toArray(); // 25 24 ... 1
        Bingo b = new Bingo(1, new int[][] {plain, flipped, plain.clone()});
        check(b.turn() == -1 && !b.timed(), "준비 단계에는 차례와 시간 제한이 없음");
        rejects(() -> b.place(0, 3), "준비 전에는 못 부름");
        b.place(0, Bingo.READY);
        rejects(() -> b.place(0, Bingo.SHUFFLE), "준비하면 못 섞음");
        b.place(1, Bingo.READY);
        check(b.turn() == -1, "모두 준비해야 시작");
        b.place(2, Bingo.SHUFFLE);
        b.place(2, Bingo.READY);
        check(b.turn() == 0 && b.timed(), "모두 준비하면 첫 자리부터 부름");
        rejects(() -> b.place(1, 0), "차례가 아님");
        b.place(0, 0); // 0번 판의 첫 칸 = 1
        rejects(() -> b.place(1, 24), "1번 판의 마지막 칸도 1 — 이미 부른 숫자");
        check(b.moves().equals(java.util.List.of(1)) && b.turn() == 1, "부른 숫자 기록, 다음 차례");
        b.place(1, 23); // 2
        int[] third = b.boardFor(2); // 2번 판은 섞였으니 아직 안 부른 칸을 찾는다
        b.place(2, java.util.stream.IntStream.range(0, 25).filter(c -> third[c] > 2).findFirst().getAsInt());
        b.resign(2);
        check(b.playing() && b.scores().size() == 3, "셋 중 하나가 빠져도 계속");
        // 0번(plain)의 첫 줄 1~5를 채운다. 이미 부른 숫자는 건너뛴다
        while (b.playing()) {
            int caller = b.turn();
            int[] mine = b.boardFor(caller);
            int cell = -1;
            for (int c = 0; c < 25 && cell < 0; c++) {
                if (!b.moves().contains(mine[c]) && (caller != 0 || mine[c] <= 5)) cell = c;
            }
            if (caller == 1) { // 1번은 0번에게 도움이 안 되는 큰 숫자를 부른다
                for (int c = 0; c < 25; c++) if (!b.moves().contains(mine[c])) { cell = c; break; }
            }
            b.place(caller, cell);
        }
        check(b.winner() != null && b.scores().get(b.winner()) >= 1, "목표 줄을 먼저 만든 사람 승리");

        Bingo both = new Bingo(1, new int[][] {plain, plain.clone()});
        both.place(0, Bingo.READY);
        both.place(1, Bingo.READY);
        for (int i = 0; i < 5; i++) both.place(both.turn(), i);
        check(both.winner() == 0, "같은 숫자로 둘이 동시에 줄을 만들면 부른 사람이 이김 (5번째는 0번이 부름)");

        Bingo late = new Bingo(1, new int[][] {plain, plain.clone(), plain.clone()});
        for (int p = 0; p < 3; p++) late.place(p, Bingo.READY);
        late.place(0, 0);
        late.place(1, 1);
        late.place(2, 2);
        late.place(0, 3);
        late.resign(1);
        late.place(2, 4); // 2번이 5를 불러 0번과 2번이 동시에 완성 — 부른 2번 승리
        check(late.winner() == 2, "부른 사람 우선");

        Bingo timeout = new Bingo(3, new int[][] {plain, flipped});
        timeout.place(0, Bingo.READY);
        timeout.place(1, Bingo.READY);
        timeout.timeOut();
        check(timeout.moves().size() == 1 && timeout.turn() == 1 && timeout.playing(), "시간 초과면 대신 불러주고 빠지지 않음");
        Bingo leave = new Bingo(3, new int[][] {plain, flipped});
        leave.place(0, Bingo.READY);
        leave.resign(1);
        check(!leave.playing() && leave.winner() == 0, "한 명만 남으면 그 사람 승리");

        Bingo wide = new Bingo(2, 3, 50);
        for (int p = 0; p < 2; p++) {
            int[] board = wide.boardFor(p);
            check(java.util.Arrays.stream(board).distinct().count() == 25
                    && java.util.Arrays.stream(board).allMatch(n -> n >= 1 && n <= 50), "1~50 중 서로 다른 25개");
        }
        wide.place(0, Bingo.READY);
        wide.place(1, Bingo.READY);
        for (int i = 0; i < 10; i++) {
            int caller = wide.turn();
            java.util.List<Integer> mine = java.util.Arrays.stream(wide.boardFor(caller)).boxed().toList();
            wide.timeOut();
            check(mine.contains(wide.moves().get(wide.moves().size() - 1)), "시간 초과면 내 판의 숫자를 대신 부름");
        }
        Room badRange = new Room(9, "방", GameType.BINGO);
        badRange.enter("a", "가", false);
        rejects(() -> badRange.changeRules("a", new Rules(false, false, false, 30, 3, false, 5, 90, 3, 40, 12, 0, 1, false, Quiz.ALL, false, false, 10, 1, 15, false)), "없는 숫자 범위");

        Room room = new Room(1, "방", GameType.BINGO);
        room.enter("a", "가", false);
        room.enter("b", "나", false);
        room.enter("c", "관전", true);
        go(room, "a");
        check(room.deadline() == 0 && room.view("a").board().length == 25 && room.view("c").board().length == 0
                && !java.util.Arrays.equals(room.view("a").board(), room.view("b").board()), "자기 판만 보임, 준비 중엔 시간 제한 없음");
        room.place("a", Bingo.READY);
        room.place("b", Bingo.READY);
        check(room.deadline() > 0 && room.view("a").ready().equals(java.util.List.of(true, true)), "모두 준비하면 시간 제한 시작");
    }

    private static void rejects(Runnable action, String what) {
        try {
            action.run();
        } catch (IllegalArgumentException e) {
            return;
        }
        throw new AssertionError("거절해야 함: " + what);
    }

    /** 방장 말고 앉은 사람이 모두 준비하고 시작한다 */
    private static void go(Room room, String host) {
        for (String s : room.sessions()) {
            if (!s.equals(host) && room.view(s).me() >= 0) room.setReady(s, true);
        }
        room.start(host);
    }

    private static void checkPassHost() {
        Room room = new Room(9, "위임", GameType.OMOK);
        room.enter("a", "가", false);
        room.enter("b", "나", false);
        room.enter("c", "다", true);
        room.setReady("b", true);
        rejects(() -> room.passHost("b", 0), "방장만 넘김");
        rejects(() -> room.passHost("a", 0), "자기에게는 못 넘김");
        rejects(() -> room.passHost("a", 2), "없는 자리");
        room.disconnect("b");
        rejects(() -> room.passHost("a", 1), "끊긴 사람에게는 못 넘김");
        room.resume("b", "b2", "나");
        room.passHost("a", 1);
        check(room.view("b2").isHost() && !room.view("a").isHost() && !room.view("b2").standby().get(1), "방장이 바뀌고 준비는 풀림");
        rejects(() -> room.start("a"), "넘긴 뒤에는 시작 못 함");
        go(room, "b2");
        rejects(() -> room.passHost("b2", 0), "게임 중에는 못 넘김");
    }

    private static void checkReady() {
        Room room = new Room(9, "준비", GameType.OMOK);
        room.enter("a", "가", false);
        room.enter("b", "나", false);
        rejects(() -> room.start("a"), "준비 안 하면 시작 못 함");
        rejects(() -> room.setReady("a", true), "방장은 준비하지 않음");
        room.setReady("b", true);
        check(room.view("a").standby().equals(java.util.List.of(false, true)), "준비가 보임");
        room.changeRules("a", Rules.DEFAULT);
        room.changeGame("a", GameType.BINGO);
        room.enter("c", "다", false);
        room.setReady("c", true);
        room.changeGame("a", GameType.OMOK);
        check(room.view("a").standby().equals(java.util.List.of(false, true)), "규칙이나 게임이 바뀌어도 준비는 그대로");
        room.changeGame("a", GameType.BINGO);
        room.moveTo("c", 2);
        check(!room.view("a").standby().get(2), "자리가 줄어 관전으로 간 사람은 준비가 풀림");
        room.leave("c");
        room.changeGame("a", GameType.OMOK);
        room.start("a");
        check(room.playing() && !room.view("a").standby().contains(true), "시작하면 준비가 풀림");

        Room wait = new Room(10, "대기", GameType.TOWER);
        wait.enter("a", "가", false);
        wait.enter("b", "나", false);
        wait.enter("c", "다", false);
        wait.setReady("c", true);
        rejects(() -> wait.bench("b", 2), "방장만 옮김");
        rejects(() -> wait.bench("a", 0), "방장은 못 옮김");
        rejects(() -> wait.bench("a", 2), "준비한 사람은 못 옮김");
        wait.bench("a", 1);
        check(wait.view("b").me() == -1 && wait.nameAt(1) == null, "준비 안 한 사람을 관전으로");
        wait.start("a");
        check(wait.playing(), "남은 사람이 모두 준비했으니 시작");

        // 방장이 시작하지 않으면 준비한 사람에게 넘어간다. 언제부터 재는지
        Room idle = new Room(11, "방치", GameType.OMOK);
        idle.enter("h", "방장", true);
        idle.enter("a", "가", false);
        idle.settle();
        check(idle.hostBy() == 0 && idle.view("a").hostMs() == null, "준비한 사람이 없으면 재지 않음");
        idle.enter("b", "나", false);
        idle.setReady("a", true);
        idle.settle();
        long by = idle.hostBy();
        check(by > System.currentTimeMillis() + Room.HOST_MS - 5_000, "준비한 사람이 기다리면 잰다");
        long left = idle.view("a").hostMs();
        check(Room.HOST_MS == 60_000 && left > 55_000 && left <= 60_000, "남은 시간은 1분부터 화면에 보낸다");
        idle.settle();
        check(idle.hostBy() == by, "이미 재고 있으면 그대로");
        idle.changeRules("h", Rules.DEFAULT);
        check(idle.hostBy() == 0, "방장이 설정을 바꾸면 처음부터 다시");
        idle.disconnect("a");
        idle.settle();
        check(idle.hostBy() == 0, "준비한 사람이 끊겼으면 재지 않음");
        idle.resume("a", "a2", "가");
        idle.settle();
        check(idle.hostBy() != 0, "돌아오면 다시 잰다");
        idle.replaceHost();
        idle.settle();
        check("a2".equals(idle.host()) && idle.view("h").me() == -1 && idle.hostBy() == 0, "준비 안 한 b가 아니라 준비한 a가 방장");
        check(!idle.view("a2").standby().contains(true), "새 방장은 준비가 풀림");
        go(idle, "a2");
        idle.settle();
        check(idle.playing() && idle.hostBy() == 0, "새 방장이 시작");

        Room seatedHost = new Room(12, "앉은 방장", GameType.OMOK);
        seatedHost.enter("a", "가", false);
        seatedHost.enter("b", "나", false);
        seatedHost.settle();
        check(seatedHost.hostBy() == 0, "준비한 사람이 없으면 재지 않음");
        seatedHost.setReady("b", true);
        seatedHost.settle();
        check(seatedHost.hostBy() != 0, "앉아 있는 방장도 잰다");
        seatedHost.replaceHost();
        seatedHost.settle();
        check("b".equals(seatedHost.host()) && seatedHost.view("a").me() == 0 && seatedHost.hostBy() == 0, "준비한 사람이 방장, 전 방장은 자리에 그대로");
        rejects(() -> seatedHost.start("b"), "전 방장도 이제 준비해야 함");
        go(seatedHost, "b");
        check(seatedHost.playing(), "새 방장이 시작");

        // 방장이 관전 중이면 인원이 모자라도 앉은 사람이 모두 준비했을 때 잰다
        Room few = new Room(13, "모자란 방", GameType.OMOK);
        few.enter("h", "방장", true);
        few.enter("a", "가", false);
        few.setReady("a", true);
        few.settle();
        check(few.hostBy() != 0, "관전 중인 방장은 인원이 모자라도 잰다");
        lapse(few);
        few.moveTo("h", 1);
        few.settle();
        check(few.hostBy() > System.currentTimeMillis() + Room.HOST_MS - 5_000, "방장이 앉으면 처음부터 다시");
        few.moveTo("h", -1);
        few.settle();
        few.replaceHost();
        few.settle();
        check("a".equals(few.host()) && few.hostBy() == 0, "준비한 a가 방장");
        few.enter("b", "나", false);
        few.leave("h");
        go(few, "a");
        check(few.playing(), "한 명이 더 앉으면 새 방장이 시작");

        // 방장이 바뀌면 새 방장도 1분을 다 받는다. 지난 방장의 남은 시간을 물려받지 않는다
        Room many = new Room(14, "여럿", GameType.TOWER);
        many.enter("h", "방장", true);
        for (String s : new String[] {"a", "b", "c", "d"}) {
            many.enter(s, s, false);
            many.setReady(s, true);
        }
        many.settle();
        lapse(many);
        many.replaceHost();
        many.settle();
        check(many.hostBy() > System.currentTimeMillis() + 5_000, "시간이 지나 바뀐 방장");
        lapse(many);
        many.passHost(many.host(), many.view(many.host()).me() == 0 ? 1 : 0);
        many.settle();
        check(many.hostBy() > System.currentTimeMillis() + 5_000, "넘겨받은 방장");
        lapse(many);
        many.leave(many.host());
        many.settle();
        check(many.hostBy() > System.currentTimeMillis() + 5_000, "방장이 나가 이어받은 방장");
    }

    /** 방장을 기다리는 시간이 다 된 것으로 만든다 */
    private static void lapse(Room room) {
        try {
            var hostBy = Room.class.getDeclaredField("hostBy");
            hostBy.setAccessible(true);
            hostBy.setLong(room, System.currentTimeMillis());
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void checkFinish() {
        Room room = new Room(11, "예약", GameType.OMOK);
        room.enter("a", "가", false);
        room.enter("b", "나", false);
        room.enter("c", "다", true);
        room.enter("d", "라", true);
        rejects(() -> room.reserve("c", true), "게임 전에는 예약 못 함");
        go(room, "a");
        rejects(() -> room.reserve("c", true), "빈자리가 없으면 예약 못 함");
        room.leave("a");
        room.finish();
        check("b".equals(room.host()), "이긴 사람이 방장");

        Room many = new Room(12, "예약", GameType.ONECARD);
        for (String s : java.util.List.of("a", "b", "c")) many.enter(s, s, false);
        go(many, "a");
        for (String s : java.util.List.of("d", "e", "f", "g")) many.enter(s, s, true);
        rejects(() -> many.reserve("a", true), "앉은 사람은 예약 못 함");
        for (String s : java.util.List.of("d", "e", "f")) many.reserve(s, true);
        rejects(() -> many.reserve("g", true), "빈자리보다 많이는 예약 못 함");
        many.reserve("e", false);
        many.reserve("g", true);
        many.resume("d", "d2", "d");
        many.leave("f");
        many.leave("a");
        many.resign("b");
        check(!many.playing(), "한 명 남으면 끝");
        many.finish();
        Room.View v = many.view("d2");
        check("c".equals(many.host()) && "c".equals(many.winner()), "여럿이 해도 1등이 방장");
        check(v.me() >= 0 && v.booked() && java.util.Set.copyOf(v.reserved()).equals(java.util.Set.of("d", "g")), "예약한 사람이 앉음 (다시 연결해도)");
        check(v.table() != null && v.table().hand().isEmpty() && many.view("e").me() < 0, "지난 판은 남고 패는 안 보임, 취소하면 그대로 관전");
        rejects(() -> many.start("c"), "예약한 사람도 준비해야 함");
        go(many, "c");
        check(many.playing() && many.view("d2").table().hand().size() == 7 && many.view("c").reserved().isEmpty(), "다음 판에 참가하고 예약은 비워짐");

        // 공동 1등은 둘 중 아무나. 기권한 사람은 후보가 아니다
        java.util.Set<String> hosts = new java.util.HashSet<>();
        for (int i = 0; i < 60; i++) {
            Room tie = new Room(13, "동점", GameType.ARROWS);
            for (String s : java.util.List.of("a", "b", "c")) tie.enter(s, s, false);
            go(tie, "a");
            tie.resign("a");
            tie.timeOut();
            tie.finish();
            check(tie.winner() == null, "동점");
            hosts.add(tie.host());
        }
        check(hosts.equals(java.util.Set.of("b", "c")), "공동 1등 중 무작위로 방장: " + hosts);
    }

    /** 점수로 겨루는 게임: 둘이 하다 한 명이 기권하면 바로 남은 사람이 이긴다. 혼자 하는 판은 그대로 계속한다 */
    private static void lastOneWins() {
        for (GameType type : GameType.values()) {
            if (type == GameType.RANDOM || type.minPlayers > 2) continue; // 라이어 게임은 셋보다 적어지면 끝난다(checkLiar)
            Room room = new Room(1, "방", type);
            room.enter("a", "철수", false);
            room.enter("b", "영희", false);
            go(room, "a");
            room.resign("b");
            check(!room.playing() && "철수".equals(room.winner()) && room.deadline() == 0, "한 명 기권하면 끝: " + type);
        }
    }

    /** 최근 메시지만 오래된 순서로 남긴다 */
    private static void chatLog() {
        com.arcade.chat.ChatLog log = new com.arcade.chat.ChatLog();
        for (int i = 0; i < com.arcade.chat.ChatLog.MAX + 5; i++) {
            log.add(com.arcade.chat.ChatMessage.of(com.arcade.chat.ChatMessage.MessageType.CHAT, "철수", "" + i));
        }
        var list = log.list();
        check(list.size() == com.arcade.chat.ChatLog.MAX && "5".equals(list.get(0).content()), "최근 것만 순서대로");
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }
}
