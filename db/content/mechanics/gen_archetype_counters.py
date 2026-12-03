"""Партия «ресурсы архетипов»: счётчики на умениях архетипов PHB (hero_class_feats).

Устроено как gen_class_counters.py: счётчик лежит на умении, ступени считаются по уровню
класса. Скрипт сверяет id и название умения с карточкой архетипа на сайте.

Таблица разобрана ВРУЧНУЮ по тексту умений PHB. Сюда не вошли умения без своего запаса:
- тратящие общий ресурс: «Острое словцо» и «Боевое вдохновение» тратят вдохновение барда,
  «Божественный канал: …» жреца — счётчик класса;
- без ограничения по отдыху: «Божественный удар», «Перегрузка» и т. п.;
- «Инстинктивное очарование»: ограничение на конкретное существо, а не
  общее число.

    python -X utf8 -I gen_archetype_counters.py --cache <dir> --out <файл партии>
"""

import argparse
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from audit import Api  # noqa: E402
from gen_class_counters import LONG, SHORT, norm  # noqa: E402


def once(key, name, short_name, recovery, level):
    """Один раз до отдыха с уровня умения."""
    return {"key": key, "name": name, "shortName": short_name, "recovery": recovery,
            "scaling": [(level, 1)]}


def by_mod(key, name, short_name, ability):
    """Число раз, равное модификатору характеристики (минимум 1), до продолжительного отдыха."""
    return {"key": key, "name": name, "shortName": short_name, "recovery": LONG,
            "max": f"@mod.{ability}", "min": 1}


# адрес архетипа -> [(id умения в карточке, название умения, счётчик)]
SPEC = {
    "/classes/cleric/tempest": [
        ("a45", "Гнев бури", by_mod("wrath-of-the-storm", "Гнев бури", "Гнев", "wis")),
    ],
    "/classes/cleric/war": [
        ("a51", "Боевой священник", by_mod("war-priest", "Боевой священник", "Священник", "wis")),
    ],
    "/classes/cleric/light": [
        ("a79", "Защищающая вспышка", by_mod("warding-flare", "Защищающая вспышка", "Вспышка", "wis")),
    ],
    "/classes/cleric/knowledge": [
        ("a66", "Видения прошлого", once("visions-of-the-past", "Видения прошлого", "Видения", SHORT, 17)),
    ],
    "/classes/druid/land": [
        ("a97", "Естественное восстановление",
         once("natural-recovery", "Естественное восстановление", "Восстановление", LONG, 2)),
    ],
    "/classes/fighter/battle_master": [
        ("a116", "Боевое превосходство",
         {"key": "superiority-dice", "name": "Кости превосходства", "shortName": "Превосходство",
          "recovery": SHORT, "scaling": [(3, 4), (7, 5), (15, 6)]}),
    ],
    "/classes/monk/open_hand": [
        ("a153", "Исцеление тела", once("wholeness-of-body", "Исцеление тела", "Исцеление", LONG, 6)),
    ],
    "/classes/paladin/devotion": [
        ("a175", "Божественный канал", once("channel-divinity", "Божественный канал", "Канал", SHORT, 3)),
        ("a178", "Святой нимб", once("holy-nimbus", "Святой нимб", "Нимб", LONG, 20)),
    ],
    "/classes/paladin/ancients": [
        ("a180", "Божественный канал", once("channel-divinity", "Божественный канал", "Канал", SHORT, 3)),
        ("a183", "Древний чемпион", once("elder-champion", "Древний чемпион", "Чемпион", LONG, 20)),
    ],
    "/classes/paladin/vengeance": [
        ("a185", "Божественный канал", once("channel-divinity", "Божественный канал", "Канал", SHORT, 3)),
        ("a188", "Мстящий ангел", once("avenging-angel", "Мстящий ангел", "Ангел", LONG, 20)),
    ],
    "/classes/sorcerer/wild_magic": [
        ("a272", "Поток хаоса", once("tides-of-chaos", "Поток хаоса", "Хаос", LONG, 1)),
    ],
    "/classes/warlock/archfey": [
        ("a357", "Фейская внешность", once("fey-presence", "Фейская внешность", "Внешность", SHORT, 1)),
        ("a358", "Туманное исчезновение", once("misty-escape", "Туманное исчезновение", "Исчезновение", SHORT, 6)),
        ("a360", "Тёмное исступление", once("dark-delirium", "Тёмное исступление", "Исступление", SHORT, 14)),
    ],
    "/classes/warlock/fiend": [
        ("a380", "Удача темнейшего", once("dark-ones-own-luck", "Удача темнейшего", "Удача", SHORT, 6)),
        ("a382", "Бросок сквозь ад", once("hurl-through-hell", "Бросок сквозь ад", "Бросок", LONG, 14)),
    ],
    "/classes/warlock/great_old_one": [
        ("a362", "Энтропическая опека", once("entropic-ward", "Энтропическая опека", "Опека", SHORT, 6)),
    ],
    "/classes/wizard/abjuration": [
        ("a313", "Магическая защита",
         {"key": "arcane-ward", "name": "Хиты магической защиты", "shortName": "Защита",
          "recovery": LONG, "max": "2*@classLevel+@mod.int", "min": 1}),
    ],
    "/classes/wizard/conjuration": [
        ("a299", "Безопасное перемещение",
         once("benign-transposition", "Безопасное перемещение", "Перемещение", LONG, 6)),
    ],
    "/classes/wizard/divination": [
        ("a328", "Знамение", {"key": "portent", "name": "Кости знамения", "shortName": "Знамение",
                              "recovery": LONG, "scaling": [(2, 2), (14, 3)]}),
        ("a330", "Третий глаз", once("the-third-eye", "Третий глаз", "Третий глаз", SHORT, 10)),
    ],
    "/classes/wizard/transmutation": [
        ("a325", "Перевёртыш", once("shapechanger", "Перевёртыш", "Перевёртыш", SHORT, 10)),
    ],
}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", default="https://5e14.ttg.club")
    parser.add_argument("--cache", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--delay", type=float, default=1.0)
    args = parser.parse_args()
    api = Api(args.base, args.cache, False, args.delay)

    records = []
    for url, counters in SPEC.items():
        detail = api.post(url, {})
        if not detail:
            sys.exit(f"Нет карточки {url}")
        features = {f["id"]: f for f in detail["traits"]["features"]}

        for feature_id, feature_name, spec in counters:
            feature = features.get(feature_id)
            if not feature or norm(feature["name"]) != norm(feature_name):
                sys.exit(f"{url}: умение {feature_id} «{feature_name}» не найдено"
                         f" (на сайте: {feature and feature['name']})")
            if not feature_id.startswith("a"):
                sys.exit(f"{url}: {feature_id} — не умение архетипа")

            counter = {k: spec[k] for k in ("key", "name", "shortName", "recovery")}
            if "scaling" in spec:
                if spec["scaling"][0][0] != feature["level"]:
                    sys.exit(f"{url}: первая ступень «{feature_name}» не на уровне умения"
                             f" ({feature['level']})")
                counter["scaling"] = [{"level": level, "max": value} for level, value in spec["scaling"]]
            else:
                counter["max"] = spec["max"]
                if "min" in spec:
                    counter["min"] = spec["min"]

            records.append({
                "table": "hero_class_feats",
                "id": int(feature_id[1:]),
                "name": feature["name"],
                "mechanics": {"counters": [counter]},
            })

    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps({
        "description": "Ресурсы архетипов PHB: счётчики на умениях. Источник — gen_archetype_counters.py",
        "records": records,
    }, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"{len(records)} записей -> {args.out}")


if __name__ == "__main__":
    main()
