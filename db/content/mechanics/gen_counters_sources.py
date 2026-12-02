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

ONE = "SHORT_REST_ONE"  # один заряд коротким отдыхом, все — продолжительным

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
ASPECT = "максимум от «модификатора аспекта» — такой характеристики у листа нет"
NO_RECOVERY = "в тексте не сказано, каким отдыхом восстанавливается"
TABLE = "число зарядов в таблице, которой нет в тексте умения"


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


# --- Официальные книги, UA и сторонние: id умения -> (название умения, счётчик)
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

# --- Официальные книги, UA и сторонние: id умения -> причина, по которой счётчика нет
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


# --- Хомбрю: id умения -> (название умения, счётчик)
SPEC_HOMEBREW = {
    # bard
    "a387": ("Мастер тональности", once(SHORT)),
    "a390": ("Баталия", mod("cha", SHORT)),
    "a394": ("Свистопляска", once(LONG)),
    "a1078": ("Печальная судьба", once(SHORT)),
    "a1080": ("Надвигающееся несчастье", once(SHORT)),
    "a1081": ("Нимб Пафоса", once(LONG)),
    "a1210": ("Всплеск фортуны", once(SHORT)),
    "a1445": ("Танец мертвых", once(SHORT)),
    # wizard
    "a426": ("Блокиратор плетения", times(2, SHORT)),
    "a428": ("Магическое святилище", once(SHORT)),
    "a979": ("Метафизические принципы", once(SHORT)),
    "a980": ("Магический парадокс", mod("int")),
    "a995": ("Формование металла", once(SHORT)),
    "a1000": ("Потустороннее Возмездие", mod("int")),
    "a1002": ("Манифестация", once(SHORT)),
    "a1116": ("Узы взаимных страданий", steps([(6, 1), (14, 2)], SHORT)),
    "a1117": ("Глиф гемокрафта", once(SHORT)),
    "a1331": ("Высшая печать", times(2, SHORT)),
    "a1332": ("Гнев ангелов", once(SHORT)),
    "a1335": ("Формование металла", once(SHORT)),
    "a1339": ("Откровение рун", once(LONG)),
    "a1340": ("Глаз ворона", once(LONG)),
    "a1341": ("Глаз вотона", once(SHORT)),
    "a1350": ("Поглощение стихий", mod("int")),
    "a1351": ("Неотвратимый удар", mod("int")),
    "a1353": ("Ритуальная фокусировка", once(SHORT)),
    "a1358": ("Неравные шансы", once(LONG)),
    "a1359": ("Изощрённая магия", once(LONG)),
    "a1360": ("Переменная сопротивляемость", once(LONG)),
    "a1363": ("Связь с лей-линией", mod("int")),
    "a1550": ("Полнокровный", named(formula("1+@classLevel", LONG), "blood-dice", "Кости крови", "Кровь")),
    "a1553": ("Алое перерождение", once(LONG)),
    # druid
    "a344": ("Хранитель леса", once(LONG)),
    "a837": ("Духовная связь", once(LONG)),
    "a942": ("Ритуал жертвоприношения", mod("wis", SHORT)),
    "a943": ("Ритуал омелы", named(formula("@classLevel", LONG), "mistletoe", "Веточки омелы", "Омела")),
    "a1094": ("Осквернение земли", once(SHORT)),
    "a1096": ("Вызов тенесемени", prof()),
    "a1303": ("Духовный танец", once(SHORT)),
    "a1304": ("Духи спасители", once(SHORT)),
    "a1305": ("Духовная прогулка", once(SHORT)),
    "a1458": ("Кровавый дар", mod("wis")),
    "a1461": ("Создание кровавого элементаля", once(LONG)),
    "a1466": ("Аура альфа хищника", once(LONG)),
    # cleric
    "a936": ("Предвидение опасности", times(2, SHORT)),
    "a937": ("Исцеляющие испарения", once(LONG)),
    "a989": ("Заводной апофеоз", once(LONG)),
    "a1029": ("Вспышка озарения", times(2, SHORT)),
    "a1034": ("Изменение реальности", once(SHORT)),
    "a1086": ("Кровавый отзыв", once(LONG)),
    "a1088": ("Аура порчи вен", once(LONG)),
    "a1089": ("Ясность каты", prof()),
    "a1093": ("Затмение дурного предзнаменования", once(LONG)),
    "a1242": ("Ужасающая внешность", once(SHORT)),
    "a1261": ("Одурманивающее прикосновение", formula("3+@mod.wis", LONG, minimum=1)),
    "a1268": ("Лунная дорожка", once(SHORT)),
    "a1274": ("Лавина", once(LONG)),
    "a1287": ("Скорость богов", mod("wis")),
    "a1301": ("Чёрная звезда", once(LONG)),
    "a1406": ("Действие сплочённости", mod("wis")),
    "a1417": ("Защищающая вспышка", mod("wis")),
    "a1423": ("Священник рвения", mod("wis")),
    "a1427": ("Пламя славы", once(LONG)),
    "a1453": ("Удар охотника на ведьм", mod("wis")),
    "a1455": ("Порицание врагов", mod("wis")),
    # warlock
    "a847": ("Шаг сквозь Хаос", once(SHORT)),
    "a849": ("Планарное головокружение", once(LONG)),
    "a975": ("Требование судьбы", times(2, LONG)),
    "a976": ("Неизбежная судьба", once(LONG)),
    "a990": ("Перемотка часов", once(SHORT)),
    "a991": ("Машинная точность", once(SHORT)),
    "a993": ("Сокрушающие шестерни", once(SHORT)),
    "a1318": ("Малое желание", once(SHORT)),
    "a1319": ("Аспект вестника", once(SHORT)),
    "a1320": ("Перемотка часов", once(SHORT)),
    "a1321": ("Машинная точность", once(SHORT)),
    "a1323": ("Сокрушающие шестерни", once(SHORT)),
    "a1324": ("Тьма зовёт", once(SHORT)),
    "a1325": ("Живая тень", once(SHORT)),
    "a1327": ("Теневой призыв", once(SHORT)),
    "a1536": ("Создания ночи", mod("cha")),
    "a1537": ("Древний голод", once(LONG)),
    "a1538": ("Вечная ночь", once(LONG)),
    "a1542": ("Создание пешки", once(LONG)),
    "a1543": ("Возрождающая личинка", once(LONG)),
    # paladin
    "a851": ("Удача смелых", mod("cha")),
    "a853": ("Длань судьбы", once(LONG)),
    "a858": ("Манипулирующая рука", once(LONG)),
    "a956": ("Нерушимая связь", once(LONG)),
    "a1107": ("Мистический ловкач", once(LONG)),
    "a1173": ("Аура решимости", once(SHORT)),
    "a1180": ("Дитя бури", once(SHORT)),
    "a1500": ("Апокалиптическое откровение", once(LONG)),
    # ranger
    "a438": ("Совместная работа", once(LONG)),
    "a439": ("Безопасность в количестве", mod("wis")),
    "a958": ("Боевой клич амазонок", mod("wis")),
    "a959": ("Отражение наручами", mod("wis", SHORT)),
    "a962": ("Точки воздействия", mod("wis", SHORT)),
    "a1501": ("Отравленный удар", prof()),
    "a1503": ("Контроль яда", mod("wis")),
    "a1509": ("Зараза распространяется", mod("wis")),
    # sorcerer
    "a432": ("Природная броня", once(SHORT)),
    "a971": ("Божественное сопротивление", once(LONG)),
    "a1110": ("Усиления Сигилик", once(LONG)),
    "a1112": ("Рунический поток", once(SHORT)),
    "a1113": ("Магический образ", once(LONG)),
    "a1312": ("Сглаз", mod("cha")),
    "a1526": ("Одержимость фантомом", once(SHORT)),
    "a1527": ("Вуаль смерти", once(LONG)),
    "a1528": ("Талисман неудачи", once(SHORT)),
    "a1529": ("Кровные узы", once(SHORT)),
    "a1532": ("Ужасающий лик", once(LONG)),
    # barbarian
    "a400": ("Чутьё крови", formula("1+@mod.con", LONG, minimum=1)),
    "a402": ("Кровь стаи", once(LONG)),
    "a485": ("Духовный лидер", once(SHORT)),
    "a541": ("Неестественный рост", once(LONG)),
    "a926": ("Могучий стрелок", once(SHORT)),
    "a928": ("Колебатель земли", once(LONG)),
    "a1435": ("Свой среди зверей", once(SHORT)),
    "a1436": ("Транс зверовода", once(SHORT)),
    "a1437": ("Первобытная форма", once(SHORT)),
    # fighter
    "a422": ("Глаза заклинателя", prof()),
    "a423": ("Расплата стража", steps([(10, 1), (15, 2)], SHORT)),
    "a556": ("Боевая удаль", once(SHORT)),
    "a570": ("Жестокие удары", once(SHORT)),
    "a572": ("Псионические силы", named(steps([(3, 4), (7, 7), (10, 9), (18, 14)], SHORT), "psi-points", "Пси-очки")),
    "a580": ("Боевая метамагия", named(steps([(7, 4), (9, 5), (11, 6), (13, 7), (15, 8), (17, 9), (19, 10)], LONG), "sorcery-points", "Единицы чародейства", "Чародейство")),
    "a585": ("Боевая песнь", mod("cha")),
    "a591": ("Аптечка", named(steps([(3, 3), (7, 4), (10, 5), (17, 6)], LONG), "bandages", "Повязки")),
    "a593": ("Целительный отдых", once(LONG)),
    "a896": ("Адепт стрелкового оружия", named(mod("wis", SHORT), "grit", "Очки стойкости", "Стойкость")),
    "a1139": ("Ваятель металла", steps([(3, 1), (7, 2), (15, 3)], LONG)),
    "a1141": ("Неподатливая плоть", once(LONG)),
    "a1145": ("Неостановимое оружие", times(2, SHORT)),
    "a1146": ("Драконье восстановление", once(LONG)),
    "a1150": ("Бледный всадник", once(LONG)),
    "a1156": ("Высоко в седле", once(LONG)),
    "a1157": ("Мастерство воздушного боя", times(5, SHORT)),
    "a1165": ("Непреступный бастион", once(SHORT)),
    "a1171": ("Зубы хамсина", times(2, SHORT)),
    "a1468": ("Пережить бурю", once(SHORT)),
    "a1469": ("Живой щит", times(2, LONG)),
    "a1475": ("Быстрое создание", once(LONG)),
    "a1650": ("Намерение убийцы", mod("con", SHORT)),
    "a1655": ("Последний вздох", once(LONG)),
    "a2025": ("Заговорённая жизнь", once(SHORT)),
    "a2030": ("Сжигание урона", once(SHORT)),
    "a2033": ("Неукротимая душа", once(SHORT)),
    "a2046": ("Оружие света", once(SHORT)),
    "a2047": ("Святой крест", once(LONG)),
    # monk
    "a859": ("Искупление", named(formula("@classLevel", SHORT), "atonement-dice", "Кости искупления", "Искупление")),
    "a863": ("Божий труд", steps([(11, 1), (17, 2)], SHORT)),
    "a864": ("Просвещённый голос", once(SHORT)),
    "a870": ("Улучшенная эмпатическая связь", once(LONG)),
    "a1690": ("Внутренний демон", once(SHORT)),
    # rogue
    "a518": ("Дурная слава", mod("cha")),
    "a520": ("Ци", named(steps([(3, 2), (6, 4), (9, 6), (12, 8), (15, 10), (18, 12)], SHORT), "ki", "Очки ци", "Ци")),
    "a531": ("Хождение сквозь мрак", once(SHORT)),
    "a533": ("Чёрная агония", once(SHORT)),
    "a538": ("Последний трюк", once(LONG)),
    "a872": ("Предвестник веры", mod("wis")),
    "a874": ("Вид верующего", once(SHORT)),
    "a875": ("Посох кары", once(LONG)),
    "a966": ("Упорно выживающий", mod("cha", SHORT)),
    "a1191": ("Доблесть", named(formula("2*@prof", SHORT), "valor-points", "Очки доблести", "Доблесть")),
    "a1202": ("Удача плута", once(LONG)),
    "a1204": ("Исчезновение", once(SHORT)),
    "a1205": ("Теневой путь", once(SHORT)),
    "a1206": ("Стать тенью", once(SHORT)),
    "a1512": ("Верный скакун", once(LONG)),
    "a1518": ("Вестник неудач", named(steps([(3, 3), (13, 5)], SHORT), "hex-points", "Единицы сглаза", "Сглаз")),
    # artificer
    "a1039": ("Путь войны", mod("int")),
    "a1043": ("Учёный по заговорам", once(LONG)),
    "a1044": ("Совершенное открытие", mod("int")),
    "a1045": ("Незавершённая работа", once(SHORT)),
    # blood_hunter
    "c309": ("Проклятая кровь", steps([(1, 1), (6, 2), (11, 3), (17, 4)], SHORT)),
    "c335": ("Клеймо наказания", once(SHORT)),
    "a911": ("Эфирный шаг", steps([(7, 1), (15, 2)], SHORT)),
    "a892": ("Странный метаболизм", once(LONG)),
    "a895": ("Высшая мутация", mod("int")),
    "a922": ("Мастерство преследователя", times(2, SHORT)),
    # alchemist
    "c408": ("Бомбы", named(formula("10+2*@classLevel", SHORT), "bombs", "Бомбы")),
    "c415": ("Реагенты", named(column("Кости реагентов", LONG), "reagent-dice", "Кости реагентов", "Реагенты")),
    "a1579": ("Спектральный анализатор", once(SHORT)),
    "a1582": ("Контрразряд", once(LONG)),
    "a1587": ("Безжизненные органы", once(LONG)),
    # savant
    "c459": ("Проблеск гениальности", mod("int")),
    "c463": ("Глубокая проницательность", once(SHORT)),
    "a1664": ("Зов дикой природы", mod("int")),
    "a1671": ("Магистр следования", once(SHORT)),
    "a1680": ("Эксперт медицины", mod("int")),
    "a1733": ("Риторика", mod("int", SHORT)),
    "a1738": ("Слова Силы", mod("int", SHORT)),
    "a1739": ("Непоколебимая воля", once(SHORT)),
    # shaman
    "c483": ("Великий дух тотема", once(LONG)),
    "a1696": ("Злой глаз", mod("wis")),
    "a1700": ("Неистовое колдовство", once(LONG)),
    "a1705": ("Духовный чемпион", once(SHORT)),
    "a1706": ("Жизнедатель", formula("@classLevel", LONG)),
    "a1714": ("Духовное пробуждение", once(SHORT)),
    "a1782": ("Великое мастерство", once(LONG)),
    "a1783": ("Первичный проводник", once(LONG)),
    "a1802": ("Драконья форма", once(SHORT)),
    # magus
    "c492": ("Магический взгляд", mod("int")),
    "c504": ("Иссушение магии", mod("int")),
    "a1754": ("Прицельное перемещение", once(SHORT)),
    "a1755": ("Элитный лучник", once(LONG)),
    "a1756": ("Танец клинков", once(SHORT)),
    "a1761": ("Покров тьмы", once(SHORT)),
    "a1764": ("Затуманивание разума", once(SHORT)),
    "a1768": ("Прилив силы", once(LONG)),
    "a1772": ("Связь стража", mod("int")),
    # the_lingering_soul
    "c527": ("Призрачный облик", once(SHORT)),
    "c530": ("Разрушение души", once(SHORT)),
    "a1810": ("Поток ярости", once(LONG)),
    "a1816": ("Сочувствующий жест", steps([(1, 2), (6, 3), (11, 4), (15, 5)], LONG)),
    "a1818": ("Священная эманация", once(LONG)),
    "a1820": ("Спектральная трансформация", once(SHORT)),
    # alternate_fighter
    "c535": ("Второе дыхание", steps([(1, 1), (14, 2)], SHORT)),
    "c536": ("Боевые приёмы", named(column("Количество костей", SHORT), "maneuver-dice", "Кости приёмов", "Приёмы")),
    "c552": ("Всплеск действий", steps([(6, 1), (20, 2)], SHORT)),
    "c554": ("Неукротимый", steps([(9, 1), (13, 2), (17, 3)], LONG)),
    "a1831": ("Разрушительный критический удар", once(LONG)),
    "a1832": ("Легендарный чемпион", once(LONG)),
    "a1860": ("Непреклонный дух", once(SHORT)),
    "a1864": ("Легендарный ронин", once(LONG)),
    "a1867": ("Мощь рун", once(LONG)),
    "a1868": ("Страж рун", mod("con")),
    "a1875": ("Перенос сознания", mod("cha", SHORT)),
    "a1880": ("Зачарованный выстрел", mod("wis")),
    "a1885": ("Легендарный сильванский лучник", once(LONG)),
    "a2001": ("Гнев крестоносца", once(LONG)),
    "a2004": ("Ревностная ярость", once(SHORT)),
    "a2342": ("Легендарный мистик", once(LONG)),
    # alternate_monk
    "c563": ("Мистические техники", named(formula("@classLevel+@mod.wis", SHORT), "ki", "Очки ци", "Ци")),
    "a1892": ("Практикуемые удары", mod("wis")),
    "a1907": ("Мастер пяти элементов", once(LONG)),
    "a1922": ("Светящая вспышка", mod("wis")),
    "a1925": ("Устрашающее прикосновение", mod("wis")),
    "a1940": ("Мастер стали", once(SHORT)),
    "a1955": ("Уличные приёмы", named(steps([(3, 2), (7, 3), (15, 4)], SHORT), "maneuver-dice", "Кости приёмов", "Приёмы")),
    "a1976": ("Мастер урагана", once(SHORT)),
    "a1985": ("Небесная защита", once(LONG)),
    "a1986": ("Свет небес", once(SHORT)),
    "a1987": ("Мастер священных чернил", once(LONG)),
    "a1989": ("Героическая личность", once(SHORT)),
    "a1999": ("Мастер энтропии", once(LONG)),
    # warlord
    "c612": ("Воодушевляющее слово", column("Воодушевляющее слово", SHORT)),
    "c614": ("Тактические приёмы", named(column("Кости приёмов", SHORT), "maneuver-dice", "Кости приёмов", "Приёмы")),
    "c623": ("Боевой клич", once(SHORT)),
    "a2094": ("Пламя надежды", once(SHORT)),
    "a2098": ("Вожак стаи", once(SHORT)),
    "a2108": ("Помечен к смерти", once(SHORT)),
    # alternate_barbarian
    "c633": ("Ярость", named(column("Ярость", ONE), "rage", "Ярость")),
    "c636": ("Дикие приёмы", named(column("Кости приёмов", SHORT), "maneuver-dice", "Кости приёмов", "Приёмы")),
    "a2123": ("Знание предков", once(LONG)),
    "a2139": ("Устрашающее присутствие", mod("con")),
    "a2151": ("Жестокие удары", mod("con")),
    "a2157": ("Могучий удар", once(SHORT)),
    "a2172": ("Заразная ярость", mod("con")),
    "a2174": ("Чувство магии", mod("con")),
    # alternate_rogue
    "c661": ("Коварные приёмы", named(column("Кости приёмов", SHORT), "maneuver-dice", "Кости приёмов", "Приёмы")),
    "c676": ("Всплеск удачи", once(SHORT)),
    "a2200": ("Похититель заклинаний", once(LONG)),
    "a2207": ("Смертельный удар", once(SHORT)),
    "a2229": ("Псионическое пробуждение", named(formula("@classLevel", LONG), "psi-points", "Пси-очки")),
    "a2246": ("Мастер дуэлей", mod("cha", SHORT)),
    "a2265": ("Сумрачная завеса", once(LONG)),
    "a2280": ("Беспощадный удар", once(SHORT)),
    "a2289": ("Древние реликвии", once(SHORT)),
    "a2293": ("Ограниченная Дикая форма", mod("wis", ONE)),
    # commoner
    "c683": ("Стойкость", named(formula("1+@classLevel", SHORT), "fortitude-dice", "Кости стойкости", "Стойкость")),
    "c692": ("Житейская мудрость", mod("wis")),
    "a2316": ("Мастер своего дела", once(SHORT)),
    # alternate_ranger
    "c701": ("Добыча следопыта", mod("wis")),
    "a2395": ("Стихийное дыхание", mod("wis")),
    "a2401": ("Страж фей", once(LONG)),
    "a2402": ("Весёлый шаг", mod("wis")),
    "a2403": ("Экстропланарный чувства", once(SHORT)),
    "a2413": ("Единство с роем", mod("wis")),
    "a2414": ("Повелитель роя", once(SHORT)),
}

# --- Хомбрю: id умения -> причина, по которой счётчика нет
SKIP_HOMEBREW = {
    "a340": NO_LIMIT,
    "a1438": SEVERAL,
    "a1441": ON_REST,
    "a427": NO_LIMIT,
    "a829": COMPLEX,
    "a977": SEVERAL,
    "a1329": SEVERAL,
    "a1348": SEVERAL,
    "a1361": NO_LIMIT,
    "a1368": ON_REST,
    "a1371": SEVERAL,
    "a1374": ON_REST,
    "a1379": COMPLEX,
    "a1382": NO_LIMIT,
    "a1544": NO_LIMIT,
    "a1214": CHANNEL,
    "a1237": COMPLEX,
    "a1289": CHANNEL,
    "a1446": ON_REST,
    "a846": ON_REST,
    "a848": ON_REST,
    "a973": ON_REST,
    "a974": ON_REST,
    "a1316": ON_REST,
    "a1540": ON_REST,
    "a850": CHANNEL,
    "a852": ON_REST,
    "a855": CHANNEL,
    "a348": ON_REST,
    "a437": NO_LIMIT,
    "a957": NO_LIMIT,
    "a354": ON_REST,
    "a968": SEVERAL,
    "a1108": COMPLEX,
    "a404": SPELLS,
    "a408": TABLE,
    "a1433": ON_REST,
    "a420": SEVERAL,
    "a554": COMPLEX,
    "a578": SPELLS,
    "a586": NO_LIMIT,
    "a608": SPELLS,
    "a902": NO_LIMIT,
    "a1473": ON_REST,
    "a1478": ON_REST,
    "a2026": NO_LIMIT,
    "a2034": COMPLEX,
    "a2037": ON_REST,
    "a2042": NO_LIMIT,
    "a2049": NO_LIMIT,
    "a860": NO_LIMIT,
    "a865": NO_LIMIT,
    "a868": ON_REST,
    "a1050": ON_REST,
    "a1099": NO_LIMIT,
    "a1689": NO_RECOVERY,
    "a511": NO_LIMIT,
    "a512": SEVERAL,
    "a525": SPELLS,
    "a527": NO_LIMIT,
    "a529": SPELLS,
    "a535": SEVERAL,
    "a537": SEVERAL,
    "a871": SPELLS,
    "a1519": COMPLEX,
    "a1037": ON_REST,
    "a1040": ON_REST,
    "a1041": SPELLS,
    "a1042": ON_REST,
    "c307": ON_REST,
    "a883": SPELLS,
    "a914": SEVERAL,
    "a888": SEVERAL,
    "c416": NO_LIMIT,
    "c425": NO_LIMIT,
    "a1568": ON_REST,
    "a1577": ON_REST,
    "a1580": SPELLS,
    "a1585": SEVERAL,
    "a1588": ON_REST,
    "c452": ON_REST,
    "c457": ON_REST,
    "a1660": ON_REST,
    "a1661": ON_REST,
    "a1662": ON_REST,
    "a1663": ON_REST,
    "a1665": ON_REST,
    "a1727": NO_LIMIT,
    "a1728": ON_REST,
    "a1731": ON_REST,
    "a1735": SEVERAL,
    "a1740": SEVERAL,
    "a1743": SEVERAL,
    "a1744": ON_REST,
    "a1745": ON_REST,
    "c474": SEVERAL,
    "c475": SPELLS,
    "c482": ON_REST,
    "c484": ON_REST,
    "a1699": ON_REST,
    "a1702": ON_REST,
    "a1707": ON_REST,
    "a1790": ON_REST,
    "a1798": ON_REST,
    "c491": ON_REST,
    "c494": SPELLS,
    "c505": NO_LIMIT,
    "a1748": ON_REST,
    "a1749": ON_REST,
    "a1751": SEVERAL,
    "a1766": ON_REST,
    "c513": NO_LIMIT,
    "c528": NO_LIMIT,
    "a1808": NO_LIMIT,
    "a1809": ASPECT,
    "c537": NO_LIMIT,
    "a1822": SPELLS,
    "a1838": ON_REST,
    "a2336": ON_REST,
    "a1862": ON_REST,
    "a1866": SEVERAL,
    "a1870": SEVERAL,
    "a2009": ON_REST,
    "a2014": ON_REST,
    "a2018": ON_REST,
    "a2337": TABLE,
    "a2346": NO_LIMIT,
    "c566": NO_LIMIT,
    "c580": NO_LIMIT,
    "a1896": ON_REST,
    "a1900": SEVERAL,
    "a1903": SEVERAL,
    "a1904": SPELLS,
    "a1928": COMPLEX,
    "a1952": ON_REST,
    "a1981": ON_REST,
    "a1983": NO_LIMIT,
    "a2111": SPELLS,
    "a2113": NO_LIMIT,
    "a2118": ON_REST,
    "a2120": NO_LIMIT,
    "a2122": ON_REST,
    "a2133": ON_REST,
    "a2134": ON_REST,
    "a2142": ON_REST,
    "a2158": ON_REST,
    "a2179": NO_LIMIT,
    "a2195": SPELLS,
    "a2203": ON_REST,
    "a2211": NO_LIMIT,
    "a2212": ON_REST,
    "a2216": NO_LIMIT,
    "a2218": NO_LIMIT,
    "a2223": ON_REST,
    "a2255": TABLE,
    "a2256": ON_REST,
    "a2257": SEVERAL,
    "a2261": NO_LIMIT,
    "a2263": NO_LIMIT,
    "a2281": ON_REST,
    "a2290": ON_REST,
    "a2291": ON_REST,
    "a2299": ON_REST,
    "a2304": SEVERAL,
    "c687": SEVERAL,
    "a2305": ON_REST,
    "a2311": ON_REST,
    "a2312": ON_REST,
    "a2321": SPELLS,
    "a2322": ON_REST,
    "c698": SEVERAL,
    "c700": SPELLS,
    "c710": COMPLEX,
    "a2359": ON_REST,
    "a2373": COMPLEX,
    "a2392": ON_REST,
    "c726": ON_REST,
    "c727": SPELLS,
    "c737": ON_REST,
    "c741": ON_REST,
    "a2416": NO_LIMIT,
    "a2421": SEVERAL,
    "a2418": ON_REST,
}

TABLES = {
    "official": (SPEC, SKIP),
    "homebrew": (SPEC_HOMEBREW, SKIP_HOMEBREW),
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

    spec_table, skip_table = TABLES[args.part]
    unreviewed = sorted(candidates - set(spec_table) - set(skip_table))
    if unreviewed:
        sys.exit(f"Не разобраны кандидаты: {unreviewed}")
    stale = sorted((set(spec_table) | set(skip_table)) - set(features))
    if stale:
        sys.exit(f"Умения из SPEC/SKIP не найдены: {stale}")

    records = []
    for feature_id, (feature_name, spec) in spec_table.items():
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
