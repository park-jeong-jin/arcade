package com.arcade.room;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * 눈싸움. 둘이 눈 언덕을 사이에 두고 번갈아 눈덩이를 던진다. 뒤로 당겼다 놓으면 반대쪽으로 날아가고, 당긴 길이가 세기다.
 * 바람은 차례마다 새로 분다. 맞은 부위(머리, 몸통, 밑동)마다 깎이는 체력이 다르고, 0이 되면 진다.
 * 좌표는 폭 1000, y는 아래로 커진다. 궤적은 서버가 끝까지 계산해 frames로 보내고 클라이언트는 재생만 한다
 */
class Snowball implements Game {

    /** 화면 Snowball.tsx의 상수와 같아야 한다 */
    static final double GROUND = 480, HAND_X = 42, HAND_Y = 112, BALL = 12, HILL_X = 500, HILL_W = 25, HILL_H = 170;
    static final double[] X = {130, 870};
    static final double MIN_PULL = 30, MAX_PULL = 240;
    static final int HP = 100, MAX_WIND = 10;

    /** 눈사람의 한 부위. y는 땅에서 중심까지의 높이 */
    record Part(double y, double r, int damage) {}

    /** 머리, 몸통, 밑동. 화면의 PARTS와 같아야 한다 */
    static final List<Part> PARTS = List.of(new Part(138, 25, 40), new Part(88, 28, 25), new Part(35, 37, 15));

    private static final double MAX_SPEED = 1100, GRAVITY = 900, WIND = 20;
    /** 한 프레임(1/40초)을 나눠 계산한다. 빠른 눈덩이가 부위를 건너뛰지 않게 */
    private static final int SUBSTEPS = 8;
    private static final double DT = 1 / 40.0 / SUBSTEPS;

    /** 방금 던진 것. frames는 눈덩이의 x, y가 번갈아 온다(40fps). wind는 던질 때의 바람, part는 맞은 부위(PARTS 순서, -1 빗나감), damage는 깎은 체력 */
    record Shot(int id, int seat, int wind, int part, int damage, List<Integer> frames) {}

    /** wind는 지금 차례의 바람. 양수면 오른쪽으로 분다 */
    record Table(List<Integer> hp, int wind, Shot shot) {}

    private final int[] hp = {HP, HP};
    private final Random random;
    private final List<Integer> moves = new ArrayList<>(); // 던진 자리
    private int turn;
    private int wind;
    private Integer winner;
    private Shot shot;

    Snowball() {
        this(new Random());
    }

    Snowball(Random random) {
        this.random = random;
        blow();
    }

    private void blow() {
        wind = random.nextInt(2 * MAX_WIND + 1) - MAX_WIND;
    }

    /** (dx, dy)만큼 당겼다 놓는다 */
    void shoot(int player, double dx, double dy) {
        requirePlaying();
        if (player != turn) throw new IllegalArgumentException("상대방 차례입니다.");
        double pull = Math.hypot(dx, dy);
        if (!Double.isFinite(pull) || pull < MIN_PULL) throw new IllegalArgumentException("더 길게 당겨주세요.");

        int target = 1 - player;
        double speed = MAX_SPEED * Math.min(pull, MAX_PULL) / MAX_PULL;
        double vx = -dx / pull * speed, vy = -dy / pull * speed;
        double x = X[player] + (player == 0 ? HAND_X : -HAND_X), y = GROUND - HAND_Y;
        List<Integer> frames = new ArrayList<>(List.of((int) x, (int) y));
        int part = -1;
        for (int step = 1; ; step++) {
            vx += wind * WIND * DT;
            vy += GRAVITY * DT;
            x += vx * DT;
            y += vy * DT;
            part = partAt(x - X[target], GROUND - y);
            boolean done = part >= 0 || y >= GROUND || Math.abs(x - HILL_X) < HILL_W + BALL && y > GROUND - HILL_H;
            if (done || step % SUBSTEPS == 0) {
                frames.add((int) Math.round(x));
                frames.add((int) Math.round(Math.min(y, GROUND)));
            }
            if (done) break;
        }
        int damage = part < 0 ? 0 : Math.min(PARTS.get(part).damage(), hp[target]);
        hp[target] -= damage;
        moves.add(player);
        shot = new Shot(moves.size(), player, wind, part, damage, frames);
        if (hp[target] == 0) {
            winner = player;
        } else {
            turn = target;
            blow();
        }
    }

    /** 상대 쪽으로 아무 세기로나 대신 던진다 */
    @Override
    public void timeOut() {
        double pull = 90 + random.nextInt(80);
        shoot(turn, turn == 0 ? -pull : pull, pull);
    }

    /** 눈덩이가 닿은 부위. 둘에 걸치면 더 깊이 닿은 쪽, 안 닿았으면 -1 */
    private static int partAt(double dx, double height) {
        int hit = -1;
        double nearest = BALL;
        for (int i = 0; i < PARTS.size(); i++) {
            double gap = Math.hypot(dx, height - PARTS.get(i).y()) - PARTS.get(i).r();
            if (gap < nearest) {
                nearest = gap;
                hit = i;
            }
        }
        return hit;
    }

    Table table() {
        return new Table(Arrays.stream(hp).boxed().toList(), wind, shot);
    }

    @Override
    public void place(int player, int cell) {
        throw new IllegalArgumentException("눈덩이를 당겼다 놓아주세요.");
    }

    @Override
    public void resign(int player) {
        if (playing()) winner = 1 - player;
    }

    @Override
    public boolean playing() {
        return winner == null;
    }

    @Override
    public Integer winner() {
        return winner;
    }

    @Override
    public int turn() {
        return turn;
    }

    @Override
    public List<Integer> moves() {
        return moves;
    }
}
