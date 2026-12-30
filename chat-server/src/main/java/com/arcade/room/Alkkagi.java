package com.arcade.room;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.function.LongSupplier;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * 알까기. 2~4명. 판은 정다각형(2명 사각형, 3명 육각형, 4명 팔각형)이고 중심에서 변까지 SIZE/2.
 * 자리마다 한 변씩 건너 하나를 맡아 그 변 앞에 돌 STONES개를 놓는다(자리 0이 아래). 가운데 돌은 조금 크고 무겁다.
 * 돌의 중심이 판 밖으로 나가면 떨어진다. 돌이 남은 사람이 하나면 그 사람이 승리, 한 번에 다 없어지면 무승부.
 * 턴제는 돌이 남은 사람끼리 돌아가며 튕긴다. 기권하면 그 사람 돌은 판에서 빠지고 나머지가 계속한다.
 * 물리(마찰, 같은 무게의 탄성 충돌)는 서버가 끝까지 돌리고, 그 과정을 frames로 보내 클라이언트가 재생한다.
 * 모드: TURN 번갈아. REALTIME은 차례 없이 각자 아무 때나(COOLDOWN_MS마다 한 번) 튕기고, Room이 TICK_MS마다 tick()으로 물리를 진행해 보낸다.
 * TOGETHER는 라운드마다 둘이 한 수씩 몰래 정해 두고, 둘 다 정하면(또는 라운드 시간이 끝나면) 정한 수들이 동시에 날아간다.
 * 장애물(blocks)은 움직이지 않는 둥근 기둥. 판 가운데 근처에 판 중심 대칭으로 짝지어 놓아 흑백이 공평하다
 */
class Alkkagi implements Game {

    static final int SIZE = 1000, R = 30, STONES = 5;
    /** 가운데 돌: 반지름과 무게(다른 돌은 1) */
    static final int BIG_R = 36;
    static final double HEAVY = 1.5;
    static final double MAX_PULL = 240, POWER = 7.5, FRICTION = 1100, BOUNCE = 0.9, DT = 1.0 / 120;
    /** 판에 그린 줄 간격. 가운데부터 맨 바깥 줄(변에서 60 안쪽)까지 9칸이라 바둑판처럼 19줄. 클라이언트 GRID와 같다 */
    static final double GRID = (SIZE / 2.0 - 60) / 9;
    static final int FRAME_EVERY = 3; // 40fps로 기록
    static final int TICK_MS = 50, COOLDOWN_MS = 500;
    static final int TURN = 0, REALTIME = 1, TOGETHER = 2;
    /** 장애물 설정(없음, 조금, 많이)마다 회전 대칭 묶음의 수. 한 묶음은 사람 수만큼 */
    static final int[] BLOCK_PAIRS = {0, 1, 3};

    /** 돌 하나. owner는 자리, r은 반지름 */
    record Stone(int owner, int x, int y, boolean alive, int r) {}

    /** 방금 튕긴 수. id는 수마다 늘어 클라이언트가 새 수인지 안다. frames는 기록한 때마다 돌 전부의 [x0, y0, x1, y1, ...] */
    record Shot(int id, List<int[]> frames) {}

    /** locked는 동시 모드에서 이번 라운드 수를 정했는지 (무슨 수인지는 숨긴다) */
    record Table(List<Stone> stones, Shot shot, List<Boolean> locked, List<Block> blocks) {}

    /** 장애물. 중심과 반지름 */
    record Block(int x, int y, int r) {}

    private final int players;
    private final double[] x, y, vx, vy, radius, mass;
    private final boolean[] alive;
    private final double[] nx, ny; // 판 변들의 바깥 법선. 변 2i가 자리 i의 변
    private final int mode, seconds;
    private final LongSupplier clock;
    private final long[] readyAt;
    private final double[][] pending; // 동시 모드: 자리마다 정해 둔 수 {돌, dx, dy}
    private long roundAt; // 동시 모드: 이번 라운드를 시작한 시각 (지난 수 재생이 끝나는 때)
    private final List<Integer> moves = new ArrayList<>();
    private final List<Block> blocks = new ArrayList<>();
    private Shot shot;
    private int turn;
    private boolean over;
    private Integer winner;

    Alkkagi(int players, int mode, int seconds, int blockSetting) {
        this(players, mode, seconds, System::currentTimeMillis, blockSetting, new Random());
    }

    /** seconds는 동시 모드의 라운드 시간(0이면 없음). blockSetting은 BLOCK_PAIRS의 번호 */
    Alkkagi(int players, int mode, int seconds, LongSupplier clock, int blockSetting, Random random) {
        this.players = players;
        this.mode = mode;
        this.seconds = seconds;
        this.clock = clock;
        this.roundAt = clock.getAsLong();
        readyAt = new long[players];
        pending = new double[players][];
        nx = new double[2 * players];
        ny = new double[2 * players];
        for (int k = 0; k < 2 * players; k++) {
            nx[k] = Math.cos(Math.PI / 2 + k * Math.PI / players);
            ny[k] = Math.sin(Math.PI / 2 + k * Math.PI / players);
        }
        int n = players * STONES;
        x = new double[n]; y = new double[n]; vx = new double[n]; vy = new double[n];
        radius = new double[n]; mass = new double[n]; alive = new boolean[n];
        // 자기 변의 맨 바깥 줄 바로 안쪽 줄에, 줄이 만나는 점마다 맞춰 늘어선다. 육각형은 줄이 비스듬히 만나 간격이 조금 넓다
        double depth = 8 * GRID;
        double gap = players == 2 ? 3 * GRID : players == 3 ? 2 * GRID / Math.sin(Math.PI / 3) : 2 * GRID;
        for (int i = 0; i < n; i++) {
            int seat = i / STONES, col = i % STONES;
            double ux = nx[2 * seat], uy = ny[2 * seat], w = (col - STONES / 2) * gap;
            x[i] = SIZE / 2.0 + ux * depth + uy * w;
            y[i] = SIZE / 2.0 + uy * depth - ux * w;
            boolean big = col == STONES / 2;
            radius[i] = big ? BIG_R : R;
            mass[i] = big ? HEAVY : 1;
            alive[i] = true;
        }
        // 장애물: 위쪽(y 0.3~0.48)에 하나 뽑고 판 중심으로 사람 수만큼 돌려 놓는다. 판 안에, 서로와 돌에 겹치지 않게 몇 번 다시 뽑는다
        for (int g = 0, tries = 0; g < BLOCK_PAIRS[blockSetting] && tries < 20000; tries++) {
            if (tries % 100 == 99) { // 먼저 놓은 것 때문에 자리가 안 나면 처음부터 다시
                blocks.clear();
                g = 0;
            }
            int r = 34 + random.nextInt(24);
            int bx = 130 + random.nextInt(SIZE - 260) - SIZE / 2, by = 300 + random.nextInt(180) - SIZE / 2;
            List<Block> group = new ArrayList<>();
            for (int j = 0; j < players; j++) {
                double a = 2 * Math.PI * j / players;
                group.add(new Block((int) Math.round(SIZE / 2.0 + bx * Math.cos(a) - by * Math.sin(a)),
                        (int) Math.round(SIZE / 2.0 + bx * Math.sin(a) + by * Math.cos(a)), r));
            }
            boolean clear = true;
            for (int j = 0; j < group.size(); j++) {
                Block a = group.get(j);
                clear &= outside(a.x(), a.y()) < -r;
                for (Block o : group.subList(j + 1, group.size())) clear &= Math.hypot(a.x() - o.x(), a.y() - o.y()) > 2 * r + 2 * R + 20;
                for (Block o : blocks) clear &= Math.hypot(a.x() - o.x(), a.y() - o.y()) > r + o.r() + 2 * R + 20;
                for (int i = 0; i < n; i++) clear &= Math.hypot(a.x() - x[i], a.y() - y[i]) > r + radius[i] + 60; // 바로 앞을 막으면 튕기자마자 되돌아와 떨어진다
            }
            if (!clear) continue;
            blocks.addAll(group);
            g++;
        }
    }

    static int owner(int stone) {
        return stone / STONES;
    }

    /** 판 밖으로 나간 거리. 판 안이면 음수 */
    private double outside(double px, double py) {
        double out = Double.NEGATIVE_INFINITY;
        for (int k = 0; k < nx.length; k++) out = Math.max(out, (px - SIZE / 2.0) * nx[k] + (py - SIZE / 2.0) * ny[k]);
        return out - SIZE / 2.0;
    }

    /** 자리마다 남은 돌 수 */
    private int[] left() {
        int[] left = new int[players];
        for (int i = 0; i < alive.length; i++) if (alive[i]) left[owner(i)]++;
        return left;
    }

    /** 동시 모드: 돌이 남은 사람이 모두 정했는지 */
    private boolean allLocked() {
        int[] left = left();
        for (int p = 0; p < players; p++) if (left[p] > 0 && pending[p] == null) return false;
        return true;
    }

    /** 턴제: 다음으로 돌이 남은 사람에게 차례를 넘긴다 */
    private void nextTurn() {
        int[] left = left();
        for (int k = 1; k <= players; k++) {
            if (left[(turn + k) % players] > 0) {
                turn = (turn + k) % players;
                return;
            }
        }
    }

    /** 자기 돌 stone을 (dx, dy)만큼 당겼다 놓는다. 반대 방향으로 당긴 길이(MAX_PULL까지)에 비례해 날아간다 */
    void shoot(int player, int stone, double dx, double dy) {
        requirePlaying();
        if (mode == TURN && player != turn) throw new IllegalArgumentException("상대방 차례입니다.");
        if (stone < 0 || stone >= x.length || owner(stone) != player || !alive[stone]) {
            throw new IllegalArgumentException("내 돌을 골라주세요.");
        }
        double len = Math.hypot(dx, dy);
        if (!Double.isFinite(len) || len < 5) throw new IllegalArgumentException("돌을 당겼다 놓아주세요.");
        if (mode == REALTIME && clock.getAsLong() < readyAt[player]) return; // 쿨다운 중 연타는 조용히 무시
        if (mode == TOGETHER) {
            if (pending[player] != null) return; // 한 라운드에 한 번
            pending[player] = new double[] {stone, dx, dy};
            if (allLocked()) fire();
            return;
        }
        launch(stone, dx, dy);
        if (mode == REALTIME) {
            readyAt[player] = clock.getAsLong() + COOLDOWN_MS;
            return;
        }
        shot = new Shot(moves.size(), simulate());
        checkEnd();
        if (!over) nextTurn();
    }

    private void launch(int stone, double dx, double dy) {
        double len = Math.hypot(dx, dy);
        double scale = Math.min(len, MAX_PULL) / len * POWER;
        vx[stone] = -dx * scale;
        vy[stone] = -dy * scale;
        moves.add(stone);
    }

    /** 동시 모드: 정해 둔 수들을 한꺼번에 날리고 다음 라운드. 아무도 안 정했어도 라운드는 넘어간다 */
    private void fire() {
        for (double[] p : pending) {
            if (p != null) launch((int) p[0], p[1], p[2]);
        }
        List<int[]> frames = simulate();
        shot = new Shot(shot == null ? 1 : shot.id() + 1, frames);
        Arrays.fill(pending, null);
        roundAt = clock.getAsLong() + (long) frames.size() * 1000 / 40; // 재생이 끝난 뒤부터 다음 라운드 시간을 잰다
        checkEnd();
    }

    /** 턴제는 아무 돌이나 골라 아무 상대 돌 쪽으로 대신 튕긴다 */
    @Override
    public void timeOut() {
        if (mode == TOGETHER) {
            fire();
            return;
        }
        int from = Game.any(IntStream.range(0, x.length).filter(i -> alive[i] && owner(i) == turn));
        int to = Game.any(IntStream.range(0, x.length).filter(i -> alive[i] && owner(i) != turn));
        double dx = x[from] - x[to], dy = y[from] - y[to], pull = MAX_PULL * 0.6 / Math.hypot(dx, dy);
        shoot(turn, from, dx * pull, dy * pull);
    }

    /** 동시 모드의 라운드 마감. 그 밖에는 Room이 한 수 제한시간으로 잰다 */
    @Override
    public long deadline() {
        return mode == TOGETHER && seconds > 0 && !over ? roundAt + seconds * 1000L : 0;
    }

    /** 실시간 모드: TICK_MS만큼 물리를 진행한다 */
    void tick() {
        for (int i = 0; i < TICK_MS * 120 / 1000; i++) step();
        checkEnd();
    }

    /** 돌이 남은 사람이 하나 이하면 끝. 아무도 없으면 무승부 */
    private void checkEnd() {
        int[] left = left();
        Integer last = null;
        int standing = 0;
        for (int p = 0; p < players; p++) {
            if (left[p] > 0) {
                standing++;
                last = p;
            }
        }
        if (standing <= 1) {
            over = true;
            winner = last;
        }
    }

    /** 모두 멈출 때까지(최대 8초) 굴리며 FRAME_EVERY 걸음마다 기록한다 */
    private List<int[]> simulate() {
        List<int[]> frames = new ArrayList<>();
        frames.add(snapshot());
        for (int n = 1; n <= 8 * 120; n++) {
            boolean moving = step();
            if (n % FRAME_EVERY == 0 || !moving) frames.add(snapshot());
            if (!moving) break;
        }
        return frames;
    }

    /** 물리 한 걸음(DT). 판 밖으로 나간 돌은 충돌에서 빠지고 미끄러지다 멈춘다. 움직이는 돌이 있으면 true */
    private boolean step() {
        boolean moving = false;
        for (int i = 0; i < x.length; i++) {
            double v = Math.hypot(vx[i], vy[i]);
            if (v == 0) continue;
            double slow = Math.max(0, v - FRICTION * DT) / v;
            vx[i] *= slow;
            vy[i] *= slow;
            x[i] += vx[i] * DT;
            y[i] += vy[i] * DT;
            if (alive[i] && outside(x[i], y[i]) > 0) alive[i] = false;
            moving |= vx[i] != 0 || vy[i] != 0;
            if (!alive[i]) continue;
            // 장애물에 부딪히면 밖으로 밀어내고 튕긴다. 장애물은 움직이지 않는다
            for (Block k : blocks) {
                double nx = x[i] - k.x(), ny = y[i] - k.y(), d = Math.hypot(nx, ny), min = radius[i] + k.r();
                if (d >= min || d == 0) continue;
                nx /= d;
                ny /= d;
                x[i] = k.x() + nx * min;
                y[i] = k.y() + ny * min;
                double vn = vx[i] * nx + vy[i] * ny;
                if (vn < 0) {
                    vx[i] -= (1 + BOUNCE) * vn * nx;
                    vy[i] -= (1 + BOUNCE) * vn * ny;
                }
            }
        }
        for (int a = 0; a < x.length; a++) {
            for (int b = a + 1; b < x.length; b++) {
                if (!alive[a] || !alive[b]) continue;
                double nx = x[b] - x[a], ny = y[b] - y[a], d = Math.hypot(nx, ny);
                double min = radius[a] + radius[b], ma = mass[a], mb = mass[b];
                if (d >= min || d == 0) continue;
                nx /= d;
                ny /= d;
                double overlap = (min - d) / (ma + mb); // 겹친 만큼 무게에 반비례해 밀어낸다
                x[a] -= nx * overlap * mb; y[a] -= ny * overlap * mb;
                x[b] += nx * overlap * ma; y[b] += ny * overlap * ma;
                double closing = (vx[a] - vx[b]) * nx + (vy[a] - vy[b]) * ny;
                if (closing <= 0) continue;
                double j = (1 + BOUNCE) * closing / (1 / ma + 1 / mb);
                vx[a] -= j / ma * nx; vy[a] -= j / ma * ny;
                vx[b] += j / mb * nx; vy[b] += j / mb * ny;
                moving = true;
            }
        }
        return moving;
    }

    private int[] snapshot() {
        int[] f = new int[2 * x.length];
        for (int i = 0; i < x.length; i++) {
            f[2 * i] = (int) Math.round(x[i]);
            f[2 * i + 1] = (int) Math.round(y[i]);
        }
        return f;
    }

    Table table() {
        List<Stone> stones = new ArrayList<>();
        for (int i = 0; i < x.length; i++) {
            stones.add(new Stone(owner(i), (int) Math.round(x[i]), (int) Math.round(y[i]), alive[i], (int) radius[i]));
        }
        List<Boolean> locked = new ArrayList<>();
        for (double[] p : pending) locked.add(p != null);
        return new Table(stones, shot, locked, List.copyOf(blocks));
    }

    @Override
    public void place(int player, int cell) {
        throw new IllegalArgumentException("돌을 당겼다 놓아주세요.");
    }

    @Override
    public void resign(int player) {
        if (over) return;
        for (int i = player * STONES; i < (player + 1) * STONES; i++) {
            alive[i] = false;
            vx[i] = vy[i] = 0;
        }
        pending[player] = null;
        checkEnd();
        if (over) return;
        if (mode == TURN && turn == player) nextTurn();
        if (mode == TOGETHER && allLocked() && Stream.of(pending).anyMatch(Objects::nonNull)) fire();
    }

    @Override
    public boolean playing() {
        return !over;
    }

    @Override
    public Integer winner() {
        return winner;
    }

    @Override
    public int turn() {
        return mode == TURN ? turn : -1;
    }

    /** 실시간 모드에는 한 수 제한시간이 없다 */
    @Override
    public boolean timed() {
        return mode == TURN;
    }

    /** 움직이는 돌이 있는지 */
    boolean moving() {
        for (int i = 0; i < x.length; i++) if (vx[i] != 0 || vy[i] != 0) return true;
        return false;
    }

    boolean realtime() {
        return mode == REALTIME;
    }

    /** 튕긴 돌 번호들. 한 수라도 뒀는지 보는 데 쓴다 */
    @Override
    public List<Integer> moves() {
        return moves;
    }
}
