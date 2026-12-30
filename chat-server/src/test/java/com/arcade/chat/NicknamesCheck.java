package com.arcade.chat;

import java.util.HashSet;
import java.util.Set;

/** 테스트 라이브러리 없이 main으로 실행하는 확인용 코드. 문제가 있으면 예외로 끝난다 */
public class NicknamesCheck {
    public static void main(String[] args) {
        Nicknames nicknames = new Nicknames();

        check(nicknames.assign(" 철수 ").equals("철수"), "비어 있는 닉네임은 그대로 배정");
        check(!nicknames.assign("철수").equals("철수"), "사용 중이면 다른 닉네임 배정");
        nicknames.release("철수", null);
        check(nicknames.assign("철수").equals("철수"), "나가면 다시 쓸 수 있음");

        check(nicknames.change("철수", "영희").equals("영희"), "변경 성공");
        check(nicknames.assign("철수").equals("철수"), "변경하면 이전 닉네임이 풀림");
        check(nicknames.list().contains("영희"), "목록에 변경된 닉네임이 있음");
        for (String bad : new String[] {"철수", " ", "가".repeat(21), null}) {
            try {
                nicknames.change("영희", bad);
            } catch (IllegalArgumentException e) {
                continue;
            }
            check(false, "거절해야 하는 닉네임: " + bad);
        }
        check(!nicknames.assign("영희").equals("영희"), "변경이 거절되면 기존 닉네임 유지");
        for (String bad : new String[] {"영희\u200B", "\u3164", "철\n수", "철\u00A0수"}) {
            check(!nicknames.assign(bad).equals(bad), "보이지 않는 글자가 든 닉네임은 랜덤 배정: " + bad);
        }
        // 조합형(ᄎ+ᅥ+ᆯ...)으로 보내도 완성형 '영희'와 같은 이름으로 본다
        check(!nicknames.assign(java.text.Normalizer.normalize("영희", java.text.Normalizer.Form.NFD)).startsWith("영"),
                "정규화하면 같은 닉네임");

        // 조합(400개)보다 많이 배정해도 겹치지 않고 끝난다
        Set<String> names = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            check(names.add(nicknames.assign(null)), "랜덤 닉네임 중복");
        }
        System.out.println("OK");
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }
}
