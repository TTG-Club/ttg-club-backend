"""Партия «магические предметы вне DMG»: заряды и постоянные бонусы предметов остальных книг,
UA, сторонних источников и хомбрю.

Устроено как gen_magic_items.py (партия 5): тот же формат механики, те же помощники.
Кандидаты — предметы, в тексте которых есть заряды или постоянный бонус (регулярка CANDIDATE).
Каждый кандидат разобран вручную: либо он в CHARGES/EFFECTS, либо в SKIP с причиной.
Новый неразобранный кандидат или устаревший slug в таблицах — ошибка: таблицы надо дополнить.

Не вошло (нечем выразить в листе или зависит от условия), причины — в SKIP:
- бонус +N «только этим оружием», если его нет в колонке bonus;
- бонусы, растущие по состояниям артефакта (дремлющий/пробуждённый/возвышенный) или по редкости
  без числа в названии; сопротивление на выбор или случайное; временные эффекты активации;
- иммунитеты к состояниям; ограничение бонуса заклинаний одним классом (лист прибавляет ко всем);
- предметы без зарядов, работающие «раз в день»;
- скорость, «равная скорости ходьбы»: формулу @speed.walk лист в эффектах не считает.

    python -X utf8 -I gen_magic_items_sources.py --cache <dir> --out <файл партии>
"""

import argparse
import html
import json
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from audit import Api  # noqa: E402
from gen_class_counters import norm  # noqa: E402
from gen_magic_items import ABILITIES, ALL, DAWN, NO_ARMOR_NO_SHIELD, change, saves, spell  # noqa: E402,F401

SHORT = "SHORT_REST"
LONG = "LONG_REST"

TAG = re.compile(r"<[^>]+>")
CANDIDATE = re.compile(
    r"заряд|\+\s?\d+ к (КД|Классу Доспеха|класс доспеха|спасброск|броскам атаки заклинани|Сл |сложност"
    r"|броскам атаки, совершаемым с помощью заклинани|проверк)|сопротивлени|иммунитет|т[её]мн\w+ зрени"
    r"|скорост\w* (полёта|полета|плавания|лазания|ходьбы|копания)"
    r"|(Сила|Ловкость|Телосложение|Интеллект|Мудрость|Харизма)\w* (становится|равн)"
    r"|значение \w+ (становится|равн)|увеличива\w+ на \d|бонус мастерства"
    r"|(бонус\w*|\+\s?\d)[^.]{0,40}(к |на )?(брос\w+ атаки[^.]{0,40}заклинани|Сл |сложност\w* спасброс|КД"
    r"|Класс\w* Доспеха|спасброс|провер)|бонус\w* к КД", re.I)
# Разметка сайта: {@b +1}, {@spell щит [shield] | url:shield} -> текст до «|»
MARKUP = re.compile(r"\{@\w+ ([^}|]*)[^}]*\}")

# url -> (максимум зарядов, формула восстановления | None, событие | None)
# Без события лист не восстанавливает заряды сам: раз в неделю, раз в десять лет, в узле стихии, вручную.
# Ежедневное восстановление на закате или в полночь записано рассветом: другого суточного события у листа нет.
CHARGES = {
    'abracadabrus': (20, '1к20', DAWN),  # Абракадабрус
    'alchemical_compendium': (3, '1к3', DAWN),  # Алхимический компендиум
    'amethyst_lodestone': (6, '1к6', DAWN),  # Аметистовый магнетит
    'amulet_of_protection_from_turning': (3, ALL, DAWN),  # Амулет защиты от превращения
    'armor_of_magical_strength': (6, '1к6', DAWN),  # Доспех магической силы
    'armor_of_weightlessness': (5, '1к4+1', DAWN),  # Доспехи невесомости
    'astromancy_archive': (3, '1к3', DAWN),  # Астрологический архив
    'atlas_of_endless_horizons': (3, '1к3', DAWN),  # Атлас бесконечных горизонтов
    'azorius_guild_signet': (3, '1к3', DAWN),  # Печатка гильдии Азориус
    'azuredge': (3, ALL, DAWN),  # Лазурное лезвие
    "baba_yaga's_mortar_and_pestle": (12, ALL, DAWN),  # Ступа и Пестик Бабы Яги
    'battering_shield': (3, '1к3', DAWN),  # Таранный щит
    "belashyrra's_beholder_crown": (10, '1к6+3', DAWN),  # Корона бехолдеров Белаширры
    'bell_branch': (3, '1к3', DAWN),  # Ветвь с колокольчиками
    'black_skull_amulet': (6, '1к6', DAWN),  # Амулет чёрного черепа
    'blasted_goggles': (3, '1к3', DAWN),  # Взрывные очки
    'blood_fury_tattoo': (10, ALL, DAWN),  # Татуировка кровавой ярости
    'boros_guild_signet': (3, '1к3', DAWN),  # Печатка гильдии Бороса
    'breastplate_of_balance': (4, '1к4', DAWN),  # Кираса Баланса
    "cabal's_ruin": (4, '1к4', DAWN),  # Погибель заговорщика
    'cape_of_enlargement': (3, '1к3', DAWN),  # Плащ увеличения
    'charm_of_plant_command': (3, ALL, DAWN),  # Амулет командования растениями
    'charred_wand_of_magic_missiles': (7, None, None),  # Обгоревшая волшебная палочка снарядов
    'clockwork_armor': (4, '1к4', DAWN),  # Заводные доспехи
    'club_of_unconsciousness': (5, '1к3+1', DAWN),  # Дубина забвения
    'coat_of_the_crest': (3, '1к3', DAWN),  # Пальто с воротником
    'crook_of_rao': (6, '1к6', DAWN),  # Трость Рао
    'crown_of_westemär': (3, '1', None),  # Корона Вестемара
    'crown_of_whirling_comets': (6, '1к6', DAWN),  # Тиара кружащихся комет
    'crystal_blade': (3, '1к3', DAWN),  # Хрустальный клинок
    'crystalline_chronicle': (3, '1к3', DAWN),  # Кристаллическая хроника
    'deck_of_dimensions': (6, '1к6', DAWN),  # Колода измерений
    'demonomicon_of_iggwilv': (8, '1к8', DAWN),  # Демономикон Иггвильв
    'dimir_guild_signet': (3, '1к3', DAWN),  # Печатка гильдии Димир
    'dragongleam': (10, None, None),  # Дракоблеск
    'dragonstaff_of_ahghairon': (10, '1к10', DAWN),  # Драконий посох Ахайрона
    'duplicitous_manuscript': (3, '1к3', DAWN),  # Двойственная рукопись
    'eagle_whistle': (3, ALL, DAWN),  # Орлиный свисток
    'earring_of_message': (5, '1к4+1', DAWN),  # Серьга сообщения
    'earworm': (4, '1к4', DAWN),  # Ушной червь
    'eldritch_staff': (10, '1к6+4', DAWN),  # Мистический посох
    'endless_quiver': (3, '1к3', DAWN),  # Бесконечный колчан
    'failed_experiment_wand': (2, '1к6+1', DAWN),  # Палочка неудачного эксперимента
    'feywrought_armor': (3, '1к3', DAWN),  # Доспехи фей
    'flame_lance': (5, ALL, None),  # Огненное копье
    'fulminating_treatise': (3, '1к3', DAWN),  # Гремящий трактат
    "galder's_bubble_pipe": (3, ALL, DAWN),  # Пузырьковая трубка игрока
    'ghost_step_tattoo': (3, ALL, DAWN),  # Татуировка призрачных шагов
    'gloomwrought_armor': (3, '1к3', DAWN),  # Доспехи мрака
    'golgari_guild_signet': (3, '1к3', DAWN),  # Печатка гильдии Голгари
    'gruul_guild_signet': (3, '1к3', DAWN),  # Печатка гильдии Груул
    'guardian_emblem': (3, ALL, DAWN),  # Эмблема стража
    'gulthias_staff': (10, '1к6+4', DAWN),  # Посох Галфиас
    'hammer_of_runic_focus': (3, '1к3', DAWN),  # Молот рунного фокуса
    'hat_of_vermin': (3, None, None),  # Шляпа вредителей
    'hazirawn': (4, '1к4', DAWN),  # Хазирун
    "heart_weaver's_primer": (3, '1к3', DAWN),  # Букварь Ткача Сердец
    'helm_of_devil_command': (3, ALL, None),  # Шлем командования дьяволами
    'helm_of_perfect_potential': (6, '1к6', DAWN),  # Шлем совершенного потенциала
    'helm_of_the_gods': (3, '1к3', DAWN),  # Шлем богов
    'heretic': (6, '1к4+1', DAWN),  # Еретик
    "heward's_handy_spice_pouch": (10, '1к6+4', DAWN),  # Удобный мешочек специй Хеварда
    'hither-thither_staff': (4, '1к4', DAWN),  # Посох тут-там
    'holy_symbol_of_ravenkind': (10, '1к6+4', DAWN),  # Святой символ Равенкинд
    'horn_of_silent_alarm': (4, None, None),  # Рог беззвучного сигнала
    "hunter's_coat": (3, '1к3', DAWN),  # Охотничье пальто
    'inscrutable_staff': (20, '2к10', DAWN),  # Непостижимый посох
    'instrument_of_scribing': (3, ALL, DAWN),  # Инструмент надписей
    'ironfang': (3, '1к3', DAWN),  # Железный Клык
    'izzet_guild_signet': (3, '1к3', DAWN),  # Печатка гильдии Иззет
    "jakarion's_staff_of_frost": (10, '1к6+4', DAWN),  # Ледяной посох Джакариона
    'khrusor,_spear_of_heliod': (10, '1к6+4', DAWN),  # Хрусор, копьё Гелиода
    'korolnor_scepter': (10, '1к6+4', DAWN),  # Скипетр Королнора
    'libram_of_souls_and_flesh': (3, '1к3', DAWN),  # Фолиант души и плоти
    'loaded_dice': (7, '1к6+1', None),  # Заряженные кости
    'longbow_of_the_healing_hearth': (8, '1к4+1', DAWN),  # Длинный лук целительного очага
    'lorehold_primer': (3, '1к3', DAWN),  # Букварь Лорехольда
    'lost_crown_of_besilmer': (3, '1к3', DAWN),  # Утерянная корона Безилмеров
    'mask_of_the_beast': (3, ALL, DAWN),  # Маска зверя
    'mizzium_mortar': (4, '1к4', DAWN),  # Миззиевая мортира
    'nightbringer': (6, '1к6', DAWN),  # Несущая ночь
    'orb_of_skoraeus': (3, ALL, DAWN),  # Сфера Скорауса
    'orrery_of_the_wanderer': (7, '1к4+4', DAWN),  # Планетарий странника
    'orzhov_guild_signet': (3, '1к3', DAWN),  # Печатка гильдии Орзова
    "planecaller's_codex": (3, '1к3', DAWN),  # Кодекс Планолога
    'prismari_primer': (3, '1к3', DAWN),  # Букварь Призмари
    'protective_verses': (3, '1к3', DAWN),  # Сборник защитных стихов
    'quandrix_primer': (3, '1к3', DAWN),  # Букварь Квандрикс
    'rakdos_guild_signet': (3, '1к3', DAWN),  # Печатка гильдии Ракдоса
    'ring_of_obscuring': (3, '1к3', DAWN),  # Кольцо затуманивания
    "ring_of_puzzler's_wit": (3, '1к4-1', DAWN),  # Кольцо остроумия Головоломщика
    'ring_of_the_orator': (6, '1к6', DAWN),  # Кольцо оратора
    'ring_of_treachery': (3, ALL, LONG),  # Кольцо предательства
    'ring_winter': (12, ALL, DAWN),  # Кольцо зимы
    'rod_of_retribution': (3, ALL, DAWN),  # Жезл возмездия
    'rod_of_seven_parts': (7, '1к4+3', DAWN),  # Жезл семи частей
    'rod_of_the_vonindod': (10, '1к6+4', DAWN),  # Жезл Вониндода
    'ruby_rod_of_asmodeus': (66, '6к6', None),  # Рубиновый жезл Асмодея
    'ruby_weave_gem': (3, ALL, DAWN),  # Рубин плетения
    "sage's_mirror": (3, ALL, DAWN),  # Зеркало мудреца
    'sceptre_of_saint_vitruvio': (10, '1к6+4', DAWN),  # Скипетр святого Витрувио
    'selesnya_guild_signet': (3, '1к3', DAWN),  # Печатка гильдии Селезнии
    'shield_of_the_hidden_lord': (3, ALL, DAWN),  # Щит скрытого лорда
    'shrieking_greaves': (3, '1к3', DAWN),  # Вопящие поножи
    'silverquill_primer': (3, '1к3', DAWN),  # Букварь Сильверквилл
    'simic_guild_signet': (3, '1к3', DAWN),  # Печатка гильдии Симиков
    'soul_coin': (3, None, None),  # Монета души
    'soul_coins': (3, None, None),  # Монеты души
    'spider_staff': (10, '1к6+4', DAWN),  # Посох паука
    'spindle_of_fate': (6, '1к6', DAWN),  # Веретено судьбы
    'spire_of_conflux': (8, '1к4+2', DAWN),  # Шпиль Слияния
    'staff_of_birdcalls': (10, '1к6+4', DAWN),  # Посох птичьего щебета
    'staff_of_contaminated_power': (20, '1', None),  # Посох силы Контаминации
    'staff_of_defense': (10, '1к6+4', DAWN),  # Посох защиты
    'staff_of_dunamancy': (10, '1к6+4', DAWN),  # Посох дюнамантии
    'staff_of_fate': (6, None, None),  # Посох судьбы
    'staff_of_flowers': (10, '1к6+4', DAWN),  # Посох цветов
    'staff_of_the_forgotten_one': (7, '1к4+3', DAWN),  # Посох Забытого
    'starcrossed_bow': (3, ALL, DAWN),  # Лук скрещенных звезд
    'starshot_crossbow': (3, '1к3', DAWN),  # Арбалет звёздострел
    'stone_of_golorr': (3, '1к3', DAWN),  # Камень Голорра
    'stonespeaking_crystal': (10, '1к6+4', DAWN),  # Говорящий с камнями кристалл
    "summer's_dance": (3, '1', DAWN),  # Летний танец
    'tearulai': (6, '1к4+2', DAWN),  # Тиарулай
    'the_shield_of_sacred_flame': (3, ALL, DAWN),  # Щит Священного пламени
    'tidecaller_trident': (3, '1к3', DAWN),  # Трезубец зова приливов
    'voyager_staff': (10, '1к6+4', DAWN),  # Посох путешественника
    'wand_of_conducting': (3, ALL, DAWN),  # Дирижёрская палочка
    'wand_of_entangle': (7, '1к6+1', DAWN),  # Волшебная палочка опутывания
    'wand_of_pyrotechnics': (7, '1к6+1', DAWN),  # Палочка пиротехники
    'wand_of_scowls': (3, ALL, DAWN),  # Палочка хмурых взглядов
    'wand_of_smiles': (3, ALL, DAWN),  # Палочка улыбок
    'wand_of_viscid_globs': (7, '1к6', DAWN),  # Жезл вязких шаров
    'waythe': (7, ALL, DAWN),  # Вэйз
    "weapon_of_throne's_command": (5, '1к4', DAWN),  # Оружие повеления Трона
    'wingwear': (3, ALL, None),  # Полётное одеяние
    "winter's_magic_wand": (7, '1к6+1', DAWN),  # Волшебная палочка зимы
    'witherbloom_primer': (3, '1к3', DAWN),  # Букварь Уизерблум
    'wrought-iron_tower': (10, ALL, DAWN),  # Башня из кованого железа
    "wyllow's_staff_of_flowers": (10, '1к6+4', DAWN),  # Посох цветов Ивы
    'wyrmskull_throne': (9, ALL, DAWN),  # Трон драконьих черепов
}

# url -> (изменения, флаги)
EFFECTS = {
    'accounting_and_valuation_of_all_things': ([change('attack.spell', 3), change('spellSaveDC', 3)], []),  # Учет и оценка всего сущего
    'akmon,_hammer_of_purphoros': ([], ['resistance.fire']),  # Акмон, молот Пирфора
    'all-purpose_tool_+1': ([change('attack.spell', 1), change('spellSaveDC', 1)], []),  # Универсальный инструмент +1
    'all-purpose_tool_+2': ([change('attack.spell', 2), change('spellSaveDC', 2)], []),  # Универсальный инструмент +2
    'all-purpose_tool_+3': ([change('attack.spell', 3), change('spellSaveDC', 3)], []),  # Универсальный инструмент +3
    'amethyst_lodestone': ([], ['save.advantage.strength']),  # Аметистовый магнетит
    'amulet_of_the_devout_+1': ([change('attack.spell', 1), change('spellSaveDC', 1)], []),  # Амулет благочестия +1
    'amulet_of_the_devout_+2': ([change('attack.spell', 2), change('spellSaveDC', 2)], []),  # Амулет благочестия +2
    'amulet_of_the_devout_+3': ([change('attack.spell', 3), change('spellSaveDC', 3)], []),  # Амулет благочестия +3
    'amulet_of_the_inferno': ([change('spellSaveDC', 3), change('attack.spell', 3)], ['resistance.cold']),  # Амулет Преисподней
    'arcane_grimoire_+1': ([change('attack.spell', 1), change('spellSaveDC', 1)], []),  # Магический гримуар +1
    'arcane_grimoire_+2': ([change('attack.spell', 2), change('spellSaveDC', 2)], []),  # Магический гримуар +2
    'arcane_grimoire_+3': ([change('attack.spell', 3), change('spellSaveDC', 3)], []),  # Магический гримуар +3
    'arcane_propulsion_armor': ([change('movement.walk', 5)], []),  # Магическая силовая броня
    'badge_of_the_watch': ([change('armorClass', 2, condition='self.armor === "noShield"')], []),  # Жетон дозора
    "belashyrra's_beholder_crown": ([change('sense.darkvision', 120, 'upgrade')], []),  # Корона бехолдеров Белаширры
    'black_dragon_mask': ([], ['resistance.acid']),  # Маска чёрного дракона
    'blast_scepter': ([], ['resistance.fire', 'resistance.lightning']),  # Скипетр взрыва
    'bloodwell_vial_+1': ([change('attack.spell', 1), change('spellSaveDC', 1)], []),  # Фиал с кровью +1
    'bloodwell_vial_+2': ([change('attack.spell', 2), change('spellSaveDC', 2)], []),  # Фиал с кровью +2
    'bloodwell_vial_+3': ([change('attack.spell', 3), change('spellSaveDC', 3)], []),  # Фиал с кровью +3
    'blue_dragon_mask': ([], ['resistance.lightning']),  # Маска Синего Дракона
    'bracers_of_asmodeus': ([change('armorClass', 2, condition=NO_ARMOR_NO_SHIELD)], []),  # Наручи Асмодея
    'bracers_of_celerity': ([change('movement.walk', 10)], []),  # Наручи стремительности
    'chronolometer': ([change('save.intelligence', 1)], []),  # Хронолометр
    'circlet_of_barbed_vision': ([change('ability.charisma', -2)], ['initiative.advantage']),  # Венец колючего зрения
    'claws_of_the_umber_hulk': ([change('movement.burrow', 20, 'upgrade')], []),  # Когти бурого увальня
    'coat_of_the_crest': ([change('armorClass', 1)], []),  # Пальто с воротником
    'deathwalker’s_ward': ([], ['save.advantage.death']),  # Оберег Смертоходца
    'delerium_crystal_focus': ([change('attack.spell', 2), change('spellSaveDC', 2)], []),  # Фокусировка из кристалла Делериума
    "delver's_claws": ([change('sense.blindsight', 15, 'upgrade')], []),  # Когти Искателя
    'demon_skin': ([], ['resistance.poison']),  # Демоническая кожа
    'dimensional_loop': ([change('save.strength', 1), change('sense.darkvision', 60, 'upgrade')], []),  # Пространственная петля
    'drown': ([], ['resistance.cold']),  # Топитель
    'enhanced_arcane_focus': ([change('attack.spell', 1)], []),  # Улучшенная магическая фокусировка
    'enhanced_defense': ([change('armorClass', 1)], []),  # Улучшенная защита
    "euryale's_aegis": ([], ['resistance.poison']),  # Эгида Эвриаллы
    'far_gear': ([change('save.charisma', 1)], ['skill.intimidation.advantage']),  # Запредельный механизм
    'gloves_of_soul_catching': ([change('ability.constitution', 20, 'upgrade')], []),  # Перчатки ловли душ
    'green_dragon_mask': ([change('sense.darkvision', 60, 'upgrade')], ['resistance.poison']),  # Маска Зеленого Дракона
    "harkon's_bite": ([change('abilityCheck', 1), change('save.strength', 1), change('save.dexterity', 1), change('save.constitution', 1), change('save.intelligence', 1), change('save.wisdom', 1), change('save.charisma', 1)], []),  # Укус Харкона
    'helm_of_patron_saints': ([change('attack.spell', 2), change('spellSaveDC', 2)], []),  # Шлем Покровителя святых
    'helm_of_perfect_potential': ([], ['skill.deception.advantage', 'skill.insight.advantage']),  # Шлем совершенного потенциала
    'helm_of_underwater_action': ([change('sense.darkvision', 60, 'upgrade'), change('movement.swim', 30, 'upgrade')], []),  # Шлем подводных действий
    "heward's_hireling_armor": ([change('armorClass', 1)], []),  # Доспех наемников Хеварда
    'infernal_amulet': ([change('attack.spell', 2), change('spellSaveDC', 2)], []),  # Инфернальный амулет
    'ingot_of_the_skold_rune': ([change('armorClass', 1)], []),  # Слиток с руной Скёльд
    'inscrutable_staff': ([change('attack.spell', 2), change('spellSaveDC', 2)], []),  # Непостижимый посох
    'ironfang': ([change('sense.tremorsense', 60, 'upgrade')], ['resistance.acid']),  # Железный Клык
    "jakarion's_staff_of_frost": ([], ['resistance.cold']),  # Ледяной посох Джакариона
    "jester's_mask": ([change('attack.spell', 3), change('spellSaveDC', 3)], []),  # Маска шута
    'kiss_of_the_changebringer': ([change('save.strength', 1), change('save.dexterity', 1), change('save.constitution', 1), change('save.intelligence', 1), change('save.wisdom', 1), change('save.charisma', 1)], []),  # Поцелуй Вестницы Перемен
    "kyrzin's_ooze": ([], ['resistance.poison', 'resistance.acid']),  # Кирзинова жижа
    'last_stand_armor': ([change('armorClass', 1)], []),  # Доспех последней битвы
    'leather_golem_armor': ([change('armorClass', 1)], ['resistance.lightning']),  # Кожаный доспех голема
    'lifewell_tattoo': ([], ['resistance.necrotic']),  # Татуировка хорошей жизни
    'living_armor': ([], ['resistance.necrotic', 'resistance.poison', 'resistance.psychic']),  # Живой доспех
    'lost_crown_of_besilmer': ([], ['resistance.psychic']),  # Утерянная корона Безилмеров
    'matalotok': ([], ['immunity.cold']),  # Маталоток
    'mind_carapace_armor': ([], ['save.advantage.intelligence', 'save.advantage.wisdom', 'save.advantage.charisma']),  # Панцирный доспех разума
    'mindguard_crown': ([], ['save.advantage.intelligence', 'save.advantage.wisdom', 'save.advantage.charisma', 'resistance.psychic']),  # Корона стража разума
    'mistral_mantle': ([], ['resistance.cold']),  # Мантия Мистраль
    'mithral_+1_armor': ([change('armorClass', 1)], []),  # Мифрильный доспех +1
    'molten_bronze_skin': ([], ['resistance.fire']),  # Расплавленная бронзовая кожа
    'moon_sickle_+1': ([change('attack.spell', 1), change('spellSaveDC', 1)], []),  # Лунный серп +1
    'moon_sickle_+2': ([change('attack.spell', 2), change('spellSaveDC', 2)], []),  # Лунный серп +2
    'moon_sickle_+3': ([change('attack.spell', 3), change('spellSaveDC', 3)], []),  # Лунный серп +3
    'nepenthe': ([], ['save.advantage.vsSpell']),  # Непенф
    'netherese_ring_of_protection': ([change('armorClass', 1), change('save.strength', 1), change('save.dexterity', 1), change('save.constitution', 1), change('save.intelligence', 1), change('save.wisdom', 1), change('save.charisma', 1)], []),  # Нетерильское кольцо защиты
    'obsidian_flint_dragon_plate': ([change('armorClass', 2)], ['resistance.poison']),  # Обсидианово-кремневые латы дракона
    'opal_of_the_ild_rune': ([], ['resistance.cold']),  # Опал с руной Ильд
    'orb_of_skoraeus': ([change('sense.darkvision', 120, 'upgrade')], []),  # Сфера Скорауса
    'orb_of_the_veil': ([change('ability.wisdom', 2)], []),  # Сфера вуали
    'order_of_the_silver_dragon_+2_shield': ([change('armorClass', 2)], []),  # Щит ордена Серебряного дракона
    'peregrine_mask': ([change('movement.fly', 60, 'upgrade')], ['initiative.advantage']),  # Маска сокола
    'piwafwi_of_fire_resistance': ([], ['resistance.fire']),  # Пивафви сопротивления огню
    'powered_armor': ([change('armorClass', 1), change('ability.strength', 18, 'upgrade')], ['save.advantage.death']),  # Силовая броня
    'radiance': ([change('attack.spell', 1)], []),  # Сияние
    'red_dragon_mask': ([change('sense.darkvision', 60, 'upgrade')], ['resistance.fire']),  # Маска Красного Дракона
    "reveler's_concertina": ([change('spellSaveDC', 2)], []),  # Концертина гуляки
    "rhythm-maker's_drum_+1": ([change('attack.spell', 1), change('spellSaveDC', 1)], []),  # Барабан задающего ритм +1
    "rhythm-maker's_drum_+2": ([change('attack.spell', 2), change('spellSaveDC', 2)], []),  # Барабан задающего ритм +2
    "rhythm-maker's_drum_+3": ([change('attack.spell', 3), change('spellSaveDC', 3)], []),  # Барабан задающего ритм +3
    'ring_winter': ([], ['immunity.cold']),  # Кольцо зимы
    'robe_of_summer': ([], ['resistance.cold']),  # Мантия лета
    'rod_of_hellish_flames': ([], ['resistance.fire']),  # Жезл адского пламени
    "rogue's_mantle": ([change('sense.darkvision', 60, 'upgrade')], []),  # Мантия плута
    'rotor_of_return': ([change('save.constitution', 1)], []),  # Ротор возврата
    'ruidium_armor': ([], ['resistance.psychic']),  # Руидиевый доспех
    'ruidium_shield': ([], ['resistance.psychic']),  # Руидиевый щит
    'sanctum_amulet': ([], ['resistance.necrotic']),  # Священный амулет
    'sapphire_buckler': ([], ['resistance.psychic', 'resistance.thunder']),  # Сапфировый баклер
    'scourge_of_shadow': ([], ['initiative.advantage', 'resistance.radiant', 'resistance.necrotic']),  # Бич тени
    'shadowfell_brand_tattoo': ([change('sense.darkvision', 60, 'upgrade')], ['skill.stealth.advantage']),  # Татуировка с клеймом Царства Теней
    'shard_of_the_ise_rune': ([], ['resistance.fire']),  # Осколок с руной Иса
    'shield_of_the_hidden_lord': ([change('armorClass', 2)], ['resistance.fire']),  # Щит скрытого лорда
    'shield_of_the_tortoise': ([change('armorClass', 1)], []),  # Щит черепахи
    'shield_of_the_uven_rune': ([], ['immunity.cold']),  # Щит руны Увен
    'silken_spite': ([change('sense.darkvision', 60, 'upgrade')], []),  # Шелковая ненависть
    'skull_helm': ([], ['resistance.cold', 'resistance.poison', 'resistance.necrotic']),  # Шлем-череп
    'skyblinder_staff': ([change('attack.spell', 1)], []),  # Посох, ослепляющий небеса
    'spire_of_conflux': ([change('attack.spell', 1), change('spellSaveDC', 1)], []),  # Шпиль Слияния
    'staff_of_defense': ([change('armorClass', 1)], []),  # Посох защиты
    'staff_of_the_ivory_claw': ([change('attack.spell', 1)], []),  # Посох костяного когтя
    "stonebreaker's_breastplate": ([], ['resistance.bludgeoning', 'resistance.piercing', 'resistance.slashing']),  # Кираса камнелома
    'stonespeaking_crystal': ([], ['skill.investigation.advantage']),  # Говорящий с камнями кристалл
    'stormgirdle': ([change('ability.strength', 21, 'upgrade')], ['resistance.lightning', 'resistance.thunder']),  # Штормовой пояс
    'sword_of_zariel': ([change('ability.charisma', 20, 'upgrade'), change('movement.fly', 90, 'upgrade'), change('sense.truesight', 60, 'upgrade')], ['resistance.radiant', 'resistance.necrotic']),  # Меч Зариэль
    'the_bloody_end': ([], ['skill.intimidation.advantage']),  # Кровавая смерть
    'the_codicil_of_white': ([], ['resistance.cold']),  # Белоснежный кодицилл
    'timepiece_of_travel': ([change('save.dexterity', 1)], []),  # Часы путешествия
    'tinderstrike': ([], ['resistance.fire']),  # Высекающий Искры
    'titanstone_knuckles': ([change('ability.strength', 22, 'upgrade')], []),  # Костяшки камня титана
    'two-handed_silver_sword': ([], ['save.advantage.intelligence', 'save.advantage.wisdom', 'save.advantage.charisma', 'resistance.psychic']),  # Двуручный серебряный меч
    "vanrak's_mithral_shirt": ([change('sense.darkvision', 60, 'upgrade')], []),  # Мифрильная кольчужная рубаха Ванрака
    'verminshroud': ([change('sense.darkvision', 60, 'upgrade')], []),  # Покров вредителей
    'voyager_staff': ([change('attack.spell', 1)], []),  # Посох путешественника
    'watchful_helm': ([change('armorClass', 1)], []),  # Шлем бдительности
    "wayfarer's_boots": ([change('movement.walk', 10)], ['skill.survival.advantage']),  # Сапоги путника
    'wheel_of_stars': ([change('save.wisdom', 1)], []),  # Звездная шестерня
    'white_dragon_cape': ([], ['resistance.cold']),  # Накидка белого дракона
    'white_dragon_mask': ([change('sense.darkvision', 60, 'upgrade')], ['resistance.cold']),  # Маска Белого Дракона
    'windvane': ([], ['resistance.lightning']),  # Перст ветра
    'wreath_of_the_prism': ([change('sense.darkvision', 60, 'upgrade')], []),  # Венец с призмами
    'wrought-iron_tower': ([change('armorClass', 2), change('save.strength', 2), change('save.dexterity', 2), change('save.constitution', 2), change('save.intelligence', 2), change('save.wisdom', 2), change('save.charisma', 2)], []),  # Башня из кованого железа
}

# Кандидаты без механики: url -> почему
SKIP = {
    'ring_of_red_fury': 'скорость плавания равна скорости ходьбы — лист не считает @speed.walk в эффектах',
    'ruidium_weapon': 'скорость плавания равна скорости ходьбы — лист не считает @speed.walk в эффектах',
    'absorbing_tattoo': 'сопротивление одному типу урона по цвету выбирает Мастер/случайно — не заполняется; иммунитет по реакции раз до рассвета',
    'arcane_cannon': 'пушка, не носимый предмет',
    'armor_of_safeguarding': 'максимум здоровья 10 + уровень — не константа; призыв руны раз в день',
    'armor_of_the_valiant_soul': 'бонус КД +1/+2/+3 зависит от состояния (дремлющий/пробуждённый/возвышенный), bonusColumn пуст; сопротивление/иммунитет кислоте только в старших состояниях; приказ раз до отдыха',
    'balloon_pack': 'слова «заряд» в тексте нет (chargeColumn=1): одноразовое, перезарядка в элементальном узле; эффекты — заклинания',
    'banner_of_the_krig_rune': 'иммунитет к испугу — состояние, флага нет; эффекты в радиусе, раз за отдых',
    'battle_standard_of_infernal_power': 'эффект на союзников в радиусе, не лист',
    'belt_of_the_monkey': 'двойной бонус мастерства только к лазанию (условие); хвост раз в день до долгого отдыха',
    'blackstaff': 'число зарядов в тексте не указано (подобен посоху силы, chargeColumn=20); разумный предмет; свойства — активации',
    'blade_of_avernus': '+3 только этому оружию (bonusColumn=None); случайные свойства; игнор сопротивления рубящему — не выражается',
    'blade_of_broken_mirrors': 'разумное оружие; бонус растёт по состояниям (+1/+2/+3), bonusColumn=None',
    'bobbing_lily_pad': 'транспортное средство, скорости принадлежат кувшинке',
    'bow_of_grounding': 'бонус +1 только этому луку',
    'bracelet_of_rock_magic': 'заряды в тексте не указаны (chargeColumn=3 — это число применений заклинания); иммунитет к окаменению — состояние, флага нет; проклятие',
    'bramblebriar': 'заряды накапливаются от 0 до 5 при активации, не восстанавливаются по расписанию; сопротивление яду только пока лозы призваны',
    "chancellor's_crest": 'языки и заклинания раз до рассвета без зарядов; ничего постоянного для листа',
    'chaos_armor': 'случайные временные эффекты после критического попадания',
    'chromatic_rose': 'цвет и тип сопротивления случайные/по цвету; предмет разрушается',
    'claw_of_the_wyrm_rune': 'сопротивление только урону от оружия дыхания дракона; 3 применения Драконобоя без слова «заряд», восстанавливаются на рассвете',
    'cure-all': 'зелье, временный эффект; иммунитет к состоянию не выражается',
    'dawnbringer': 'разумное оружие, как солнечный клинок; бонус оружия не в bonusColumn; раз в день малое восстановление',
    'deck_of_many_more_things': 'колода случайных эффектов',
    'deck_of_several_things': 'колода случайных эффектов',
    'deck_of_wonder': 'колода случайных эффектов',
    'dekella,_bident_of_thassa': '+3 к атаке/урону — бонус самого оружия; плавание 60 фт и дыхание под водой только для поклоняющихся Тассе (условие); заклинания раз до заката',
    'devastation_orb': 'расходный предмет-бомба, листу ничего не даёт',
    'dragon_vessel': 'наполнение сосуда раз до рассвета без зарядов; причуды случайные',
    'dragonguard': '+1 КД уже в bonusColumn; преимущество на спасброски только от оружия дыхания драконов — условное',
    'dragonhide_belt_+1': 'бонус к Сл спасброска ци — не spellSaveDC',
    'dragonhide_belt_+2': 'бонус к Сл спасброска ци — не spellSaveDC',
    'dragonhide_belt_+3': 'бонус к Сл спасброска ци — не spellSaveDC',
    'dust_of_deliciousness': '6 порций порошка — расходник, не заряды; помеха действует на съевшего',
    'earthboard': 'скорости только пока стоите на доске (условие)',
    'eldritch_claw_tattoo': '+1 только безоружным ударам; жуткие удары — активация раз до рассвета',
    'elemental_essence_shard': 'свойство случайное и действует при метамагии',
    'elk_horn_rod': 'бонус к спасброскам против заклинаний только временно по действию',
    'faerie_dust': 'расходник со случайными эффектами',
    "fate_dealer's_deck": 'бонус по редкости без числа в названии — неизвестен',
    'fish_suit': 'иммунитет к газу — не тип урона; плавание только под водой, полёт только в невесомости — условия; дыхание без воздуха',
    'flamefriend_lantern': 'сопротивление огню — временная активация на 1 час',
    'flying_chariot': 'бонус получают всадники и тянущие существа, не носитель',
    'flying_citadel_helm': 'управление цитаделью, листу ничего не даёт',
    'glimmering_moonbow': '+1 к атаке/урону — бонус самого оружия; сопротивление при полубестелесности — активация раз до рассвета',
    'glowrune_pigment': 'расходные краски, временные эффекты рун',
    'grimoire_infinitus': 'преимущество на спасброски против заклинаний только в Пробуждённом состоянии — не включено; остальное — подготовка заклинаний',
    'grovelthrash': 'разумное оружие; бонус оружия +1/+2/+3 по состояниям — бонус самого оружия; копание только в Пробуждённом состоянии; преимущество Проницательности только против лжи',
    'hag_eye': 'предмет шабаша карг, листу ничего не даёт',
    'harp_of_gilded_plenty': '5 использований умиротворения восстанавливаются на рассвете, но слова заряд нет — это свойство (5 раз в день); песня стойкости — минимум 10 на кубе проверок Харизмы, не выражается; разумный предмет',
    'hazewalker_plate': 'иммунитет к яду/болезням и сопротивление некротике/яду только при закрытом забрале (условие не выражается); помеха Скрытности — свойство доспеха',
    'hide_of_the_feral_guardian': 'бонус к КД +1/+2/+3 зависит от состояния артефакта (Дремлющий/Пробуждённый/Возвышенный), состояние не выразить; атака ближнего боя — только при превращении; доспех сам не даёт значений КД в тексте',
    "honor's_last_stand": 'бонус КД зависит от состояния (дремлющий/пробуждённый/возвышенный) — не выражается',
    "hook_of_fisher's_delight": 'раз в день до рассвета, эффекты рыбы — не постоянные',
    'horn_of_beckoning_death': 'активируемый эффект, раз в год',
    'house_of_cards': 'убежище с раз в день; иммунитеты принадлежат убежищу',
    "iggwilv's_cauldron": 'активируемые свойства, случайные свойства; зарядов нет',
    'ignacious,_the_sword_of_burning_truth': 'бонус +3 только этому оружию, bonusColumn пуст; разумный предмет; 3 исцеления в день при трёх реликвиях',
    'inescapable_lash': 'бонус +1 только этому оружию',
    'jewel_of_three_prayers': 'заряды (3/5/7) и бонус КД (+1/+2/+3) зависят от состояния (Дремлющий/Пробуждённый/Возвышенный), которое не выражается; восстановление все на рассвете',
    'knife_of_stolen_resistance': 'сопротивления временные, зависят от убитого существа; раз в долгий отдых',
    'lash_of_shadows': 'разумное оружие, бонус только этим оружием, зависит от состояния; яды — активации',
    'leather_jerkin': 'бонус зависит от редкости, числа в названии нет',
    'living_gloves': 'владение по выбору, удвоенный бонус мастерства к выбранному — не выражается',
    'lyre_of_building': 'активируемые заклинания и раз в день; иммунитет объекту — реакция',
    'mace_of_the_black_crown': 'разумное оружие, бонус +1..+3 зависит от состояния и только этому оружию; сопротивление ядом/огнём только в Пробужденном/Возвышенном состоянии',
    "maddgoth's_helm": 'иммунитет только в замке Мэдгота — условие не выражается',
    'mask_of_the_dragon_queen': 'свойства пяти масок и легендарное сопротивление — не выражаются',
    "master's_amulet": 'амулет щитостража, листу ничего не даёт',
    'medal_of_the_conch': 'одноразовая активация, скорость плавания на 1 час',
    'mimir': 'активации, раз в день; ничего постоянного',
    'mind_crystal': 'одноразовые эффекты',
    'mudslick_tower': 'активируемый предмет',
    'nimbus_coronet': 'отсутствие урона от падения — нет флага; телепорт и облачная форма — активации',
    'oceanic_weapon': 'бонус +1 только этому оружию; плавание 30 фт только при удержании двумя руками (условие); подводное дыхание раз до рассвета',
    'orb_of_the_stein_rune': 'активации; иммунитет к окаменению — нет флага; преимущество Скрытности только для обуви после ритуала',
    'orc_stone': '3 использования без слова «заряд», камень рассыпается после третьего — не счётчик с восстановлением',
    'orcsplitter': '+2 только этому оружию; разумное оружие; защита от испуга и внезапности — условные',
    'orcus_figurine': 'листу ничего не даёт',
    'ornithopter_of_flying': 'транспортное средство, не даёт скорость персонажу',
    'paper_bird': 'расходуемый предмет',
    'pariahs_shield': 'бонус КД зависит от числа союзников (+1 за двоих) — не выражается',
    'petrified_grung_egg': 'функционирует как жемчужина силы; сопротивление ядом только у заклинателя — условие не выражается',
    'pixie_dust': 'расходуемый, временный полёт',
    'plate_of_the_dawnmartyr': 'бонус КД брони +1/+2/+3 по состоянию — магический бонус доспеха, bonusColumn пуст; сопротивление огню и иммунитет к испугу только в пробуждённом состоянии',
    'platinum_scarf': 'расходуются чешуйки, а не «заряды» (3, отрастают на рассвете) — не счётчик зарядов; эффекты — активации',
    'potion_of_aqueous_form': 'временные эффекты зелья',
    'potion_of_giant_size': 'временный эффект зелья',
    'ratbite': 'бонус +3 только этому оружию (в колонке bonusColumn=1, текст говорит +3); иммунитет к болезням — нет флага',
    "ruin's_wake": 'разумное оружие; бонусы только этому оружию; в дремлющем состоянии только языки',
    'ruinblade': 'бонус +2 только этому оружию; проклятие, разумный предмет, заклинания раз до рассвета',
    'salamander_sauce': 'временные эффекты зелья',
    'sandstone_solution': 'зелье, разовый эффект',
    'scaled_ornament': 'преимущество на спасброски от очарования/испуга — нет флага; зависит от состояния (Спящий/Пробуждающийся/...), КД +1 и полёт только в старших состояниях',
    'serpent_scale_armor': 'нет числовых бонусов (модификатор Ловкости без лимита, нет помехи Скрытности) — не выражается',
    'shield_guardian_amulet': 'ничего не даёт листу',
    'shield_of_far_sight': 'ничего не даёт листу',
    'shield_of_the_blazing_dreadnought': 'иммунитет к огню только пока щит активирован (активация на 1 минуту)',
    'shoes_of_the_party_lord': 'двойное мастерство только для танца/кувырка (условие)',
    'skymetal_shield': 'заряды накапливаются от 0 до 5 при попаданиях и теряются на рассвете — не стандартный счётчик; бонус КД щита не указан',
    'skysail': 'полёт 60 фт только пока вы на парусе (условие); заклинание полёта раз до рассвета',
    'snicker-snack': 'бонус +3 только этому оружию; Харизма вместо Силы для атак этим оружием — не выражается; разумное оружие',
    'spear_of_backbiting': 'бонус только этому оружию; проклятие',
    'staff_of_ruling': 'эффекты раз в день, постоянных бонусов нет',
    'star_razor': 'бонус и сопротивление излучению только пока меч светится (активация), зависит от состояния',
    'statuette_of_saint_markovia': 'только для доброго персонажа — условие не выражается',
    "steward's_seal": 'заклинания, раз до рассвета без зарядов; ничего постоянного',
    'stonemaker_war_pick': 'заряды: 1к6+1 при находке (случайный максимум), не восстанавливаются; +1 только этому оружию; слияние с камнем раз в день',
    'storm_boomerang': 'слово «заряд» не упоминается: свойство звука восстанавливается в узле воздуха, не счётчик',
    'stormrider_boots': 'полёт 90 фт — временная активация до конца хода, раз до рассвета',
    'studded_collar': 'бонус получает зверь, не носитель',
    "tasha's_creeping_keelboat": 'лодка, бонус КД +1 существам внутри — не владельцу листа',
    'teeth_of_dahlver-nar': 'случайные зубы с разными эффектами имплантации (таблица), заряды у отдельных зубов',
    'the_infernal_machine_of_lum_the_mad': 'стационарная машина, случайные свойства, заклинания 1/день и реже',
    'thunderbuss': 'руна — раз в день; без свойства перезарядки — не лист',
    "tromberd's_ladle": 'волшебная еда раз в неделю — эффект для отдыха',
    'true-ice_shards': '+3 к КД только когда кинжал в второй руке (условие), бонус +3 только рапире; случайные свойства',
    'vicious_rapier_+1': '+1 только этому оружию (колонка bonus None), доп. урон на 20 — свойство оружия',
    'voidwalker_armor': 'проекция раз в день, проклятие',
    'war_horn_of_valor': 'временные эффекты после действия',
    'weird_tank': 'зарядов в тексте нет (колонка =1), перезарядка в узле воды; вызов существа',
    'whisper': 'бонус +1/+2/+3 только этому кинжалу по состоянию',
    'will_of_the_talon': '+1 только этому оружию, остальное — активации, заклинания, разумное оружие; пробуждённое состояние не включено',
    "winter's_bite": '+1 только этому оружию (уже в bonusColumn)',
    'witchlight_watch': 'заклинания, грузоподъёмность — не выражаются',
    'wraps_of_unarmed_prowess': 'бонус безоружным атакам зависит от редкости, не константа',
    'wyrmreaver_gauntlets': 'сопротивление на выбор после отдыха — не заполняется; доп. урон силовым полем безоружным ударом',
    'ythryn_mythallar': 'стационарный артефакт, без зарядов и постоянных бонусов',
}


def text(detail):
    description = detail.get("description") or []
    if isinstance(description, str):
        description = [description]
    joined = " ".join(x if isinstance(x, str) else json.dumps(x, ensure_ascii=False) for x in description)
    return re.sub(r"\s+", " ", MARKUP.sub(r"\1", html.unescape(TAG.sub(" ", joined))))


def mechanics_of(slug, name):
    mechanics = {}
    if slug in CHARGES:
        maximum, recharge, event = CHARGES[slug]
        resource = {"maxCharges": maximum}
        if recharge:
            resource["recharge"] = recharge
        if event:
            resource["rechargeEvent"] = event
        mechanics["resource"] = resource
    if slug in EFFECTS:
        changes, flags = EFFECTS[slug]
        mechanics["activation"] = "EQUIPPED"
        mechanics["activeEffects"] = [{
            "id": f"item-{slug}",
            "name": name,
            "description": "",
            "disabled": False,
            "origin": "item",
            "transfer": True,
            "duration": {"type": "permanent"},
            "changes": changes,
            "flags": flags,
        }]
    return mechanics


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", default="https://5e14.ttg.club")
    parser.add_argument("--cache", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--delay", type=float, default=1.0)
    args = parser.parse_args()
    api = Api(args.base, args.cache, False, args.delay)

    catalog = {e["url"].rsplit("/", 1)[-1]: e for e in api.post("/items/magic", {"page": 0, "size": 5000}) or []
               if (e.get("source") or {}).get("shortName") != "DMG"}
    tables = set(CHARGES) | set(EFFECTS)
    overlap = sorted(tables & set(SKIP))
    if overlap:
        sys.exit(f"И в таблицах, и в SKIP: {overlap}")
    stale = sorted((tables | set(SKIP)) - set(catalog))
    if stale:
        sys.exit(f"Нет среди предметов вне DMG: {stale}")

    records, unreviewed = [], []
    for slug in sorted(catalog):
        entry = catalog[slug]
        if slug not in tables:
            detail = api.post(entry["url"], {})
            if slug not in SKIP and (detail.get("charge") or CANDIDATE.search(text(detail))):
                unreviewed.append(slug)
            continue
        detail = api.post(entry["url"], {})
        name = detail["name"]["rus"]
        if norm(name) != norm(entry["name"]["rus"]):
            sys.exit(f"{slug}: название карточки «{name}» не совпало со списком")
        records.append({"table": "artifactes", "id": detail["id"], "name": name,
                        "mechanics": mechanics_of(slug, name)})
    if unreviewed:
        sys.exit(f"Не разобраны ({len(unreviewed)}): {unreviewed}")

    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps({
        "description": "Магические предметы вне DMG: заряды и постоянные бонусы. "
                       "Источник — gen_magic_items_sources.py",
        "records": records,
    }, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"{len(records)} записей -> {args.out}")


if __name__ == "__main__":
    main()
