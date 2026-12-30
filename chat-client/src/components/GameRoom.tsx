import { useEffect, useRef, useState } from 'react';
import { GAMES, LAST_GAME_KEY, type ChatMessage, type GameType, type RoomState, type SendRoom } from '../hooks/useChat';
import AlkkagiBoard from './Alkkagi';
import ArrowBoard from './Arrows';
import BingoBoard from './Bingo';
import BlackjackBoard, { DRAW_MS } from './Blackjack';
import { Bubbles, Clock, Countdown, HostNote, PHONE, TurnNote, useMedia, type Hud } from './Board';
import ColorMixBoard from './ColorMix';
import GamePicker, { GameIcon } from './GamePicker';
import Guesses from './Guess';
import LiarBoard from './Liar';
import { Gear } from './MenuBar';
import Quiz from './Quiz';
import CardTable from './OneCard';
import PairsBoard from './Pairs';
import PlanetsBoard from './Planets';
import { Stone, type Tone } from './pixels';
import type { PointerProps } from './Pointer';
import ReactionBoard from './Reaction';
import RulesForm, { ONE_CLOCK, ruleSummary } from './Rules';
import SequenceBoard from './Sequence';
import ShellBoard from './Shell';
import Sketch, { type SketchProps } from './Sketch';
import SnakesBoard from './Snakes';
import SnowballBoard from './Snowball';
import SumBoard from './SumTen';
import TenSecondsBoard from './TenSeconds';
import TerritoryBoard from './Territory';
import TowerBoard from './Tower';
import Sentence from './Typing';
import { HostMark } from './UserList';
import YachtBoard from './Yacht';

// 칸을 누르는 판의 한 변. DOTS는 점·선·상자 격자 (상자 4x4)
const SIZES: Partial<Record<GameType, number>> = { OMOK: 15, TICTACTOE: 3, OTHELLO: 8, DOTS: 9 };
/** 차례 시간을 넘기면 서버가 대신 하는 일. "시간이 지나면 …" */
const AUTO: Partial<Record<GameType, string>> = {
  OMOK: '아무 데나 대신 둬요', TICTACTOE: '아무 데나 대신 둬요', OTHELLO: '아무 데나 대신 둬요', DOTS: '아무 선이나 대신 그어요',
  BASEBALL: '숫자를 대신 불러요', UPDOWN: '숫자를 대신 불러요', BINGO: '숫자를 대신 불러요', ONECARD: '카드를 뽑아요', PAIRS: '카드를 대신 뒤집어요',
  ALKKAGI: '돌을 대신 튕겨요', SNOWBALL: '대신 던져요', SNAKES: '주사위를 대신 굴려요', YACHT: '점수를 대신 적어요',
};

interface Props {
  room: RoomState;
  /** 게임방 채팅. 방금 한 말을 이름 밑에 말풍선으로 띄운다 */
  chats: ChatMessage[];
  connected: boolean;
  /** 방에 관한 요청을 서버로 보낸다 */
  send: SendRoom;
  onRemoteStroke: SketchProps['onRemoteStroke'];
  onRemotePointer: PointerProps['onRemotePointer'];
}

/** 게임 방. 규칙 판정은 서버가 하고, 여기서는 받은 상태를 그리기만 한다 */
export default function GameRoom({ room: state, chats, connected, send, onRemoteStroke, onRemotePointer }: Props) {
  // 서버는 끝난 판을 다음 판까지 남겨 둔다. 그 뒤에 관전으로 들어왔으면 보지도 않은 판이라 결과를 띄우지 않는다
  const [resultSeen, setResultSeen] = useState(() => state.me < 0 && !state.playing && (!state.medley || state.medley.over));
  // 랜덤 게임이 끝나고 결과를 확인했으면 마지막 게임 대신 다시 랜덤 게임 방으로 보인다
  const live: RoomState = resultSeen && state.medley?.over
    ? { ...state, game: 'RANDOM', rules: state.medley.rules, seatNames: state.players.map((_, i) => `${i + 1}번`), medley: null } : state;
  const medley = live.medley ?? null;
  // 게임 중인지. 랜덤 게임은 판 사이에 쉬는 동안(playing이 false)에도 게임 중이다
  const busy = live.playing || (medley !== null && !medley.over);
  // 방장이 고른 게임과 규칙. 랜덤 게임 중에는 지금 하는 게임(game, rules)과 다르다
  const chosen = medley ? { game: 'RANDOM' as GameType, rules: medley.rules } : { game: live.game, rules: live.rules };
  // 예약한 사람은 게임이 끝나면 바로 앉는다. 결과를 보는 동안은 지난 판에 없던 사람이니 그 자리를 비워 보여준다
  const fresh = (name: string | null) => name !== null && live.reserved.includes(name);
  const room = busy || resultSeen || live.reserved.length === 0 ? live
    : { ...live, players: live.players.map((name) => (fresh(name) ? null : name)), me: live.booked ? -1 : live.me };
  const { game, players: names, moves, board, turn, legal, forbidden, playing, winner, rules, host, isHost, me } = room;
  const size = SIZES[game] ?? 0;
  const seats = room.seatNames;
  const guessing = game === 'BASEBALL' || game === 'UPDOWN';
  // 방금 누른 금수 자리. n은 같은 자리를 또 눌러도 애니메이션을 다시 시작하게 하는 key
  const [denied, setDenied] = useState<{ cell: number; rule: string; n: number } | null>(null);
  // 휴대폰 오목은 칸이 작아 옆 칸을 누르기 쉽다. 한 번 눌러 고르고 다시 눌러 둔다
  const [aimed, setAimed] = useState<number | null>(null);
  useEffect(() => setAimed(null), [moves.length, playing]);
  const confirmRef = useRef<HTMLDialogElement>(null);
  const [picking, setPicking] = useState(false); // 방 설정 창에서 게임 목록을 펼쳤는지
  const settingsRef = useRef<HTMLDialogElement>(null);
  const pickerRef = useRef<HTMLDialogElement>(null); // 대기 카드에서 게임 바꾸기: 페이지가 길어지지 않게 창으로 띄운다
  const titleRef = useRef<HTMLInputElement>(null);
  const [asking, setAsking] = useState<'leave' | 'resign'>('leave');
  // 관전자(me -1)와 차례가 없는 단계(turn -1: 타자 대결, 빙고 준비)가 같다고 내 차례로 치지 않게 me >= 0을 함께 본다
  const myTurn = playing && me >= 0 && turn === me;
  const vacant = live.players.flatMap((name, i) => (name === null ? [i] : []));
  const missing = room.minPlayers - names.filter((name) => name !== null).length; // 0 이하면 시작할 수 있다
  // 추측 게임은 아무도 추측하지 않고 무승부로 끝날 수 있다. 끝나면 정답(answer)이 공개된다
  // 시간이 끝나는 게임은 아무도 점수를 못 내고 끝날 수 있다. 판이 있으면 한 판이 있었던 것
  const finished = !playing && (winner !== null || moves.length > 0 || (guessing && room.answer !== null)
    || (ONE_CLOCK.includes(game) && board.length > 0) || room.cups !== null || room.towers.length > 0 || room.jars.length > 0 || !!room.quiz || !!room.mix || !!room.tenSec || !!room.sequence || !!room.liar || !!room.blackjack || !!medley?.over);
  const last = moves[moves.length - 1];
  // 점수: 리버시는 돌, 도트 앤 박스는 상자(홀수행 홀수열)의 수
  const isBox = (cell: number) => cell % size % 2 === 1 && Math.floor(cell / size) % 2 === 1;
  const scored = board.filter((_, cell) => game !== 'DOTS' || isBox(cell));
  const counts = [scored.filter((s) => s === 1).length, scored.filter((s) => s === 2).length];
  const counted = game === 'OTHELLO' || game === 'DOTS';
  const score = counted && finished ? ` (${counts[0]} : ${counts[1]})` : '';
  // 정답은 추측 게임만. 그림 맞히기·타자 대결의 answer는 지난 라운드의 제시어·문장이라 결과에 붙이지 않는다
  const answer = guessing && room.answer ? ` (정답 ${room.answer})` : '';
  // 무한 틱택토: 지금 둘 사람이 이미 3개면, 다음에 두는 순간 가장 오래된 것이 사라진다 (번갈아 두니 하나 건너 하나가 내 수)
  const mine = game === 'TICTACTOE' && rules.vanishing && playing ? moves.filter((_, i) => i % 2 === turn).slice(-3) : [];
  const vanishNext = mine.length === 3 ? mine[0] : null;
  const drawing = game === 'DRAW';
  const bingo = game === 'BINGO';
  const typing = game === 'TYPING' || game === 'MATH'; // 둘 다 문제를 보고 입력칸에 먼저 치는 게임
  const pointGame = drawing || typing || game === 'REACTION' || game === 'SHELL' || game === 'QUIZ' || game === 'COLORMIX' || game === 'PAIRS'
    || game === 'TENSEC' || game === 'SEQUENCE' || game === 'LIAR' || game === 'BLACKJACK' || ONE_CLOCK.includes(game); // 점수로 겨루고 순위표를 위에 보여주는 게임
  const yacht = game === 'YACHT'; // 차례가 있지만 점수로 겨룬다. 점수는 자기 점수표에 보인다
  const bingoSetup = bingo && playing && turn < 0;
  const onecard = game === 'ONECARD';
  const hudGame = !pointGame && !bingo && !onecard; // 순위표 대신 HUD(양쪽 이름판, 가운데 시계)를 쓰는 게임
  const over = game === 'SNOWBALL' || yacht; // HUD를 게임판 위에 겹치는 게임. 차례와 안내도 판 안에 있다
  const draw = guessing ? '아무도 못 맞혔어요' : pointGame || yacht ? '공동 1등' : bingo ? '공동 우승' : '무승부';
  // 원카드는 꼴찌까지 순위가 나온다: "1등 철수 · 2등 영희 · 꼴찌 민수"
  const ranks = room.table?.ranks ?? [];
  const rankName = (n: number) => (n === ranks.length - 1 && n > 0 && !playing ? '꼴찌' : `${n + 1}등`);
  // 점수로 겨루는 게임(그림 맞히기, 타자·암산 대결, 빙고)은 점수순 순위. 같은 점수는 같은 등수 (1, 1, 3등)
  const unit = bingo ? '줄' : game === 'TERRITORY' ? '칸' : game === 'TOWER' ? '층' : game === 'PAIRS' ? '쌍' : game === 'SEQUENCE' ? '번' : game === 'BLACKJACK' ? '칩' : '점';
  // 블랙잭: 딜러가 카드를 다 뒤집기 전에 이름판의 칩이 먼저 바뀌면 결과가 새니, 그때까지는 바뀌기 전 칩을 보여준다
  const jack = playing && room.blackjack?.phase === 'SETTLE' ? room.blackjack : null;
  const [flipped, setFlipped] = useState(0); // 딜러를 다 본 판
  useEffect(() => {
    if (!jack) return setFlipped(0);
    const id = setTimeout(() => setFlipped(jack.round), (jack.dealer.length - 1) * DRAW_MS);
    return () => clearTimeout(id);
  }, [jack?.round]); // eslint-disable-line react-hooks/exhaustive-deps
  const ranked = names.flatMap((name, i) => {
    if (name === null) return [];
    const points = (room.scores[i] ?? 0) - (jack && flipped !== jack.round ? jack.hands[i].gain : 0);
    // 상대가 기권하면 점수가 낮아도 이긴다. 랜덤 게임이 끝나면 winner는 최종 우승자라 이번 판 순위에 쓰지 않는다
    return [{ i, name, points, key: name === winner && !medley?.over ? Infinity : points }];
  }).sort((a, b) => (a.key === b.key ? 0 : b.key - a.key));
  const place = (key: number) => ranked.findIndex((x) => x.key === key) + 1;
  const tiedTop = ranked.length > 1 && ranked[1].key === ranked[0].key;
  const result: ResultInfo = onecard && ranks.length > 0
    ? { title: `${names[ranks[0]] ?? '(나감)'} 1등!`, rows: ranks.map((seat, n) => ({ rank: rankName(n), name: names[seat] ?? '(나감)', mine: seat === me })) }
    : (pointGame || bingo || yacht) && ranked.length > 0
      ? {
        title: ranked.length === 1 ? `${ranked[0].points}${unit}` : tiedTop ? draw : `${ranked[0].name} 우승!`,
        rows: ranked.map(({ i, name, points, key }) => ({ rank: `${place(key)}등`, name, value: `${points}${unit}`, mine: i === me })),
      }
      : { title: winner === null ? draw : `${winner} 승리!`, sub: (score + answer).trim() || undefined, rows: [] };

  // 랜덤 게임에서 판이 끝났을 때: 이번 판에 얻은 점수와 지금까지의 합
  const totals = medley ? names.flatMap((name, i) => (name === null ? [] : [{ i, name, total: medley.totals[i], gain: medley.gains[i] }]))
    .sort((a, b) => b.total - a.total) : [];
  const champions = totals.filter((t) => t.total === totals[0].total);
  const shownResult: ResultInfo = !medley ? result : {
    title: !medley.over ? (winner === null ? result.title : `${winner} 1등!`) : champions.length === 1 ? `${champions[0].name} 최종 우승!` : '공동 우승',
    sub: `${medley.round}/${medley.rounds} ${GAMES[game].label}${medley.round === medley.rounds ? ' · 점수 2배' : ''}`,
    rows: totals.map(({ i, name, total, gain }) => ({
      rank: `${totals.findIndex((t) => t.total === total) + 1}등`, name, value: `${gain > 0 ? `+${gain} → ` : ''}${total}점`, mine: i === me,
    })),
  };
  if (!busy && winner !== null && room.streak?.name === winner) shownResult.sub = [shownResult.sub, `🔥 ${room.streak.count}연승!`].filter(Boolean).join(' · ');
  const streak = (name: string) => room.streak?.name === name && <span className="streak" role="img" aria-label={`${room.streak.count}연승`} title={`${room.streak.count}연승`}>🔥{room.streak.count}</span>;
  const say = (name: string) => <Bubbles messages={chats.filter((m) => m.type === 'CHAT' && m.sender === name)} />;
  // 이번 판에서 나간 사람은 흐린 이름으로 남긴다. 기권하고 앉아 있는 사람은 이름 옆에 적는다. 새 판이나 대기실에서는 보이지 않는다
  const inMatch = playing || (finished && !resultSeen);
  const leavers = inMatch ? room.quit.flatMap((name, i) => (name !== null && names[i] === null ? [{ i, name }] : [])) : [];
  const gaveUp = (i: number) => inMatch && names[i] !== null && room.quit[i] !== null;
  const leaverRows = leavers.map(({ i, name }) => (
    <li key={`quit${i}`} className="quit"><span className="rank">–</span><Mark game={game} seat={i} label={seats[i]} /><span className="who">{name}</span><span className="value">나감</span></li>
  ));
  const upNext = medley?.next && <NextGame game={medley.next} last={medley.round + 1 === medley.rounds} room={room} />;

  // 게임 영역 위에 띄우는 안내. 꼭 알아야 할 때만 쓴다. 누구 차례·점수·목표·결과는 칩, 설정, 결과 카드가 이미 보여준다
  let note: string | null = myTurn && !hudGame ? '내 차례예요' : null;
  if (playing && vanishNext !== null) note = `${note ? `${note} · ` : ''}흐린 표시가 다음에 사라져요`;
  if (bingoSetup) {
    note = me < 0 ? '모두 판을 준비하는 중…' : room.ready[me] ? '다른 사람이 준비하기를 기다리는 중…' : '판을 섞어보고 준비를 눌러주세요';
  }
  if (playing && drawing) {
    note = turn === me
      ? `제시어: ${room.prompt} · 그려주세요!`
      : `${names[turn]}님이 그리는 중 · ${room.prompt}${me >= 0 ? ' · 채팅으로 맞혀보세요' : ''}`;
  }
  if (playing && onecard && room.table) {
    const p = room.table.penalty;
    note = ranks.includes(me)
      ? `다 털었어요! ${ranks.indexOf(me) + 1}등 · 끝날 때까지 구경해요`
      : myTurn
      ? p > 0 ? `공격 +${p}! 공격 카드로 막거나 ${p}장 먹기` : '낼 카드를 고르세요'
      : p > 0 ? `${names[turn]} 차례 · 공격 +${p}` : null;
  }
  // 안내가 한 번도 뜨지 않는 게임은 자리도 비워 두지 않는다. 그만큼 판이 커진다
  // 원카드의 안내는 판 안에 있다
  const noNote = onecard && (playing || finished) || ((hudGame && game !== 'OMOK' && game !== 'TICTACTOE') || (pointGame && !drawing && game !== 'PAIRS')) && (playing || finished);
  if (myTurn && aimed !== null) note = '한 번 더 누르면 둬요';
  if (denied) note = `${denied.rule} 금지 자리입니다`;
  const noteClass = `game-note${denied ? ' denied' : myTurn && !bingoSetup ? ' mine-turn' : ''}`;
  const auto = playing && turn >= 0 && !denied ? (yacht && room.board[5] === 0 ? '주사위를 대신 굴려요' : AUTO[game]) : undefined; // 야추 board[5]는 이번 차례에 굴린 수

  // 결과를 확인했으면 다음 판 대기. 첫 판 전과 같이 게임판 자리에 규칙 카드를 보여준다
  // 결과는 각자 확인을 눌러야 닫힌다. 방장이 게임·규칙을 바꿔 판이 치워져도(finished가 풀려도) 대기 카드 위에 남는다
  const [kept, setKept] = useState<ResultInfo | null>(null);
  useEffect(() => { if (finished && !resultSeen) setKept(shownResult); }, [finished]); // eslint-disable-line react-hooks/exhaustive-deps
  useEffect(() => { if (playing) { setResultSeen(false); setKept(null); } }, [playing]);
  const waiting = !playing && (!finished || resultSeen);
  // 원카드: 진행 중에는 차례 순서(지금 차례부터 진행 방향으로), 다 턴 사람과 탈락한 사람은 아래. 끝나면 순위대로
  const oneRows = (() => {
    const tb = room.table;
    if (!onecard || !tb || waiting) return null;
    const n = names.length, step = tb.clockwise ? 1 : n - 1;
    const order: number[] = [];
    if (playing) {
      for (let k = 0, s = turn; k < n; k++, s = (s + step) % n) {
        if (names[s] !== null && !ranks.includes(s) && tb.counts[s] >= 0) order.push(s);
      }
    }
    const rest = names.flatMap((name, s) => (name !== null && !order.includes(s) && !ranks.includes(s) ? [s] : []));
    return [...order, ...ranks.filter((s) => names[s] !== null), ...rest].map((i, k) => ({
      i, name: names[i]!,
      label: ranks.includes(i) ? rankName(ranks.indexOf(i)) : tb.counts[i] < 0 ? '탈락' : playing ? `${k + 1}` : '',
      value: ranks.includes(i) ? '' : tb.counts[i] < 0 ? '' : `${tb.counts[i]}장`,
    }));
  })();
  // 실시간 순위표: 점수로 겨루는 게임(빙고 준비 단계 빼고)이 진행 중이거나 끝난 판을 볼 때
  const narrow = useMedia(PHONE);
  /** 이름판을 이름과 점수 두 줄로 쌓아 한 줄에 여럿 놓는다. 휴대폰이거나 넷부터 */
  const compact = (n: number) => (narrow || n > 3 ? ' compact' : '');
  // 시계가 판 안에 있는 게임은 이름판에 또 보여주지 않는다
  const rankClock = (i: number) => playing && turn === i && room.turnMs !== null && !onecard && game !== 'SEQUENCE' && game !== 'LIAR' && <Countdown room={room} ms={room.turnMs} />;
  const liveRanks = (pointGame || bingo) && !waiting && !bingoSetup && ranked.length > 0;
  // HUD에 보이는 점수: 리버시·도트 앤 박스는 차지한 수, 알까기는 남은 돌
  const hudValue = (i: number) => (counted ? counts[i] : room.alkkagi?.stones.filter((s) => s.owner === i && s.alive).length);
  const hud: Hud = (seat, below) => {
    const all = names.flatMap((name, i) => (name ?? leavers.find((l) => l.i === i)?.name ?? null) === null ? [] : [i]);
    const side = (part: number[]) => (
      <div className="hud-side">
        {part.map((i) => {
          const name = names[i], extra = seat?.(i), value = extra?.value ?? hudValue(i);
          const state = name === null ? '나감' : gaveUp(i) ? '기권' : room.offline.includes(name) ? '연결 끊김' : null;
          return (
            <div key={i} className={`hud-seat${playing && turn === i ? ' turn' : ''}${name === null ? ' quit' : ''}`}>
              {extra?.bar}
              <div className="hud-name">
                <Mark game={game} seat={i} label={seats[i]} />
                {name !== null && streak(name)}
                <span className="title">{name ?? room.quit[i]}{i === me && ' (나)'}</span>
                {state && <small>{state}</small>}
                {value !== undefined && <b>{value}</b>}
              </div>
              {name !== null && say(name)}
            </div>
          );
        })}
      </div>
    );
    const half = Math.ceil(all.length / 2);
    return (
      <div className={`hud${over ? ' over' : ''}${all.length > 2 ? ' many' : ''}`} style={{ '--n': all.length } as React.CSSProperties}>
        {/* 야추는 점수표에 이름과 점수가 다 있다 */}
        {!yacht && side(all.slice(0, half))}
        <Clock room={room} auto={auto}>{below}</Clock>
        {!yacht && side(all.slice(half))}
      </div>
    );
  };
  const toLobby = () => { setResultSeen(true); setKept(null); };
  const canTurn = connected && myTurn; // 차례가 있는 게임에서 둘 수 있는지
  const canPlay = connected && playing && me >= 0 && room.quit[me] === null; // 차례가 없는 게임에서 할 수 있는지. 기권했으면 앉아서 보기만 한다
  // 준비: 방장 말고 앉은 사람이 모두 준비해야 방장이 시작한다
  const guests = names.flatMap((name, i) => (name !== null && name !== host ? [i] : []));
  const readyCount = guests.filter((i) => room.standby[i]).length;
  const allReady = readyCount === guests.length;
  useEffect(() => {
    if (playing) localStorage.setItem(LAST_GAME_KEY, chosen.game); // 다음에 방을 만들 때 이 게임으로
  }, [playing, chosen.game]);
  // '한 판 더': 앉은 사람은 준비까지 한 번에. 방장은 모두 준비하는 대로 자동으로 시작한다. 게임을 바꾸거나 자리를 뜨면 취소된다
  const [again, setAgain] = useState(false);
  const canStart = connected && missing <= 0 && allReady && !live.players.some((name) => name !== null && live.offline.includes(name));
  useEffect(() => { if (!isHost || busy || live.me < 0) setAgain(false); }, [isHost, busy, live.me < 0]); // eslint-disable-line react-hooks/exhaustive-deps
  useEffect(() => setAgain(false), [chosen.game]);
  useEffect(() => { if (again && canStart) { setAgain(false); send('start'); } }, [again, canStart]); // eslint-disable-line react-hooks/exhaustive-deps
  const onAgain = live.me < 0 ? undefined : () => {
    if (isHost) setAgain(true);
    else if (!live.standby[live.me]) send('ready', { ready: true });
    toLobby();
  };

  const card = finished && <Result info={shownResult} now={room.resigned} medley={medley !== null} next={upNext} onClose={toLobby} onAgain={connected ? onAgain : undefined} />;

  const onMove = (cell: number) => send('move', { cell });
  const onShoot = (stone: number, dx: number, dy: number) => send('shoot', { stone, dx, dy });
  const click = (cell: number) => {
    const rule = forbidden[cell];
    if (rule) {
      setDenied((prev) => ({ cell, rule, n: (prev?.n ?? 0) + 1 }));
      return;
    }
    setDenied(null);
    if (game === 'OMOK' && aimed !== cell && matchMedia('(pointer: coarse) and (max-width: 599px)').matches) {
      setAimed(cell);
      return;
    }
    onMove(cell);
  };

  // confirm()은 메인 스레드를 막아 하트비트가 끊기므로 <dialog>로 묻는다
  const ask = (what: 'leave' | 'resign') => {
    const dialog = confirmRef.current;
    if (busy && me >= 0 && dialog) {
      setAsking(what);
      dialog.returnValue = '';
      dialog.showModal();
    } else if (what === 'leave') {
      send('leave');
    }
  };

  // 첫 판 전 대기 중에는 게임판 자리에 규칙을 펼쳐 둔다. 방장만 바꾸고, 나머지는 같은 화면을 보기만 한다
  const rulesPanel = (
    <>
      <div className="rules-game" title={GAMES[chosen.game].desc}>
        <span className="icon" aria-hidden="true"><GameIcon type={chosen.game} /></span>
        <span className="rules-name"><strong>{GAMES[chosen.game].label}</strong><small>{GAMES[chosen.game].players}</small></span>
        {isHost && <button type="button" className="plain" aria-expanded={picking && !busy} disabled={!connected || busy}
          onClick={() => waiting ? pickerRef.current?.showModal() : setPicking(!picking)}>{picking && !waiting ? '접기' : '게임 바꾸기'}</button>}
      </div>
      {/* 방 설정 창에서는 게임 목록을 이 자리에 펼친다(창 위에 창을 띄우지 않게). 고르면 바로 바뀌고 접힌다 */}
      {picking && !busy && !waiting && (
        <GamePicker value={chosen.game} onChange={(g) => { if (g !== chosen.game) send('game', { game: g }); setPicking(false); }} />
      )}
      {busy && <p className="settings-note">게임 중에는 게임과 규칙을 바꿀 수 없어요</p>}
      <RulesForm game={chosen.game} rules={chosen.rules} onRules={(next) => send('rules', next)} disabled={!connected || busy || !isHost} hidden={picking && !busy && !waiting} />
    </>
  );

  return (
    <section className="rooms game-room" data-game={game} aria-label={room.title}>
      <header>
        <div className="room-title">
          <span className="icon" aria-hidden="true"><GameIcon type={game} /></span>
          <div>
            <strong className="title">{room.title}</strong>
            <small className="meta" title={GAMES[game].desc}>{medley && medley.round > 0 && `랜덤 ${medley.round}/${medley.rounds} · `}{ruleSummary(game, rules)}</small>
          </div>
          {isHost && (
            <button type="button" className="gear" aria-label="방 설정" title="방 설정" onClick={() => settingsRef.current?.showModal()}><Gear /></button>
          )}
        </div>
        {room.spectators.length > 0 && (
          <span className="meta" title={room.spectators.join(', ')}>관전 {room.spectators.length}</span>
        )}
        {live.me < 0 && <span className="meta">관전 중</span>}
        {busy && me < 0 && (room.booked || vacant.length > room.reserved.length) && (
          <button type="button" className={room.booked ? 'plain' : 'primary'} disabled={!connected} onClick={() => send('reserve', { on: !room.booked })}>
            {room.booked ? '예약 취소' : '다음 판 예약'}
          </button>
        )}
        {live.me >= 0 && !busy && (
          <button type="button" className="plain" disabled={!connected} onClick={() => send('seat', { seat: -1 })}>관전하기</button>
        )}
        {me >= 0 && playing && (
          <button type="button" className="plain danger" disabled={!connected} onClick={() => ask('resign')}>기권</button>
        )}
        <button type="button" className="plain" onClick={() => ask('leave')}>나가기</button>
      </header>
      <dialog ref={confirmRef} className="settings center confirm" onClose={(e) => {
        const v = e.currentTarget.returnValue;
        if (v === 'leave' || v === 'resign') send(v);
      }}>
        <form method="dialog">
          <p>{asking === 'leave' ? '게임 중에 나가면 패배합니다. 나갈까요?' : '기권하면 패배합니다. 기권할까요?'}</p>
          <div>
            <button value="" className="plain">취소</button>
            <button value={asking} className="danger">{asking === 'leave' ? '나가기' : '기권'}</button>
          </div>
        </form>
      </dialog>

      {/* 앉은 사람은 칩 하나씩, 빈자리는 칩 하나로 묶는다. 관전자가 누르면 첫 빈자리에 앉는다.
          시작할 때 서버가 앞자리부터 다시 채우고 판마다 순서를 돌리니, 앉은 사람이 번호를 바꿀 이유는 없다.
          게임 중에는 앉을 수 없으니 숨긴다 */}
      {/* 점수로 겨루는 게임은 진행 중·결과를 볼 때 점수순 실시간 순위표. 대기 중에는 아래 칩(준비 표시) */}
      {oneRows ? (
        <ol className={`live-ranks one-order${compact(oneRows.length)}`} aria-label={playing ? '차례 순서' : '순위'}>
          {oneRows.map(({ i, name, label, value }) => (
            <li key={i} className={`${playing && turn === i ? 'turn' : ''}${i === me ? ' mine' : ''}`}>
              <span className="rank">{label}</span>
              <Mark game={game} seat={i} label={seats[i]} />
              <span className="who">{streak(name)}{name}{i === me && <em> (나)</em>}{gaveUp(i) && <em> · 기권</em>}{room.offline.includes(name) && <em> · 연결 끊김</em>}</span>
              {rankClock(i)}
              {/* 외친 사람만. 한 장인데 안 외친 사람은 따로 알려주지 않는다. 장수를 보고 눈치껏 잡는다 */}
              <span className="value">{playing && room.table?.called.includes(i) && <span className="one-mark">원카드!</span>}{value}</span>
              {say(name)}
            </li>
          ))}
          {leaverRows}
        </ol>
      ) : liveRanks ? (
        <ol className={`live-ranks${compact(ranked.length)}`} aria-label="실시간 순위">
          {ranked.map(({ i, name, points, key }) => (
            <li key={i} className={`${playing && turn === i ? 'turn' : ''}${i === me ? ' mine' : ''}${ranked[0].key === key && points > 0 ? ' top' : ''}`}>
              <span className="rank">{place(key)}</span>
              <Mark game={game} seat={i} label={seats[i]} />
              <span className="who">{streak(name)}{name}{i === me && <em> (나)</em>}{gaveUp(i) ? <em> · 기권</em> : (room.sequence?.out[i] || room.blackjack?.hands[i].out) && <em> · 탈락</em>}{room.offline.includes(name) && <em> · 연결 끊김</em>}</span>
              {rankClock(i)}
              <span className="value">{points}{unit}</span>
              {say(name)}
            </li>
          ))}
          {leaverRows}
        </ol>
      ) : (waiting || !hudGame) && (
      <div className="players">
        {live.players.map((name, i) => name !== null && (
          <div key={i} className="player">
            <Mark game={game} seat={i} label={seats[i]} />
            {name === host && <HostMark />}
            {streak(name)}
            <span className="title">{name}{i === live.me && ' (나)'}</span>
            {counted && !fresh(name) && (playing || finished) && <span className="meta">{counts[i]}개</span>}
            {pointGame && !fresh(name) && (playing || finished) && <span className="meta">{room.scores[i] ?? 0}{unit}</span>}
            {bingoSetup && <span className="meta">{room.ready[i] ? '준비 완료' : '준비 중'}</span>}
            {bingo && !bingoSetup && !fresh(name) && (playing || finished) && <span className="meta">{room.scores[i] ?? 0}줄</span>}
            {room.table && !fresh(name) && (ranks.includes(i) ? <span className="meta rank-mark">{rankName(ranks.indexOf(i))}</span>
              : room.table.counts[i] < 0 ? <span className="meta">탈락</span> : <span className="meta">{room.table.counts[i]}장</span>)}
            {!busy && name !== host && <span className={room.standby[i] ? 'meta ready-mark on' : 'meta ready-mark'}>{room.standby[i] ? '준비 완료' : '준비 전'}</span>}
            {isHost && !busy && name !== host && !room.offline.includes(name) && (
              <button type="button" className="plain bench" disabled={!connected} onClick={() => send('host', { seat: i })}>방장 넘기기</button>
            )}
            {isHost && !busy && name !== host && !room.standby[i] && (
              <button type="button" className="plain bench" disabled={!connected} onClick={() => send('bench', { seat: i })}>관전으로</button>
            )}
            {gaveUp(i) && <span className="meta">기권</span>}
            {room.offline.includes(name) && <span className="meta">연결 끊김</span>}
            {say(name)}
          </div>
        ))}
        {leavers.map(({ i, name }) => (
          <div key={`quit${i}`} className="player quit">
            <Mark game={game} seat={i} label={seats[i]} />
            <span className="title">{name}</span>
            <span className="meta">나감</span>
          </div>
        ))}
        {!busy && vacant.length > 0 && (
          <button type="button" className={live.me < 0 ? 'player vacant invite' : 'player vacant'}
            disabled={!connected || live.me >= 0} onClick={() => send('seat', { seat: vacant[0] })}>
            <Mark game={game} seat={vacant[0]} label={seats[vacant[0]]} />
            <span>{vacant.length === 1 ? `${seats[vacant[0]]} 빈자리` : `빈자리 ${vacant.length}`}</span>
            {live.me < 0 && <span className="meta">앉기</span>}
          </button>
        )}
      </div>
      )}
      {/* 방 설정(방장만): 제목, 게임, 규칙. 제목은 게임 중에도 바꾸고, 게임과 규칙은 게임 중이 아닐 때만 */}
      <dialog ref={settingsRef} className="settings center room-settings" aria-label="방 설정" onClose={() => setPicking(false)}
        onClick={(e) => e.target === e.currentTarget && e.currentTarget.close()}>
        <div className="room-settings-body">
          <form className="title-form" onSubmit={(e) => {
            e.preventDefault();
            const title = titleRef.current!.value.trim();
            if (title && title !== room.title) send('title', { title });
          }}>
            <label htmlFor="room-title-edit">방 제목</label>
            <div>
              {/* key: 다른 곳에서 제목이 바뀌면 입력칸도 새 제목으로 */}
              <input id="room-title-edit" ref={titleRef} key={room.title} defaultValue={room.title} required maxLength={30} autoComplete="off" />
              <button type="submit" className="primary" disabled={!connected}>변경</button>
            </div>
          </form>
          {waiting ? <p className="settings-hint">게임과 규칙은 게임판 자리에서 바로 바꿀 수 있어요</p> : rulesPanel}
          <button type="button" className="plain close" onClick={() => settingsRef.current?.close()}>닫기</button>
        </div>
      </dialog>

      <dialog ref={pickerRef} className="settings center game-picker-dialog" aria-label="게임 바꾸기"
        onClick={(e) => e.target === e.currentTarget && e.currentTarget.close()}>
        <div className="room-settings-body">
          <strong className="dialog-title">게임 바꾸기</strong>
          {waiting && <GamePicker value={chosen.game} onChange={(g) => { if (g !== chosen.game) send('game', { game: g }); pickerRef.current?.close(); }} />}
          <button type="button" className="plain close" onClick={() => pickerRef.current?.close()}>닫기</button>
        </div>
      </dialog>

      {/* 게임 영역. 넓은 화면에서는 남는 높이의 세로 가운데에 둔다. 안내 자리는 비어 있어도 높이를 지켜 판이 흔들리지 않게 */}
      <div className="game-stage">
      {hudGame && !over && !waiting && hud()}
      {room.hostMs !== null && <HostNote room={room} ms={room.hostMs} />}
      {!noNote && (auto && !hudGame && room.turnMs !== null
        ? <TurnNote room={room} ms={room.turnMs} auto={auto} mine={myTurn} className={noteClass}>{note}</TurnNote>
        : <p role="status" className={noteClass}>{note}</p>)}
      {waiting && upNext ? <div className="lobby-card">{upNext}</div> : waiting ? (
        <div className="lobby-card">
          {kept && <Result info={kept} onClose={toLobby} onAgain={connected ? onAgain : undefined} />}
          {rulesPanel}
          <div className="lobby-start">
            <span>{missing > 0 ? `${missing}명 더 앉으면 시작할 수 있어요`
              : !allReady ? `준비 ${readyCount}/${guests.length} · 모두 준비하면 ${isHost ? (again ? '바로 시작해요' : '시작할 수 있어요') : '방장이 시작해요'}`
              : isHost ? '모두 준비했어요' : me >= 0 ? '방장이 시작하기를 기다리는 중…' : '방장이 규칙을 정하고 시작해요'}
              {/* 서버 Room.HOST_MS와 같다 */}
              {room.hostMs !== null && <small className="meta"> · 방장이 1분 {missing > 0 ? '안에 앉지' : '동안 시작하지'} 않으면 방장이 바뀌어요</small>}</span>
            {isHost ? (
              <button type="button" className="primary" disabled={!connected || missing > 0 || !allReady} onClick={() => send('start')}>{finished ? '다시 시작' : '시작하기'}</button>
            ) : me >= 0 ? (
              <button type="button" className={room.standby[me] ? 'plain' : 'primary'} disabled={!connected} onClick={() => send('ready', { ready: !room.standby[me] })}>
                {room.standby[me] ? '준비 취소' : '준비'}
              </button>
            ) : null}
          </div>
        </div>
      ) : onecard ? room.table && (
        <CardTable room={room} table={room.table} canMove={canTurn} canCall={canPlay && !ranks.includes(me) && room.table.counts[me] >= 0} onMove={onMove} auto={AUTO[game]} note={playing ? note : null}>{card}</CardTable>
      ) : bingo ? (
        <BingoBoard room={room} canMove={canTurn} setup={bingoSetup} onMove={onMove}>{card}</BingoBoard>
      ) : typing ? (
        <Sentence room={room} canType={canPlay} onType={(text) => send('type', { text })}>{card}</Sentence>
      ) : game === 'QUIZ' ? room.quiz && (
        <Quiz room={room} quiz={room.quiz} canPlay={canPlay} onType={(text) => send('type', { text })}>{card}</Quiz>
      ) : game === 'COLORMIX' ? room.mix && (
        <ColorMixBoard room={room} mix={room.mix} canMove={canPlay} onMove={onMove}>{card}</ColorMixBoard>
      ) : game === 'TENSEC' ? room.tenSec && (
        <TenSecondsBoard room={room} card={room.tenSec} canMove={canPlay} onMove={onMove}>{card}</TenSecondsBoard>
      ) : game === 'SEQUENCE' ? room.sequence && (
        <SequenceBoard room={room} card={room.sequence} canMove={canTurn} onMove={onMove}>{card}</SequenceBoard>
      ) : game === 'LIAR' ? room.liar && (
        <LiarBoard room={room} card={room.liar} canMove={canPlay} onMove={onMove} onType={(text) => send('type', { text })}>{card}</LiarBoard>
      ) : game === 'BLACKJACK' ? room.blackjack && (
        <BlackjackBoard room={room} table={room.blackjack} canMove={canPlay} onMove={onMove}>{card}</BlackjackBoard>
      ) : game === 'PAIRS' ? (
        <PairsBoard room={room} canMove={canTurn} onMove={onMove}>{card}</PairsBoard>
      ) : drawing ? (
        <Sketch room={room} drawer={turn === me} onStroke={(stroke) => send('draw', stroke)} onRemoteStroke={onRemoteStroke}>{card}</Sketch>
      ) : game === 'REACTION' ? (
        <ReactionBoard room={room} canMove={canPlay} onMove={onMove} onPointer={(p) => send('pointer', p)} onRemotePointer={onRemotePointer}>{card}</ReactionBoard>
      ) : game === 'TOWER' ? (
        <TowerBoard room={room} canMove={canPlay} onMove={onMove}>{card}</TowerBoard>
      ) : game === 'PLANETS' ? (
        <PlanetsBoard room={room} canMove={canPlay} onJar={(items, score, over) => send('jar', { items, score, over })}>{card}</PlanetsBoard>
      ) : yacht ? (
        <YachtBoard room={room} canMove={canTurn} onMove={onMove} onPointer={(p) => send('pointer', p)} onRemotePointer={onRemotePointer} hud={hud} say={say}>{card}</YachtBoard>
      ) : game === 'SNAKES' ? (
        <SnakesBoard room={room} canMove={canTurn} onMove={onMove}>{card}</SnakesBoard>
      ) : game === 'SNOWBALL' ? room.snowball && (
        <SnowballBoard room={room} table={room.snowball} canMove={canTurn} onShoot={onShoot} hud={hud}>{card}</SnowballBoard>
      ) : game === 'ALKKAGI' ? room.alkkagi && (
        <AlkkagiBoard room={room} table={room.alkkagi} canMove={canPlay && (rules.alkkagiMode > 0 || myTurn)} onShoot={onShoot} onPointer={(p) => send('pointer', p)} onRemotePointer={onRemotePointer}>{card}</AlkkagiBoard>
      ) : game === 'SHELL' ? room.cups && (
        <ShellBoard room={room} cups={room.cups} canMove={canPlay} onMove={onMove}>{card}</ShellBoard>
      ) : game === 'TERRITORY' ? (
        <TerritoryBoard room={room} canMove={canPlay} onMove={onMove}>{card}</TerritoryBoard>
      ) : game === 'ARROWS' ? (
        <ArrowBoard room={room} canMove={canPlay} onMove={onMove}>{card}</ArrowBoard>
      ) : game === 'SUM10' ? (
        <SumBoard room={room} canMove={canPlay} onMove={onMove} onPointer={(p) => send('pointer', p)} onRemotePointer={onRemotePointer}>{card}</SumBoard>
      ) : guessing ? (
        <Guesses room={room} canMove={canTurn} onMove={onMove}>{card}</Guesses>
      ) : (
      <div className="board" style={{ '--size': size } as React.CSSProperties}>
        {Array.from({ length: size * size }, (_, cell) => {
          const seat = (board[cell] ?? 0) - 1; // -1 빈칸
          const hint = canTurn && legal.includes(cell);
          if (game === 'DOTS') {
            const x = cell % size;
            const y = Math.floor(cell / size);
            if ((x + y) % 2 === 0) {
              return <i key={cell} className={x % 2 === 0 ? 'dot' : `box${seat >= 0 ? ` m${seat}` : ''}`} />;
            }
            return (
              <button
                key={cell}
                type="button"
                className={`line${seat >= 0 ? ` m${seat}` : ''}${cell === last ? ' last' : ''}`}
                aria-label={`${y % 2 === 0 ? '가로' : '세로'}선 ${y + 1}행 ${x + 1}열 ${seat >= 0 ? seats[seat] : ''}`}
                disabled={!canTurn || seat >= 0}
                onClick={() => click(cell)}
              />
            );
          }
          return (
            <button
              key={cell}
              type="button"
              aria-label={`${Math.floor(cell / size) + 1}행 ${(cell % size) + 1}열 ${seat >= 0 ? seats[seat] : hint ? '둘 수 있음' : ''}`}
              disabled={!canTurn || seat >= 0 || (game === 'OTHELLO' && !hint)}
              onClick={() => click(cell)}
            >
              {seat >= 0 && <Mark game={game} seat={seat} label={seats[seat]} className={`${cell === last ? ' last' : ''}${room.winLine.includes(cell) ? ' win' : ''}${cell === vanishNext ? ' fading' : ''}`} />}
              {hint && <i className="hint" />}
              {canTurn && seat < 0 && aimed === cell && <Mark game={game} seat={me} label="고른 자리" className=" fading" />}
              {denied?.cell === cell && (
                <span key={denied.n} className="banned" onAnimationEnd={() => setDenied(null)}>✕</span>
              )}
            </button>
          );
        })}
        {card}
      </div>
      )}
      </div>
    </section>
  );
}

/** 자리마다 돌 색. 셋째부터는 알까기만 쓴다 */
const STONE_TONES: Tone[] = ['b', 'w', 'g', 'p'];

/** 자리 표시. 틱택토는 O/X 글자, 돌을 쓰지 않는 게임은 색 네모, 나머지는 돌 */
function Mark({ game, seat, label, className = '' }: { game: GameType; seat: number; label: string; className?: string }) {
  if (game === 'TICTACTOE') {
    // pathLength=1로 맞춰 두면 CSS에서 선을 그리는 애니메이션을 길이와 상관없이 줄 수 있다
    return (
      <svg className={`mark m${seat}${className}`} viewBox="0 0 100 100" role="img" aria-label={label}>
        {seat === 0 ? <circle cx="50" cy="50" r="32" pathLength={1} /> : <path d="M22 22 78 78 M78 22 22 78" pathLength={1} />}
      </svg>
    );
  }
  if (game === 'OMOK' || game === 'OTHELLO' || game === 'ALKKAGI') return <Stone tone={STONE_TONES[seat]} className={className} />;
  return <i className={`swatch m${seat}`} />;
}

type ResultInfo = { title: string; sub?: string; rows: { rank: string; name: string; value?: string; mine?: boolean }[] };

/** 끝난 판의 결과: 제목(승자)과 순위표. 한 판 더(onAgain, 앉은 사람만)는 준비까지 하고, 대기실로는 규칙 카드만 연다. 랜덤 게임에서 다음 판이 있으면 확인 대신 그 안내(next) */
function Result({ info, now, medley, next, onClose, onAgain }: { info: ResultInfo; now?: boolean; medley?: boolean; next?: React.ReactNode; onClose: () => void; onAgain?: () => void }) {
  return (
    <div className={`result${now ? ' now' : ''}${medley ? ' medley' : ''}`}>
      <div role="alert" className="result-head">
        <strong>{info.title}</strong>
        {info.sub && <small>{info.sub}</small>}
      </div>
      {info.rows.length > 1 && (
        <ol className="result-ranks">
          {info.rows.map((r, i) => (
            <li key={i} className={`${r.rank === '1등' ? 'top' : ''}${r.mine ? ' mine' : ''}`}>
              <span className="rank">{r.rank}</span>
              <span className="who">{r.name}{r.mine && <em> (나)</em>}</span>
              {r.value && <span className="value">{r.value}</span>}
            </li>
          ))}
        </ol>
      )}
      {next || (
        <div className="result-actions">
          {onAgain && <button type="button" onClick={onAgain}>한 판 더</button>}
          <button type="button" className={onAgain ? 'plain' : undefined} onClick={onClose}>{onAgain ? '대기실로' : '확인'}</button>
        </div>
      )}
    </div>
  );
}

/** 랜덤 게임에서 쉬는 동안: 곧 시작할 게임과 하는 법. 때가 되면 서버가 시작한다 */
function NextGame({ game, last, room }: { game: GameType; last: boolean; room: RoomState }) {
  return (
    <div className="next-game" data-game={game} role="status">
      <span className="icon" aria-hidden="true"><GameIcon type={game} /></span>
      <div>
        <small>{last ? '마지막 게임 · 점수 2배' : '다음 게임'}</small>
        <strong>{GAMES[game].label}</strong>
        <p>{GAMES[game].desc}</p>
      </div>
      {room.turnMs !== null && <Countdown room={room} ms={room.turnMs} />}
    </div>
  );
}
