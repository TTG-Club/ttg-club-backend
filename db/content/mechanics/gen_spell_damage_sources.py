"""Партия «урон заклинаний, часть 2»: spells.damage для всех источников, кроме книги игрока.

Продолжение gen_spell_damage.py (партия 0058): та же модель и те же правила. Разбор только
предлагает черновик; решение по каждому заклинанию, в тексте которого есть кости, записано
вручную в spell_damage_sources.txt — по строке на заклинание:

    slug = ok                         черновик проверен и верен
    slug = - причина                  урона в партии нет
    slug = 8d6 FIRE; 2d6 COLD ?условие ^1d6
                                      урон целиком вместо черновика

Бросок: «[+]кости[+число][+mod] ТИП/ТИП [?условие]»; «+» впереди — лечение, «+mod» —
модификатор базовой характеристики, FIRE — огонь (в модели он называется FAIR).
В конце строки: «^1d6» — кости за каждый круг ячейки, «cantrip» — рост заговора на 5/11/17.

Скрипт падает, если заклинание с костями не разобрано, если в таблице есть лишнее или
черновик изменился после проверки: у «ok» после решётки записан сам черновик.

    python -X utf8 -I gen_spell_damage_sources.py --cache <dir> --out <файл партии> [--dump <файл>]
"""

import argparse
import json
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from audit import Api  # noqa: E402
from gen_spell_damage import MARKUP_RE, damage_type, paragraphs  # noqa: E402

DECISIONS = Path(__file__).resolve().parent / "spell_damage_sources.txt"
TYPES = {"FIRE": "FAIR"} | {name: name for name in (
    "COLD", "LIGHTNING", "POISON", "ACID", "THUNDER", "NECROTIC", "PSYCHIC", "BLUDGEONING",
    "PIERCING", "SLASHING", "RADIANT", "FORCE")}
NAMES = {value: name for name, value in TYPES.items()}
TEXT_RE = re.compile(r"\{@roll\s+[^}]*\|\s*text:\s*([^}|]*)[^}]*\}")
DICE_RE = re.compile(r"(?<![\dкd])(\d*)\s*[кdkд](4|6|8|10|12|20|100)(?!\d)(?:\s*([+-])\s*(\d+)(?!\s*[кd\d]))?", re.IGNORECASE)
ABILITY_RE = re.compile(r"^\W*(?:\+|плюс|и)?\s*(?:ваш\w*\s+)?модификатор\w*\s+(?:ваше\w*\s+)?(?:базов|заклинательн|характеристик)")
ROLL_SPEC_RE = re.compile(r"^(\+)?(?:(\d+d\d+))?((?:[+-]?\d+)?)(\+mod)?(?:\s+([A-Z/]+))?(?:\s*\?(.+))?$")


def plain(text: str) -> str:
    text = TEXT_RE.sub(r"\1", text)
    while MARKUP_RE.search(text):
        text = MARKUP_RE.sub(r"\1", text)
    return re.sub(r"\s+", " ", re.sub(r"<[^>]+>", "", text).replace("\xa0", " "))


def draft_of(detail: dict) -> dict | None:
    rolls, scaling = [], False
    for paragraph in map(plain, paragraphs(detail.get("description"))):
        if detail["level"] == 0 and re.search(r"\b11\b", paragraph) and re.search(r"\b17\b", paragraph):
            scaling = True
            paragraph = re.split(r"(?=Урон[^.]*увеличива|Урон[^.]*возраста|На 5|Когда вы достиг)", paragraph)[0]
        for sentence in re.split(r"(?<=[.!?])\s+", paragraph):
            for match in DICE_RE.finditer(sentence):
                tail, head = sentence[match.end():match.end() + 90], sentence[max(0, match.start() - 60):match.start()]
                healing = bool(re.search(r"хит", tail[:40] + head)) and bool(
                    re.search(r"восстан|лечени|исцел|излеч", sentence)) and not re.match(r"[^,.]{0,25}урон", tail)
                types = [] if healing else damage_type(tail[:60]) or damage_type(head[-45:])
                if not healing and not types and "урон" not in sentence.lower():
                    continue
                roll = {"dice": f"{int(match.group(1) or 1)}d{match.group(2)}", "types": types}
                if match.group(4):
                    roll["bonus"] = int(match.group(3) + match.group(4))
                if ABILITY_RE.match(tail):
                    roll["abilityModifier"] = True
                if healing:
                    roll["healing"] = True
                if roll not in rolls:
                    rolls.append(roll)
    if not rolls:
        return None
    damage = {"rolls": rolls}
    if scaling:
        damage["cantripScaling"] = True
    for paragraph in map(plain, paragraphs(detail.get("upper"))):
        match = DICE_RE.search(paragraph)
        if match and re.search(r"(?:за|для|с|на) кажд\w+ (?:уров|круг|дополнительн|ячейк|последующ|следующ)", paragraph):
            damage["upcastDice"] = f"{int(match.group(1) or 1)}d{match.group(2)}"
            break
    return damage


def show(damage: dict | None) -> str:
    """Урон строкой таблицы решений."""
    if not damage:
        return "-"
    parts = []
    for roll in damage["rolls"]:
        bonus = roll.get("bonus", 0)
        text = ("+" if roll.get("healing") else "") + (roll.get("dice") or "")
        text += (f"{bonus:+d}" if roll.get("dice") else str(bonus)) if bonus else ""
        text += "+mod" if roll.get("abilityModifier") else ""
        text += " " + "/".join(NAMES[kind] for kind in roll["types"]) if roll["types"] else ""
        text += f" ?{roll['condition']}" if roll.get("condition") else ""
        parts.append(text)
    return "; ".join(parts) + (f" ^{damage['upcastDice']}" if damage.get("upcastDice") else "") + (
        " cantrip" if damage.get("cantripScaling") else "")


def read(spec: str) -> dict:
    """Строка таблицы решений — урон."""
    damage = {}
    if spec.endswith(" cantrip"):
        damage["cantripScaling"], spec = True, spec[:-8]
    match = re.search(r" \^(\d+d\d+)$", spec)
    if match:
        damage["upcastDice"], spec = match.group(1), spec[:match.start()]
    rolls = []
    for part in spec.split("; "):
        match = ROLL_SPEC_RE.match(part.strip())
        if not match or not (match.group(2) or match.group(3) or match.group(4)):
            raise ValueError(f"не читается бросок «{part}»")
        healing, dice, bonus, ability, types, condition = match.groups()
        roll = {"types": [TYPES[kind] for kind in types.split("/")] if types else []}
        if dice:
            roll = {"dice": dice, **roll}
        if bonus:
            roll["bonus"] = int(bonus)
        if ability:
            roll["abilityModifier"] = True
        if healing:
            roll["healing"] = True
        if condition:
            roll["condition"] = condition.strip()
        rolls.append(roll)
    return {"rolls": rolls} | damage


def decisions() -> dict:
    result = {}
    for line in DECISIONS.read_text(encoding="utf-8").splitlines() if DECISIONS.exists() else []:
        if line.strip() and not line.startswith("#"):
            slug, _, value = line.partition(" = ")
            if slug in result:
                sys.exit(f"повтор: {slug}")
            result[slug] = value.strip()
    return result


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", default="https://5e14.ttg.club")
    parser.add_argument("--cache", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--dump", type=Path, help="непроверенные заклинания с текстом")
    args = parser.parse_args()
    api = Api(args.base, args.cache, False, 1.0)

    table, records, problems, dump, seen = decisions(), [], [], [], set()
    for entry in api.post("/spells", {"page": 0, "size": 2000}):
        if entry["source"]["shortName"] == "PHB":
            continue
        detail = api.post(entry["url"], {})
        slug, draft = entry["url"].removeprefix("/spells/"), draft_of(detail)
        text = [plain(part) for part in paragraphs(detail.get("description"))]
        upper = " ".join(plain(part) for part in paragraphs(detail.get("upper")))
        relevant = draft or any(DICE_RE.search(part) for part in [*text, upper]) or any(
            re.search(r"\d+ (?:\w+ ){0,2}(?:урон|хит)|урон\w*,? равн|хит\w*,? равн", part) for part in text)
        if slug not in table:
            if relevant:
                problems.append(slug)
                dump.append(f"## {slug} | {detail['name']['rus']} | {entry['source']['shortName']} | {detail['level']}\n"
                            f"= {show(draft)}\n" + "\n".join(text) + (f"\nВЫШЕ: {upper}" if upper else ""))
            continue
        seen.add(slug)
        value = table[slug]
        if value.startswith("- "):
            continue
        if value.startswith("ok"):
            if value != f"ok # {show(draft)}":
                problems.append(f"{slug}: черновик изменился: {show(draft)}")
                continue
            damage = draft
        else:
            damage = read(value)
        records.append({"table": "spells", "id": detail["id"], "name": detail["name"]["rus"], "damage": damage})

    problems += [f"нет на сайте: {slug}" for slug in table.keys() - seen]
    if args.dump:
        args.dump.write_text("\n\n".join(dump), encoding="utf-8")
    if problems:
        sys.exit(f"не разобрано ({len(problems)}): " + ", ".join(problems[:20]))
    records.sort(key=lambda record: record["id"])
    body = ",\n".join("    " + json.dumps(record, ensure_ascii=False) for record in records)
    args.out.write_text('{\n  "records": [\n' + body + "\n  ]\n}\n", encoding="utf-8", newline="\n")
    print(f"записей: {len(records)}, без урона: {len(table) - len(records)}")


if __name__ == "__main__":
    main()
