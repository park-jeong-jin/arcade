package com.arcade.room;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** 숫자야구. 정답은 0~9 중 서로 다른 (0으로 시작해도 된다) digits자리 숫자. 판정은 "1S 2B", "OUT", 다 맞으면 "3S" */
class Baseball extends GuessGame {

    static final int MIN_DIGITS = 3;
    static final int MAX_DIGITS = 5;

    Baseball(int digits, int players) {
        this(randomSecret(digits), players);
    }

    /** 검사 코드(RoomCheck)에서 정답을 정해 놓고 확인할 때 쓴다. 자릿수는 정답의 길이 */
    Baseball(String secret, int players) {
        super(secret, players);
    }

    @Override
    String judge(String guess, String secret) {
        int n = secret.length();
        if (!guess.matches("[0-9]{" + n + "}") || guess.chars().distinct().count() != n) {
            throw new IllegalArgumentException("0~9 중 서로 다른 숫자 " + n + "개를 입력하세요.");
        }
        int strikes = 0;
        int balls = 0;
        for (int i = 0; i < n; i++) {
            if (guess.charAt(i) == secret.charAt(i)) {
                strikes++;
            } else if (secret.indexOf(guess.charAt(i)) >= 0) {
                balls++;
            }
        }
        if (strikes == n) return n + "S";
        return strikes + balls == 0 ? "OUT" : strikes + "S " + balls + "B";
    }

    @Override
    int anyGuess() {
        return Integer.parseInt(randomSecret(secret.length()));
    }

    /** 숫자로 오가서 앞의 0이 빠진다 (012 -> 12). 자릿수만큼 다시 채운다 */
    @Override
    String text(int guess) {
        String g = String.valueOf(guess);
        return "0".repeat(Math.max(0, secret.length() - g.length())) + g;
    }

    private static String randomSecret(int n) {
        List<Integer> digits = IntStream.rangeClosed(0, 9).boxed().collect(Collectors.toList());
        Collections.shuffle(digits);
        return digits.subList(0, n).stream().map(String::valueOf).collect(Collectors.joining());
    }
}
