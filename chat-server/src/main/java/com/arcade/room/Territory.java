package com.arcade.room;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * 땅따먹기 한 판 (오락실 Qix 방식). W x H 칸 판의 꼭짓점((W+1) x (H+1), 번호 y * VW + x) 위를 TICK_MS마다 한 칸씩 계속 움직이고(RoomController가 tick을 부른다), 수는 방향만 바꾼다(0↑ 1→ 2↓ 3←).
 * 땅 없이 판 테두리 아무 데서나 안쪽을 보고 시작하고, 움직이는 대로 선이 그어진다. 테두리도 공짜 길이 아니라 선을 그어야 한다.
 * 선이 내 선이나 내 땅에 닿아 한 바퀴가 완성되면 그 안이 통째로 내 땅이 된다(남의 땅도 먹는다). 남은 선은 지워진다.
 * 땅이 생기면 그 가장자리는 선 없이 다닌다: 아무것도 안 누르면 모퉁이도 알아서 돌고, 밖을 누르면 다시 선을 긋는다. 내 땅 속으로는 못 들어간다.
 * 땅 가장자리에서 가던 쪽을 누르면 모퉁이에서 돌지 않고 곧장 나간다.
 * 화면의 말은 서버보다 한 칸쯤 뒤에 있어서, 모퉁이를 막 지나 누른 것(방향 + LATE)은 마지막 한 걸음을 물러 그 모퉁이에서 꺾는다.
 * 벽에 막히면 선의 출발점에 가까운 쪽으로 꺾어 계속 간다. 남이 내 선을 밟거나, 서 있던 내 땅 가장자리를 남이 먹으면 다시 나온다(respawn).
 * 점수는 땅 칸 수, 게임 전체에 시간 하나(Room이 rules.drawSeconds로 잰다).
 * board는 칸마다 0 빈칸, 주인 자리 + 1. moves()는 자리마다 지금 꼭짓점(나갔으면 -1), lines()는 자리마다 긋는 중인 선(출발점부터의 꼭짓점들). 차례가 없다(turn -1)
 */
class Territory extends ScoreGame {

    static final int W = 30, H = 20, CELLS = W * H, VW = W + 1, TICK_MS = 150;
    private static final int[] DX = {0, 1, 0, -1}, DY = {-1, 0, 1, 0};
    /** 변의 종류: 못 가는 곳, 내 땅 가장자리, 가면 선이 그어지는 곳 */
    private static final int BLOCKED = 0, RAIL = 1, FREE = 2;
    /** 방향에 더해 보내면 방금 지난 모퉁이에서 꺾겠다는 뜻 */
    static final int LATE = 4;

    private final int[] board = new int[CELLS];
    private final int[] at, dir;
    private final List<List<Integer>> lines = new ArrayList<>();
    private final List<ArrayDeque<Integer>> turns = new ArrayList<>(); // 아직 안 쓴 방향 전환 (빠른 연타를 위해 2개까지)
    private final Step[] last; // 무를 수 있는 마지막 한 걸음. 없으면 null
    private final Random random;

    /** 떠난 꼭짓점과 그때의 방향, 선의 길이 */
    private record Step(int from, int dir, int line) {}

    Territory(int players) {
        this(players, spots(players, new Random()), new Random());
    }

    /** 판 테두리에서 모서리 빼고 아무 데나. 테두리를 사람 수만큼 나눠 구간마다 앞쪽 절반에서 한 곳씩 골라, 서로 붙어서 시작하지는 않게 한다 */
    private static int[][] spots(int players, Random random) {
        int round = 2 * (W + H), part = round / players, from = random.nextInt(round);
        int[][] spots = new int[players][];
        for (int p = 0; p < players; p++) {
            int k = (from + p * part + random.nextInt(part / 2)) % round; // 왼쪽 위 모서리부터 시계 방향으로 k칸
            if (k == 0 || k == W || k == W + H || k == 2 * W + H) k++;
            int v = k < W ? k : k < W + H ? (k - W) * VW + W : k < 2 * W + H ? H * VW + 2 * W + H - k : (round - k) * VW;
            spots[p] = new int[] {v % VW, v / VW, inward(v)};
        }
        return spots;
    }

    /** 테두리의 꼭짓점에서 판 안쪽을 보는 방향 */
    private static int inward(int v) {
        return v / VW == 0 ? 2 : v / VW == H ? 0 : v % VW == 0 ? 1 : 3;
    }

    /** 검사 코드(RoomCheck)에서 시작 자리와 난수를 정해 놓고 확인할 때 쓴다. spots는 자리마다 {x, y, 방향} */
    Territory(int players, int[][] spots, Random random) {
        super(players);
        this.random = random;
        at = new int[players];
        dir = new int[players];
        last = new Step[players];
        for (int p = 0; p < players; p++) {
            at[p] = spots[p][1] * VW + spots[p][0];
            dir[p] = spots[p][2];
            lines.add(new ArrayList<>(List.of(at[p]))); // 땅이 없으니 처음부터 긋는 중이다
            turns.add(new ArrayDeque<>());
        }
    }

    @Override
    public void place(int player, int cell) {
        requirePlaying();
        if (out[player] || cell < 0 || cell >= 2 * LATE || cell >= LATE && turnBack(player, cell - LATE)) return;
        int d = cell % LATE;
        ArrayDeque<Integer> q = turns.get(player);
        int ahead = q.isEmpty() ? dir[player] : q.peekLast();
        boolean drawing = !lines.get(player).isEmpty();
        // 선을 긋는 중에는 가던 쪽은 이미 가고 있고, 뒤로 돌면 내 선이라 멈추기만 하니 무시한다
        if (d == ahead && (drawing || !q.isEmpty()) || d == (ahead + 2) % 4 && drawing || q.size() >= 2) return;
        q.add(d);
    }

    /** 마지막 한 걸음을 무르고 그 자리에서 d로 간다. 못 무르면 false (그러면 다음 모퉁이에서 꺾인다) */
    private boolean turnBack(int p, int d) {
        Step s = last[p];
        if (s == null || d == dir[p]) return false;
        // 선을 긋던 중이면 뒤로는 못 돌고, 땅에 있었으면 그사이 그 땅을 빼앗기지 않았어야 한다
        if (s.line > 0 ? d == (s.dir + 2) % 4 : !onEdge(s.from, p)) return false;
        int now = at[p];
        at[p] = s.from;
        if (kind(p, d) == BLOCKED) {
            at[p] = now;
            return false;
        }
        List<Integer> line = lines.get(p);
        line.subList(s.line, line.size()).clear();
        turns.get(p).clear();
        last[p] = null;
        step(p, d);
        return true;
    }

    /** 모두 한 칸씩 움직인다 */
    void tick() {
        if (!playing()) return;
        for (int p = 0; p < at.length; p++) {
            if (out[p]) continue;
            int presses = turns.get(p).size();
            Step s = new Step(at[p], dir[p], lines.get(p).size());
            int d = s.line == 0 ? alongRail(p) : drawing(p);
            boolean pressed = turns.get(p).size() < presses;
            last[p] = null;
            // 누른 대로 꺾은 걸음이나, 땅을 먹거나 남의 선을 끊은 걸음은 무르지 않는다
            if (!step(p, d) && !pressed) last[p] = s;
        }
    }

    /** 내 땅 가장자리에서 갈 방향. 누른 쪽으로 갈 수 있으면 그쪽, 아니면 가장자리를 따라 앞, 옆, 뒤. 누르지 않으면 밖으로 나가지 않는다 */
    private int alongRail(int p) {
        ArrayDeque<Integer> q = turns.get(p);
        int d = dir[p];
        // 가던 쪽을 누른 것은 땅이 끝나는 모퉁이까지 기억한다. 그사이 다른 쪽을 누르면 그쪽
        if (kind(p, d) == RAIL && !q.isEmpty() && q.peek() == d) {
            if (q.size() == 1) return d;
            q.poll();
        }
        Integer want = q.poll();
        if (want != null && kind(p, want) != BLOCKED) return want;
        int right = (d + 1) % 4, left = (d + 3) % 4;
        if (kind(p, d) == RAIL) return d;
        return kind(p, right) == RAIL ? right : kind(p, left) == RAIL ? left : (d + 2) % 4;
    }

    /** 선을 긋는 중에 갈 방향. 뒤로는 못 돌고, 벽에 막히면 한 바퀴를 완성하기 쉽게 출발점에 가까운 쪽으로 꺾는다 (같으면 오른쪽) */
    private int drawing(int p) {
        Integer want = turns.get(p).poll();
        int d = dir[p];
        if (want != null && want != (d + 2) % 4 && next(at[p], want) >= 0) return want;
        if (next(at[p], d) >= 0) return d;
        int start = lines.get(p).get(0), right = (d + 1) % 4, left = (d + 3) % 4;
        return distance(next(at[p], right), start) <= distance(next(at[p], left), start) ? right : left;
    }

    /** 가로세로 칸 수. 판 밖(-1)이면 아주 멀다 */
    private static int distance(int a, int b) {
        return a < 0 ? Integer.MAX_VALUE : Math.abs(a % VW - b % VW) + Math.abs(a / VW - b / VW);
    }

    /** d로 한 칸 간다. 땅이 생기거나 누가 다시 나와서 무를 수 없으면 true */
    private boolean step(int p, int d) {
        List<Integer> line = lines.get(p);
        boolean free = kind(p, d) == FREE;
        int to = next(at[p], d);
        boolean loop = line.contains(to); // 내 선에 닿았다
        if (free) {
            if (line.isEmpty()) line.add(at[p]);
            line.add(to);
        }
        at[p] = to;
        dir[p] = d;
        boolean changed = false;
        // 남의 선을 밟았다
        for (int q = 0; q < at.length; q++) {
            int i = lines.get(q).indexOf(to);
            // 내 땅에서 나온 선의 출발점은 땅 가장자리라 밟아도 된다
            if (q != p && lines.get(q).size() > 1 && (i > 0 || i == 0 && !onEdge(to, q))) {
                respawn(q);
                changed = true;
            }
        }
        if (free && (loop || onEdge(to, p))) {
            close(p);
            if (!onEdge(to, p)) respawn(p); // 빼앗겼던 구멍을 메우면 선 자리가 내 땅 속이 되어 갇힌다
            changed = true;
        }
        return changed;
    }

    /** 지금 꼭짓점에서 d 쪽 변: 판 밖이나 내 땅 속이면 BLOCKED, 내 땅 가장자리면 RAIL, 나머지(판 테두리 포함)는 FREE */
    private int kind(int p, int d) {
        int to = next(at[p], d);
        if (to < 0) return BLOCKED;
        int[] s = sides(at[p], to);
        return mine(s[0], p) && mine(s[1], p) ? BLOCKED : mine(s[0], p) || mine(s[1], p) ? RAIL : FREE;
    }

    /** d 쪽 이웃 꼭짓점. 판 밖이면 -1 */
    private static int next(int v, int d) {
        int x = v % VW + DX[d], y = v / VW + DY[d];
        return x < 0 || y < 0 || x > W || y > H ? -1 : y * VW + x;
    }

    /** 선을 닫았다. 판 밖에서 내 땅과 선을 건너지 않고 닿는 칸만 남기고 모두 내 땅으로. 테두리는 선을 그은 변만 막힌다 */
    private void close(int p) {
        List<Integer> line = lines.get(p);
        Set<Long> cut = new HashSet<>();
        for (int i = 1; i < line.size(); i++) cut.add(edge(line.get(i - 1), line.get(i)));
        boolean[] outside = new boolean[CELLS];
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        // 판 테두리의 칸으로 바깥에서 들어온다. 테두리 변 위로 선이 지나가면 그 변으로는 못 들어온다
        for (int c = 0; c < CELLS; c++) {
            int cx = c % W, cy = c / W;
            if (mine(c, p)) continue;
            boolean open = (cy == 0 && !cut.contains(edge(cx, cx + 1)))
                    || (cy == H - 1 && !cut.contains(edge(H * VW + cx, H * VW + cx + 1)))
                    || (cx == 0 && !cut.contains(edge(cy * VW, (cy + 1) * VW)))
                    || (cx == W - 1 && !cut.contains(edge(cy * VW + W, (cy + 1) * VW + W)));
            if (open) {
                outside[c] = true;
                queue.add(c);
            }
        }
        while (!queue.isEmpty()) {
            int c = queue.poll(), cx = c % W, cy = c / W;
            for (int d = 0; d < 4; d++) {
                int nx = cx + DX[d], ny = cy + DY[d];
                if (nx < 0 || ny < 0 || nx >= W || ny >= H) continue;
                int nc = ny * W + nx;
                // 두 칸 사이의 변. 선이 지나가면 못 건넌다
                long shared = nx != cx
                        ? edge(cy * VW + Math.max(cx, nx), (cy + 1) * VW + Math.max(cx, nx))
                        : edge(Math.max(cy, ny) * VW + cx, Math.max(cy, ny) * VW + cx + 1);
                if (outside[nc] || mine(nc, p) || cut.contains(shared)) continue;
                outside[nc] = true;
                queue.add(nc);
            }
        }
        for (int c = 0; c < CELLS; c++) {
            if (!outside[c]) board[c] = p + 1;
        }
        line.clear();
        // 서 있던 땅 가장자리를 빼앗긴 사람은 다시 나온다. 선을 긋는 중이면 그대로 계속한다
        for (int q = 0; q < at.length; q++) {
            if (q != p && !out[q] && lines.get(q).isEmpty() && !onEdge(at[q], q)) respawn(q);
        }
    }

    /** 선을 지우고 다시 나온다: 내 땅 가장자리 아무 데나. 땅이 없으면 처음처럼 빈칸에 닿은 판 테두리에서, 그것도 없으면 테두리 아무 데나에서 안쪽으로 */
    private void respawn(int q) {
        lines.get(q).clear();
        turns.get(q).clear();
        last[q] = null;
        List<Integer> land = new ArrayList<>(), empty = new ArrayList<>(), wall = new ArrayList<>();
        for (int v = 0; v < VW * (H + 1); v++) {
            if (onEdge(v, q)) land.add(v);
            int[] near = Arrays.stream(around(v)).filter(c -> c >= 0).toArray();
            if (near.length != 2) continue; // 판 안쪽이나 모서리
            wall.add(v);
            if (Arrays.stream(near).anyMatch(c -> board[c] == 0)) empty.add(v);
        }
        List<Integer> pool = !land.isEmpty() ? land : !empty.isEmpty() ? empty : wall;
        at[q] = pool.get(random.nextInt(pool.size()));
        if (land.isEmpty()) {
            dir[q] = inward(at[q]);
            lines.get(q).add(at[q]);
        }
    }

    /** 꼭짓점 둘레 네 칸 (판 밖은 -1) */
    private static int[] around(int v) {
        int x = v % VW, y = v / VW;
        return new int[] {cell(x - 1, y - 1), cell(x, y - 1), cell(x - 1, y), cell(x, y)};
    }

    /** 내 땅 가장자리인지. 둘레가 모두 내 땅이면 땅 속이라 아니다 */
    private boolean onEdge(int v, int p) {
        int mine = 0;
        for (int c : around(v)) {
            if (mine(c, p)) mine++;
        }
        return mine > 0 && mine < 4;
    }

    private boolean mine(int c, int p) {
        return c >= 0 && board[c] == p + 1;
    }

    /** 이웃한 두 꼭짓점 사이 변의 양옆 두 칸 (판 밖은 -1) */
    private static int[] sides(int a, int b) {
        int ax = a % VW, ay = a / VW, bx = b % VW, by = b / VW;
        return ay == by
                ? new int[] {cell(Math.min(ax, bx), ay - 1), cell(Math.min(ax, bx), ay)}
                : new int[] {cell(ax - 1, Math.min(ay, by)), cell(ax, Math.min(ay, by))};
    }

    private static long edge(int a, int b) {
        return (long) Math.min(a, b) * 100_000 + Math.max(a, b);
    }

    /** 판 밖이면 -1 */
    private static int cell(int x, int y) {
        return x < 0 || y < 0 || x >= W || y >= H ? -1 : y * W + x;
    }

    @Override
    public void resign(int player) {
        if (playing()) {
            lines.get(player).clear();
            at[player] = -1; // 판에서 뺀다. 땅은 남는다
        }
        super.resign(player);
    }

    @Override
    public List<Integer> scores() {
        int[] count = new int[out.length];
        for (int v : board) {
            if (v > 0) count[v - 1]++;
        }
        return Arrays.stream(count).boxed().toList();
    }

    List<List<Integer>> lines() {
        return lines.stream().map(List::copyOf).toList();
    }

    @Override
    public List<Integer> moves() {
        return Arrays.stream(at).boxed().toList();
    }

    @Override
    public int[] board() {
        return board.clone();
    }
}
