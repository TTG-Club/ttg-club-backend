"""Партия «владения классов»: доспехи, оружие и инструменты первого класса.

Источник — короткие поля карточки класса («Доспехи», «Оружие», «Инструменты»), разобранные
ВРУЧНУЮ в таблицу SPEC ниже: строк всего 32, и ручная таблица надёжнее разбора текста.
Скрипт только сверяет названия оружия и инструментов со справочником сайта (берёт оттуда
url и точное название) и пишет файл партии для MechanicsDataChange.

Не входит (нечем выразить или зависит от условия в тексте): импровизированное оружие, бомбы
алхимика, условные владения напарников («если гуманоид»), запрет друидов на металл.

    python -I gen_class_proficiencies.py --cache <dir> --out <файл партии>
"""

import argparse
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from audit import Api  # noqa: E402

SIMPLE = ["SIMPLE_MELE", "SIMPLE_RANGED"]
MARTIAL = ["WAR_MELE", "WAR_RANGED"]
LIGHT, MEDIUM, HEAVY, SHIELD = "LIGHT", "MEDIUM", "HEAVY", "SHIELD"
ALL_ARMOR = [LIGHT, MEDIUM, HEAVY]

# категории снаряжения (EquipmentType) для выбора инструмента
# группы снаряжения справочника (categoryGroups)
ARTISAN, MUSICAL, GAME = "Инструменты ремесленников", "Муз. инструменты", "Игровой набор"
ANY_TOOL = None  # выбор без списка — лист ищет по всему справочнику инструментов

# id класса -> (название для сверки, доспехи, категории оружия, оружие поштучно, инструменты, выборы инструментов)
# выбор инструментов: (количество, [категории] | ANY_TOOL)
SPEC = {
    1: ("Бард", [LIGHT], SIMPLE, ["Длинный меч", "Короткий меч", "Рапира", "Арбалет, ручной"], [], [(3, [MUSICAL])]),
    2: ("Волшебник", [], [], ["Кинжал", "Дротик", "Праща", "Боевой посох", "Арбалет, лёгкий"], [], []),
    3: ("Друид", [LIGHT, MEDIUM, SHIELD], [],
        ["Боевой посох", "Булава", "Дротик", "Дубинка", "Кинжал", "Копьё", "Метательное копьё", "Праща", "Серп", "Скимитар"],
        ["Набор травника"], []),
    4: ("Жрец", [LIGHT, MEDIUM, SHIELD], SIMPLE, [], [], []),
    5: ("Колдун", [LIGHT], SIMPLE, [], [], []),
    6: ("Паладин", ALL_ARMOR + [SHIELD], SIMPLE + MARTIAL, [], [], []),
    7: ("Следопыт", [LIGHT, MEDIUM, SHIELD], SIMPLE + MARTIAL, [], [], []),
    8: ("Чародей", [], [], ["Боевой посох", "Дротик", "Кинжал", "Арбалет, лёгкий", "Праща"], [], []),
    9: ("Варвар", [LIGHT, MEDIUM, SHIELD], SIMPLE + MARTIAL, [], [], []),
    11: ("Воин", ALL_ARMOR + [SHIELD], SIMPLE + MARTIAL, [], [], []),
    12: ("Монах", [], SIMPLE, ["Короткий меч"], [], [(1, [ARTISAN, MUSICAL])]),
    13: ("Плут", [LIGHT], SIMPLE, ["Арбалет, ручной", "Длинный меч", "Рапира", "Короткий меч"], ["Воровские инструменты"], []),
    14: ("Изобретатель", [LIGHT, MEDIUM, SHIELD], SIMPLE, [], ["Воровские инструменты", "Инструменты жестянщика (ремонтный)"], [(1, [ARTISAN])]),
    15: ("Кровавый охотник", [LIGHT, MEDIUM, SHIELD], SIMPLE + MARTIAL, [], ["Инструменты алхимика"], []),
    16: ("Напарник заклинатель", [LIGHT], [], [], [], []),
    17: ("Напарник эксперт", [LIGHT], [], [], [], []),
    18: ("Напарник боец", ALL_ARMOR, SIMPLE + MARTIAL, [], [], []),
    19: ("Алхимик", [LIGHT], SIMPLE, [], ["Инструменты алхимика", "Набор травника"], []),
    20: ("Мистик", [LIGHT], SIMPLE, [], [], []),
    21: ("Савант", [LIGHT], SIMPLE, ["Короткий меч"], [], [(1, [ARTISAN])]),
    22: ("Шаман", [LIGHT, SHIELD], SIMPLE, ["Духовая трубка", "Сеть"], [], []),
    23: ("Магус", [LIGHT, MEDIUM, SHIELD], SIMPLE + MARTIAL, [], [], []),
    25: ("Альтернативный воин", ALL_ARMOR + [SHIELD], SIMPLE + MARTIAL, [], [], [(1, [ARTISAN])]),
    26: ("Альтернативный монах", [], SIMPLE, ["Короткий меч"], [], [(1, [ARTISAN, MUSICAL])]),
    27: ("Кулачник", [LIGHT], SIMPLE, ["Кнут", "Арбалет, ручной"], [], [(1, [ARTISAN, GAME, "THIEVES"])]),
    28: ("Военачальник", [LIGHT, MEDIUM, SHIELD], SIMPLE,
         ["Арбалет, ручной", "Длинный лук", "Длинный меч", "Рапира", "Скимитар", "Короткий меч"], [], [(1, [GAME])]),
    29: ("Альтернативный варвар", [LIGHT, MEDIUM, SHIELD], SIMPLE + MARTIAL, [], [], []),
    30: ("Альтернативный плут", [LIGHT], SIMPLE,
         ["Духовая трубка", "Арбалет, ручной", "Скимитар", "Короткий меч", "Рапира", "Кнут"], [], [(1, ANY_TOOL)]),
    31: ("Обыватель", [LIGHT], [], ["Дубинка", "Кинжал", "Боевой посох", "Праща"], [], [(1, [ARTISAN])]),
    32: ("Альтернативный следопыт", [LIGHT, MEDIUM, SHIELD], SIMPLE + MARTIAL, [], [], []),
    33: ("Механист", [LIGHT, MEDIUM], SIMPLE, ["Арбалет, ручной", "Арбалет, тяжёлый"], ["Воровские инструменты"], [(1, ANY_TOOL)]),
}


def norm(name: str) -> str:
    return " ".join(name.replace("ё", "е").replace("Ё", "Е").lower().split())


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", default="https://5e14.ttg.club")
    parser.add_argument("--cache", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--delay", type=float, default=1.0)
    args = parser.parse_args()
    api = Api(args.base, args.cache, False, args.delay)

    def index(entries):
        # одно название может быть и в книге игрока, и в homebrew: берётся запись PHB
        result = {}
        for entry in entries:
            key = norm(entry["name"]["rus"])
            if key not in result or (entry.get("source") or {}).get("shortName") == "PHB":
                result[key] = entry
        return result

    weapons = index(api.post("/weapons", {"page": 0, "size": 500}) or [])
    items = api.post("/items", {"page": 0, "size": 5000}) or []
    tools = index(items)

    def ref(catalog, name, what):
        entry = catalog.get(norm(name))
        if not entry:
            sys.exit(f"{what} «{name}» нет в справочнике")
        return {"url": entry["url"], "name": entry["name"]["rus"]}

    def tool_options(categories):
        if categories is ANY_TOOL:
            return None
        options = []
        seen = set()
        for item in items:
            groups = {group["name"] for group in item.get("categoryGroups") or []}
            name = item["name"]["rus"]
            if groups & set(categories) and norm(name) not in seen:
                seen.add(norm(name))
                options.append({"value": name, "name": name})
        if "THIEVES" in categories:
            options.append({"value": ref(tools, "Воровские инструменты", "Инструмент")["name"],
                            "name": ref(tools, "Воровские инструменты", "Инструмент")["name"]})
        if not options:
            sys.exit(f"Пустой список инструментов для {categories}: проверьте поле категории в ответе /items")
        return options

    records = []
    for class_id, (name, armor, weapon_categories, weapon_names, tool_names, tool_choices) in sorted(SPEC.items()):
        proficiencies = {}
        if armor:
            proficiencies["armorCategories"] = armor
        if weapon_categories:
            proficiencies["weaponCategories"] = weapon_categories
        if weapon_names:
            proficiencies["weapons"] = [ref(weapons, w, "Оружие") for w in weapon_names]
        if tool_names:
            proficiencies["tools"] = [ref(tools, t, "Инструмент") for t in tool_names]
        mechanics = {}
        if proficiencies:
            mechanics["proficiencies"] = proficiencies
        choices = []
        for index, (count, categories) in enumerate(tool_choices):
            choice = {"key": "class-tools" if index == 0 else f"class-tools-{index + 1}", "type": "TOOL", "count": count}
            options = tool_options(categories)
            if options:
                choice["options"] = options
            choices.append(choice)
        if choices:
            mechanics["choices"] = choices
        if mechanics:
            records.append({"table": "classes", "id": class_id, "name": name, "mechanics": mechanics})

    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps({
        "description": "Владения классов: доспехи, оружие, инструменты (первый класс). Источник — gen_class_proficiencies.py",
        "records": records,
    }, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"{len(records)} записей -> {args.out}")


if __name__ == "__main__":
    main()
