package com.arcade.room;

import java.util.concurrent.ThreadLocalRandom;

/** 업다운. 정답은 1~MAX. 판정은 정답이 더 크면 "UP", 작으면 "DOWN", 맞으면 "정답" */
class UpDown extends GuessGame {

    static final int MAX = 100;

    UpDown(int players) {
        this(ThreadLocalRandom.current().nextInt(1, MAX + 1), players);
    }

    /** 검사 코드(RoomCheck)에서 정답을 정해 놓고 확인할 때 쓴다 */
    UpDown(int secret, int players) {
        super(String.valueOf(secret), players);
    }

    @Override
    int anyGuess() {
        return ThreadLocalRandom.current().nextInt(1, MAX + 1);
    }

    @Override
    String judge(String guess, String secret) {
        int g = Integer.parseInt(guess);
        if (g < 1 || g > MAX) {
            throw new IllegalArgumentException("1~" + MAX + " 사이의 숫자를 입력하세요.");
        }
        int s = Integer.parseInt(secret);
        return g < s ? "UP" : g > s ? "DOWN" : "정답";
    }
}
