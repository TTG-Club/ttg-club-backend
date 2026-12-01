"""Партия «ресурсы классов»: счётчики на умениях классов PHB.

Счётчик кладётся на умение, которое даёт ресурс (hero_class_traits), а не на сам класс:
лист заводит ресурс, когда персонаж получает умение, и считает ступени по уровню класса.
Если счётчик положить на класс, «Ци» висела бы на первом уровне монаха пустой строкой.

Максимум задаётся одним из двух способов:
- колонкой таблицы уровней класса (`column`): скрипт берёт значения из карточки класса на
  сайте и сжимает их в ступени, начиная с уровня умения;
- вручную: ступенями (`scaling`) или формулой (`max`, `min`).

Значение колонки -1 («без ограничения», ярость на 20-м уровне) ступенью не становится:
у счётчика нет бесконечности, и остаётся предыдущая ступень.

Таблица разобрана ВРУЧНУЮ по тексту умений PHB. Сюда не вошли:
- «Источник вдохновения» барда: с 5-го уровня вдохновение восстанавливается коротким
  отдыхом, а у счётчика одно правило отдыха на все уровни. Осталось продолжительным;
- «Таинственный арканум» колдуна: это заклинания, а не счётчик;
- «Божественное вмешательство» жреца: восстанавливается через 7 дней, а не отдыхом.

    python -X utf8 -I gen_class_counters.py --cache <dir> --out <файл партии>
"""

import argparse
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from audit import Api  # noqa: E402

SHORT, LONG = "SHORT_REST", "LONG_REST"
UNLIMITED = -1

# адрес класса -> [(id умения в карточке, название умения, счётчик)]
# у счётчика: key, name, shortName, recovery и одно из column | scaling | max (+ min)
SPEC = {
    "/classes/barbarian": [
        ("c71", "Ярость", {"key": "rage", "name": "Ярость", "shortName": "Ярость",
                           "recovery": LONG, "column": "Ярость"}),
    ],
    "/classes/bard": [
        ("c1", "Вдохновение барда", {"key": "bardic-inspiration", "name": "Вдохновение барда",
                                     "shortName": "Вдохновение", "recovery": LONG,
                                     "max": "@mod.cha", "min": 1}),
    ],
    "/classes/cleric": [
        ("c27", "Божественный канал: Изгнание нежити",
         {"key": "channel-divinity", "name": "Божественный канал", "shortName": "Канал",
          "recovery": SHORT, "scaling": [(2, 1), (6, 2), (18, 3)]}),
    ],
    "/classes/druid": [
        ("c19", "Дикий облик", {"key": "wild-shape", "name": "Дикий облик", "shortName": "Облик",
                                "recovery": SHORT, "scaling": [(2, 2)]}),
    ],
    "/classes/fighter": [
        ("c85", "Второе дыхание", {"key": "second-wind", "name": "Второе дыхание",
                                   "shortName": "Дыхание", "recovery": SHORT, "scaling": [(1, 1)]}),
        ("c86", "Всплеск действий", {"key": "action-surge", "name": "Всплеск действий",
                                     "shortName": "Всплеск", "recovery": SHORT,
                                     "scaling": [(2, 1), (17, 2)]}),
        ("c90", "Упорный", {"key": "indomitable", "name": "Упорный", "shortName": "Упорный",
                            "recovery": LONG, "scaling": [(9, 1), (13, 2), (17, 3)]}),
    ],
    "/classes/monk": [
        ("c93", "Ци", {"key": "ki", "name": "Очки ци", "shortName": "Ци",
                       "recovery": SHORT, "column": "Очки ци"}),
    ],
    "/classes/paladin": [
        ("c38", "Божественное чувство", {"key": "divine-sense", "name": "Божественное чувство",
                                         "shortName": "Чувство", "recovery": LONG,
                                         "max": "1+@mod.cha", "min": 1}),
        ("c39", "Наложение рук", {"key": "lay-on-hands", "name": "Наложение рук",
                                  "shortName": "Руки", "recovery": LONG, "max": "5*@classLevel"}),
    ],
    "/classes/rogue": [
        ("c122", "Удача", {"key": "stroke-of-luck", "name": "Удача", "shortName": "Удача",
                           "recovery": SHORT, "scaling": [(20, 1)]}),
    ],
    "/classes/sorcerer": [
        ("c66", "Источник магии", {"key": "sorcery-points", "name": "Единицы чародейства",
                                   "shortName": "Чародейство", "recovery": LONG,
                                   "column": "Единицы чародейства"}),
    ],
    "/classes/wizard": [
        ("c12", "Магическое восстановление", {"key": "arcane-recovery",
                                              "name": "Магическое восстановление",
                                              "shortName": "Восстановление", "recovery": LONG,
                                              "scaling": [(1, 1)]}),
    ],
}


def norm(name: str) -> str:
    return " ".join(name.replace("ё", "е").replace("Ё", "Е").lower().split())


def column_scaling(levels: list, from_level: int) -> list:
    """Колонка таблицы (значение на каждый уровень 1–20) -> ступени с уровня умения."""
    steps = []
    previous = None
    for level in range(from_level, len(levels) + 1):
        value = levels[level - 1]
        if value == UNLIMITED or value == previous:
            continue
        steps.append({"level": level, "max": value})
        previous = value
    return steps


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", default="https://5e14.ttg.club")
    parser.add_argument("--cache", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--delay", type=float, default=1.0)
    args = parser.parse_args()
    api = Api(args.base, args.cache, False, args.delay)

    records = []
    for class_url, counters in SPEC.items():
        detail = api.post(class_url, {})
        if not detail:
            sys.exit(f"Нет карточки {class_url}")
        features = {f["id"]: f for f in detail["traits"]["features"]}
        columns = {norm(c["name"]): c["levels"] for c in detail.get("tableColumns") or []}

        for feature_id, feature_name, spec in counters:
            feature = features.get(feature_id)
            if not feature or norm(feature["name"]) != norm(feature_name):
                sys.exit(f"{class_url}: умение {feature_id} «{feature_name}» не найдено"
                         f" (на сайте: {feature and feature['name']})")
            if not feature_id.startswith("c"):
                sys.exit(f"{class_url}: {feature_id} — не умение класса")

            counter = {k: spec[k] for k in ("key", "name", "shortName", "recovery")}
            if "column" in spec:
                levels = columns.get(norm(spec["column"]))
                if not levels:
                    sys.exit(f"{class_url}: нет колонки «{spec['column']}»")
                if all(levels[level - 1] == level for level in range(feature["level"], len(levels) + 1)):
                    # «по уровню класса» (ци, единицы чародейства) короче формулой, чем 19 ступенями
                    counter["max"] = "@classLevel"
                else:
                    counter["scaling"] = column_scaling(levels, feature["level"])
            elif "scaling" in spec:
                if spec["scaling"][0][0] != feature["level"]:
                    sys.exit(f"{class_url}: первая ступень {feature_name} не на уровне умения"
                             f" ({feature['level']})")
                counter["scaling"] = [{"level": level, "max": value} for level, value in spec["scaling"]]
            else:
                counter["max"] = spec["max"]
                if "min" in spec:
                    counter["min"] = spec["min"]

            records.append({
                "table": "hero_class_traits",
                "id": int(feature_id[1:]),
                "name": feature["name"],
                "mechanics": {"counters": [counter]},
            })

    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps({
        "description": "Ресурсы классов PHB: счётчики на умениях. Источник — gen_class_counters.py",
        "records": records,
    }, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"{len(records)} записей -> {args.out}")


if __name__ == "__main__":
    main()
