"""Партия «выдача заклинаний»: врождённая магия рас (race_features), заклинания черт (traits),
умений классов и архетипов (hero_class_traits, hero_class_feats) и особенностей классов (options).

Три вида механики:
- spells — заклинания без выбора: у каждого свой уровень, характеристика общая;
- choices — выбор заговора или заклинания, списка класса и заклинательной характеристики;
- spellList — расширение списка заклинаний класса («Заклинания метки» драконьих меток).

Кандидаты — записи, где есть ссылка на заклинание или слова о выдаче (CANDIDATE), кроме умений,
повторяющих таблицу заклинаний архетипа: по ней лист выдаёт заклинания сам. Решение по
каждому записано в granted_spells.txt, строка `id = решение`:

    r266 = ok # <черновик>        — черновик из ссылок текста верен (сверяется при запуске)
    r740 = - причина              — не заполняется
    r921 = list                   — все заклинания текста расширяют список класса
    r271 = invisibility@5 / INT   — заклинание с 5 уровня, характеристика — Интеллект
    ... / INT,WIS,CHA             — характеристику выбирает игрок

Выбор: cantrip или spell<круг>, spell<=<круг> (не выше), :количество, @уровень, затем
[классы;школы] ([*] — любые) либо {Группа:заклинание,…;…} и "подпись"; ! в конце — выбранное
не «всегда подготовлено» (входит в число известных или лишь добавлено в книгу), и у
заклинаний без выбора тоже. class[…] — выбор списка класса,
[@class] — классы из него.

    python -X utf8 -I gen_granted_spells.py --cache <dir> --out <файл партии> [--dump]
"""

import argparse
import json
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from audit import Api  # noqa: E402

TABLE = Path(__file__).with_name("granted_spells.txt")
TABLES = {"r": "race_features", "t": "traits", "c": "hero_class_traits", "a": "hero_class_feats", "o": "options"}
LINK = re.compile(r"\{@spell ([^|}]*)(?:\|\s*url:\s*([^}]*))?\}")
CANDIDATE = re.compile(
    r"\{@spell |(знаете|узна\w+|изуча\w+|изучи\w+|выучи\w+|выберите|получа\w+)[^.]{0,80}(заговор|заклинани)", re.I)
ABILITIES = {"STR": ("STRENGTH", "Сила"), "DEX": ("DEXTERITY", "Ловкость"), "CON": ("CONSTITUTION", "Телосложение"),
             "INT": ("INTELLIGENCE", "Интеллект"), "WIS": ("WISDOM", "Мудрость"), "CHA": ("CHARISMA", "Харизма")}
STEMS = {"Интеллект": "INT", "Мудрост": "WIS", "Харизм": "CHA"}
SCHOOLS = {"CONJURATION", "EVOCATION", "ILLUSION", "NECROMANCY", "ABJURATION", "ENCHANTMENT", "TRANSMUTATION",
           "DIVINATION"}
CHOICE = re.compile(
    r'(cantrip|spell|class)(<=)?(\d)?(?::(\d))?(?:@(\d+))?(?:\[([^\]]*)\]|\{([^}]*)\})?(?:"([^"]*)")?(!)?$')
TOKEN = re.compile(r'(?:[^\s\[{"]|\[[^\]]*\]|\{[^}]*\}|"[^"]*")+')


def flat(node) -> str:
    if isinstance(node, list):
        return " ".join(flat(part) for part in node)
    if isinstance(node, dict):
        return " ".join(flat(part) for part in node.values())
    return str(node or "")


def plain(text: str) -> str:
    return re.sub(r"\{@\w+ ([^|{}]*)(?:\|[^{}]*)?\}", r"<\1>", text)


class Catalog:
    """Справочники сайта: заклинания, классы и записи-кандидаты."""

    def __init__(self, api: Api, spells: Api):
        self.api = api
        self.spells = {s["url"].removeprefix("/spells/").lower(): s
                       for s in spells.post("/spells", {"page": 0, "size": 2000})}
        self.english = {s["name"].get("eng", "").lower(): slug for slug, s in self.spells.items()}
        self.class_list = api.post("/classes", {"page": 0, "size": 5000})
        self.classes = {c["url"].removeprefix("/classes/"): c for c in self.class_list}

    def detail(self, url: str) -> dict:
        detail = self.api.post(url, {})
        if not detail:
            sys.exit(f"Нет карточки {url}")
        return detail

    def entries(self) -> dict:
        """id -> (название, текст, владелец, механика)."""
        result = {}
        for race in self.api.post("/races", {"page": 0, "size": 5000}):
            for url in [race["url"]] + [sub["url"] for sub in race.get("subraces") or [] if sub.get("url")]:
                detail = self.detail(url)
                for f in detail.get("features") or []:
                    result.setdefault(f"r{f['id']}", (f["name"], flat(f.get("description")), detail, f.get("mechanics")))
        for section, prefix in (("traits", "t"), ("options", "o")):
            for item in self.api.post(f"/{section}", {"page": 0, "size": 5000}):
                detail = self.detail(item["url"])
                result[f"{prefix}{detail['id']}"] = (
                    detail["name"]["rus"], flat(detail.get("description")), detail, detail.get("mechanics"))
        for hero_class in self.class_list:
            detail = self.detail(hero_class["url"])
            for url in [hero_class["url"]] + [a["url"] for a in detail.get("archetypes") or []]:
                card = self.detail(url)
                for f in card["traits"]["features"]:
                    if str(f["id"])[0] in "ca":
                        result.setdefault(str(f["id"]), (f["name"], flat(f.get("description")), card, f.get("mechanics")))
        return result

    def find(self, name: str, url: str | None) -> str | None:
        slug = (url or "").strip().lower()
        if slug in self.spells:
            return slug
        english = re.search(r"\[([^\]]+)\]", name)
        return self.english.get(english.group(1).strip().lower()) if english else None

    def covered(self, entry) -> bool:
        """Умение лишь повторяет таблицу заклинаний архетипа — её лист выдаёт сам."""
        _, text, owner, _ = entry
        table = {ref["url"].removeprefix("/spells/").lower()
                 for row in (owner.get("archetypeSpellTable") or {}).get("levels") or [] for ref in row["spells"]}
        found = [part.partition("@")[0] for part in self.draft(text).partition(" / ")[0].split(" ") if part]
        return bool(found) and set(found) <= table

    def draft(self, text: str) -> str:
        """Черновик: заклинания по ссылкам с ближайшим уровнем слева и характеристика."""
        found, level, last = [], 0, 0
        for match in LINK.finditer(text):
            between = text[last:match.start()]
            for mark in re.finditer(r"(\d+)(?:-?\w{0,3})?\s+уровн|уровн\w+ (\d+)", between):
                if not re.search(r"(заклинани\w*|ячейк\w*)\s*$", between[:mark.start()]):
                    level = int(mark.group(1) or mark.group(2))
            last = match.end()
            slug = self.find(match.group(1), match.group(2)) or f"??{match.group(1).strip()}"
            if slug not in [s for s, _ in found]:
                found.append((slug, level))
        ability = re.search(r"характеристик\w*[^.]{0,160}", text)
        codes = [code for stem, code in STEMS.items() if ability and stem in ability.group(0)]
        return " ".join(s + (f"@{lvl}" if lvl > 1 else "") for s, lvl in found) + (
            f" / {','.join(codes)}" if codes and found else "")

    def ref(self, slug: str, where: str) -> dict:
        spell = self.spells.get(slug)
        if not spell:
            sys.exit(f"{where}: нет заклинания {slug}")
        return {"url": spell["url"], "name": spell["name"]["rus"]}

    def class_ref(self, slug: str, where: str) -> dict:
        if slug not in self.classes:
            sys.exit(f"{where}: нет класса {slug}")
        return {"url": f"/classes/{slug}", "name": self.classes[slug]["name"]["rus"]}

    def choice(self, match, where: str) -> dict:
        kind, upto, circle, count, level, scope, listed, label, known = match.groups()
        if kind == "class":
            return {"key": "spell-class", "type": "SPELL_LIST", "label": label or "Список заклинаний класса", "count": 1,
                    "options": [{"value": r["url"], "name": r["name"]}
                                for r in (self.class_ref(s, where) for s in scope.split(","))]}
        cantrip = kind == "cantrip"
        choice = {"key": ("cantrip" if cantrip else f"spell-{circle or 'known'}")
                  + (f"-at-{level}" if level else ""),
                  "type": "CANTRIP" if cantrip else "SPELL",
                  "label": label or ("Заговор" if cantrip else f"Заклинание{' до' if upto else ''} {circle} уровня"),
                  "count": int(count or 1)}
        if level:
            choice["requiredLevel"] = int(level)
        if listed:
            groups = {}
            for part in listed.split(";"):
                name, _, slugs = part.rpartition(":")
                for slug in slugs.split(","):
                    groups.setdefault(slug, []).append(name)
            choice["options"] = []
            for slug, names in groups.items():
                ref = self.ref(slug, where)
                expected = 0 if cantrip else int(circle) if circle else None
                if expected is not None and self.spells[slug]["level"] != expected:
                    sys.exit(f"{where}: {slug} — круг не подходит к выбору")
                title = ", ".join(filter(None, names))
                choice["options"].append({"value": ref["url"], "name": ref["name"] + (f" ({title})" if title else "")})
        else:
            classes, _, schools = (scope or "").partition(";")
            spell_filter = {"level": 0} if cantrip else {"maxLevel" if upto else "level": int(circle)}
            if classes == "@class":
                spell_filter["classesFromChoiceKey"] = "spell-class"
            elif classes and classes != "*":
                spell_filter["classes"] = [self.class_ref(s, where) for s in classes.split(",")]
            if schools:
                if set(schools.split(",")) - SCHOOLS:
                    sys.exit(f"{where}: школа {schools}")
                spell_filter["schools"] = schools.split(",")
            choice["spellFilter"] = spell_filter
        if not cantrip and not known:
            choice["alwaysPrepared"] = True  # выбранное чертой или умением подготовку не занимает
        return choice

    def mechanics(self, spec: str, where: str) -> dict:
        body, _, ability = spec.partition(" / ")
        spells, choices = [], []
        for token in TOKEN.findall(body):
            match = CHOICE.match(token)
            if match and (match.group(6) is not None or match.group(7) is not None):
                choices.append(self.choice(match, where))
                continue
            slug, _, level = token.removesuffix("!").partition("@")
            spells.append(self.ref(slug, where) | ({"requiredLevel": int(level)} if level else {})
                          | ({"alwaysPrepared": False} if token.endswith("!") else {}))
        grant = {"spells": spells} if spells else {}
        codes = ability.split(",") if ability else []
        if len(codes) == 1:
            grant["spellcastingAbility"] = ABILITIES[codes[0]][0]
        elif codes:
            choices.append({"key": "spellcasting-ability", "type": "SPELLCASTING_ABILITY",
                            "label": "Заклинательная характеристика", "count": 1,
                            "options": [dict(zip(("value", "name"), ABILITIES[c])) for c in codes]})
        keys = [c["key"] for c in choices]
        if len(keys) != len(set(keys)) or len({s["url"] for s in spells}) != len(spells):
            sys.exit(f"{where}: повтор")
        if not spells and not choices:
            sys.exit(f"{where}: пустое решение «{spec}»")
        return ({"spells": grant} if grant else {}) | ({"choices": choices} if choices else {})


def decisions() -> dict:
    result = {}
    for line in TABLE.read_text(encoding="utf-8").splitlines():
        if line.strip() and not line.startswith("#"):
            key, _, value = line.partition(" = ")
            if key in result or not value:
                sys.exit(f"Повтор или пустое решение: {line}")
            result[key] = value.strip()
    return result


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", default="https://5e14.ttg.club")
    parser.add_argument("--cache", required=True, type=Path)
    parser.add_argument("--spells-cache", type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--delay", type=float, default=1.2)
    parser.add_argument("--only", default="rtcao", help="виды записей: буквы id")
    parser.add_argument("--dump", action="store_true", help="напечатать неразобранных кандидатов")
    args = parser.parse_args()
    api = Api(args.base, args.cache, False, args.delay)
    catalog = Catalog(api, Api(args.base, args.spells_cache or args.cache, False, args.delay))
    entries = {i: e for i, e in catalog.entries().items() if i[0] in args.only}
    table = {i: v for i, v in decisions().items() if i[0] in args.only}

    stale = sorted(set(table) - set(entries))
    if stale:
        sys.exit(f"Нет таких записей: {stale}")
    unreviewed = [i for i, e in entries.items()
                  if i not in table and CANDIDATE.search(e[1]) and not catalog.covered(e)]
    if unreviewed and args.dump:
        for i in unreviewed:
            name, text, owner, mechanics = entries[i]
            print(f"## {i}|{name}|{owner['name']['rus']}|{owner['source']['shortName']}|"
                  f"{','.join(mechanics or {})}\n= {catalog.draft(text)}\n{plain(plain(text))}")
    if unreviewed:
        sys.exit(f"Не разобраны ({len(unreviewed)}): {unreviewed}")

    records = []
    for i, value in sorted(table.items(), key=lambda kv: (list(TABLES).index(kv[0][0]), int(kv[0][1:]))):
        name, text, _, _ = entries[i]
        if value.startswith("- "):
            continue
        draft = catalog.draft(text)
        if value.startswith("ok # "):
            value = value.removeprefix("ok # ")
            if value != draft:
                sys.exit(f"{i}: черновик изменился: {draft}")
        if value == "list":
            slugs = [part.partition("@")[0] for part in draft.partition(" / ")[0].split()]
            mechanics = {"spellList": {"groups": [{"spells": [catalog.ref(s, i) for s in slugs]}],
                                       "requiresSpellcasting": True}}
        else:
            mechanics = catalog.mechanics(value, i)
        records.append({"table": TABLES[i[0]], "id": int(i[1:]), "name": name, "mechanics": mechanics})

    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text('{\n"description": "Выдача заклинаний расами, чертами, умениями и особенностями классов. '
                        'Источник — gen_granted_spells.py",\n"records": [\n'
                        + ",\n".join(json.dumps(r, ensure_ascii=False) for r in records) + "\n]\n}\n", encoding="utf-8")
    print(f"{len(records)} записей -> {args.out}, пропущено {sum(v.startswith('- ') for v in table.values())}")


if __name__ == "__main__":
    main()
