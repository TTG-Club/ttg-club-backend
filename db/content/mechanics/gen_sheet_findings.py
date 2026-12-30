"""Партии по итогам прогона листа персонажа на проде (все классы 1–20, расы, предыстории).

0088 (JSON) — тёмное зрение разновидностей, вариант человека, выборы умений классов.
0089 (SQL)  — варианты умений: боевые стили кровавого охотника, коварные приёмы альтернативного
              плута (разбираются из текста умения c661), земли круга Земли.

Карточки — ответы публичного API: races.json (список карточек рас), rogue.json (карточка
альтернативного плута), druid.json (карточка круга Земли), options.json (список особенностей),
spells.json (список заклинаний).

    python -X utf8 -I gen_sheet_findings.py --cards <dir> --changelog <src/main/resources/db/changelog>
"""

import argparse
import json
import re
from pathlib import Path

DARKVISION = {"senses": [{"type": "DARKVISION", "range": 60}]}
WIZARD = [{"url": "/classes/wizard", "name": "Волшебник"}]
DRUID = [{"url": "/classes/druid", "name": "Друид"}]

# Прибавка разновидности нежити: +1 Телосложение основной расы и +2 на выбор из текста умения
UNDEAD = {
    139: ["DEXTERITY", "INTELLIGENCE"],
    140: ["CHARISMA", "STRENGTH"],
    141: ["DEXTERITY", "STRENGTH"],
    142: ["STRENGTH", "WISDOM", "CHARISMA"],
    143: ["CHARISMA", "WISDOM"],
}
SUBRACES_WITHOUT_DARKVISION = 39

ALL_ABILITIES = ["STRENGTH", "DEXTERITY", "CONSTITUTION", "INTELLIGENCE", "WISDOM", "CHARISMA"]
ANIMALS = [("wolf", "Волк"), ("bear", "Медведь"), ("eagle", "Орёл"), ("elk", "Лось"), ("tiger", "Тигр")]


def option(key: str, label: str, values: list, count: int = 1, scaling: list | None = None) -> dict:
    """Выбор из вариантов, описанных в тексте умения: значение — ключ, а не адрес карточки."""
    choice = {"key": key, "type": "OPTION", "label": label, "count": count,
              "options": [{"value": f"{key}-{value}", "name": name} for value, name in values]}
    if scaling:
        choice["scaling"] = [{"level": level, "count": total} for level, total in scaling]
    return choice


def known_spells(key: str, label: str, level: int, count: int, always: bool) -> dict:
    """Выбор из заклинаний, которые уже есть в книге персонажа."""
    choice = {"key": key, "type": "SPELL", "label": label, "count": count, "onlyIfProficient": True,
              "spellFilter": {"level": level, "classes": WIZARD}}
    if always:
        choice["alwaysPrepared"] = True
    return choice


FEATURES = [
    ("hero_class_feats", 27, "Дополнительные навыки",
     [{"key": "skills", "type": "SKILL", "label": "Навыки", "count": 3}]),
    ("hero_class_feats", 6, "Тотемный дух", [option("totem-spirit", "Тотемное животное", ANIMALS)]),
    ("hero_class_feats", 7, "Аспект зверя",
     [option("beast-aspect", "Тотемное животное",
             ANIMALS[:-1] + [("tiger", "Тигр (два навыка отметьте в листе)")])]),
    ("hero_class_feats", 9, "Гармония тотема", [option("totemic-attunement", "Тотемное животное", ANIMALS)]),
    ("hero_class_traits", 52, "Исследователь природы",
     [option("favored-terrain", "Известная местность",
             [("arctic", "Арктика"), ("swamp", "Болота"), ("mountain", "Горы"), ("forest", "Леса"),
              ("grassland", "Луга"), ("coast", "Побережье"), ("underdark", "Подземье"), ("desert", "Пустыня")],
             scaling=[(6, 2), (10, 3)])]),
    ("hero_class_feats", 203, "Добыча охотника",
     [option("hunters-prey", "Добыча охотника",
             [("horde-breaker", "Сокрушитель орд"), ("giant-killer", "Убийца великанов"),
              ("colossus-slayer", "Убийца колоссов")])]),
    ("hero_class_feats", 205, "Оборонительная тактика",
     [option("defensive-tactics", "Оборонительная тактика",
             [("multiattack-defense", "Защита от мультиатаки"), ("escape-the-horde", "Побег от орды"),
              ("steel-will", "Стальная воля")])]),
    ("hero_class_feats", 206, "Мультиатака",
     [option("hunter-multiattack", "Мультиатака", [("whirlwind-attack", "Вихревая атака"), ("volley", "Залп")])]),
    ("hero_class_feats", 207, "Улучшенная защита охотника",
     [option("superior-hunters-defense", "Улучшенная защита охотника",
             [("uncanny-dodge", "Невероятное уклонение"), ("stand-against-the-tide", "Стоять против течения"),
              ("evasion", "Увёртливость")])]),
    ("hero_class_feats", 96, "Дополнительный заговор",
     [{"key": "cantrip", "type": "CANTRIP", "label": "Заговор друида", "count": 1,
       "spellFilter": {"level": 0, "classes": DRUID}}]),
    ("hero_class_feats", 266, "Драконий предок",
     [option("dragon-ancestor", "Дракон-предок",
             [("white", "Белый (холод)"), ("green", "Зелёный (яд)"), ("gold", "Золотой (огонь)"),
              ("red", "Красный (огонь)"), ("brass", "Латунный (огонь)"), ("bronze", "Бронзовый (электричество)"),
              ("copper", "Медный (кислота)"), ("silver", "Серебряный (холод)"), ("blue", "Синий (электричество)"),
              ("black", "Чёрный (кислота)")])]),
    ("hero_class_traits", 15, "Мастерство заклинателя",
     [known_spells("mastery-1", "Заклинание 1 уровня", 1, 1, False),
      known_spells("mastery-2", "Заклинание 2 уровня", 2, 1, False)]),
    ("hero_class_traits", 16, "Фирменное заклинание",
     [known_spells("signature", "Фирменные заклинания 3 уровня", 3, 2, True)]),
]


def mechanics_records(races: list) -> list:
    records = []
    bases = {race["id"]: race for race in races if not race.get("parentId")}
    for race in sorted(races, key=lambda item: item["id"]):
        base = bases.get(race.get("parentId"))
        if base is None:
            continue
        own = (race.get("mechanics") or {}).get("modifiers") or {}
        inherited = (base.get("mechanics") or {}).get("modifiers") or {}
        if not inherited.get("senses") or own.get("senses") or race.get("darkvision"):
            continue
        if inherited["senses"] != DARKVISION["senses"]:
            raise SystemExit(f"другое зрение у основы: {race['name']['rus']}")
        # механика с modifiers отменяет скорости из карточки: они должны быть в механике
        if any(race.get(speed) for speed in ("fly", "swim", "climb")) and not own.get("speed"):
            raise SystemExit(f"скорость только в карточке: {race['name']['rus']}")
        mechanics = {}
        if race["id"] in UNDEAD:
            if (race.get("mechanics") or {}).get("abilityBonuses"):
                raise SystemExit(f"прибавки уже есть: {race['name']['rus']}")
            mechanics["abilityBonuses"] = [
                {"abilities": ["CONSTITUTION"], "bonus": 1},
                {"abilities": UNDEAD[race["id"]], "bonus": 2, "count": 1}]
        mechanics["modifiers"] = DARKVISION
        records.append({"table": "races", "id": race["id"], "name": race["name"]["rus"], "mechanics": mechanics})
    if len(records) != SUBRACES_WITHOUT_DARKVISION:
        raise SystemExit(f"разновидностей {len(records)}, ожидалось {SUBRACES_WITHOUT_DARKVISION}")

    human = next(race for race in races if race["id"] == 227)
    before = {"abilityBonuses": [{"abilities": ALL_ABILITIES, "bonus": 1, "count": 1}]}
    if human["mechanics"] != before:
        raise SystemExit("механика варианта человека изменилась")
    records.append({
        "table": "races", "id": 227, "name": human["name"]["rus"], "previous": before,
        "mechanics": {"abilityBonuses": [{"abilities": ALL_ABILITIES, "bonus": 1, "count": 2}]}})
    records.append({
        "table": "race_features", "id": 1301, "name": "Черта",
        "mechanics": {"choices": [{"key": "feat", "type": "FEAT", "label": "Черта", "count": 1}]}})
    for table, identifier, name, choices in FEATURES:
        records.append({"table": table, "id": identifier, "name": name, "mechanics": {"choices": choices}})
    return records


HEADING = re.compile(r"\{@h (.+?) \| level:(\d)\}$")
EXPLOIT = re.compile(r"(.+?) \[(.+?)\]$")
DEGREE = re.compile(r"Приёмы (\d)-й степени$")
DEGREE_LEVELS = {1: None, 2: 5, 3: 9, 4: 13, 5: 17}
REQUIREMENT = re.compile(r"\{@i Требовани[ея]: (.+)\}$")
LEVEL_REQUIREMENT = re.compile(r"(\d+)-й уровень(?:, )?")
MARKUP_LINK = re.compile(r"\{@\w+ ([^|{}]+?) \| url:[^{}]*\}")
ROGUE_EXPLOITS = 53


def rogue_exploits(card: dict, taken: set) -> list:
    """Приёмы из текста умения: заголовок со степенью, название, требование, описание."""
    blocks = next(f for f in card["traits"]["features"] if f["id"] == "c661")["description"]
    exploits, level, source, current = [], None, "LH", None
    for block in blocks:
        heading = HEADING.match(block)
        if heading:
            current = None
            title = heading.group(1)
            degree, exploit = DEGREE.match(title), EXPLOIT.match(title)
            if degree:
                level = DEGREE_LEVELS[int(degree.group(1))]
            elif title == "Продвинутые коварные приёмы":
                source = "LHEX"
            elif exploit:
                english = exploit.group(2).strip()
                if english.lower() in taken:
                    # одноимённый приём воина или варвара — другая запись раздела (как «… AB»)
                    english += " AR"
                if english.lower() in taken:
                    raise SystemExit(f"занято: {english}")
                taken.add(english.lower())
                current = {"name": MARKUP_LINK.sub(r"\1", exploit.group(1)).strip(), "englishName": english,
                           "level": level, "prerequisite": None, "description": [], "mechanics": None,
                           "source": source}
                exploits.append(current)
            continue
        if current is None:
            continue
        requirement = REQUIREMENT.match(block)
        if requirement and not current["description"]:
            text = requirement.group(1)
            stated = LEVEL_REQUIREMENT.search(text)
            if stated and int(stated.group(1)) != level:
                raise SystemExit(f"{current['name']}: уровень {stated.group(1)}, а степень — с {level}")
            text = LEVEL_REQUIREMENT.sub("", text).strip()
            current["prerequisite"] = text[:1].upper() + text[1:] if text else None
        else:
            current["description"].append(block.replace("url:#c", "url:alternate_rogue#c"))
    if len(exploits) != ROGUE_EXPLOITS or any(not item["description"] for item in exploits):
        raise SystemExit(f"приёмов {len(exploits)} или пустое описание")
    return exploits


LANDS = {"Болото": "Swamp", "Гора": "Mountain", "Лес": "Forest", "Луг": "Grassland", "Побережье": "Coast",
         "Подземье": "Underdark", "Пустыня": "Desert", "Тундра": "Arctic"}
LAND = re.compile(r"\{@h \{@b (.+?)\} \| level:2\}$")
LAND_ROW = re.compile(r"\{@tr \{@td (\d) \| align:center\}\{@td (.+?\})\}\}")
SPELL = re.compile(r"\{@spell [^|{}]+? \| url:([^{}]+)\}")


def circle_lands(card: dict, spells: dict, taken: set) -> list:
    """Земли круга из описания архетипа: по два заклинания на 3, 5, 7 и 9 уровнях."""
    blocks = card["traits"]["archetype"]["description"]
    lands = []
    for index, block in enumerate(blocks):
        land = LAND.match(block)
        if not land:
            continue
        name = land.group(1)
        table = blocks[index + 1]
        granted = []
        for row in LAND_ROW.finditer(table):
            level = int(row.group(1))
            for slug in SPELL.findall(row.group(2)):
                spell = spells[f"/spells/{slug.lower()}"]
                if spell["level"] != (level + 1) // 2:
                    raise SystemExit(f"{name}: {slug} — круг {spell['level']} на {level} уровне")
                granted.append({"url": spell["url"], "name": spell["name"]["rus"], "requiredLevel": level})
        if [ref["requiredLevel"] for ref in granted] != [3, 3, 5, 5, 7, 7, 9, 9]:
            raise SystemExit(f"{name}: разобрано {len(granted)} заклинаний")
        english = f"{LANDS[name]} Land"
        if english.lower() in taken:
            raise SystemExit(f"занято: {english}")
        lands.append({
            "name": name, "englishName": english, "level": None, "prerequisite": None,
            "description": ["Заклинания круга для этой земли. Они всегда подготовлены и не учитываются в "
                            "количестве подготовленных заклинаний.", table],
            "mechanics": {"spells": {"spells": granted, "spellcastingAbility": "WISDOM", "alwaysPrepared": True}},
            "source": "PHB"})
    if len(lands) != len(LANDS):
        raise SystemExit(f"земель {len(lands)}")
    return lands


def quote(value) -> str:
    if value is None:
        return "null"
    if isinstance(value, int):
        return str(value)
    return "'" + value.replace("'", "''") + "'"


def jsonb(value) -> str:
    return "null::jsonb" if value is None else quote(json.dumps(value, ensure_ascii=False)) + "::jsonb"


ITEM_SELECT = """select jsonb_agg(jsonb_build_object(
        'name', o.name,
        'englishName', o.english_name,
        'altName', o.alt_name,
        'level', o.level,
        'prerequisite', nullif(nullif(trim(o.prerequisite), ''), 'Нет'),
        'additional', null,
        'description', coalesce(o.description, '[]'::jsonb),
        'repeatable', false,
        'hideInSubclasses', false,
        'mechanics', o.mechanics,
        'activeEffects', o.active_effects,
        'source', o.source,
        'page', o.page
    ) order by o.level nulls first, o.name)
    from options o
    join option_types ot on ot.option_id = o.id
    where ot.option_type = '%s'"""


def insert_options(code: str, items: list) -> str:
    """Записи раздела и их тип одним запросом: тип получают только созданные им записи."""
    rows = ",\n".join(
        "    ({})".format(", ".join([
            quote(item["name"]), quote(item["englishName"]),
            "null::integer" if item["level"] is None else str(item["level"]),
            quote(item["prerequisite"] or "Нет"), quote(item["source"]),
            jsonb(item["description"]), jsonb(item["mechanics"])]))
        for item in items)
    return f"""with created as (
    insert into options (name, english_name, level, prerequisite, source, description, mechanics)
    select v.name, v.english_name, v.level, v.prerequisite, v.source, v.description, v.mechanics
    from (values
{rows}
    ) as v(name, english_name, level, prerequisite, source, description, mechanics)
    join books b on b.source = v.source
    where not exists (select 1 from options o where o.english_name = v.english_name)
    returning id
)
insert into option_types (option_id, option_type, sort_order)
select id, '{code}', 0 from created"""


def rollback(sql: str) -> str:
    return "--rollback " + " ".join(sql.split())


def delete_options(code: str, items: list) -> str:
    names = ", ".join(quote(item["englishName"]) for item in items)
    owned = f"select o.id from options o where o.english_name in ({names})"
    return "\n".join([
        rollback(f"delete from option_types where option_type = '{code}' and option_id in ({owned});"),
        rollback(f"delete from options o where o.english_name in ({names}) "
                 "and not exists (select 1 from option_types t where t.option_id = o.id);")])


def fill_list(table: str, identifier: int, code: str) -> str:
    return f"""update {table} t
set option_lists = (
    select jsonb_agg(
        case when l.list ->> 'type' = '{code}'
                and coalesce(l.list -> 'options', '[]'::jsonb) in ('[]'::jsonb, 'null'::jsonb)
            then jsonb_set(l.list, '{{options}}', coalesce((
    {ITEM_SELECT % code}), '[]'::jsonb))
            else l.list end
        order by l.position)
    from jsonb_array_elements(t.option_lists) with ordinality l(list, position))
where t.id = {identifier}
  and exists (
    select 1 from jsonb_array_elements(t.option_lists) l(list) where l.list ->> 'type' = '{code}')"""


def empty_list(table: str, identifier: int, code: str) -> str:
    return rollback(f"""update {table} t set option_lists = (
        select jsonb_agg(case when l.list ->> 'type' = '{code}' then jsonb_set(l.list, '{{options}}', '[]'::jsonb)
            else l.list end order by l.position)
        from jsonb_array_elements(t.option_lists) with ordinality l(list, position))
        where t.id = {identifier} and jsonb_array_length(t.option_lists) > 0;""")


SQL_HEADER = """--liquibase formatted sql

-- Варианты умений, которых лист персонажа не спрашивал: списки были пустыми или их не было вовсе.
-- Собрано db/content/mechanics/gen_sheet_findings.py из текстов самих умений.
--
-- Вариант правится в умении (option_lists), раздел «Особенности классов» (options) — его копия
-- (FeatureOptionProjection), поэтому записи заводятся в обоих местах. Заполненное в мастерской не
-- меняется: в раздел добавляются только новые записи, в умении заполняется только пустой список.
-- Приём, одноимённый приёму альтернативного воина, получает приставку «AR», как «AB» у варвара.
"""

CIRCLE_DESCRIPTION = [
    "Духовная связь с землёй наделяет вас некоторыми заклинаниями. На 3 уровне выберите землю, где вы были "
    "посвящены: болото, гора, лес, луг, побережье, подземье, пустыня или тундра.",
    "На 3, 5, 7 и 9 уровнях вы получаете доступ к заклинаниям, связанным с этой землёй. Они всегда "
    "подготовлены и не учитываются в количестве подготовленных заклинаний.",
    "Если такого заклинания нет в списке заклинаний друида, для вас оно всё равно считается заклинанием друида."]


def options_sql(exploits: list, lands: list) -> str:
    circle_lists = [{"type": "CIRCLE_LAND", "name": "Земли круга", "options": [],
                     "choice": {"label": "Земля круга", "count": 1, "scaling": []}}]
    styles = "('Archery', 'Dueling', 'Great Weapon Fighting', 'Two-Weapon Fighting')"
    sections = [
        ("blood-hunter-styles-type",
         f"""insert into option_types (option_id, option_type, sort_order)
select o.id, 'FIGHTING_STYLE_BLOODHANTER',
    coalesce((select max(t.sort_order) + 1 from option_types t where t.option_id = o.id), 0)
from options o
where o.english_name in {styles}
  and not exists (
    select 1 from option_types t where t.option_id = o.id and t.option_type = 'FIGHTING_STYLE_BLOODHANTER')""",
         rollback("delete from option_types where option_type = 'FIGHTING_STYLE_BLOODHANTER' and option_id in "
                  f"(select o.id from options o where o.english_name in {styles});")),
        ("blood-hunter-styles", fill_list("hero_class_traits", 308, "FIGHTING_STYLE_BLOODHANTER"),
         empty_list("hero_class_traits", 308, "FIGHTING_STYLE_BLOODHANTER")),
        ("rogue-exploits-section", insert_options("DEGREE_EXPLOITS", exploits),
         delete_options("DEGREE_EXPLOITS", exploits)),
        ("rogue-exploits", fill_list("hero_class_traits", 661, "DEGREE_EXPLOITS"),
         empty_list("hero_class_traits", 661, "DEGREE_EXPLOITS")),
        ("circle-land-type",
         """insert into option_type_definitions (code, name, class_name, archetype_name, homebrew, feature_stem, ordering)
values ('CIRCLE_LAND', 'Земли круга: Друид круга Земли', 'Druid', 'Land', false, null, 15)""",
         rollback("delete from option_type_definitions where code = 'CIRCLE_LAND';")),
        ("circle-land-section", insert_options("CIRCLE_LAND", lands), delete_options("CIRCLE_LAND", lands)),
        ("circle-land-feature",
         f"""insert into hero_class_feats (name, english_name, level, description, archetype_id, source, option_lists)
select 'Заклинания круга', 'Circle Spells', 3, {jsonb(CIRCLE_DESCRIPTION)},
    a.id, a.source, jsonb_set({jsonb(circle_lists)}, '{{0,options}}', coalesce((
    {ITEM_SELECT % "CIRCLE_LAND"}), '[]'::jsonb))
from archetypes a
join classes c on c.id = a.class_id
where a.english_name = 'Land'
  and c.english_name = 'Druid'
  and not exists (
    select 1 from hero_class_feats f where f.archetype_id = a.id and f.name = 'Заклинания круга')""",
         rollback("delete from hero_class_feats f using archetypes a where a.id = f.archetype_id "
                  "and a.english_name = 'Land' and f.english_name = 'Circle Spells';")),
    ]
    # Тексты содержат «;» и могут содержать «--»: запрос передаётся базе как есть
    return SQL_HEADER + "".join(
        f"\n--changeset mechanics-data:0089-{name} splitStatements:false stripComments:false\n{sql};\n{undo}\n"
        for name, sql, undo in sections)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--cards", required=True, type=Path)
    parser.add_argument("--changelog", required=True, type=Path)
    args = parser.parse_args()

    def card(name: str):
        return json.loads((args.cards / f"{name}.json").read_text(encoding="utf-8"))

    records = mechanics_records(card("races"))
    lines = ",\n".join(json.dumps(record, ensure_ascii=False) for record in records)
    description = "Тёмное зрение разновидностей, вариант человека, выборы умений классов"
    (args.changelog / "data/mechanics/0088-sheet-findings.json").write_text(
        f'{{\n"description": "{description}",\n"records": [\n{lines}\n]\n}}\n', encoding="utf-8", newline="\n")

    taken = {item["name"]["eng"].lower() for item in card("options")}
    spells = {spell["url"].lower(): spell for spell in card("spells")}
    lands = circle_lands(card("druid"), spells, taken)
    exploits = rogue_exploits(card("rogue"), taken)
    (args.changelog / "changes/0089-feature-options-fill.sql").write_text(
        options_sql(exploits, lands), encoding="utf-8", newline="\n")
    print(f"механика: {len(records)}, приёмы: {len(exploits)}, земли: {len(lands)}")


if __name__ == "__main__":
    main()
