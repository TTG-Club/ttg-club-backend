"""Партии «ресурсы классов и архетипов вне книги игрока»: счётчики на умениях.

Продолжение gen_class_counters.py и gen_archetype_counters.py (там — PHB). Здесь — все
остальные источники: официальные книги, UA и сторонние (часть official), хомбрю (часть
homebrew, отдельная партия).

Скрипт сам обходит классы и архетипы выбранной части и отбирает КАНДИДАТОВ — умения, в
тексте которых есть ограничение по отдыху или числу использований (CANDIDATE). Каждый
кандидат разобран ВРУЧНУЮ: либо он в SPEC со счётчиком, либо в SKIP с причиной. Новый или
непроверенный кандидат роняет скрипт — так новые умения на сайте не проскочат молча.

Счётчик лежит на умении (класса — hero_class_traits `c<id>`, архетипа — hero_class_feats
`a<id>`), ступени считаются по уровню класса. Ключ ресурса уникален в пределах умения,
поэтому у типовых счётчиков он общий — `uses`.

Не выражается счётчиком (и уходит в SKIP):
- варианты «Божественного канала» и прочие траты общего ресурса класса;
- «пока не закончите 1к4 продолжительных отдыха», «через 7 дней»;
- эффекты, которые выбираются или обновляются на отдыхе, а не тратятся;
- несколько независимых «по разу» внутри одного умения (руны, грязные приёмы).

    python -X utf8 -I gen_counters_sources.py --part official --cache <dir> --out <файл партии>
"""

import argparse
import json
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from audit import Api  # noqa: E402
from gen_class_counters import LONG, SHORT, column_scaling, norm  # noqa: E402

PARTS = {
    "official": lambda group: group != "HB",
    "homebrew": lambda group: group == "HB",
}

CANDIDATE = re.compile(
    r"(коротк\w* или продолжительн\w* отдых|продолжительн\w* отдых|коротк\w* отдых"
    r"|количество раз, равное|число раз, равное|раз(а)? в день|на рассвете|после отдыха"
    r"|пока не закончите отдых)", re.I)

# Причины пропуска
CHANNEL = "вариант «Божественного канала»: тратит счётчик класса"
ON_REST = "выбирается или обновляется на отдыхе, а не тратится"
DICE_RESTS = "восстанавливается за 1к4 продолжительных отдыха — счётчиком не выражается"
SEVERAL = "несколько независимых «по разу» в одном умении"
NO_LIMIT = "ограничения по числу использований нет — отдых упомянут в другом смысле"
SPELLS = "ячейки или подготовка заклинаний, а не счётчик"
COMPLEX = "откат сложнее правил счётчика"


def once(recovery):
    """Один раз до отдыха с уровня умения."""
    return {"recovery": recovery, "uses": 1}


def times(count, recovery):
    """Фиксированное число раз до отдыха."""
    return {"recovery": recovery, "uses": count}


def prof(recovery=LONG):
    """Число раз, равное бонусу мастерства."""
    return {"recovery": recovery, "max": "@prof"}


def mod(ability, recovery=LONG):
    """Число раз, равное модификатору характеристики (минимум 1)."""
    return {"recovery": recovery, "max": f"@mod.{ability}", "min": 1}


def formula(expression, recovery=LONG, minimum=None):
    spec = {"recovery": recovery, "max": expression}
    if minimum:
        spec["min"] = minimum
    return spec


def steps(pairs, recovery):
    """Ступени по уровню класса; первая — на уровне умения."""
    return {"recovery": recovery, "scaling": pairs}


def half_level(from_level, recovery):
    """Половина уровня класса с округлением вниз: формула листа не умеет делить."""
    return steps([(level, level // 2) for level in range(from_level, 21, 2)], recovery)


def column(name, recovery):
    """Колонка таблицы уровней класса."""
    return {"recovery": recovery, "column": name}


def named(spec, key, name, short_name=None):
    """Свой ключ и название — для запаса с собственным именем (очки, кости)."""
    result = {**spec, "key": key, "name": name}
    if short_name:
        result["shortName"] = short_name
    return result


# id умения -> (название умения, счётчик)
SPEC = {
    # --- Бард
    "a36": ("Завораживающее выступление", once(SHORT)),
    "a38": ("Мантия величия", once(LONG)),
    "a39": ("Несокрушимое величие", once(SHORT)),
    "a41": ("Слова ужаса", once(SHORT)),
    "a42": ("Мантия шёпотов", once(SHORT)),
    "a43": ("Знание тени", once(LONG)),
    "a641": ("Дурацкое чутьё", mod("cha")),
    "a659": ("Созидательное выступление (Средний)", once(LONG)),
    "a660": ("Оживляющее выступление", once(LONG)),
    "a665": ("Универсальная речь", once(LONG)),
    "a666": ("Заразительное вдохновение", mod("cha")),
    "a1011": ("Духовный обряд", once(LONG)),
    "a1643": ("Эхо войны", prof()),
    "a1644": ("Капризы истории", once(LONG)),
    "a1646": ("Колкие фразы", once(LONG)),
    "a1647": ("Чернильная завеса", once(LONG)),
    "a1648": ("Усиление красноречием", prof()),
    # --- Волшебник
    "a477": ("Песнь клинка", times(2, SHORT)),
    "a494": ("Хроно-сдвиг", times(2, LONG)),
    "a496": ("Кратковременный стазис", mod("int")),
    "a497": ("Сжатие магии", once(SHORT)),
    "a501": ("Агрессивное притяжение", mod("int")),
    "a502": ("Горизонт событий", once(LONG)),
    "a643": ("Извлечение имени", mod("int")),
    "a645": ("Важное называние", mod("int")),
    "a646": ("Произнесение резонантов", named(half_level(6, LONG), "resonants", "Резонанты")),
    "a724": ("Песнь клинка", prof()),
    "a729": ("Пробужденная книга заклинаний", once(LONG)),
    "a730": ("Пробуждение разума", prof()),
    "a732": ("Единый со словом", once(LONG)),
    "a1131": ("Рунические силы", prof()),
    "a1394": ("Гениальная Память", once(SHORT)),
    "a1395": ("Мастер Магии", once(LONG)),
    # --- Друид
    "a108": ("Тотем духов", once(SHORT)),
    "a111": ("Верные призванные", once(LONG)),
    "a112": ("Утешение Летнего двора",
             named(formula("@classLevel"), "fey-dice", "Кости энергии фей", "Кости фей")),
    "a114": ("Скрытые пути", mod("wis")),
    "a115": ("Странник во снах", once(LONG)),
    "a636": ("Грибное заражение", mod("wis")),
    "a690": ("Грибковая инфекция", mod("wis")),
    "a693": ("Звездная карта", prof()),
    "a695": ("Космическое знамение", prof()),
    "a700": ("Прижигающее пламя", prof()),
    "a701": ("Огненное возрождение", once(LONG)),
    # --- Жрец
    "a85": ("Благословление кузницы", once(LONG)),
    "a91": ("Глаза могилы", mod("wis")),
    "a93": ("Страж на пороге смерти", mod("wis")),
    "a670": ("Воплощение закона", mod("wis")),
    "a675": ("Ободряющая связь", prof()),
    "a682": ("Глаза ночи", once(LONG)),
    "a685": ("Шаги ночи", prof()),
    # --- Колдун
    "a365": ("Проклятие ведьмовского клинка", once(SHORT)),
    "a367": ("Проклятый спектр", once(LONG)),
    "a375": ("Лечащий свет",
             named(formula("1+@classLevel"), "healing-light", "Кости лечащего света", "Свет")),
    "a378": ("Жгучее возмездие", once(LONG)),
    "a778": ("Щупальце глубин", prof()),
    "a783": ("Хвататкие щупальца", once(LONG)),
    "a784": ("Бездонное погружение", once(SHORT)),
    "a814": ("Сосуд гения", once(LONG)),
    "a815": ("Стихийный дар", prof()),
    "a1013": ("Облик ужаса", prof()),
    "a1016": ("Проекция духа", once(LONG)),
    "a1383": ("Проклятие колдовского клинка", once(SHORT)),
    "a1390": ("Правая рука Королевы", once(LONG)),
    # --- Паладин
    "a202": ("Непобедимый покоритель", once(LONG)),
    "a192": ("Жуткий лорд", once(LONG)),
    "a737": ("Славная защита", mod("cha")),
    "a738": ("Живая легенда", once(LONG)),
    "a744": ("Оплот смертных", once(LONG)),
    # --- Следопыт
    "a213": ("Обнаружить портал", once(SHORT)),
    "a215": ("Эфирный шаг", once(SHORT)),
    "a225": ("Охотничьи чувства", mod("wis", SHORT)),
    "a228": ("Враг заклинателя", once(SHORT)),
    "a750": ("Подкрепление фей", once(LONG)),
    "a751": ("Туманный странник", mod("wis")),
    "a754": ("Извивающийся поток", prof()),
    "a756": ("Растворение в рое", prof()),
    "a1061": ("Дрейк компаньон", once(LONG)),
    "a1064": ("Превосходная связь", prof()),
    # --- Чародей
    "a277": ("Любимчик богов", once(SHORT)),
    "a280": ("Неземное восстановление", once(LONG)),
    "a282": ("Сила могилы", once(LONG)),
    "a291": ("Душа ветра", once(SHORT)),
    "a773": ("Восстановление баланса", prof()),
    "a775": ("Медитация порядка", once(LONG)),
    "a776": ("Заводная кавалькада", once(LONG)),
    "a1067": ("Лунные дары", prof()),
    "a1070": ("Лунный феномен", once(LONG)),
    "a1397": ("Изменение скорости", prof()),
    "a1398": ("Нулевое уравнение", prof()),
    "a1401": ("Кинетический артистизм", prof()),
    "a1557": ("Лунное воплощение", once(LONG)),
    "a1559": ("Лунные дары", prof()),
    "a1562": ("Лунный феномен", once(LONG)),
    # --- Варвар
    "a16": ("Совет предков", once(SHORT)),
    "a21": ("Фанатичное присутствие", once(LONG)),
    "a651": ("Заразная ярость", prof()),
    "a652": ("Зов охоты", prof()),
    "a653": ("Магическая осведомлённость", prof()),
    "a655": ("Поддерживающая магия", prof()),
    # --- Воин
    "a134": ("Непоколебимая метка", mod("str")),
    "a136": ("Защитный маневр", mod("con")),
    "a141": ("Магический выстрел", times(2, SHORT)),
    "a147": ("Боевой дух", times(3, LONG)),
    "a151": ("Стойкость перед смертью", once(LONG)),
    "a489": ("Раскрыть потенциал", mod("con")),
    "a491": ("Эхо-мученик", once(SHORT)),
    "a492": ("Поглотить потенциал", mod("con")),
    "a702": ("Псионическая сила",
             named(formula("2*@prof"), "psionic-dice", "Кости псионической энергии", "Пси-кости")),
    "a703": ("Адепт-телекинетик", once(SHORT)),
    "a705": ("Оплот силы", once(SHORT)),
    "a706": ("Мастер телекинеза", once(SHORT)),
    "a709": ("Мощь великана", prof()),
    "a710": ("Рунический щит", prof()),
    # --- Монах
    "a718": ("Рука абсолютного милосердия", once(LONG)),
    "a1054": ("Ученик дракона", once(LONG)),
    "a1055": ("Дыхание дракона", prof()),
    "a1057": ("Расправленные крылья", prof()),
    "a1058": ("Аспект вирма", once(LONG)),
    "a1786": ("Исцеляющие руки",
              named(formula("10*@classLevel"), "healing-hands", "Запас исцеления", "Исцеление")),
    "a1789": ("Гнев нежной души", once(SHORT)),
    # --- Плут
    "a264": ("Безошибочный взгляд", mod("wis")),
    "a758": ("Могильные вопли", prof()),
    "a760": ("Призрачная походка", once(LONG)),
    "a762": ("Псионическая сила",
             named(formula("2*@prof"), "psionic-dice", "Кости псионической энергии", "Пси-кости")),
    "a799": ("Психическая завеса", once(LONG)),
    "a765": ("Раздирание разума", once(LONG)),
    # --- Изобретатель
    "c274": ("Проблеск гениальности", mod("int")),
    "a631": ("Восстанавливающие реагенты", mod("int")),
    "a621": ("Мистическая пушка", once(LONG)),
    "a619": ("Магическая встряска", mod("int")),
    "a786": ("Модель доспеха", prof()),
    "a789": ("Идеальная броня", prof()),
    # --- Напарники
    "c379": ("Второе дыхание", steps([(2, 1), (20, 2)], SHORT)),
    "c392": ("Упорство", steps([(11, 1), (18, 2)], LONG)),
    # --- Мистик (UA)
    "c428": ("Псионика", named(column("Пси-очки", LONG), "psi-points", "Пси-очки")),
    "c440": ("Истощающая сила", once(LONG)),
    "c441": ("Псионическое мастерство", once(LONG)),
    "a1633": ("Псионическое расследование", once(SHORT)),
    "a1635": ("Спектральная форма", once(LONG)),
    "a1638": ("Память тысячи шагов", once(SHORT)),
    # --- Кулачник (сторонний)
    "c586": ("Мокси", named(column("Очки мокси", SHORT), "moxie", "Очки мокси", "Мокси")),
    "c588": ("Окровавленный, но не сломленный", once(SHORT)),
    "c601": ("Сбит, но не выбит", once(LONG)),
    "c606": ("Боевой дух", once(LONG)),
    "a2056": ("Вольная персона",
              named(formula("3+@mod.cha", minimum=1), "persona-points", "Очки персоны", "Персона")),
    "a2057": ("Завести толпу", once(LONG)),
    "a2059": ("Фирменный приём", once(LONG)),
    "a2073": ("Длань ужаса", once(SHORT)),
    "a2076": ("Фонтан внутренностей", once(LONG)),
    "a2081": ("Нецензурное искусство", once(LONG)),
}

# id умения -> причина, по которой счётчика нет
SKIP = {
    "a1641": ON_REST, "a334": COMPLEX, "a498": "цена — истощение, а не число использований",
    "a731": ON_REST, "a113": ON_REST, "a366": ON_REST, "a377": ON_REST,
    "a816": NO_LIMIT, "a817": DICE_RESTS, "a1015": DICE_RESTS, "a1387": ON_REST,
    "a194": CHANNEL, "a199": CHANNEL, "a189": CHANNEL, "a466": CHANNEL, "a734": CHANNEL,
    "a740": CHANNEL, "a1889": "ограничение относится к дыханию облика, а не к умению",
    "a226": ON_REST, "a774": "щит заводится тратой единиц чародейства", "a1402": ON_REST,
    "a1560": SEVERAL, "a650": ON_REST, "a708": SEVERAL, "a790": SEVERAL, "a757": ON_REST,
    "a761": ON_REST, "c263": SPELLS, "c264": ON_REST, "c265": NO_LIMIT,
    "c276": "заряды лежат на предмете, а не на изобретателе", "a627": ON_REST,
    "a632": SEVERAL, "a624": ON_REST, "a615": ON_REST, "c338": SPELLS, "c437": ON_REST,
    "c442": NO_LIMIT, "a1616": NO_LIMIT, "a1619": "блокирует психофокус, а не тратит заряд",
    "a1624": SPELLS, "a1634": "блокирует психофокус, а не тратит заряд", "a1637": ON_REST,
    "c603": NO_LIMIT, "c607": NO_LIMIT, "a2063": ON_REST, "a2079": SEVERAL,
}


def features_of(api, part):
    """Умения классов и архетипов вне PHB выбранной части: (умение, адрес, адрес класса)."""
    keep = PARTS[part]
    for item in api.post("/classes", {"page": 0, "size": 500}):
        targets = []
        if item["source"]["shortName"] != "PHB" and keep(item["source"]["group"]["shortName"]):
            targets.append((item["url"], "c"))
        targets += [(arch["url"], "a") for arch in item["archetypes"]
                    if arch["source"]["shortName"] != "PHB" and keep(arch["source"]["group"]["shortName"])]
        for url, prefix in targets:
            detail = api.post(url, {})
            if not detail:
                sys.exit(f"Нет карточки {url}")
            for feature in detail["traits"]["features"]:
                if str(feature["id"]).startswith(prefix):
                    yield feature, url, item["url"]


def text_of(description):
    if isinstance(description, list):
        return "\n".join(text_of(part) for part in description)
    if isinstance(description, dict):
        return "\n".join(text_of(part) for part in description.values())
    return str(description or "")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", default="https://5e14.ttg.club")
    parser.add_argument("--part", required=True, choices=PARTS)
    parser.add_argument("--cache", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--delay", type=float, default=1.0)
    args = parser.parse_args()
    api = Api(args.base, args.cache, False, args.delay)

    features = {}
    candidates = set()
    for feature, url, class_url in features_of(api, args.part):
        features[feature["id"]] = (feature, url, class_url)
        if CANDIDATE.search(text_of(feature.get("description"))):
            candidates.add(feature["id"])

    reviewed = (set(SPEC) | set(SKIP)) & set(features)
    unreviewed = sorted(candidates - reviewed)
    if unreviewed:
        sys.exit(f"Не разобраны кандидаты: {unreviewed}")
    stale = sorted(set(SPEC) - set(features))
    if stale and args.part == "official":
        sys.exit(f"Умения из SPEC не найдены: {stale}")

    records = []
    for feature_id, (feature_name, spec) in SPEC.items():
        if feature_id not in features:
            continue
        feature, url, class_url = features[feature_id]
        if norm(feature["name"]) != norm(feature_name):
            sys.exit(f"{url}: {feature_id} «{feature_name}» — на сайте «{feature['name']}»")

        counter = {"key": spec.get("key", "uses"), "name": spec.get("name", " ".join(feature["name"].split()))}
        if "shortName" in spec:
            counter["shortName"] = spec["shortName"]
        counter["recovery"] = spec["recovery"]
        if "uses" in spec:
            counter["scaling"] = [{"level": feature["level"], "max": spec["uses"]}]
        elif "scaling" in spec:
            if spec["scaling"][0][0] != feature["level"]:
                sys.exit(f"{url}: первая ступень «{feature_name}» не на уровне умения ({feature['level']})")
            counter["scaling"] = [{"level": level, "max": value} for level, value in spec["scaling"]]
        elif "column" in spec:
            detail = api.post(class_url, {})
            levels = {norm(c["name"]): c["levels"] for c in detail.get("tableColumns") or []}.get(
                norm(spec["column"]))
            if not levels:
                sys.exit(f"{class_url}: нет колонки «{spec['column']}»")
            counter["scaling"] = column_scaling(levels, feature["level"])
        else:
            counter["max"] = spec["max"]
            if "min" in spec:
                counter["min"] = spec["min"]

        records.append({
            "table": "hero_class_traits" if feature_id.startswith("c") else "hero_class_feats",
            "id": int(feature_id[1:]),
            "name": feature["name"],
            "mechanics": {"counters": [counter]},
        })

    title = {"official": "официальных книг, UA и сторонних", "homebrew": "хомбрю"}[args.part]
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps({
        "description": f"Ресурсы классов и архетипов {title}: счётчики на умениях."
                       " Источник — gen_counters_sources.py",
        "records": records,
    }, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"{len(records)} записей из {len(candidates)} кандидатов -> {args.out}")


if __name__ == "__main__":
    main()
