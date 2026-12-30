import { useCallback, useEffect, useRef, useState } from "react";
import { Client, TickerStrategy } from "@stomp/stompjs";

// 기본은 페이지와 같은 주소의 /ws. 개발 서버(vite)가 채팅 서버로 넘겨줘서, 다른 컴퓨터나 터널 주소로 들어와도 연결된다
const WS_URL = import.meta.env.VITE_WS_URL ?? `${location.protocol === "https:" ? "wss" : "ws"}://${location.host}/ws`;
const NICKNAME_KEY = "nickname";
const BROWSER_KEY = "browser-key";
// 끊긴 이전 연결이 닉네임을 아직 잡고 있어도, 입장할 때 같이 보내면 서버가 나인 걸 알고 그대로 이어 준다.
// PAGE는 재연결할 때, 브라우저 값은 새로고침하거나 새 탭으로 방에 돌아올 때 쓴다. crypto.randomUUID는 http 주소로 들어오면 없다
const newSecret = () => crypto.getRandomValues(new Uint32Array(4)).join("-");
const PAGE = newSecret();
const browserKey = () => {
  const key = localStorage.getItem(BROWSER_KEY) ?? newSecret();
  localStorage.setItem(BROWSER_KEY, key);
  return key;
};
// 탭마다 따로인 sessionStorage에 둔다. 탭을 닫았다 새로 열어도 돌아갈 수 있게 localStorage에도 마지막 것을 남긴다
const ROOM_SESSION_KEY = "room-session";

const forgetRoom = () => {
  // 다른 탭이 남긴 것은 지우지 않는다
  if (localStorage.getItem(ROOM_SESSION_KEY) === sessionStorage.getItem(ROOM_SESSION_KEY)) localStorage.removeItem(ROOM_SESSION_KEY);
  sessionStorage.removeItem(ROOM_SESSION_KEY);
};
const MAX_MESSAGES = 500; // 채팅은 최근 것만 남긴다. 오래 켜 두어도 메모리가 늘지 않게

/** connected는 소켓 연결 + 입장까지 끝난 상태 */
export type Status = "connecting" | "connected" | "error";

/** 서버의 ChatMessage.java와 같은 형식. NOTICE는 안내 문구로, 전체 채팅에서는 클라이언트가 직접 넣는다(나에게만 보임) */
export interface ChatMessage {
  type: "JOIN" | "CHAT" | "RENAME" | "LEAVE" | "NOTICE";
  sender: string;
  content: string;
  timestamp: number;
  /** 내가 보낸 메시지인지. 닉네임이 바뀌어도 유지되도록 받는 시점에 정한다 */
  mine?: boolean;
  /** 게임방에서 방금 받은 메시지면 받은 시각(이 컴퓨터 시계). 지난 채팅에는 없다. 말풍선을 띄우는 데 쓴다 */
  at?: number;
}

/**
 * 서버의 GameType.java와 같은 값. 게임을 추가하면 여기에 이름을 넣는다.
 * players는 GameType의 minPlayers와 자리 수를 옮겨 적은 것이라 서버를 바꾸면 같이 바꾼다
 */
export const GAMES = {
  OMOK: { label: "오목", players: "2명", desc: "가로·세로·대각선으로 돌 5개를 먼저 이으면 승리" },
  TICTACTOE: { label: "틱택토", players: "2명", desc: "3x3 판에서 먼저 한 줄을 만들면 승리. 무한 모드도 있어요" },
  OTHELLO: { label: "리버시", players: "2명", desc: "상대 돌을 사이에 끼워 뒤집고, 끝날 때 돌이 많으면 승리" },
  DOTS: { label: "도트 앤 박스", players: "2명", desc: "선을 그어 상자를 닫으면 내 것, 닫으면 한 번 더" },
  BASEBALL: { label: "숫자야구", players: "1~4명", desc: "스트라이크·볼 힌트로 숨은 숫자를 먼저 맞히기" },
  UPDOWN: { label: "업다운", players: "1~4명", desc: "UP·DOWN 힌트로 1~100 중 숨은 숫자를 먼저 맞히기" },
  DRAW: { label: "그림 맞히기", players: "2~6명", desc: "한 명이 그리고 나머지는 채팅으로 맞히기" },
  BINGO: { label: "빙고", players: "2~6명", desc: "숫자를 번갈아 부르며 먼저 줄을 완성하기" },
  TYPING: { label: "타자 대결", players: "1~6명", desc: "나온 문장을 가장 빨리 똑같이 치기" },
  MATH: { label: "암산 대결", players: "1~6명", desc: "나온 계산 문제의 답을 가장 빨리 치기" },
  ONECARD: { label: "원카드", players: "2~6명", desc: "같은 숫자나 무늬를 내며 먼저 다 털기. 공격 카드 조심" },
  REACTION: { label: "반응속도", players: "1~6명", desc: "동그라미가 뜨면 가장 먼저 누르기" },
  SUM10: { label: "합 10", players: "1~6명", desc: "합이 10(11, 12로도 바꿀 수 있어요)이 되게 숫자를 드래그해 지우기. 시간 안에 많이 지우면 승리" },
  SHELL: { label: "도토리 찾기", players: "1~6명", desc: "도토리를 숨긴 다람쥐가 무리에 섞여요. 눈으로 따라가 먼저 찾을수록 높은 점수" },
  TERRITORY: { label: "땅따먹기", players: "2~6명", desc: "선을 그어 한 바퀴를 완성하면 그 안이 내 땅(판 테두리도 선을 그어야 해요). 남의 땅도 먹고, 남의 선을 밟으면 그 선은 지워져요" },
  ALKKAGI: { label: "알까기", players: "2~4명", desc: "내 돌을 당겼다 놓아 튕겨서 남의 돌을 판 밖으로. 3명이면 육각형, 4명이면 팔각형 판. 턴제·라운드·실시간 모드가 있어요" },
  TOWER: { label: "탑 쌓기", players: "1~6명", desc: "움직이는 층을 타이밍 맞춰 멈춰 쌓기. 넘친 만큼 잘려 떨어지고, 완전히 빗나가면 끝" },
  PLANETS: { label: "공 합치기", players: "1~6명", desc: "같은 색 공끼리 닿으면 다음 색으로 합쳐져요. 집게로 떨어뜨려 크게 키울수록 높은 점수, 하나라도 그릇 밖으로 넘치면 끝" },
  SNAKES: { label: "뱀 사다리", players: "2~6명", desc: "주사위를 꾹 눌러 흔들고 놓아서 던져요. 사다리는 타고 오르고 뱀은 미끄러져요. 64칸에 딱 맞게 먼저 닿으면 승리" },
  YACHT: { label: "야추", players: "1~4명", desc: "주사위 5개를 최대 3번 굴려 점수표 12칸을 채워요. 남길 주사위는 빼두고 나머지만 다시 던지기. 총점이 높으면 승리" },
  SNOWBALL: { label: "눈싸움", players: "2명", desc: "언덕 너머로 번갈아 눈덩이를 던져 상대 체력을 다 깎으면 승리. 머리 40, 몸통 25, 밑동 15. 바람이 차례마다 바뀌어요" },
  QUIZ: { label: "퀴즈", players: "1~6명", desc: "상식, 사자성어, 신조어, 롤 문제를 먼저 맞히기. 낼 종류를 고를 수 있어요. 못 맞히면 글자 수가 나오고 초성이 하나씩 열려요" },
  COLORMIX: { label: "색 맞추기", players: "1~6명", desc: "검정·흰색·빨강·초록·파랑 물감을 섞어 목표색과 비슷하게 만들기. 비슷할수록 높은 점수" },
  PAIRS: { label: "짝 맞추기", players: "2~4명", desc: "카드를 두 장씩 뒤집어 같은 그림 찾기. 맞히면 한 번 더, 많이 모으면 승리" },
  TENSEC: { label: "10초 맞추기", players: "1~6명", desc: "시계를 처음 2초만 보고, 10초라고 생각할 때 멈추기. 가장 가까운 사람이 1점" },
  SEQUENCE: { label: "순서 외우기", players: "2~6명", desc: "앞사람까지의 순서를 그대로 누르고 한 칸을 더해 넘기기. 틀리거나 한 칸에 5초를 넘기면 탈락, 마지막까지 남으면 승리" },
  LIAR: { label: "라이어 게임", players: "3~6명", desc: "제시어를 모르는 라이어 한 명을 찾아요. 한 줄씩 설명하고 투표하기. 라이어도 자기가 라이어인 줄 모르는 바보 모드도 있어요" },
  BLACKJACK: { label: "블랙잭", players: "1~6명", desc: "첫 장을 보고 칩을 건 뒤, 딜러보다 21에 가깝게. 21을 넘기면 져요. 칩이 다 떨어지면 탈락, 끝날 때 가장 많으면 승리" },
  RANDOM: { label: "랜덤 게임", players: "2~6명", desc: "지금 인원으로 할 수 있는 게임이 무작위로 이어져요. 판마다 내가 이긴 사람 수만큼 점수, 마지막 판은 2배" },
  ARROWS: { label: "화살표", players: "1~6명", desc: "모두 같은 화살표를 순서대로 누르기. 맞으면 +1, 틀리면 -1" },
};
export type GameType = keyof typeof GAMES;

/** 마지막으로 시작한 게임. 방을 만들 때 이 게임으로 만든다 */
export const LAST_GAME_KEY = "lastGame";

type RoomAction = "create" | "join" | "leave" | "move" | "seat" | "rules" | "game" | "start" | "resign" | "chat" | "draw" | "type" | "title" | "shoot" | "pointer" | "jar" | "ready" | "bench" | "reserve" | "host" | "invite";

/** 방에 관한 요청을 서버로 보낸다 */
export type SendRoom = (action: RoomAction, body?: object) => void;

/** 받은 초대(서버 RoomController.Invite). id는 방 번호, from은 초대한 사람 */
export interface Invite {
  id: number;
  title: string;
  game: GameType;
  from: string;
}

/** 서버의 Room.Summary */
export interface RoomSummary {
  id: number;
  title: string;
  game: GameType;
  players: number;
  /** 최대 인원 */
  seats: number;
  spectators: number;
  playing: boolean;
}

/** 서버의 Rules. 모든 게임이 같이 쓴다 */
export interface Rules {
  noThreeThree: boolean;
  noFourFour: boolean;
  noOverline: boolean;
  /** 한 수 제한시간(초). 0이면 없음 */
  turnSeconds: number;
  /** 숫자야구 자릿수 (3~5) */
  digits: number;
  /** 무한 틱택토: 각자 3개까지, 4번째를 두면 가장 오래된 것이 사라진다 */
  vanishing: boolean;
  /** 그림 맞히기 라운드 수 */
  rounds: number;
  /** 그림 맞히기 한 라운드 시간(초) */
  drawSeconds: number;
  /** 빙고 목표 줄 수 (1~5) */
  bingoLines: number;
  /** 빙고 숫자 범위: 1~25, 1~50, 1~75 중 25개로 판을 채운다. 25보다 크면 부른 숫자가 내 판에 없을 수도 있다 */
  bingoRange: number;
  /** 도토리 찾기 다람쥐 수 (3~30) */
  crowd: number;
  /** 알까기 모드: 0 턴제, 1 실시간, 2 라운드 (서버 Alkkagi.TURN, REALTIME, TOGETHER) */
  alkkagiMode: number;
  /** 알까기 장애물: 0 없음, 1 조금(2개), 2 많이(6개) */
  alkkagiBlocks: number;
  /** 화살표: 좌우만 나온다 */
  sideways: boolean;
  /** 퀴즈 문제 종류를 더한 값: 1 롤 스킬, 2 롤 칭호, 4 롤 아이템 이름, 8 사자성어, 16 신조어, 32 상식, 64 롤 대사 (서버 Quiz의 상수) */
  quizKinds: number;
  /** 랜덤 게임: 오래 걸리는 게임도 나온다. 랜덤 게임은 rounds가 판 수 */
  longGames: boolean;
  /** 색 맞추기: 섞는 동안 내 색을 가리고 채점할 때 보여준다 */
  hideMix: boolean;
  /** 합 10: 만들 합 (10~12) */
  sumTarget: number;
  /** 도토리 찾기: 숨기는 도토리 수이자 고르는 다람쥐 수 (1~3) */
  acorns: number;
  /** 짝 맞추기: 짝 수 (9, 15, 21) */
  pairs: number;
  /** 라이어 게임: 바보 모드. 라이어도 같은 주제의 다른 제시어를 받아 자기가 라이어인 줄 모른다 */
  foolLiar: boolean;
}

/** 서버의 Drawing.Stroke. points는 x, y가 번갈아 오는 좌표(1000 x 750). clear면 판을 지운다 */
export interface Stroke {
  color: number;
  width: number;
  points: number[];
  clear: boolean;
}

/**
 * 서버 Reaction.Target. x, y는 표적 가운데(판 가로·세로 비율 0~1), size는 지름(판 가로 비율),
 * inMs는 표적이 뜰 때까지 남은 시간(0 이하면 이미 떴음)
 */
export interface ReactionTarget {
  round: number;
  x: number;
  y: number;
  size: number;
  inMs: number;
}

/** 도토리 찾기 섞기 한 번 (서버 Shell.Step) */
export interface ShellStep {
  /** 동시에 자리를 바꾸는 무리들. [a, b]면 서로, [a, b, c]면 a→b→c→a */
  swap: number[][];
  /** 다가갔다 돌아오는 쌍들 */
  fake: number[][];
  /** 움직이는 시간. 쉬지 않고 바로 다음 섞기로 넘어간다 */
  moveMs: number;
}

/** 도토리 찾기 이번 라운드. inMs 뒤 balls 자리 다람쥐들이 도토리를 보여주고 숨긴 다음 steps대로 섞는다 (서버 Shell) */
export interface ShellCups {
  round: number;
  count: number;
  balls: number[];
  steps: ShellStep[];
  inMs: number;
  /** 자리마다 이번 라운드에 도토리 수만큼 다 골랐는지 (어디를 골랐는지는 공개 때까지 숨긴다) */
  picked: boolean[];
  /** 지난 라운드의 정답 자리들(첫 라운드면 비어 있다), 자리마다 고른 다람쥐들과 고른 것마다 얻은 점수 */
  lastBalls: number[];
  lastPicks: number[][];
  lastGains: number[][];
}

/** 알까기 판(서버 Alkkagi.Table). 중심 (500, 500), 중심에서 변까지 500인 정다각형. shot.frames는 방금 튕긴 수의 움직임(40fps, 돌마다 x, y) */
export interface AlkkagiTable {
  stones: { owner: number; x: number; y: number; alive: boolean; r: number }[];
  /** 움직이지 않는 둥근 장애물 */
  blocks: { x: number; y: number; r: number }[];
  shot: { id: number; frames: number[][] } | null;
  /** 라운드: 자리마다 이번 라운드 수를 정했는지 */
  locked: boolean[];
}

/** 알까기에서 다른 사람의 포인터(서버 RoomController.Pointer). stone은 당기는 중인 돌(-1 없음), dx·dy는 당긴 만큼 */
export interface RemotePointer {
  name: string;
  x: number;
  y: number;
  stone: number;
  dx: number;
  dy: number;
  on: boolean;
}

/**
 * 랜덤 게임의 점수와 다음 게임(서버 Medley.Card). round는 지금까지 시작한 판 수, next는 판 사이에 쉬는 동안만(남은 시간은 turnMs),
 * totals와 gains는 자리마다 점수 합과 지난 판에 얻은 점수, rules는 방장이 고른 랜덤 게임의 규칙
 */
export interface MedleyCard {
  round: number;
  rounds: number;
  next: GameType | null;
  totals: number[];
  gains: number[];
  over: boolean;
  rules: Rules;
}

/**
 * 퀴즈의 이번 문제(서버 Quiz.Card). blanks는 글자 수 힌트(안 열린 글자는 _, 아직이면 null), answer는 정답을 공개하는 동안만.
 * solver는 맞힌 자리(-1 없음), misses는 내가 이번 문제에서 틀린 횟수
 */
export interface QuizCard {
  round: number;
  kind: number;
  question: string;
  blanks: string | null;
  answer: string | null;
  leftMs: number;
  solver: number;
  misses: number;
}

/**
 * 색 맞추기의 이번 라운드(서버 ColorMix.Card). 배합은 물감(검정, 흰색, 빨강, 초록, 파랑) 순서의 방울 수. mine은 내 배합(관전자는 빈 배열),
 * done은 자리마다 완료했는지. recipe(목표 배합), mixes와 gains(자리마다 배합과 얻은 점수)는 공개하는 동안만
 */
export interface MixCard {
  round: number;
  target: number[];
  mine: number[];
  done: boolean[];
  recipe: number[] | null;
  mixes: number[][] | null;
  gains: number[] | null;
}

/** 10초 맞추기의 이번 라운드(서버 TenSeconds.Card). inMs는 시계가 출발할 때까지 남은 시간(출발했으면 음수), done은 내가 눌렀는지, times(ms, 안 눌렀으면 -1)와 won은 공개하는 동안만, past는 끝난 라운드마다 점수를 얻은 자리들 */
export interface TenSecCard {
  round: number;
  inMs: number;
  done: boolean;
  times: number[] | null;
  won: boolean[] | null;
  past: number[][];
}

/**
 * 순서 외우기(서버 Sequence.Card). length는 외울 칸 수, step은 이번 차례에 맞힌 칸 수, presses는 지금까지 누른 횟수, recent는 그중 최근 것.
 * missed는 방금 탈락한 자리(-1 없음), wrong은 누른 칸(-1 시간 초과), right는 눌러야 했던 칸(-1 없음)
 */
export interface SequenceCard {
  length: number;
  step: number;
  presses: number;
  recent: number[];
  missed: number;
  wrong: number;
  right: number;
  out: boolean[];
}

/**
 * 라이어 게임의 이번 라운드(서버 Liar.Card). word는 내 제시어(라이어와 관전자는 null), liar는 내가 라이어인지(바보 모드에서는 늘 false),
 * lines는 설명(시간을 넘겼으면 빈 글), vote는 내가 고른 자리(-1 아직), again은 동점이라 한 바퀴 더 하는 중인지, reveal은 공개하는 동안만, past는 끝난 라운드마다 라이어였던 자리
 */
export interface LiarCard {
  round: number;
  phase: "SPEAK" | "VOTE" | "GUESS" | "REVEAL";
  topic: string;
  word: string | null;
  liar: boolean;
  lines: { seat: number; text: string }[];
  voted: boolean[];
  vote: number;
  again: boolean;
  reveal: { liar: number; word: string; decoy: string | null; votes: number[]; caught: boolean; guess: string | null; gains: number[] } | null;
  past: number[];
}

/** 블랙잭의 이번 판(서버 Blackjack.Table). 카드 번호는 원카드와 같고 딜러의 덮인 카드는 -1. outcome과 gain은 결과를 보여주는 동안만, out은 빠졌는지(탈락이나 기권) */
export interface BlackjackTable {
  round: number;
  phase: "BET" | "PLAY" | "SETTLE";
  dealer: number[];
  dealerTotal: number;
  hands: { bet: number; cards: number[]; total: number; done: boolean; outcome: "BLACKJACK" | "WIN" | "PUSH" | "LOSE" | "BUST" | null; gain: number; out: boolean }[];
}

/** 눈싸움 판(서버 Snowball.Table). wind는 -10~10이고 양수면 오른쪽. shot은 방금 던진 것, part는 맞은 부위(0 머리, 1 몸통, 2 밑동, -1 빗나감), frames는 눈덩이의 [x, y, x, y, ...] (40fps) */
export interface SnowballTable {
  hp: number[];
  wind: number;
  shot: { id: number; seat: number; wind: number; part: number; damage: number; frames: number[] } | null;
}

/**
 * 서버의 OneCard.Table. 카드 번호는 0~51이 무늬(번호 / 13: ♠ ♥ ♦ ♣)와 숫자(번호 % 13 + 1: A … K), 52 흑백 조커, 53 컬러 조커.
 * suit는 맞춰야 할 무늬(-1 아무거나), counts는 자리마다 손패 수(빠졌으면 -1), hand와 playable은 내 손패와 지금 낼 수 있는 카드
 */
export interface OneCardTable {
  top: number;
  suit: number;
  penalty: number;
  clockwise: boolean;
  deck: number;
  counts: number[];
  hand: number[];
  playable: number[];
  oneCard: number | null;
  /** 원카드를 외치고 아직 한 장인 자리들 */
  called: number[];
  /** 지금까지 누구든 외친 횟수. 늘면 event가 그 결과다 */
  calls: number;
  event: { seat: number; text: string } | null;
  /** 다 턴 자리를 순위대로. 끝나면 꼴찌까지 모두 */
  ranks: number[];
}

/** 서버의 Room.View. me는 내 자리(0부터), -1이면 관전 중 */
export interface RoomState {
  id: number;
  title: string;
  game: GameType;
  /** 자리마다 앉은 사람의 닉네임. 빈자리는 null */
  players: (string | null)[];
  /** 자리 이름 ("흑", "O", "1번" 등) */
  seatNames: string[];
  /** 이 인원 이상 앉으면 시작할 수 있다 */
  minPlayers: number;
  spectators: string[];
  /** 둔 순서대로의 칸 번호 (y * 판크기 + x) */
  moves: number[];
  /** 칸마다 0 빈칸, 1 흑(O), 2 백(X) */
  board: number[];
  /** 지금 둘 자리. 리버시는 상대가 둘 곳이 없으면 같은 사람이 이어서 둔다 */
  turn: number;
  /** 지금 둘 수 있는 칸. 리버시만 채운다 */
  legal: number[];
  /** 추측 게임: moves와 같은 순서로, 추측한 자리 */
  movers: number[];
  /** 추측 게임: moves(추측한 숫자)와 같은 순서의 판정 ("1S 1B", "OUT", "UP" 등) */
  results: string[];
  /** 추측 게임: 끝난 뒤의 정답. 그림 맞히기는 마지막으로 끝난 라운드의 제시어 */
  answer: string | null;
  /** 그림 맞히기: 그리는 사람에게는 제시어, 나머지에게는 "3글자". 타자 대결: 이번 문장 (단어 안 글자 사이에 폭 없는 U+2060) */
  prompt: string | null;
  /** 그림 맞히기: 자리마다 점수 */
  scores: number[];
  /** 그림 맞히기: 이번 라운드에 지금까지 그린 선 */
  strokes: Stroke[];
  /** 빙고 준비 단계: 자리마다 준비했는지. 빙고는 board가 내 판(관전자는 빈 배열), scores가 완성한 줄 수,
   * moves가 부른 숫자, turn이 준비 단계에서는 -1 */
  ready: boolean[];
  /** 원카드 판. 원카드가 아니면 null */
  table: OneCardTable | null;
  /** 반응속도의 이번 라운드 표적. 반응속도가 아니거나 끝났으면 null */
  reaction: ReactionTarget | null;
  /** 도토리 찾기의 이번 라운드. 도토리 찾기가 아니면 null */
  cups: ShellCups | null;
  /** 알까기 판. 알까기가 아니면 null */
  alkkagi: AlkkagiTable | null;
  /** 탑 쌓기: 자리마다 쌓은 층(0층 바닥부터 [왼쪽 끝, 폭, ...], 폭 1000 기준)과 빗나가서 끝났는지 */
  towers: { floors: number[]; fell: boolean }[];
  /** 공 합치기: 자리마다 통. items는 [종류, x, y, ...] */
  jars: { items: number[]; score: number; over: boolean }[];
  /** 눈싸움 판. 눈싸움이 아니면 null */
  snowball: SnowballTable | null;
  /** 퀴즈의 이번 문제. 퀴즈가 아니면 null */
  quiz: QuizCard | null;
  /** 색 맞추기의 이번 라운드. 색 맞추기가 아니면 null */
  mix: MixCard | null;
  /** 10초 맞추기, 순서 외우기, 라이어 게임, 블랙잭의 이번 라운드. 그 게임이 아니면 null */
  tenSec: TenSecCard | null;
  sequence: SequenceCard | null;
  liar: LiarCard | null;
  blackjack: BlackjackTable | null;
  /** 랜덤 게임을 하는 중이거나 막 끝났으면. 그동안 game과 rules는 지금 하는(막 끝난) 게임의 것이고, 쉬는 동안 playing은 false */
  medley: MedleyCard | null;
  /** 대기 중 자리마다 준비했는지. 방장은 늘 false(시작 버튼을 누른다) */
  standby: boolean[];
  /** 다음 판을 예약한 사람. 게임이 끝나면 자리에 앉지만 지난 판의 참가자는 아니다. 다음 판이 시작되면 빈다 */
  reserved: string[];
  /** 내가 예약했는지 */
  booked: boolean;
  /** 지난 판이 기권(퇴장 포함)으로 끝났는지. 그러면 결과를 바로 띄운다 */
  resigned: boolean;
  /** 자리마다 이번 판에서 기권하거나 나간 사람의 닉네임(없으면 null). 나갔으면 players의 그 자리는 null */
  quit: (string | null)[];
  /** 이 방에서 이어지는 연승(게임 종류와 상관없이). 2연승부터, 아니면 null */
  streak: { name: string; count: number } | null;
  /** 땅따먹기: 자리마다 긋는 중인 선(꼭짓점 y * 31 + x들). moves가 자리마다 지금 꼭짓점 */
  lines: number[][];
  /** 지금 둘 사람이 둘 수 없는 자리 -> 걸린 규칙("3-3" 등). 미리 보여주지 않고 누르면 알려준다 */
  forbidden: Record<number, string>;
  playing: boolean;
  /** 이긴 사람의 닉네임. 진행 중이거나 무승부면 null */
  winner: string | null;
  rules: Rules;
  /** 방장의 닉네임. 관전 중일 수도 있다 */
  host: string;
  isHost: boolean;
  /** 이긴 돌들. 기권으로 끝났으면 비어 있다 */
  winLine: number[];
  /** 연결이 끊겨 기다리는 중인 사람의 닉네임 */
  offline: string[];
  /** 이 상태를 받은 시점에 이번 차례의 남은 시간(ms). 제한이 없으면 null */
  turnMs: number | null;
  /** 준비한 사람이 기다리는데 방장이 시작하지 않을 때, 방장이 바뀌기까지 남은 시간(ms). 재지 않으면 null */
  hostMs: number | null;
  /** 다시 연결했을 때 자리를 되찾는 나만의 비밀 값. 되찾을 때마다 바뀐다 */
  session: string;
  /** 이 상태를 받은 시각(이 컴퓨터 시계). 서버가 아니라 받을 때 적는다. turnMs 같은 남은 시간을 여기부터 센다 */
  at: number;
  me: number;
}

/**
 * 채팅 훅. 화면이 뜨면 연결부터 입장까지 자동으로 합니다.
 * 1) STOMP 연결 -> 개인 큐(joined/renamed/errors)와 접속자 목록(/topic/users) 구독
 * 2) /app/chat.join (저장된 닉네임이 있으면 같이 보냄) -> 서버가 닉네임을 배정해 joined로 응답
 * 3) 그때 /topic/public 구독
 * 4) send(내용) -> /app/chat.send, rename(새 닉네임) -> /app/chat.rename
 * 5) 방 목록은 /topic/rooms, 내가 들어간 방의 상태는 /user/queue/room 으로 받는다. 보낼 때는 /app/room.*
 */
export function useChat() {
  const clientRef = useRef<Client | null>(null);
  const drawRef = useRef<((stroke: Stroke) => void) | null>(null); // 그림판이 열려 있으면 다른 사람의 선을 받는다
  const pointerRef = useRef<((p: RemotePointer) => void) | null>(null); // 포인터를 나누는 판이 열려 있으면 다른 사람의 포인터를 받는다
  const nameRef = useRef(""); // 서버가 배정한 내 닉네임
  // 내가 쓰려는 닉네임. 잠깐 랜덤 닉네임을 받아도 바뀌지 않고, 재연결할 때 이 이름을 요청한다.
  // 끊긴 이전 연결이 이 이름을 아직 잡고 있으면, 풀리는 순간(접속자 목록에서 빠지면) 되찾는다
  const wantedRef = useRef("");
  const [error, setError] = useState(""); // 거절 사유. 잠깐 보였다 사라진다
  const [status, setStatus] = useState<Status>("connecting");
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [users, setUsers] = useState<string[]>([]); // 접속 중인 닉네임
  const [username, setUsername] = useState("");
  const [rooms, setRooms] = useState<RoomSummary[]>([]);
  const [room, setRoom] = useState<RoomState | null>(null); // 내가 들어가 있는 방
  const [invite, setInvite] = useState<Invite | null>(null); // 마지막으로 받은 초대
  const [roomMessages, setRoomMessages] = useState<ChatMessage[]>([]); // 게임방 채팅. 나가면 비운다

  useEffect(() => {
    if (!error) return;
    const id = setTimeout(() => setError(""), 4000);
    return () => clearTimeout(id);
  }, [error]);

  useEffect(() => {
    const withMine = (msg: ChatMessage) => ({
      ...msg,
      mine: msg.type === "CHAT" && msg.sender === nameRef.current,
    });
    const addMessage = (msg: ChatMessage) => setMessages((prev) => [...prev, withMine(msg)].slice(-MAX_MESSAGES));

    /** 서버가 보내 준 최근 메시지 중 화면에 없는 것만 시간 순서에 맞게 끼워 넣는다 */
    const merge = (history: ChatMessage[]) => (prev: ChatMessage[]) => {
      const missed = history.filter((m) => !prev.some((p) => p.timestamp === m.timestamp && p.sender === m.sender && p.content === m.content));
      // 새로고침 직후에는 잠깐 다른 닉네임일 수 있어서 쓰려는 닉네임도 내 것으로 본다
      const mine = (m: ChatMessage) => ({ ...m, mine: m.type === "CHAT" && (m.sender === nameRef.current || m.sender === wantedRef.current) });
      return [...missed.map(mine), ...prev].sort((a, b) => a.timestamp - b.timestamp).slice(-MAX_MESSAGES);
    };

    const changeRoom = (next: RoomState | null) => {
      setRoom(next && { ...next, at: Date.now() });
      if (next) {
        setInvite(null);
        sessionStorage.setItem(ROOM_SESSION_KEY, next.session);
        localStorage.setItem(ROOM_SESSION_KEY, next.session);
      } else {
        forgetRoom();
        setRoomMessages([]);
      }
    };

    const changeName = (name: string) => {
      nameRef.current = name;
      setUsername(name);
    };

    const client = new Client({
      brokerURL: WS_URL,
      reconnectDelay: 3000, // 끊기면 3초 후 재연결 시도
      // 최소화된 탭은 타이머가 1분에 한 번까지 느려져 서버가 끊어버리므로, 하트비트는 Worker에서 보낸다
      heartbeatStrategy: TickerStrategy.Worker,
      debug: () => {}, // 디버깅할 때는 (s) => console.log(s)

      onConnect: () => {
        const saved = localStorage.getItem(NICKNAME_KEY);
        const wanted = wantedRef.current || saved || "";

        // alert()는 메인 스레드를 막아 하트비트가 끊기므로 쓰지 않는다
        client.subscribe("/user/queue/errors", (frame) => setError(frame.body));

        client.subscribe("/user/queue/joined", (frame) => {
          const msg: ChatMessage = JSON.parse(frame.body);
          client.subscribe("/topic/public", (f) => addMessage(JSON.parse(f.body)));
          changeName(msg.sender);
          wantedRef.current ||= wanted || msg.sender;
          client.subscribe("/app/chat.history", (f) => setMessages(merge(JSON.parse(f.body)))); // 새로고침하거나 끊긴 동안의 메시지
          addMessage(msg); // 내 입장 메시지는 topic 구독 전에 나가므로 여기서 추가
          if (wanted && wanted !== msg.sender) {
            addMessage({
              ...msg,
              type: "NOTICE",
              content: `'${wanted}'은(는) 사용 중이라 '${msg.sender}'(으)로 입장했어요.`,
            });
          }
          // 임시로 받은 랜덤 닉네임이 원래 닉네임을 덮어쓰지 않도록, 저장된 게 없을 때만 저장
          if (!saved) localStorage.setItem(NICKNAME_KEY, msg.sender);
          setStatus("connected");
          // 끊기거나 새로고침하기 전에 있던 방으로 돌아간다. 이미 정리됐으면 null이 온다
          const own = sessionStorage.getItem(ROOM_SESSION_KEY);
          const session = own ?? localStorage.getItem(ROOM_SESSION_KEY);
          if (session) {
            client.publish({ destination: "/app/room.resume", body: JSON.stringify({ session, newTab: !own }) });
          }
        });

        client.subscribe("/user/queue/renamed", (frame) => {
          const { sender }: ChatMessage = JSON.parse(frame.body);
          changeName(sender);
          wantedRef.current = sender;
          localStorage.setItem(NICKNAME_KEY, sender);
        });

        // 입장하면 나를 포함한 목록이 오므로 join보다 먼저 구독
        client.subscribe("/topic/users", (frame) => {
          const list: string[] = JSON.parse(frame.body);
          setUsers(list);
          const want = wantedRef.current;
          if (want && nameRef.current && nameRef.current !== want && !list.includes(want)) {
            client.publish({ destination: "/app/chat.rename", body: JSON.stringify({ type: "RENAME", sender: want }) });
          }
        });
        client.subscribe("/topic/rooms", (frame) => setRooms(JSON.parse(frame.body)));
        client.subscribe("/user/queue/room", (frame) => changeRoom(JSON.parse(frame.body))); // 나가면 null
        client.subscribe("/user/queue/invite", (frame) => setInvite(JSON.parse(frame.body)));
        client.subscribe("/user/queue/room-draw", (frame) => drawRef.current?.(JSON.parse(frame.body)));
        client.subscribe("/user/queue/room-pointer", (frame) => pointerRef.current?.(JSON.parse(frame.body)));
        client.subscribe("/user/queue/room-history", (frame) => setRoomMessages(merge(JSON.parse(frame.body))));
        client.subscribe("/user/queue/room-chat", (frame) => {
          const msg = { ...withMine(JSON.parse(frame.body)), at: Date.now() };
          setRoomMessages((prev) => [...prev, msg].slice(-MAX_MESSAGES));
        });

        client.publish({
          destination: "/app/chat.join",
          body: JSON.stringify({ sender: wanted, page: PAGE, browser: browserKey() }),
        });
      },

      // 연결돼 있다 끊기면 재연결 중(connecting), 연결 시도 자체가 실패하면 error.
      // error여도 3초마다 계속 재시도하고, 성공하면 connected가 됨
      onWebSocketClose: () => {
        setStatus((s) => (s === "connected" ? "connecting" : "error"));
        setUsers([]);
        setRooms([]);
        setInvite(null);
        // 방은 그대로 둔다. 서버가 잠시 자리를 비워두므로 다시 연결되면 이어서 한다
      },

      onStompError: (frame) => {
        console.error("STOMP 오류", frame.headers.message);
        setStatus("error");
      },
    });

    client.activate();
    clientRef.current = client;
    return () => {
      client.deactivate();
    };
  }, []);

  /** 연결돼 있을 때만 보낸다. 못 보냈으면 false */
  const publish = useCallback((path: string, body: object) => {
    const client = clientRef.current;
    if (!client?.connected) return false;
    client.publish({ destination: `/app/${path}`, body: JSON.stringify(body) });
    return true;
  }, []);

  const send = useCallback((content: string) => {
    if (content.trim()) publish("chat.send", { type: "CHAT", content });
  }, [publish]);

  const rename = useCallback((name: string) => {
    if (name.trim() && name.trim() !== nameRef.current) publish("chat.rename", { type: "RENAME", sender: name });
  }, [publish]);

  /** 방 관련 요청. 결과는 /user/queue/room 이나 /user/queue/errors 로 온다 */
  const sendRoom: SendRoom = useCallback((action, body = {}) => {
    // 끊긴 동안 나가면 이 화면에서만 나가고 되돌아가지 않는다. 서버는 비워둔 자리를 잠시 뒤 정리한다
    if (!publish(`room.${action}`, body) && action === "leave") {
      forgetRoom();
      setRoom(null);
      setRoomMessages([]);
    }
  }, [publish]);

  /** 그림판이 다른 사람의 선을 받을 함수를 등록한다 (null이면 해제) */
  const onRemoteStroke = useCallback((handler: ((stroke: Stroke) => void) | null) => {
    drawRef.current = handler;
  }, []);

  /** 포인터를 나누는 판이 다른 사람의 포인터를 받을 함수를 등록한다 (null이면 해제) */
  const onRemotePointer = useCallback((handler: ((p: RemotePointer) => void) | null) => {
    pointerRef.current = handler;
  }, []);

  const closeInvite = useCallback(() => setInvite(null), []);

  return { invite, closeInvite, error, status, messages, users, username, rooms, room, roomMessages, send, rename, sendRoom, onRemoteStroke, onRemotePointer };
}
