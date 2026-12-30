"""퀴즈 문제(src/main/resources/lol-quiz.tsv)를 라이엇 공개 데이터(Data Dragon, 대사는 유니버스)로 다시 만든다.
패치로 챔피언이나 아이템이 바뀌면 돌리고 서버를 다시 켠다: python3 scripts/lol-quiz.py
한 줄은 종류(1 스킬, 2 칭호, 4 아이템, 64 대사. Quiz의 상수와 같다), 문제, 정답, (있으면) 받아줄 다른 답
"""
import json
import re
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from urllib.request import urlopen

BASE = 'https://ddragon.leagueoflegends.com'
UNIVERSE = 'https://universe-meeps.leagueoflegends.com/v1/ko_kr/champions'
OUT = Path(__file__).parent.parent / 'src/main/resources/lol-quiz.tsv'
# 상점에서 사는 게 아니어서 이름을 볼 일이 드문 것: 서포터 퀘스트 완성품, 장화 무료 강화, 부서진 팔목 보호대, 칼바람 전용 수호자 아이템, 정글 펫, 룬으로 받는 물약
SKIP = {'3869', '3870', '3871', '3876', '3877', '3168', '3170', '3171', '3172', '3173', '3174', '3175', '2421',
        '2051', '3112', '3177', '3184', '1101', '1102', '1103', '1105', '1106', '1107', '2141'}
# 대사만 보고 누군지 짐작할 만한 챔피언. 나머지는 대사에 단서가 없거나, 이름이 나오거나, 남이 한 말이다
QUOTED = '''아무무, 아우렐리온 솔, 아이번, 아지르, 아트록스, 암베사, 애니, 애니비아, 애쉬, 야스오, 오리아나, 요네, 요릭, 워윅, 유미, 이렐리아, 이즈리얼,
갈리오, 갱플랭크, 그라가스, 나미, 녹턴, 다리우스, 다이애나, 드레이븐, 라칸, 람머스, 럭스, 레넥톤, 레오나, 렝가, 루시안, 룰루, 리 신, 리븐, 리산드라,
마스터 이, 말파이트, 모데카이저, 미스 포츈, 바이, 베인, 벡스, 벨베스, 벨코즈, 브랜드, 블리츠크랭크, 비에고, 빅토르, 뽀삐, 사일러스, 세나, 세라핀, 세주아니, 세트,
쉔, 쉬바나, 스몰더, 시비르, 신 짜오, 신드라, 신지드, 자야, 자이라, 잔나, 제드, 제라스, 조이, 진, 질리언, 징크스, 초가스, 카밀, 카사딘, 카서스, 카직스, 칼리스타,
케넨, 케이틀린, 케인, 케일, 코르키, 키아나, 킨드레드, 타릭, 탐 켄치, 트런들, 트리스타나, 트린다미어, 트위스티드 페이트, 트위치, 파이크, 판테온, 피오라, 피즈,
하이머딩거, 흐웨이'''.replace('\n', ' ').split(', ')


def get(path, base=BASE):
    with urlopen(base + path, timeout=30) as r:
        return json.load(r)


def quote(champion):
    """유니버스에 실린 대표 대사. 따옴표가 제각각(''…'', “…”, "…")이라 “…” 하나로 맞춘다"""
    text = get(f"/{champion['id'].lower()}/index.json", UNIVERSE)['champion']['biography']['quote']
    text = re.sub("''|‘‘|’’|[“”]", '"', re.sub('<[^>]+>', ' ', text)).strip('" ')
    return '“' + re.sub('" +"', '” “', text) + '”'


def blanked(name, names):
    """아이템 이름에서 가장 긴 단어를 □로 가린다: "리안드리의 고통" -> ("□□□□의 고통", "리안드리", "리안드리의 고통|리안드리의").
    그 자리에 들어갈 다른 아이템이 있으면("□□□ 히드라") 그다음으로 긴 단어를 가린다"""
    words = name.split()
    masks = []
    for n, word in enumerate(words):
        stem = word[:-1] if word.endswith('의') and len(word) > 2 else word
        if len(stem) > 1:
            masks.append((' '.join([*words[:n], '□' * len(stem) + word[len(stem):], *words[n + 1:]]), stem, f'{name}|{word}'))
    for mask in sorted(masks, key=lambda m: -len(m[1])):
        if sum(re.fullmatch(re.escape(mask[0]).replace('□', '.'), other) is not None for other in names) == 1:
            return mask


def plain(text):
    return re.sub(r'[\W_]', '', text).lower()


version = get('/api/versions.json')[0]
champions = get(f'/cdn/{version}/data/ko_KR/championFull.json')['data'].values()
items = get(f'/cdn/{version}/data/ko_KR/item.json')['data']

rows = []
# 스킬 이름을 보고 챔피언을 맞힌다. 패시브는 이름을 볼 일이 드물어 뺀다. 변신하는 챔피언은 "음파 / 공명의 일격"처럼 둘이다
used = Counter(name for c in champions for name in {n for s in c['spells'] for n in s['name'].split(' / ')})
for c in champions:
    rows.append((2, c['title'], c['name']))
    rows += [(1, f"{s['name']} ({key})", c['name']) for key, s in zip('QWER', c['spells'])
             if all(used[n] == 1 for n in s['name'].split(' / '))]  # "매복"처럼 둘이 같이 쓰는 이름이면 뺀다
quoted = [c for c in champions if c['name'] in QUOTED]
assert len(quoted) == len(QUOTED), set(QUOTED) - {c['name'] for c in quoted}
with ThreadPoolExecutor(8) as pool:
    rows += [(64, q, c['name']) for c, q in zip(quoted, pool.map(quote, quoted))]
names = {i['name'] for i in items.values()}
for id, i in items.items():
    # 번호가 다섯 자리 이상이면 칼바람·아레나용 복제품이다. 짧은 이름은 가리면 단서가 너무 적다
    if len(id) < 5 and id not in SKIP and i['maps'].get('11') and i['gold']['purchasable'] and i['gold']['total'] > 0 \
            and i.get('inStore', True) and not i.get('requiredChampion') and not i.get('requiredAlly') \
            and len(plain(i['name'])) >= 6 and (mask := blanked(i['name'], names)):
        rows.append((4, *mask))

rows = [(k, *(' '.join(text.split()) for text in row)) for k, *row in rows]
# "드레이븐의 리그"처럼 문제에 답이 있으면 뺀다. "문도 박사"는 "문도"만 나와도 답이다
rows = [r for r in rows if not any(plain(w) in plain(r[1]) for w in [r[2], *r[2].split()] if len(w) > 1)]
assert not any('<' in q for _, q, *_ in rows), 'HTML 태그가 남았다'
questions = [r[:2] for r in rows]
assert len(set(questions)) == len(questions), '답이 둘인 문제가 있다'
assert len(rows) > 950, '데이터 형식이 바뀐 것 같다'
OUT.parent.mkdir(parents=True, exist_ok=True)
OUT.write_text(''.join('\t'.join(map(str, r)) + '\n' for r in rows), encoding='utf-8')
print(version, {k: sum(r[0] == k for r in rows) for k in (1, 2, 4, 64)}, OUT.stat().st_size, 'bytes')
