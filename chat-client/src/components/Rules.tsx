import { GAMES, type GameType, type Rules } from '../hooks/useChat';
import { QUIZ_KINDS } from './Quiz';

const RULES: ['noThreeThree' | 'noFourFour' | 'noOverline', string][] = [
  ['noThreeThree', '3-3 금지'],
  ['noFourFour', '4-4 금지'],
  ['noOverline', '6목 이상 금지'],
];

/** 규칙 하나. 아래에 고른 값의 설명(옵션의 세 번째 값)이나, 없으면 note를 한 줄로 보여준다 */
function Choice<T extends number | boolean>({ label, value, options, onPick, note }: {
  label: string; value: T; options: [T, string, string?][]; onPick: (value: T) => void; note?: string;
}) {
  const desc = options.find(([v]) => v === value)?.[2] ?? note;
  return (
    <div className="choice">
      <span className="choice-label">{label}</span>
      <div className="segmented" role="radiogroup" aria-label={label}>
        {options.map(([v, text]) => (
          <button key={String(v)} type="button" role="radio" aria-checked={v === value} onClick={() => onPick(v)}>{text}</button>
        ))}
      </div>
      {desc && <p className="choice-desc">{desc}</p>}
    </div>
  );
}

/** 한 수마다 제한시간(turnSeconds)을 거는, 차례가 있는 게임 */
const TURN_TIMED: GameType[] = ['OMOK', 'TICTACTOE', 'OTHELLO', 'DOTS', 'BASEBALL', 'UPDOWN', 'BINGO', 'ONECARD', 'ALKKAGI', 'SNAKES', 'YACHT', 'SNOWBALL', 'PAIRS'];
/** 실시간 알까기는 차례가 없다 */
const turnTimed = (game: GameType, r: Rules) => TURN_TIMED.includes(game) && !(game === 'ALKKAGI' && r.alkkagiMode === 1);

/** 게임 전체 시간 하나로 점수를 겨루는 게임. 서버 Room.ONE_CLOCK과 같다 */
export const ONE_CLOCK: GameType[] = ['SUM10', 'ARROWS', 'TERRITORY', 'TOWER', 'PLANETS'];

/** 헤더에 보이는 지금 게임과 규칙 한 줄. 방 설정 창에서 고르는 값과 같은 것 */
export function ruleSummary(game: GameType, r: Rules) {
  const parts: string[] = [game === 'SUM10' ? `합 ${r.sumTarget}` : GAMES[game].label];
  if (game === 'OMOK') {
    const banned = RULES.filter(([key]) => r[key]).map(([, label]) => label);
    if (banned.length > 0) parts.push(banned.join(', '));
  }
  if (game === 'TICTACTOE' && r.vanishing) parts.push('무한 모드');
  if (game === 'DRAW') parts.push(`${r.rounds}판`, `라운드 ${r.drawSeconds}초`);
  if (game === 'TYPING' || game === 'MATH') parts.push(`목표 ${r.rounds}점`, `라운드 ${r.drawSeconds}초`);
  if (game === 'REACTION') parts.push(`목표 ${r.rounds}점`);
  if (game === 'ALKKAGI') parts.push(['턴제', '실시간', '라운드'][r.alkkagiMode], ['장애물 없음', '장애물 조금', '장애물 많이'][r.alkkagiBlocks] ?? '');
  if (game === 'SHELL') parts.push(`${r.rounds}판`, `${r.crowd}마리`, `도토리 ${r.acorns}개`);
  if (game === 'PAIRS') parts.push(`${r.pairs}쌍`);
  if (game === 'TENSEC' || game === 'BLACKJACK' || game === 'LIAR') parts.push(`${r.rounds}판`);
  if (game === 'LIAR' && r.foolLiar) parts.push('바보 모드');
  if (game === 'COLORMIX') parts.push(`${r.rounds}판`, ...(r.hideMix ? ['내 색 가리기'] : []));
  if (game === 'RANDOM') parts.push(`${r.rounds}판`, r.longGames ? '모든 게임' : '짧은 게임');
  if (game === 'QUIZ') parts.push(`${r.rounds}문제`, QUIZ_KINDS.filter(([k]) => r.quizKinds & k).map(([, label]) => label).join(', '));
  if (game === 'ARROWS') parts.push(r.sideways ? '좌우만' : '상하좌우');
  if (ONE_CLOCK.includes(game)) parts.push(`${r.drawSeconds}초`);
  if (game === 'BINGO') parts.push(`${r.bingoLines}줄`, `1~${r.bingoRange}`);
  if (game === 'BASEBALL') parts.push(`${r.digits}자리`);
  if (turnTimed(game, r)) parts.push(r.turnSeconds ? `${game === 'ALKKAGI' && r.alkkagiMode === 2 ? '라운드' : '한 수'} ${r.turnSeconds}초` : '시간 제한 없음');
  return parts.join(' · ');
}

/** 라운드 수를 고르는 새 게임들의 설명 */
const ROUND_NOTES: Partial<Record<GameType, string>> = {
  TENSEC: '라운드마다 10초에 가장 가까운 사람이 1점',
  LIAR: '못 잡으면 라이어 2점, 잡혀도 제시어를 맞히면 1점. 잡으면 나머지가 1점씩',
  BLACKJACK: '칩 100개로 시작해요. 첫 장을 보고 걸고, 다 떨어지면 탈락이에요',
};

/** 고를 수 있는 값에 지금 값을 넣는다. 그림 맞히기와 타자 대결이 같은 설정을 쓰는데 목록이 달라서, 없으면 화면과 서버 값이 어긋난다 */
function withCurrent(options: number[], current: number) {
  return options.includes(current) ? options : [...options, current].sort((a, b) => a - b);
}

/** 지금 게임에 맞는 규칙들. 방장만 바꾸고, 나머지는 같은 화면을 보기만 한다(disabled) */
export default function RulesForm({ game, rules, onRules, disabled, hidden }: {
  game: GameType; rules: Rules; onRules: (rules: Rules) => void; disabled: boolean; hidden: boolean;
}) {
  const set = (patch: Partial<Rules>) => onRules({ ...rules, ...patch });
  const drawing = game === 'DRAW', typing = game === 'TYPING' || game === 'MATH', shell = game === 'SHELL', lol = game === 'QUIZ', random = game === 'RANDOM', mix = game === 'COLORMIX';
  const tower = game === 'TOWER', planets = game === 'PLANETS';
  const toPoints = typing || game === 'REACTION'; // rounds를 목표 점수로 쓴다
  const wholeGame = ONE_CLOCK.includes(game);
  return (
    <fieldset className="rules" disabled={disabled} hidden={hidden}>
      <legend className="sr-only">규칙</legend>
      {game === 'TICTACTOE' && (
        <Choice label="모드" value={rules.vanishing} onPick={(vanishing) => set({ vanishing })}
          options={[[false, '일반', '3x3 판에서 먼저 한 줄을 만들면 이겨요'],
            [true, '무한 (3개씩)', '각자 3개까지만 남고, 4번째를 두면 가장 오래된 것이 사라져요. 무승부가 없어요']]} />
      )}
      {game === 'SUM10' && (
        <Choice label="만들 합" value={rules.sumTarget} onPick={(sumTarget) => set({ sumTarget })} note="클수록 두 칸으로 되는 조합이 적어서 조금 더 어려워요"
          options={[[10, '10', '1+9처럼 두 칸으로 되는 조합이 가장 많아요'], [11, '11'], [12, '12']]} />
      )}
      {game === 'OMOK' && (
        <div className="choice">
          <span className="choice-label">금수</span>
          <div className="segmented">
            {RULES.map(([key, label]) => (
              <button key={key} type="button" aria-pressed={rules[key]} onClick={() => set({ [key]: !rules[key] })}>{label}</button>
            ))}
          </div>
          <p className="choice-desc">켠 규칙은 흑백 모두에게 적용돼요. 5목을 만드는 수는 언제나 둘 수 있어요</p>
        </div>
      )}
      {(drawing || toPoints || shell || lol || random || mix || ROUND_NOTES[game]) && (
        <Choice label={toPoints ? '목표' : lol ? '문제 수' : random ? '판 수' : '라운드'} value={rules.rounds} onPick={(rounds) => set({ rounds })}
          note={ROUND_NOTES[game] ?? (toPoints ? '이 점수에 먼저 닿으면 이겨요' : random ? '판마다 내가 이긴 사람 수만큼 점수를 받아요. 마지막 판은 2배예요' : lol ? '먼저 맞힌 사람이 1점. 한 문제는 30초예요' : mix ? '라운드마다 비슷한 만큼 0~100점. 한 라운드는 30초예요' : shell ? '도토리마다 먼저 찾은 순서대로 3·2·1점' : '돌아가며 그리고, 이만큼 그리면 끝나요')}
          options={withCurrent(game === 'BLACKJACK' ? [5, 10, 15] : toPoints || shell || random || mix || ROUND_NOTES[game] ? [3, 5, 7, 10] : lol ? [5, 10, 15, 20] : [3, 5, 10, 15], rules.rounds).map((n) => [n, `${n}${toPoints ? '점' : lol ? '문제' : '판'}`])} />
      )}
      {mix && (
        <Choice label="내 색" value={rules.hideMix} onPick={(hideMix) => set({ hideMix })}
          options={[[false, '보면서', '섞은 색이 바로 보여요'], [true, '가리기', '방울 수만 보고 짐작해서 섞어요. 내 색은 채점할 때 나와요']]} />
      )}
      {game === 'LIAR' && (
        <Choice label="모드" value={rules.foolLiar} onPick={(foolLiar) => set({ foolLiar })}
          options={[[false, '일반', '라이어는 자기가 라이어인 줄 알고, 제시어만 몰라요'],
            [true, '바보', '라이어도 비슷한 다른 제시어를 받아서 자기가 라이어인 줄 몰라요. 셋이서 하기 좋아요']]} />
      )}
      {random && (
        <Choice label="나올 게임" value={rules.longGames} onPick={(longGames) => set({ longGames })}
          options={[[false, '짧은 것만', '한 판이 1~2분이면 끝나는 게임만. 지금 인원으로 할 수 있는 것 중에 나와요'],
            [true, '전부', '오목, 원카드, 야추처럼 오래 걸리는 것도. 지금 인원으로 할 수 있는 것 중에 나와요']]} />
      )}
      {lol && (
        <div className="choice">
          <span className="choice-label">문제 종류</span>
          <div className="segmented">
            {/* 마지막 하나는 끌 수 없다 */}
            {QUIZ_KINDS.map(([kind, label]) => (
              <button key={kind} type="button" aria-pressed={(rules.quizKinds & kind) !== 0}
                onClick={() => {
                  const rest = rules.quizKinds & ~kind;
                  if (rest !== rules.quizKinds) { if (rest) set({ quizKinds: rest }); } else set({ quizKinds: rest | kind });
                }}>{label}</button>
            ))}
          </div>
          <p className="choice-desc">켠 종류에서 섞어 나와요. 하나는 켜 두어야 해요</p>
        </div>
      )}
      {game === 'ALKKAGI' && (
        <Choice label="모드" value={rules.alkkagiMode} onPick={(alkkagiMode) => set({ alkkagiMode })}
          options={[[0, '턴제', '번갈아 한 번씩 튕겨요. 상대가 당기는 모습도 보여요'],
            [2, '라운드', '모두 몰래 한 수씩 정하면 한꺼번에 날아가요. 중간에 부딪히기도 해요'],
            [1, '실시간', '차례 없이 아무 때나 튕겨요. 한 번 쏘면 0.5초 뒤에 다시 쏠 수 있어요']]} />
      )}
      {game === 'ALKKAGI' && (
        <Choice label="장애물" value={rules.alkkagiBlocks} onPick={(alkkagiBlocks) => set({ alkkagiBlocks })}
          options={[[0, '없음', '판에 돌만 있어요'],
            [1, '조금', '가운데 근처에 기둥이 사람 수만큼. 맞으면 튕겨 나와요'],
            [2, '많이', '기둥이 여럿. 튕기는 각을 노려 보세요']]} />
      )}
      {game === 'SHELL' && (
        <Choice label="다람쥐" value={rules.crowd} onPick={(crowd) => set({ crowd })} note="많을수록 한 번에 여럿이 섞여서 따라가기 어려워요"
          options={withCurrent([6, 12, 20, 30], rules.crowd).map((n) => [n, `${n}마리`])} />
      )}
      {game === 'SHELL' && (
        <Choice label="도토리" value={rules.acorns} onPick={(acorns) => set({ acorns })} note="이만큼 숨기고, 다람쥐도 이만큼 골라요. 한 번 고르면 바꿀 수 없어요"
          options={[1, 2, 3].map((n) => [n, `${n}개`])} />
      )}
      {game === 'PAIRS' && (
        <Choice label="짝" value={rules.pairs} onPick={(pairs) => set({ pairs })}
          options={[[9, '9쌍', '카드 18장. 금방 끝나요'], [15, '15쌍', '카드 30장'], [21, '21쌍', '카드 42장. 외울 게 많아서 오래 걸려요']]} />
      )}
      {game === 'ARROWS' && (
        <Choice label="방향" value={rules.sideways} onPick={(sideways) => set({ sideways })}
          options={[[true, '좌우만', '왼쪽과 오른쪽만 나와요'], [false, '상하좌우', '네 방향이 섞여 나와요']]} />
      )}
      {wholeGame && (
        <Choice label="시간" value={rules.drawSeconds} onPick={(drawSeconds) => set({ drawSeconds })}
          note={planets ? '게임 전체 시간이에요. 넘치지 않고 버티며 점수를 가장 많이 낸 사람이 이겨요' : tower ? '게임 전체 시간이에요. 끝날 때 가장 높이 쌓은 사람이 이겨요' : '게임 전체 시간이에요. 끝날 때 점수가 높은 사람이 이겨요'}
          options={withCurrent(tower || planets || game === 'SUM10' ? [60, 90, 120] : [20, 30, 60], rules.drawSeconds).map((n) => [n, `${n}초`])} />
      )}
      {(drawing || typing) && (
        <Choice label="라운드 시간" value={rules.drawSeconds} onPick={(drawSeconds) => set({ drawSeconds })}
          note={typing ? '한 문제에 주는 시간이에요' : '한 사람이 그리는 시간이에요'}
          options={withCurrent(typing ? [20, 30, 60] : [60, 90, 120, 180], rules.drawSeconds).map((n) => [n, `${n}초`])} />
      )}
      {turnTimed(game, rules) && (
        <Choice label="제한시간" value={rules.turnSeconds} onPick={(turnSeconds) => set({ turnSeconds })}
          note={game === 'ALKKAGI' && rules.alkkagiMode === 2 ? '한 라운드에 수를 정하는 시간이에요. 넘기면 그 라운드는 쉬어요' : '내 차례마다 쓸 수 있는 시간이에요. 넘기면 자동으로 진행돼요'}
          options={withCurrent([0, 15, 30, 60], rules.turnSeconds).map((n) => [n, n === 0 ? '없음' : `${n}초`])} />
      )}
      {game === 'BINGO' && (
        <Choice label="목표" value={rules.bingoLines} onPick={(bingoLines) => set({ bingoLines })} note="이만큼 줄을 먼저 완성하면 이겨요"
          options={[1, 2, 3, 4, 5].map((n) => [n, `${n}줄`])} />
      )}
      {game === 'BINGO' && (
        <Choice label="숫자" value={rules.bingoRange} onPick={(bingoRange) => set({ bingoRange })}
          options={[[25, '1~25', '모두 같은 숫자를 배치만 다르게 가져요'], [50, '1~50', '부른 숫자가 내 판에 없을 수도 있어요'], [75, '1~75', '범위가 넓어 부른 숫자가 내 판에 없을 때가 많아요']]} />
      )}
      {game === 'BASEBALL' && (
        <Choice label="자릿수" value={rules.digits} onPick={(digits) => set({ digits })} note="0~9 중 서로 다른 숫자로 된 비밀 숫자의 자릿수예요"
          options={[3, 4, 5].map((n) => [n, `${n}자리`])} />
      )}
    </fieldset>
  );
}
