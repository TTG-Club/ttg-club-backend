"""Партия «эффекты умений, добор»: умения классов и архетипов, которые не попали в кандидаты
партий 9 (постоянные эффекты, gen_feature_effects.py) и 10 (включаемые, gen_toggle_effects.py).

Регулярка тех партий не видела, например, «Максимум ваших хитов увеличивается…». Здесь кандидаты
отбираются шире: CANDIDATE партии 9 или EXTRA партии рас и черт (gen_race_feat_effects.py), кроме
служебных умений и уже разобранных в партиях 9 и 10. Каждый кандидат разобран вручную: либо он в
EFFECTS, либо в SKIP с причиной. Новый неразобранный кандидат или устаревший id — ошибка.

Эффекты двух видов, как в партии рас и черт:
- PERMANENT — лист применяет с момента получения умения;
- TOGGLE — `activation: {mode: "toggle"}`, лежит выключенным, включает игрок; включение тратит
  счётчик, если он указан (свой «uses», «rage», «channel-divinity», «ki» и т.п.).

Формулы — только + - * с @prof, @classLevel, @level, @mod.xxx: деления в формулах листа нет.

    python -X utf8 -I gen_feature_effects_extra.py --cache <dir> --out <файл партии>
"""

import argparse
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from audit import Api  # noqa: E402
from gen_class_counters import norm  # noqa: E402
from gen_feature_effects import CANDIDATE, EFFECTS as PERMANENT_DONE, NO_ARMOR, NO_ARMOR_NO_SHIELD, SKIP as PERMANENT_SKIP, TABLES, features  # noqa: E402,F401
from gen_magic_items import change  # noqa: E402
from gen_race_feat_effects import EXTRA, SERVICE  # noqa: E402
from gen_toggle_effects import RAGE, SKIP as TOGGLE_SKIP, TOGGLES  # noqa: E402,F401

PERMANENT, TOGGLE = "permanent", "toggle"
REVIEWED = set(PERMANENT_DONE) | set(PERMANENT_SKIP) | set(TOGGLES) | set(TOGGLE_SKIP)

# id умения -> (название, [(вид, имя эффекта, счётчик, трата, изменения, флаги, иммунитеты к состояниям)])
EFFECTS = {
    'a246': ('Лихая удаль', [(PERMANENT, 'Лихая удаль', None, 1, [change('initiative', '@mod.cha')], [], [])]),  # /classes/rogue/swashbuckler
    'a258': ('Мастер засад', [(PERMANENT, 'Мастер засад', None, 1, [], ['initiative.advantage'], [])]),  # /classes/rogue/scout
    'a333': ('Тактическая смекалка', [(PERMANENT, 'Инициатива', None, 1, [change('initiative', '@mod.int')], [], [])]),  # /classes/wizard/warmage
    'a495': ('Вневременная осведомленность', [(PERMANENT, 'Инициатива', None, 1, [change('initiative', '@mod.int')], [], [])]),  # /classes/wizard/chronurgy
    'a513': ('Опытный исследователь', [(PERMANENT, 'Опытный исследователь', None, 1, [change('initiative', '@mod.int')], [], [])]),  # /classes/rogue/archaeologist
    'a562': ('Тренированная спина', [(PERMANENT, 'Тренированная спина', None, 1, [], ['skill.athletics.advantage'], [])]),  # /classes/fighter/brute
    'a709': ('Мощь великана', [(TOGGLE, 'Мощь великана', 'uses', 1, [], ['abilityCheck.advantage.strength', 'save.advantage.strength'], [])]),  # /classes/fighter/rune_knight
    'a897': ('Переброс', [(PERMANENT, 'Переброс', None, 1, [change('initiative', '@prof')], [], [])]),  # /classes/fighter/gunslinger
    'a966': ('Упорно выживающий', [(PERMANENT, 'Упорно выживающий', None, 1, [change('initiative', '@mod.cha')], [], [])]),  # /classes/rogue/odyssey
    'a1523': ('Шестое чувство', [(PERMANENT, 'Шестое чувство', None, 1, [change('initiative', '@mod.cha')], [], [])]),  # /classes/sorcerer/haunted
    'a1653': ('Азарт битвы', [(PERMANENT, 'Азарт битвы', None, 1, [], ['initiative.advantage'], [])]),  # /classes/fighter/slayer
    'a1757': ('Плавные шаги', [(PERMANENT, 'Плавные шаги', None, 1, [change('initiative', '@prof')], [], [])]),  # /classes/magus/blade_dancers
    'a1842': ('Быстрый выстрел', [(PERMANENT, 'Быстрый выстрел', None, 1, [change('initiative', '@prof')], [], [])]),  # /classes/alternate_fighter/marksman
    'a1867': ('Мощь рун', [(TOGGLE, 'Мощь рун', 'uses', 1, [], ['save.advantage.strength', 'abilityCheck.advantage.strength'], [])]),  # /classes/alternate_fighter/runecarver
    'a2060': ('Всегда начеку', [(PERMANENT, 'Всегда начеку', None, 1, [], ['initiative.advantage'], [])]),  # /classes/pugilist/bloodhound_bruisers
    'a2075': ('Чудовищный рост', [(TOGGLE, 'Чудовищный рост', None, 1, [], ['save.advantage.strength', 'abilityCheck.advantage.strength'], [])]),  # /classes/pugilist/hand_of_dread
    'a2239': ('Смертоносный охотник', [(PERMANENT, 'Смертоносный охотник', None, 1, [change('initiative', '@prof')], [], [])]),  # /classes/alternate_rogue/skout
    'a2271': ('Быстрый выхват', [(PERMANENT, 'Быстрый выхват', None, 1, [], ['initiative.advantage'], [])]),  # /classes/alternate_rogue/gambler
    'a2291': ('Древнее знание', [(PERMANENT, 'Древнее знание', None, 1, [], ['save.advantage.vsSpell'], [])]),  # /classes/alternate_rogue/seeker
    'c390': ('Боеготовность', [(PERMANENT, 'Боеготовность', None, 1, [], ['initiative.advantage'], [])]),  # /classes/warrior_sidekick
    'c456': ('Ускоренные рефлексы', [(PERMANENT, 'Ускоренные рефлексы', None, 1, [change('initiative', '@mod.int')], [], [])]),  # /classes/savant
    'c643': ('Чутьё опасности', [(PERMANENT, 'Чутьё опасности', None, 1, [], ['initiative.advantage'], [])]),  # /classes/alternate_barbarian
}

# Кандидаты без эффекта: id -> почему
SKIP = {
    'a37': 'Временные хиты союзникам — не эффект листа.',  # /classes/bard/glamour
    'a10': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/barbarian/storm_herald: Аура бури
    'a17': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/barbarian/ancestral_guardian: Мстительные предки
    'a21': 'эффект на союзников, до начала следующего хода',  # /classes/barbarian/zealot: Фанатичное присутствие
    'a68': 'преимущество на атаки против определённых существ, иллюзия — не эффект на лист',  # /classes/cleric/trickery: Божественный канал: Двуличность
    'a120': 'костей превосходства нет в эффектах листа; ресурс',  # /classes/fighter/battle_master: Неослабевающий
    'a134': 'метка на цель, короче минуты',  # /classes/fighter/cavalier: Непоколебимая метка
    'a144': 'восстановление ресурса',  # /classes/fighter/arcane_archer: Выстрел всегда наготове
    'a147': 'до конца хода, короче минуты; временные хиты не выражаются',  # /classes/fighter/samurai: Боевой дух
    'a149': 'восстановление ресурса',  # /classes/fighter/samurai: Неутомимая душа
    'a150': 'условное, разовое',  # /classes/fighter/samurai: Стремительный удар
    'a157': 'телепорт, преимущество только на первую атаку',  # /classes/monk/shadow: Шаг тени
    'a163': 'бонус только к одному оружию, не ко всем атакам',  # /classes/monk/kensei: Заостренный клинок
    'a214': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/ranger/horizon_walker: Планарный воин
    'a223': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/ranger/gloom_stalker: Теневое уклонение
    'a234': '—',  # /classes/rogue/thief: Воровские рефлексы
    'a236': '—',  # /classes/rogue/assassin: Ликвидация
    'a238': 'условное преимущество',  # /classes/rogue/assassin: Самозванец
    'a243': '—',  # /classes/rogue/arcane_trickster: Многогранный ловкач
    'a248': '—',  # /classes/rogue/swashbuckler: Элегантный маневр
    'a249': '—',  # /classes/rogue/swashbuckler: Мастер дуэлянт
    'a262': 'тактика против цели, не эффект листа',  # /classes/rogue/inquisitive: Проницательный бой
    'a263': 'условное преимущество',  # /classes/rogue/inquisitive: Неторопливый взгляд
    'a283': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/sorcerer/shadow: Гончая дурного знамения
    'a311': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/wizard/necromancy: Управление нежитью
    'a334': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/wizard/warmage: Всплеск мощи
    'a336': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/wizard/warmage: Отражающий покров
    'a349': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/ranger/seedmaster: Растительная сила
    'a350': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/ranger/seedmaster: Жуткие удары
    'a362': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/warlock/great_old_one: Энтропическая опека
    'a367': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/warlock/hexblade: Проклятый спектр
    'a405': 'выбор игрока; язык и удвоение мастерства условные',  # /classes/barbarian/sacred_kin: Происхождение предков
    'a411': 'действие в бою, не эффект листа',  # /classes/barbarian/sacred_kin: Указание предков
    'a468': 'преимущество только против паралича/ошеломления — условное, только notes',  # /classes/paladin/crown: Непоколебимый дух
    'a493': 'эхо и восстановление ресурса, не эффект листа',  # /classes/fighter/echo: Легион одного
    'a502': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/wizard/graviturgy: Горизонт событий
    'a510': 'скорость лазанья равна ходьбе — не выражается',  # /classes/rogue/archaeologist: Полевые тренировки
    'a511': '—',  # /classes/rogue/archaeologist: Интеллектуальный бой
    'a516': '—',  # /classes/rogue/corsair: Бесчестная драка
    'a518': '—',  # /classes/rogue/corsair: Дурная слава
    'a519': '—',  # /classes/rogue/corsair: А ну стоять, жалкие псины!
    'a523': '—',  # /classes/rogue/ninja: Теневой клон
    'a524': 'условное преимущество',  # /classes/rogue/impostor: Шарлатанство
    'a531': '—',  # /classes/rogue/shadowlet: Хождение сквозь мрак
    'a534': '—',  # /classes/rogue/jester: Маска арлекина
    'a538': '—',  # /classes/rogue/jester: Последний трюк
    'a540': 'условное преимущество (пока неподвижны), без фиксированной длительности',  # /classes/barbarian/spoilage: Ложная внешность
    'a552': 'разовое движение/атака',  # /classes/fighter/avant-gardist: Удар авангарда
    'a577': 'восстановление ресурса',  # /classes/fighter/warmind: Безупречная фокусировка
    'a583': 'восстановление ресурса',  # /classes/fighter/warmagi: Мастер боевой метамагии
    'a606': 'разовая атака',  # /classes/fighter/myrmidon: Адепт восстановления
    'a615': 'ничего не даёт листу',  # /classes/artificer/battle_smith: Стальной защитник
    'a619': 'ничего не даёт листу',  # /classes/artificer/battle_smith: Магическая встряска
    'a625': 'ничего не даёт листу',  # /classes/artificer/artillerist: Взрывоопасная пушка
    'a646': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/wizard/onomancy: Произнесение резонантов
    'a648': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/wizard/onomancy: Непреклонное называние
    'a660': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/bard/creation: Оживляющее выступление
    'a683': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/cleric/twilight: Благословение бдительности
    'a698': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/druid/wildfire: Призыв духа дикого огня
    'a702': 'ресурс и способности без постоянных эффектов',  # /classes/fighter/psi_warrior: Псионическая сила
    'a719': 'замена модификатора и досягаемость не выражаются; урон по цели',  # /classes/monk/astral_self: Руки астрального Я
    'a721': 'реакция и урон, не выражается',  # /classes/monk/astral_self: Тело астрального Я
    'a732': 'преимущество на Магию только пока книга при вас — условие не о доспехе',  # /classes/wizard/scribes: Единый со словом
    'a771': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/sorcerer/aberrant_mind: Искажающий взрыв
    'a773': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/sorcerer/clockwork_soul: Восстановление баланса
    'a775': 'атаки по вам без преимущества и броски 9 или ниже как 10 не выражаются',  # /classes/sorcerer/clockwork_soul: Медитация порядка
    'a789': 'ничего не даёт листу',  # /classes/artificer/armorer: Идеальная броня
    'a823': 'условный перебро с преимуществом',  # /classes/barbarian/courageous_heart: Приток воодушевления
    'a824': 'выбор игрока; эффекты на союзников/короткие',  # /classes/barbarian/courageous_heart: Героическое сердце
    'a832': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/wizard/beguiler: Скрытое заклинание
    'a853': 'преимущество на атаки и общее на спасброски (всех видов) не выражается одним флагом; помеха врагам и восстановление ресурсов не относятся к листу',  # /classes/paladin/providence: Длань судьбы
    'a855': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/paladin/predation: Божественный канал
    'a861': '—',  # /classes/monk/atonement: Сила веры
    'a869': '—',  # /classes/monk/empathy: Всплеск адреналина
    'a896': 'выбор игрока; ресурс',  # /classes/fighter/gunslinger: Адепт стрелкового оружия
    'a911': 'длительность зависит от мод. Интеллекта, эффектов для листа нет',  # /classes/blood_hunter/ghostslayer: Эфирный шаг
    'a919': 'условное преимущество',  # /classes/blood_hunter/lycan: Обострённые чувства
    'a928': 'эффект области, короткий',  # /classes/barbarian/titanium: Колебатель земли
    'a940': '—',  # /classes/monk/shield: Танцор со щитом
    'a957': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/ranger/conclave_of_the_amazons: Спутник стимфай
    'a967': '—',  # /classes/rogue/odyssey: Легендарная хитрость
    'a985': 'преимущество против определённых существ',  # /classes/cleric/clock_mechanisms: Благословение шестеренок
    'a990': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/warlock/deus_ex_machina: Перемотка часов
    'a991': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/warlock/deus_ex_machina: Машинная точность
    'a1043': 'условный бонус только при наложении заговоров',  # /classes/artificer/dissenter: Учёный по заговорам
    'a1061': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/ranger/drakewarden: Дрейк компаньон
    'a1096': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/druid/blighted: Вызов тенесемени
    'a1100': '—',  # /classes/monk/cobalt_soul: Вымогательство правды
    'a1110': 'разовая реакция на бросок, не постоянный эффект',  # /classes/sorcerer/runechild: Усиления Сигилик
    'a1112': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/sorcerer/runechild: Рунический поток
    'a1126': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/druid/primary: Первозданный компаньон
    'a1127': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/druid/primary: Доисторический проводник
    'a1159': 'разовая атака с урона',  # /classes/fighter/griffon_knight: Улучшенное мастерство воздушного боя
    'a1162': 'условные проверки; местность для врагов',  # /classes/fighter/shieldbearer: Стена щитов
    'a1186': 'преимущество только против избранных врагов — условное',  # /classes/ranger/zobecker_scout: Пульс перекрёстка
    'a1195': '—',  # /classes/rogue/duelist: Глубокий резерв
    'a1209': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/bard/entropy: Похититель удачи
    'a1219': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/cleric/beer: Божественный канал: Напои и сплоти
    'a1253': 'условное преимущество при добыче пищи/привале',  # /classes/cleric/hunting: Промысел охотника
    'a1260': 'преимущество только при выслеживании',  # /classes/cleric/labyrinth: Божественный канал: Мудрость извилистого пути
    'a1320': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/warlock/the_great_machine: Перемотка часов
    'a1321': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/warlock/the_great_machine: Машинная точность
    'a1327': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/warlock/the_light_eater: Теневой призыв
    'a1358': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/wizard/entropy: Неравные шансы
    'a1368': 'преимущество на две проверки инициативы, не постоянное',  # /classes/wizard/illumination: Знак предупреждения
    'a1392': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/wizard/lore_mastery: Секреты Заклинаний
    'a1393': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/wizard/lore_mastery: Алхимическое Плетение
    'a1418': 'преимущество на атаки против определённых существ, иллюзия — не эффект на лист',  # /classes/cleric/bontu_ambition: Божественный канал: Двуличность
    'a1427': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/cleric/hazoret_zeal: Пламя славы
    'a1447': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/cleric/eldritch: Мистическая болезнь
    'a1453': 'урон не считается; временные хиты/ресурс — не эффекты листа',  # /classes/cleric/inquisition: Удар охотника на ведьм
    'a1455': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/cleric/inquisition: Порицание врагов
    'a1456': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/cleric/inquisition: Божественный удар
    'a1461': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/druid/blood: Создание кровавого элементаля
    'a1479': '—',  # /classes/monk/leaden_crown: Мягкая ладонь
    'a1488': '—',  # /classes/monk/pride: Иррациональная месть
    'a1506': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/ranger/vermin_lord: Призыв паразитов
    'a1511': '—',  # /classes/rogue/highway_rider: Самая быстрая рука…
    'a1513': 'ничего не даёт листу',  # /classes/rogue/highway_rider: Гони их
    'a1517': 'ничего не даёт листу',  # /classes/rogue/misfortune_bringer: Дурной глаз
    'a1519': 'ничего не даёт листу',  # /classes/rogue/misfortune_bringer: Кража удачи
    'a1533': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/sorcerer/wretched_bloodline: Мстительный призыв
    'a1572': 'короче минуты',  # /classes/alchemist/apothecary: Самолечение
    'a1581': 'ничего не даёт листу',  # /classes/alchemist/dynamo_engineer: Формула: Мистическая бомба
    'a1584': 'ничего не даёт листу',  # /classes/alchemist/xenoalchemist: Ксенобиология
    'a1613': 'эффект на союзников',  # /classes/mystic/order_of_the_avatar: Аватар битвы
    'a1628': 'бонус только к духовному лезвию',  # /classes/mystic/order_of_the_soul_knife: Отточенный клинок
    'a1641': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/bard/mage_of_lorehold: Компаньон из прошлого
    'a1655': 'реакция, разовое',  # /classes/fighter/slayer: Последний вздох
    'a1661': 'условные преимущества, владения не включаются',  # /classes/savant/naturalist: Изучающий природу
    'a1666': 'пассивное Восприятие с минимумом +1 не выражается; остальное условно или владение',  # /classes/savant/investigator: Студент правды
    'a1669': 'ничего не даёт листу',  # /classes/savant/investigator: Ухо к земле
    'a1755': 'нет эффектов для листа',  # /classes/magus/arcane_archers: Элитный лучник
    'a1760': 'ничего не даёт листу',  # /classes/magus/blade_dancers: Мастер клинков
    'a1777': 'ничего не даёт листу',  # /classes/magus/spellbreakers: Всегда на страже
    'a1792': 'бонус к инициативе с минимумом +1 не выражается',  # /classes/shaman/far_seer: Вознесенное осознание
    'a1840': 'до конца хода',  # /classes/alternate_fighter/marksman: Смертоносная сосредоточенност
    'a1844': 'дальность оружия не выражается',  # /classes/alternate_fighter/marksman: Надёжный выстрел
    'a1845': 'условные эффекты не выражаются',  # /classes/alternate_fighter/marksman: Легендарный стрелок
    'a1860': 'действует до конца хода — короче минуты',  # /classes/alternate_fighter/ronin: Непреклонный дух
    'a1862': 'восстановление ресурса',  # /classes/alternate_fighter/ronin: Безжалостный
    'a1863': 'доп. атака за отказ от преимущества',  # /classes/alternate_fighter/ronin: Стремительные удары
    'a1869': 'преимущество на спасброски против состояний — только notes',  # /classes/alternate_fighter/runecarver: Несгибаемая стойкость
    'a1880': 'выбор игрока / ресурсы',  # /classes/alternate_fighter/sylvan_archer: Зачарованный выстрел
    'a1884': 'ничего не даёт листу напрямую',  # /classes/alternate_fighter/sylvan_archer: Зачарованный колчан
    'a1889': 'замена характеристик на голема, не выражается',  # /classes/paladin/oaths_of_weaving: Аватар магии
    'a1893': 'ничего не даёт листу напрямую',  # /classes/alternate_monk/open_hand: Прилив и отлив
    'a1901': 'ничего не даёт листу напрямую',  # /classes/alternate_monk/shadow_arts: Теневой шаг
    'a1908': 'замена характеристики и дальность не выражаются',  # /classes/alternate_monk/astral_warrior: Астральное Я
    'a1911': 'ничего не даёт листу напрямую',  # /classes/alternate_monk/astral_warrior: Мистическая защита
    'a1939': 'бонус зависит от потраченных очков Ци (1-3), не фиксирован',  # /classes/alternate_monk/wuxia: Духовный клинок
    'a1996': 'ничего не даёт листу напрямую',  # /classes/alternate_monk/void: Удар пустоты
    'a1997': 'ничего не даёт листу напрямую',  # /classes/alternate_monk/void: Ворпальный шаг
    'a2006': 'ничего не даёт листу напрямую',  # /classes/alternate_fighter/crusader: Легендарный крестоносец
    'a2022': 'бонус к урону не считается',  # /classes/fighter/filibuster: Скрытая атака
    'a2061': 'ничего не даёт листу напрямую',  # /classes/pugilist/bloodhound_bruisers: Сыскная работа
    'a2080': 'ничего не даёт листу напрямую',  # /classes/pugilist/piss_and_vinegar: Злобный старый хрыч
    'a2085': 'ничего не даёт листу напрямую',  # /classes/pugilist/the_squared_circle: Чистая победа
    'a2098': 'ничего не даёт листу напрямую',  # /classes/warlord/academy_of_ferocity: Вожак стаи
    'a2112': 'ничего не даёт листу напрямую',  # /classes/warlord/academy_of_skalds: Доблестный натиск
    'a2113': 'ничего не даёт листу напрямую',  # /classes/warlord/academy_of_skalds: Песни войны и мира
    'a2114': 'только союзники, до начала следующего хода',  # /classes/warlord/academy_of_skalds: Песнь войны
    'a2121': 'нельзя застать врасплох и особое действие — не выражается',  # /classes/warlord/academy_of_tactics: Одарённый стратег
    'a2173': 'ресурс/союзники',  # /classes/alternate_barbarian/path_of_the_lycan: Первобытный рёв
    'a2184': 'эффект на других существ, до начала следующего хода',  # /classes/alternate_barbarian/path_of_the_zealot: Фанатичное рвение
    'a2197': 'короче минуты',  # /classes/alternate_rogue/arcane_trickster: Мистическое отвлечение
    'a2201': 'условные преимущества и кость на инициативу — не выражается',  # /classes/alternate_rogue/assassin: Убийственный удар
    'a2235': 'реакция, не эффект',  # /classes/alternate_rogue/skout: Засада
    'a2249': 'условное, эффект на цель',  # /classes/alternate_rogue/acrobat: Удар в прыжке
    'a2250': 'условное преимущество',  # /classes/alternate_rogue/acrobat: Смерть сверху
    'a2257': 'Обет вражды — преимущество только против одной цели; прозрение — знание, не статы',  # /classes/alternate_rogue/avenger: Божественный канал
    'a2258': 'телепорт и атака',  # /classes/alternate_rogue/avenger: Божественный шаг
    'a2259': 'восстановление ресурсов',  # /classes/alternate_rogue/avenger: Длань богов
    'a2269': 'оружие и эффекты попадания',  # /classes/alternate_rogue/gambler: Выбери карту
    'a2285': 'эффект на врагов',  # /classes/alternate_rogue/saboteur: Саботаж
    'a2299': 'владения; проверки Медицины на Интеллекте не выражаются',  # /classes/alternate_rogue/surgeon: Анатомические исследования
    'a2330': 'преимущество Скрытности условное',  # /classes/alternate_rogue/burglar: Выдающаяся скрытность
    'a2335': 'приёмы и кости приёма — ресурсы',  # /classes/alternate_fighter/master_at_arms: Ученик войны
    'a2339': 'ничего не даёт листу напрямую',  # /classes/alternate_fighter/mystic: Фазовый шаг
    'a2357': 'преимущество на спасброски против состояний — только notes',  # /classes/alternate_fighter/pugilist: Легендарный кулачник
    'a2365': 'реакция',  # /classes/alternate_ranger/hunter_conclave: Внезапный удар
    'a2381': 'урон/проверки условные',  # /classes/alternate_ranger/spellbreaker_conclave: Погибель чар
    'a2386': 'бонус инициативы с условием и минимумом +1 — не выражается',  # /classes/alternate_ranger/deep_stalker_conclave: Жуткий зачинщик
    'a2390': 'реакция',  # /classes/alternate_ranger/deep_stalker_conclave: Смертельная контратака
    'a2404': 'тип урона/Добыча',  # /classes/alternate_ranger/planar_warden_conclave: Воин планов
    'a2407': 'атаки и тип урона',  # /classes/alternate_ranger/planar_warden_conclave: Усиленные удары
    'a2410': 'заговор и действия роя — не выражаются',  # /classes/alternate_ranger/swarm_keeper_conclave: Симбиотический рой
    'c8': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/bard: Контрочарование
    'c10': 'ничего не даёт листу (кратко, на других, призыв или условно)',  # /classes/bard: Превосходное вдохновение
    'c72': 'нет постоянного или длительного эффекта для листа (разовое действие, призыв, урон или реакция)',  # /classes/barbarian: Безрассудная атака
    'c109': 'восстановление ресурса',  # /classes/monk: Совершенство
    'c111': '—',  # /classes/rogue: Скрытая атака
    'c290': '—',  # /classes/rogue: Точное прицеливание
    'c317': 'условное преимущество',  # /classes/blood_hunter: Мрачная психометрия
    'c410': 'ничего не даёт листу',  # /classes/alchemist: Формулы бомб
    'c425': 'ничего не даёт листу',  # /classes/alchemist: Философский камень
    'c458': 'ничего не даёт листу',  # /classes/savant: Острая осведомлённость
    'c460': 'ничего не даёт листу',  # /classes/savant: Предсказательный эксперт
    'c463': 'ничего не даёт листу',  # /classes/savant: Глубокая проницательность
    'c505': 'ничего не даёт листу',  # /classes/magus: Магические удары
    'c580': 'ничего не даёт листу напрямую',  # /classes/alternate_monk: Чистота духа
    'c603': 'ничего не даёт листу напрямую',  # /classes/pugilist: Подстрекатель толпы
    'c611': 'выбор игрока',  # /classes/warlord: Стиль лидерства
    'c625': 'ничего не даёт листу напрямую',  # /classes/warlord: Тактическое превосходство
    'c635': 'преимущество до начала следующего хода — короче минуты',  # /classes/alternate_barbarian: Безрассудная атака
    'c645': 'преимущество на спасбросок Ловкости условное (эффект, который видите)',  # /classes/alternate_barbarian: Звериный инстинкт
    'c657': 'компетентность',  # /classes/alternate_rogue: Компетентность
    'c658': 'урон',  # /classes/alternate_rogue: Скрытая атака
    'c675': 'условие против атак по вам, не выражается',  # /classes/alternate_rogue: Неуловимый
    'c687': 'выбор игрока',  # /classes/commoner: Байки
}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", default="https://5e14.ttg.club")
    parser.add_argument("--cache", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--delay", type=float, default=1.2)
    args = parser.parse_args()
    catalog = features(Api(args.base, args.cache, False, args.delay))

    overlap = sorted(set(EFFECTS) & set(SKIP))
    if overlap:
        sys.exit(f"И в EFFECTS, и в SKIP: {overlap}")
    earlier = sorted((set(EFFECTS) | set(SKIP)) & REVIEWED)
    if earlier:
        sys.exit(f"Уже разобраны в партиях 9–10: {earlier}")
    stale = sorted((set(EFFECTS) | set(SKIP)) - set(catalog))
    if stale:
        sys.exit(f"Нет таких умений: {stale}")
    unreviewed = sorted(i for i, (name, body) in catalog.items()
                        if i not in EFFECTS and i not in SKIP and i not in REVIEWED and not SERVICE.match(name)
                        and (CANDIDATE.search(body) or EXTRA.search(body)))
    if unreviewed:
        sys.exit(f"Не разобраны ({len(unreviewed)}): {unreviewed}")

    records = []
    for feature_id in sorted(EFFECTS, key=lambda i: (i[0], int(i[1:]))):
        name, _ = catalog[feature_id]
        name_check, effects = EFFECTS[feature_id]
        if norm(name) != norm(name_check):
            sys.exit(f"{feature_id}: название «{name}» не совпало с таблицей «{name_check}»")
        active = []
        for index, (kind, label, counter, amount, changes, flags, immunities) in enumerate(effects, 1):
            if kind not in (PERMANENT, TOGGLE):
                sys.exit(f"{feature_id}: вид эффекта {kind}")
            if not (changes or flags or immunities):
                sys.exit(f"{feature_id}: пустой эффект")
            if counter and kind != TOGGLE:
                sys.exit(f"{feature_id}: счётчик у постоянного эффекта")
            effect = {
                "id": f"feature-{feature_id}" + (f"-{index}" if len(effects) > 1 else ""),
                "name": label,
                "description": "",
                "disabled": kind == TOGGLE,
                "origin": "feature",
                "transfer": True,
                "duration": {"type": "permanent"},
                "changes": changes,
                "flags": flags,
            }
            if immunities:
                effect["conditionImmunities"] = immunities
            if kind == TOGGLE:
                effect["activation"] = {"mode": "toggle"}
                if counter:
                    effect["activation"]["counter"] = counter
                    if amount != 1:
                        effect["activation"]["amount"] = amount
            active.append(effect)
        records.append({"table": TABLES[feature_id[0]], "id": int(feature_id[1:]), "name": name,
                        "activeEffects": active})

    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps({
        "description": "Эффекты умений классов и архетипов, пропущенные партиями 9 и 10. "
                       "Источник — gen_feature_effects_extra.py",
        "records": records,
    }, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"{len(records)} записей -> {args.out}")


if __name__ == "__main__":
    main()
