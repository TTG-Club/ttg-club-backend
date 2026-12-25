"""Партии «повышения характеристик рас» и «владения рас, черт, предысторий, умений».

Повышения собираются сами: у расы с ключом CHOICE_DOUBLE («+2 и +1 / +1 к трём») без механики
появляются два варианта на выбор. Владения решены ВРУЧНУЮ в granted_proficiencies.txt (формат — в его
шапке); скрипт сверяет названия со справочником, собирает механику и падает, если в тексте
записи о владении говорится, а решения нет.

Нет в справочнике (транспорт, диалекты, языки сеттингов): инструмент и оружие пишутся названием
без url, язык — в otherLanguages, потому что LanguageType таких не знает.

    python -I gen_granted_proficiencies.py --cache <dir> --part abilities|origins|classes --out <файл партии>

Партии 0079 и 0080 уже залиты, поэтому правка решений выпускается отдельной партией: --part changes
сравнивает решения с --previous (залитые партии) и пишет только разницу — что было (previous) и что
стало (mechanics).

Рядом печатается changelog партии (--changelog <файл>): заливка и откат.
"""

import argparse
import json
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from audit import Api  # noqa: E402

DECISIONS = Path(__file__).with_name("granted_proficiencies.txt")
TABLES = {"r": "race_features", "t": "traits", "b": "backgrounds",
          "c": "hero_class_traits", "a": "hero_class_feats", "o": "options"}
PARTS = {"origins": "rtb", "classes": "cao", "changes": "rtbcao"}
DESCRIPTIONS = {"abilities": "Повышения характеристик рас на выбор: +2 и +1 либо +1 к трём",
                "origins": "Владения и языки рас, черт и предысторий",
                "classes": "Владения, языки и компетентность умений и особенностей классов",
                "changes": "Навык или инструмент одним выбором, компетентность в инструментах, языки вне справочника"}

SKILLS = dict(zip(
    "ATH ACR SLE STE ARC HIS INV NAT REL ANI INS MED PER SUR DEC INT PRF PRS".split(),
    "ATHLETICS ACROBATICS SLEIGHT_OF_HAND STEALTH ARCANA HISTORY INVESTIGATION NATURE RELIGION ANIMAL_HANDLING "
    "INSIGHT MEDICINE PERCEPTION SURVIVAL DECEPTION INTIMIDATION PERFORMANCE PERSUASION".split()))
SKILL_NAMES = dict(zip(SKILLS, ["Атлетика", "Акробатика", "Ловкость рук", "Скрытность", "Магия", "История", "Анализ",
                                "Природа", "Религия", "Уход за животными", "Проницательность", "Медицина",
                                "Внимательность", "Выживание", "Обман", "Запугивание", "Выступление", "Убеждение"]))
SAVES = {"STR": ("STRENGTH", "Сила"), "DEX": ("DEXTERITY", "Ловкость"), "CON": ("CONSTITUTION", "Телосложение"),
         "INT": ("INTELLIGENCE", "Интеллект"), "WIS": ("WISDOM", "Мудрость"), "CHA": ("CHARISMA", "Харизма")}
LANGUAGES = {"COM": ("COMMON", "Общий"), "DRA": ("DRACONIC", "Драконий"), "DWA": ("DWARVISH", "Дварфский"),
             "ELV": ("ELVISH", "Эльфийский"), "GIA": ("GIANT", "Великаний"), "GNO": ("GNOMISH", "Гномий"),
             "GOB": ("GOBLIN", "Гоблинский"), "HAL": ("HALFLING", "Полуросликов"), "ORC": ("ORC", "Орочий"),
             "ABY": ("ABYSSAL", "Бездны"), "CEL": ("Celestial", "Небесный"), "DEE": ("DEEP", "Глубинная речь"),
             "DRU": ("DRUIDIC", "Друидический"), "INF": ("INFERNAL", "Инфернальный"),
             "PRI": ("PRIMORDIAL", "Первичный"), "SYL": ("SYLVAN", "Сильван"),
             "THI": ("THIEVES", "Воровской жаргон"), "UND": ("UNDERCOMMON", "Подземный")}
ARMOR = {"L": "LIGHT", "M": "MEDIUM", "H": "HEAVY", "S": "SHIELD"}
WEAPON_TYPES = {"SM": "Простое рукопашное", "SR": "Простое дальнобойное",
                "WM": "Воинское рукопашное", "WR": "Воинское дальнобойное"}
WEAPON_CODES = {"SM": "SIMPLE_MELE", "SR": "SIMPLE_RANGED", "WM": "WAR_MELE", "WR": "WAR_RANGED"}
WEAPON_BANS = {"1": {"Двуручное"}, "k": {"Тяжёлое", "Тяжелое", "Особое"}}
TOOL_GROUPS = {"artisan": "Инструменты ремесленников", "music": "Муз. инструменты", "game": "Игровой набор"}
TOOL_SLUGS = {name: f"{name}'s_tools" for name in
              "smith mason tinker thieves jeweler carpenter woodcarver leatherworker weaver cartographer navigator".split()
              } | {"thieves": "thieves'_tools", "alchemist": "alchemist's_supplies", "brewer": "brewer's_supplies",
                   "cook": "cook's_utensils", "calligrapher": "calligrapher's_supplies",
                   "painter": "painter's_supplies", "poisoner": "poisoner's_kit", "disguise": "disguise_kit",
                   "forgery": "forgery_kit", "herbalism": "herbalism_kit", "playing_card_set": "playing_card_set"}

CHOICES = {"s": ("skill", "SKILL"), "e": ("expertise", "SKILL"), "v": ("saving-throw", "SAVING_THROW"),
           "w": ("weapon", "WEAPON"), "t": ("tool", "TOOL"), "l": ("language", "LANGUAGE")}
FIXED = re.compile(r"([svawtlT]):(.+)$")
CHOICE = re.compile(r'([sevwtl]+)(\d+)\(((?:"[^"]*"|[^()"])+)\)([!?+]?)(?:@(\d+))?(?:~(.+))?$')
COMMA = re.compile(r",(?!_)")  # запятая внутри slug: crossbow,_light

CANDIDATE = re.compile(
    r"(получает|получили|приобрет|обрета|осваива|изуча|учит|выучи|знаете|обладаете)[^.;]*(владен|язык|навык)"
    r"|владени\w+ (?:\S+ ){0,4}(навык|доспех|брон|оруж|инструмент|набор|щит|спасброс|меч)"
    r"|(?<!которым )(?<!которыми )(?<!не )(?<!уже )(?<!если вы )владеете [а-я]"
    r"|компетентн|удваива|удвоен\w+ бонус|говорить, |читать|разговаривать|жаргон|выбер\w+[^.;]{0,40}язык", re.I)


def flat(node) -> str:
    if isinstance(node, list):
        return " ".join(map(flat, node))
    if isinstance(node, dict):
        return " ".join(map(flat, node.values()))
    return str(node or "")


def plain(text: str) -> str:
    for _ in range(3):
        text = re.sub(r"\{@\w+ ?([^{}|]*)(\|[^{}]*)?\}", r"\1", text)
    return re.sub(r"\s+", " ", text)


class Catalog:
    def __init__(self, api: Api):
        self.api = api
        self.weapons = self.section("weapons")
        self.items = self.section("items")

    def section(self, name: str) -> list:
        return self.api.post(f"/{name}", {"page": 0, "size": 5000}) or sys.exit(f"Нет раздела {name}")

    def detail(self, url: str) -> dict:
        return self.api.post(url, {}) or sys.exit(f"Нет карточки {url}")

    def races(self) -> list:
        """Расы и подрасы: карточка подрасы полная, с повышениями родителя."""
        return [self.detail(url) for race in self.section("races")
                for url in [race["url"]] + [s["url"] for s in race.get("subraces") or [] if s.get("url")]]

    def entries(self, kinds: str) -> dict:
        """id -> (название, текст, владелец, механика)."""
        result = {}
        if "r" in kinds:
            for card in self.races():
                for f in card.get("features") or []:
                    result.setdefault(f"r{f['id']}", (f["name"], flat(f.get("description")), card, f.get("mechanics")))
        for prefix, section in (("t", "traits"), ("o", "options"), ("b", "backgrounds")):
            if prefix in kinds:
                for item in self.section(section):
                    card = self.detail(item["url"])
                    text = flat(card.get("description")) if prefix != "b" else "владеете навыком"
                    result[f"{prefix}{card['id']}"] = (card["name"]["rus"], text, card, card.get("mechanics"))
        if "c" in kinds:
            for hero_class in self.section("classes"):
                card = self.detail(hero_class["url"])
                for url in [hero_class["url"]] + [a["url"] for a in card.get("archetypes") or []]:
                    owner = self.detail(url)
                    for f in owner["traits"]["features"]:
                        if str(f["id"])[0] in "ca":
                            result.setdefault(str(f["id"]),
                                              (f["name"], flat(f.get("description")), owner, f.get("mechanics")))
        return result

    def ref(self, entries: list, url: str, where: str) -> dict:
        found = next((e for e in entries if e["url"] == url), None)
        return {"url": url, "name": found["name"]["rus"]} if found else sys.exit(f"{where}: нет {url}")

    def tool(self, code: str, where: str) -> dict:
        if code.startswith('"'):
            return {"name": code.strip('"')}
        return self.ref(self.items, f"/items/{TOOL_SLUGS.get(code) or sys.exit(f'{where}: инструмент {code}')}", where)

    def weapon(self, code: str, where: str) -> dict:
        return {"name": code.strip('"')} if code.startswith('"') else self.ref(self.weapons, f"/weapons/{code}", where)

    def tool_options(self, codes: list, where: str) -> list:
        names = []
        for code in codes:
            if code in TOOL_GROUPS:
                names += [i["name"]["rus"] for i in self.items
                          if TOOL_GROUPS[code] in {g["name"] for g in i.get("categoryGroups") or []}]
            else:
                names.append(self.tool(code, where)["name"])
        return [{"value": n, "name": n} for n in dict.fromkeys(names)]

    def weapon_options(self, codes: list, where: str) -> list:
        """Категории дают официальное оружие; 1 — без двуручного, k — без тяжёлого и особого."""
        names = []
        for code in codes:
            if code[:2] not in WEAPON_TYPES:
                names.append(self.weapon(code, where)["name"])
                continue
            for weapon in self.weapons:
                if weapon["type"]["name"] != WEAPON_TYPES[code[:2]] or weapon["source"]["group"]["shortName"] != "Basic":
                    continue
                if code[2:]:
                    card = self.detail(weapon["url"])
                    if {p["name"] for p in card.get("properties") or []} & WEAPON_BANS[code[2:]]:
                        continue
                names.append(weapon["name"]["rus"])
        return [{"value": n, "name": n} for n in dict.fromkeys(names)]

    def options(self, kind: str, codes: list, where: str) -> list | None:
        if codes in (["*"], ["any"]):
            return None
        if len(kind) > 1:
            return [option for code in codes for option in self.options(self.kind_of(kind, code), [code], where)]
        if kind in "se":
            return [{"value": SKILLS[c], "name": SKILL_NAMES[c]} for c in codes]
        if kind == "v":
            return [dict(zip(("value", "name"), SAVES[c])) for c in codes]
        if kind == "l":
            return [language_option(c) for c in codes]
        return self.tool_options(codes, where) if kind == "t" else self.weapon_options(codes, where)

    @staticmethod
    def kind_of(kinds: str, code: str) -> str:
        """Вид варианта смешанного выбора: навык и язык — по коду, остальное — инструмент или оружие."""
        if code in SKILLS:
            return next(k for k in kinds if k in "se")
        if code in LANGUAGES:
            return "l"
        return next(k for k in kinds if k in "tw")

    def mechanics(self, spec: str, where: str) -> dict:
        granted, choices, keys = {}, [], {}

        def key(base: str, level: str | None) -> str:
            name = base + (f"-at-{level}" if level else "")
            keys[name] = keys.get(name, 0) + 1
            return name if keys[name] == 1 else f"{name}-{keys[name]}"

        for token in filter(None, map(str.strip, spec.split(";"))):
            if fixed := FIXED.match(token):
                kind, codes = fixed[1], COMMA.split(fixed[2])
                if kind == "s":
                    granted["skills"] = [SKILLS[c] for c in codes]
                elif kind == "v":
                    granted["savingThrows"] = [SAVES[c][0] for c in codes]
                elif kind == "a":
                    granted["armorCategories"] = [ARMOR[c] for c in codes]
                elif kind == "T" and codes == ["*"]:
                    granted["allToolsExpertise"] = True
                elif kind == "T":
                    granted["toolExpertise"] = [self.tool(c, where) for c in codes]
                elif kind == "t":
                    granted.setdefault("tools", []).extend(self.tool(c, where) for c in codes)
                elif kind == "w":
                    codes = [c for code in codes for c in (WEAPON_CODES if code == "simple" else [code])]
                    if codes == ["martial"]:
                        granted["weaponCategories"] = ["WAR_MELE", "WAR_RANGED"]
                    elif codes[0] in WEAPON_CODES:
                        granted["weaponCategories"] = [WEAPON_CODES[c] for c in codes]
                    else:
                        granted["weapons"] = [self.weapon(c, where) for c in codes]
                else:
                    known = [LANGUAGES[c][0] for c in codes if not c.startswith('"')]
                    if known:
                        granted["languages"] = known
                    other = [c.strip('"') for c in codes if c.startswith('"')]
                    if other:
                        granted["otherLanguages"] = other
                continue
            match = CHOICE.match(token) or sys.exit(f"{where}: не разобрано «{token}»")
            kind, count, codes, flag, level, label = match.groups()
            base, choice_type = CHOICES[kind[0]]
            options = self.options(kind, COMMA.split(codes), where)
            if len(kind) == 1 and options is not None and len(options) < int(count):
                sys.exit(f"{where}: вариантов меньше, чем выбирают")
            choice = {"key": key(base, level), "type": choice_type, "count": int(count)}
            if len(kind) > 1:
                del choice["type"]
                choice["types"] = [CHOICES[k][1] for k in kind]
            if label:
                choice["label"] = label
            if level:
                choice["requiredLevel"] = int(level)
            if options:
                choice["options"] = options
            if kind[0] == "e" or flag == "+":
                choice["grants"] = "EXPERTISE"
                if flag == "!":
                    choice["onlyIfProficient"] = True
            elif flag == "!":
                choice["expertiseIfProficient"] = True
            elif flag == "?":
                choice["onlyIfNotProficient"] = True
            choices.append(choice)
        return ({"proficiencies": granted} if granted else {}) | ({"choices": choices} if choices else {})


def language_option(code: str) -> dict:
    if code.startswith('"'):
        return {"value": code.strip('"'), "name": code.strip('"')}
    return dict(zip(("value", "name"), LANGUAGES[code]))


def decisions() -> dict:
    result = {}
    for line in DECISIONS.read_text(encoding="utf-8").splitlines():
        if line.strip() and not line.startswith("#"):
            ids, _, value = line.partition(" = ")
            for i in ids.split():
                if i in result or not value:
                    sys.exit(f"Повтор или пустое решение: {i}")
                result[i] = value.strip()
    return result


def ability_records(catalog: Catalog) -> list:
    variants = [{"name": "+2 к одной характеристике и +1 к другой", "abilityBonuses": [{"bonus": 2}, {"bonus": 1}]},
                {"name": "+1 к трём разным характеристикам", "abilityBonuses": [{"bonus": 1, "count": 3}]}]
    records = {}
    for race in catalog.races():
        mechanics = race.get("mechanics") or {}
        keys = {a.get("key") for a in race.get("abilities") or []}
        if "CHOICE_DOUBLE" not in keys or mechanics.get("abilityBonuses") or mechanics.get("abilityBonusVariants"):
            continue
        if keys != {"CHOICE_DOUBLE"}:
            sys.exit(f"{race['name']['rus']}: повышение не только на выбор: {keys}")
        records[race["id"]] = {"table": "races", "id": race["id"], "name": race["name"]["rus"],
                               "mechanics": {"abilityBonusVariants": variants}}
    return [records[i] for i in sorted(records)]


def changed(before: dict, after: dict) -> dict:
    """Что из before не осталось прежним в after: виды владений и выборы (по key)."""
    result = {}
    kept = after.get("proficiencies", {})
    if granted := {k: v for k, v in before.get("proficiencies", {}).items() if kept.get(k) != v}:
        result["proficiencies"] = granted
    if choices := [c for c in before.get("choices", []) if c not in after.get("choices", [])]:
        result["choices"] = choices
    return result


def change_records(records: list, previous: list) -> list:
    """Разница решений с залитыми партиями: previous — прежние значения, mechanics — новые."""
    before = {(r["table"], r["id"]): r["mechanics"] for file in previous
              for r in json.loads(file.read_text(encoding="utf-8"))["records"]}
    if lost := set(before) - {(r["table"], r["id"]) for r in records}:
        sys.exit(f"Решение убрано, а в партии было: {sorted(lost)}")
    result = []
    for record in records:
        old, new = before.get((record["table"], record["id"]), {}), record["mechanics"]
        if old == new:
            continue
        replaced = changed(old, new)
        result.append({k: v for k, v in record.items() if k != "mechanics"}
                      | ({"previous": replaced} if replaced else {}) | {"mechanics": changed(new, old)})
    return result


def rollback(records: list) -> list:
    """SQL отката по таблицам: владения — только совпадающие с партией, выборы — по ключам партии."""
    quote = lambda value: json.dumps(value, ensure_ascii=False, separators=(",", ":")).replace("'", "''")
    if records[0]["table"] == "races":
        ids = ", ".join(str(r["id"]) for r in records)
        return [f"""update races
set mechanics = nullif(mechanics - 'abilityBonusVariants', '{{}}'::jsonb)
where mechanics -> 'abilityBonusVariants' = '{quote(records[0]["mechanics"]["abilityBonusVariants"])}'::jsonb
  and id in ({ids})"""]
    statements = []
    for table in dict.fromkeys(r["table"] for r in records):
        rows = ",\n".join(
            f"  ({r['id']}, '{quote(r['mechanics'].get('proficiencies', {}))}'::jsonb, "
            f"'{quote([c['key'] for c in r['mechanics'].get('choices', [])])}'::jsonb)"
            for r in records if r["table"] == table)
        statements.append(f"""update {table} t
set mechanics = nullif(
  (t.mechanics - 'proficiencies' - 'choices')
  || coalesce((
    select jsonb_build_object('proficiencies', jsonb_object_agg(p.key, p.value))
    from jsonb_each(t.mechanics -> 'proficiencies') p
    where b.granted -> p.key is distinct from p.value
    having count(*) > 0), '{{}}'::jsonb)
  || coalesce((
    select jsonb_build_object('choices', jsonb_agg(c.item order by c.position))
    from jsonb_array_elements(t.mechanics -> 'choices') with ordinality c(item, position)
    where not jsonb_exists(b.keys, c.item ->> 'key')
    having count(*) > 0), '{{}}'::jsonb), '{{}}'::jsonb)
from (values
{rows}
) b(id, granted, keys)
where t.id = b.id and t.mechanics is not null""")
    return statements


def changelog(name: str, records: list, description: str) -> str:
    number, _, title = name.partition("-")
    lines = [f"# Механика листа персонажа: {description[0].lower() + description[1:]}.",
             f"# Данные — db/changelog/data/mechanics/{name}.json, собраны",
             "# db/content/mechanics/gen_granted_proficiencies.py (решения — granted_proficiencies.txt). Заливка —",
             "# MechanicsDataChange: заполненное в мастерской не затирается. Откат убирает добавленное партией.",
             "databaseChangeLog:", "  - changeSet:", f"      id: {number}-mechanics-{title}",
             "      author: mechanics-data", "      changes:", "        - customChange:",
             "            class: club.dnd5.portal.config.liquibase.MechanicsDataChange",
             f"            file: db/changelog/data/mechanics/{name}.json", "      rollback:"]
    if any("previous" in r for r in records):
        # откат меняет прежние и новые значения местами
        return "\n".join(lines + [
            "        - customChange:",
            "            class: club.dnd5.portal.config.liquibase.MechanicsDataChange",
            f"            file: db/changelog/data/mechanics/{name}.json",
            '            reverse: "true"']).replace(
            "# MechanicsDataChange: заполненное в мастерской не затирается. Откат убирает добавленное партией.",
            "# MechanicsDataChange: прежнее значение (previous) заменяется, если его не правили в мастерской.\n"
            "# Откат той же заливкой возвращает прежние значения.") + "\n"
    for statement in rollback(records):
        lines += ["        - sql:", "            splitStatements: false", "            sql: |-"]
        lines += ["              " + line for line in statement.splitlines()]
    return "\n".join(lines) + "\n"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", default="https://5e14.ttg.club")
    parser.add_argument("--cache", required=True, type=Path)
    parser.add_argument("--part", required=True, choices=DESCRIPTIONS)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--changelog", type=Path)
    parser.add_argument("--previous", type=Path, nargs="*", default=[], help="залитые партии для --part changes")
    parser.add_argument("--delay", type=float, default=1.2)
    args = parser.parse_args()
    catalog = Catalog(Api(args.base, args.cache, False, args.delay))
    skipped = 0
    if args.part == "abilities":
        records = ability_records(catalog)
    else:
        kinds = PARTS[args.part]
        entries = catalog.entries(kinds)
        table = {i: v for i, v in decisions().items() if i[0] in kinds}
        if stale := sorted(set(table) - set(entries)):
            sys.exit(f"Нет таких записей: {stale}")
        unreviewed = [i for i, (_, text, _, mechanics) in entries.items() if i not in table
                      and (i[0] == "b" or CANDIDATE.search(plain(text))) and not
                      (i[0] != "b" and (mechanics or {}).get("proficiencies"))]
        for i in unreviewed:
            name, text, owner, _ = entries[i]
            hits = [s for s in re.split(r"(?<=[.!?;}])\s*", plain(text)) if CANDIDATE.search(s)]
            print(f"{i}|{name}|{owner['name']['rus']}|{' // '.join(h[:230] for h in hits) or plain(text)[:230]}")
        if unreviewed:
            sys.exit(f"Не разобраны ({len(unreviewed)})")
        records = []
        for i, value in sorted(table.items(), key=lambda kv: (list(TABLES).index(kv[0][0]), int(kv[0][1:]))):
            if value.startswith("- "):
                skipped += 1
                continue
            records.append({"table": TABLES[i[0]], "id": int(i[1:]), "name": entries[i][0],
                            "mechanics": catalog.mechanics(value, i)})
        if args.part == "changes":
            records = change_records(records, args.previous)
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text('{\n"description": "' + DESCRIPTIONS[args.part]
                        + '. Источник — gen_granted_proficiencies.py",\n"records": [\n'
                        + ",\n".join(json.dumps(r, ensure_ascii=False) for r in records) + "\n]\n}\n", encoding="utf-8", newline="\n")
    if args.changelog:
        args.changelog.write_text(changelog(args.out.stem, records, DESCRIPTIONS[args.part]), encoding="utf-8", newline="\n")
    print(f"{len(records)} записей -> {args.out}, пропущено {skipped}")


if __name__ == "__main__":
    main()
