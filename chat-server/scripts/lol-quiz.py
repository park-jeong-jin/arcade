"""롤 퀴즈 문제(src/main/resources/lol-quiz.tsv)를 라이엇 공개 데이터(Data Dragon)로 다시 만든다.
패치로 챔피언이나 아이템 가격이 바뀌면 돌리고 서버를 다시 켠다: python3 scripts/lol-quiz.py
한 줄은 종류(1 스킬, 2 칭호, 4 아이템. LolQuiz의 상수와 같다), 문제, 정답
"""
import json
import re
from pathlib import Path
from urllib.request import urlopen

BASE = 'https://ddragon.leagueoflegends.com'
OUT = Path(__file__).parent.parent / 'src/main/resources/lol-quiz.tsv'
# 상점에서 그 값에 사는 게 아닌 것: 서포터 퀘스트 완성품, 장화 무료 강화, 부서진 팔목 보호대, 칼바람 전용 수호자 아이템, 정글 펫, 룬으로 받는 물약
SKIP = {'3869', '3870', '3871', '3876', '3877', '3168', '3170', '3171', '3172', '3173', '3174', '3175', '2421',
        '2051', '3112', '3177', '3184', '1101', '1102', '1103', '1105', '1106', '1107', '2141'}


def get(path):
    with urlopen(BASE + path, timeout=30) as r:
        return json.load(r)


def plain(text):
    return re.sub(r'[\W_]', '', text).lower()


version = get('/api/versions.json')[0]
champions = get(f'/cdn/{version}/data/ko_KR/championFull.json')['data'].values()
items = get(f'/cdn/{version}/data/ko_KR/item.json')['data']

rows = []
for c in champions:
    rows.append((2, c['title'], c['name']))
    rows.append((1, f"{c['name']} 패시브", c['passive']['name']))
    rows += [(1, f"{c['name']} {key}", s['name']) for key, s in zip('QWER', c['spells'])]
for id, i in items.items():
    # 번호가 다섯 자리 이상이면 칼바람·아레나용으로 값이 다른 복제품이다
    if len(id) < 5 and id not in SKIP and i['maps'].get('11') and i['gold']['purchasable'] and i['gold']['total'] > 0 \
            and i.get('inStore', True) and not i.get('requiredChampion') and not i.get('requiredAlly'):
        rows.append((4, i['name'], str(i['gold']['total'])))

rows = [(k, ' '.join(q.split()), ' '.join(a.split())) for k, q, a in rows]
rows = [r for r in rows if plain(r[2]) and plain(r[2]) not in plain(r[1])]  # "나르 R"의 "나르!"처럼 문제에 답이 있으면 뺀다
questions = [r[:2] for r in rows]
assert len(set(questions)) == len(questions), '답이 둘인 문제가 있다'
assert len(rows) > 900, '데이터 형식이 바뀐 것 같다'
OUT.parent.mkdir(parents=True, exist_ok=True)
OUT.write_text(''.join(f'{k}\t{q}\t{a}\n' for k, q, a in rows), encoding='utf-8')
print(version, {k: sum(r[0] == k for r in rows) for k in (1, 2, 4)}, OUT.stat().st_size, 'bytes')
