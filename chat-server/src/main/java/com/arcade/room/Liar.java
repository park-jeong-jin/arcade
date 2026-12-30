package com.arcade.room;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.LongSupplier;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * 라이어 게임. 라운드마다 한 명이 라이어다. 주제는 모두 보고 제시어는 라이어만 모른다. 차례대로 한 줄씩 설명하고(셋이면 두 바퀴) 라이어를 투표한다.
 * 표가 동점이면 한 바퀴 더 설명하고 다시 투표하고, 또 동점이면 못 잡은 것이다.
 * 못 잡으면 라이어 2점, 잡혔지만 제시어를 맞히면 라이어 1점, 그것도 틀리면 나머지가 1점씩.
 * 바보 모드(fool)에서는 라이어도 같은 주제의 다른 제시어를 받아 자기가 라이어인 줄 모른다. 이때는 제시어 맞히기 없이 투표로 끝난다.
 * 라이어가 나가면 그 라운드는 점수 없이 넘어가고, 셋보다 적어지면 게임이 끝난다. rounds라운드 뒤 점수로 승자
 */
class Liar extends ScoreGame {

    static final int MIN_PLAYERS = 3, MAX_LINE = 60, SPEAK_MS = 45_000, VOTE_MS = 60_000, GUESS_MS = 30_000, REVEAL_MS = 9_000;

    enum Phase { SPEAK, VOTE, GUESS, REVEAL }

    /** 한 사람의 설명. 시간을 넘겨 말하지 못했으면 text가 비어 있다 */
    record Line(int seat, String text) {}

    /** 라운드 결과. decoy는 바보 모드에서 라이어가 받은 제시어, votes는 자리마다 고른 자리(-1 안 함), guess는 라이어가 맞혀 본 제시어. 라이어가 나가 무효면 gains가 모두 0 */
    record Reveal(int liar, String word, String decoy, List<Integer> votes, boolean caught, String guess, int[] gains) {}

    /**
     * 자리마다 보내는 이번 라운드. word는 내 제시어(라이어와 관전자는 null), liar는 내가 라이어인지(바보 모드에서는 알리지 않는다),
     * voted는 자리마다 투표했는지, vote는 내가 고른 자리(-1 아직), again은 동점이라 한 바퀴 더 하는 중인지, reveal은 공개하는 동안만, past는 끝난 라운드마다 라이어였던 자리
     */
    record Card(int round, Phase phase, String topic, String word, boolean liar, List<Line> lines,
                List<Boolean> voted, int vote, boolean again, Reveal reveal, List<Integer> past) {}

    /** 그림 맞히기의 제시어에, 그리기는 어려워도 말로 설명하기 좋은 주제를 더한다 */
    static final Map<String, List<String>> TOPICS = Stream.of(Drawing.WORDS, Map.of(
            "장소", List.of("영화관", "도서관", "병원", "학교", "공항", "놀이공원", "헬스장", "미용실", "은행", "찜질방", "수영장", "백화점", "PC방", "캠핑장", "동물원", "마트"),
            "운동", List.of("축구", "야구", "농구", "배구", "탁구", "테니스", "배드민턴", "수영", "골프", "볼링", "스키", "태권도", "복싱", "양궁", "씨름", "마라톤"),
            "직업", List.of("가수", "배우", "선생님", "변호사", "기자", "약사", "미용사", "운동선수", "프로게이머", "유튜버", "개발자", "택배기사", "군인", "비행기조종사", "사진작가", "판사"),
            "나라", List.of("미국", "일본", "중국", "프랑스", "영국", "이탈리아", "스페인", "독일", "브라질", "호주", "인도", "이집트", "태국", "베트남", "러시아", "스위스")))
            .flatMap(m -> m.entrySet().stream()).collect(java.util.stream.Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));

    private final int rounds;
    private final boolean fool;
    private final LongSupplier clock;
    private final Random random;
    private final int[] scores, votes;
    private final Set<String> used = new HashSet<>();
    private final List<Line> lines = new ArrayList<>();
    private final List<Integer> past = new ArrayList<>();
    private final Deque<Integer> speakers = new ArrayDeque<>();
    private int round, starter, liar;
    private String topic, word, decoy, guess;
    private Phase phase;
    private boolean again;
    private Reveal reveal;
    private long until;

    Liar(int players, int rounds, boolean fool) {
        this(players, rounds, fool, System::currentTimeMillis, new Random());
    }

    Liar(int players, int rounds, boolean fool, LongSupplier clock, Random random) {
        super(players);
        this.rounds = rounds;
        this.fool = fool;
        this.clock = clock;
        this.random = random;
        this.scores = new int[players];
        this.votes = new int[players];
        this.starter = random.nextInt(players);
        nextRound();
    }

    private void nextRound() {
        round++;
        List<Integer> left = Game.left(out);
        liar = left.get(random.nextInt(left.size()));
        starter = Game.next(starter, out);
        List<String> topics = TOPICS.keySet().stream().sorted().filter(t -> !t.equals(topic)).toList();
        topic = topics.get(random.nextInt(topics.size()));
        // 라운드는 최대 30이고 주제마다 단어가 열여섯 개 이상이라 두 개는 늘 남는다
        List<String> words = new ArrayList<>(TOPICS.get(topic).stream().filter(w -> !used.contains(w)).toList());
        word = words.remove(random.nextInt(words.size()));
        decoy = fool ? words.get(random.nextInt(words.size())) : null;
        used.add(word);
        guess = null;
        reveal = null;
        again = false;
        lines.clear();
        lap(left.size() <= MIN_PLAYERS ? 2 : 1);
    }

    /** starter부터 돌아가며 설명한다 */
    private void lap(int laps) {
        phase = Phase.SPEAK;
        Arrays.fill(votes, -1);
        for (int i = 0, p = out[starter] ? Game.next(starter, out) : starter; i < laps * Game.left(out).size(); i++, p = Game.next(p, out)) speakers.add(p);
        advance();
    }

    /** 다음 사람이 설명한다. 모두 했으면 투표 */
    private void advance() {
        if (speakers.isEmpty()) phase = Phase.VOTE;
        until = clock.getAsLong() + (speakers.isEmpty() ? VOTE_MS : SPEAK_MS);
    }

    /** 입력칸에 쓴 글. 내 차례의 설명이거나, 잡힌 라이어가 맞혀 보는 제시어 */
    void speak(int player, String text) {
        requirePlaying();
        if (player != turn()) throw new IllegalArgumentException("내 차례에 입력할 수 있습니다.");
        String line = text.strip();
        if (line.length() > MAX_LINE) throw new IllegalArgumentException(MAX_LINE + "자까지 쓸 수 있습니다.");
        if (phase == Phase.GUESS) {
            guess = line;
            reveal(true);
            return;
        }
        if (leaks(player, line)) throw new IllegalArgumentException("제시어를 그대로 말할 수 없습니다.");
        said(line);
    }

    private void said(String line) {
        lines.add(new Line(speakers.poll(), line));
        advance();
    }

    /** 이 사람이 아는 제시어가 글에 들어 있는지. 제시어를 모르는 라이어의 글은 막지 않는다(막으면 정답을 알려주는 셈이다) */
    boolean leaks(int player, String text) {
        String known = playing() && phase != Phase.REVEAL ? wordOf(player) : null;
        return known != null && Drawing.mentions(text, known);
    }

    private String wordOf(int seat) {
        return seat < 0 ? null : seat == liar ? decoy : word;
    }

    /** 투표. cell은 라이어로 고른 자리. 모두 투표하기 전까지는 바꿀 수 있다 */
    @Override
    public void place(int player, int cell) {
        requirePlaying();
        if (phase != Phase.VOTE || out[player]) return;
        if (cell < 0 || cell >= out.length || cell == player || out[cell]) throw new IllegalArgumentException("투표할 수 없는 사람입니다.");
        votes[player] = cell;
        tallyIfAllVoted();
    }

    private void tallyIfAllVoted() {
        if (Game.left(out).stream().allMatch(p -> votes[p] >= 0)) tally();
    }

    private void tally() {
        int[] counts = new int[votes.length];
        for (int p : Game.left(out)) if (votes[p] >= 0) counts[votes[p]]++;
        int most = Arrays.stream(counts).max().orElse(0);
        List<Integer> top = Game.left(out).stream().filter(p -> counts[p] == most).toList();
        boolean caught = top.equals(List.of(liar));
        if (top.size() > 1 && !again) {
            again = true;
            lap(1);
        } else if (caught && !fool) {
            phase = Phase.GUESS;
            until = clock.getAsLong() + GUESS_MS;
        } else {
            reveal(caught);
        }
    }

    private void reveal(boolean caught) {
        int[] gains = new int[scores.length];
        if (!out[liar]) {
            if (!caught) gains[liar] = 2;
            else if (guess != null && Drawing.normalize(guess).equals(Drawing.normalize(word))) gains[liar] = 1;
            else for (int p : Game.left(out)) if (p != liar) gains[p] = 1;
        }
        for (int p = 0; p < scores.length; p++) scores[p] += gains[p];
        reveal = new Reveal(liar, word, decoy, IntStream.of(votes).boxed().toList(), caught, guess, gains);
        past.add(liar);
        speakers.clear();
        phase = Phase.REVEAL;
        until = clock.getAsLong() + REVEAL_MS;
    }

    @Override
    public void timeOut() {
        switch (phase) {
            case SPEAK -> said("");
            case VOTE -> tally();
            case GUESS -> reveal(true);
            case REVEAL -> {
                if (round >= rounds) finish();
                else nextRound();
            }
        }
    }

    @Override
    boolean done() {
        return Game.left(out).size() < MIN_PLAYERS;
    }

    @Override
    public void resign(int player) {
        if (!playing() || out[player]) return;
        boolean speaking = turn() == player;
        super.resign(player);
        if (!playing() || phase == Phase.REVEAL) return;
        if (player == liar) {
            reveal(false);
            return;
        }
        speakers.removeIf(p -> p == player);
        votes[player] = -1;
        for (int p = 0; p < votes.length; p++) if (votes[p] == player) votes[p] = -1; // 나간 사람에게 준 표는 다시 고른다
        if (phase == Phase.SPEAK && speaking) advance();
        else if (phase == Phase.VOTE) tallyIfAllVoted();
    }

    /** 설명할 사람, 또는 제시어를 맞혀 보는 라이어. 투표와 공개 중에는 차례가 없다(-1) */
    @Override
    public int turn() {
        return phase == Phase.SPEAK ? speakers.peek() : phase == Phase.GUESS ? liar : -1;
    }

    @Override
    public long deadline() {
        return until;
    }

    /** seat이 -1이면 관전자 */
    Card card(int seat) {
        return new Card(round, phase, topic, wordOf(seat), seat == liar && !fool, List.copyOf(lines),
                IntStream.of(votes).mapToObj(v -> v >= 0).toList(), seat < 0 ? -1 : votes[seat], again, reveal, List.copyOf(past));
    }

    @Override
    public List<Integer> scores() {
        return IntStream.of(scores).boxed().toList();
    }
}
