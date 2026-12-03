"""Партия «эффекты особенностей классов»: боевые стили, воззвания, манёвры, тотемы, дисциплины
и прочие особенности, которые игрок выбирает (таблица options).

Эффекты двух видов, как в партиях рас и черт (gen_race_feat_effects.py):
- PERMANENT — лист применяет с момента выбора особенности («Оборона»: +1 к КД в доспехе,
  «Стрельба»: +2 к дальнобойным атакам, «Дьявольское зрение»);
- TOGGLE — `activation: {mode: "toggle"}`, лежит выключенным, включает игрок; включение тратит
  общий счётчик класса, если он указан (ци, псионические очки, кости превосходства…).

Не заполняется: то, что накладывается на предмет (инфузии изобретателя), выбор внутри
особенности («выберите тип урона»), бонус к урону (лист его не считает), владения и заклинания.

Кандидаты — особенности, в тексте которых есть похожее на эффект листа (CANDIDATE партии 9,
EXTRA партии рас и черт, ATTACK). Каждый кандидат разобран вручную: либо он в EFFECTS, либо в
SKIP с причиной. Новый неразобранный кандидат или устаревший id — ошибка. Особенности с уже
заполненными эффектами не трогаются (заливка пишет только в пустую колонку).

Формулы — только + - * с @prof, @classLevel, @level, @mod.xxx: деления в формулах листа нет.

    python -X utf8 -I gen_option_effects.py --cache <dir> --out <файл партии>
"""

import argparse
import json
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from audit import Api  # noqa: E402
from gen_class_counters import norm  # noqa: E402
from gen_feature_effects import CANDIDATE, NO_ARMOR, NO_ARMOR_NO_SHIELD  # noqa: E402,F401
from gen_magic_items import change  # noqa: E402
from gen_race_feat_effects import EXTRA, clean  # noqa: E402

ATTACK = re.compile(r"к броскам атаки|бонус\w* \+?\d|\+\d к|видеть [^.]{0,40}(тьм|темнот)|в темноте", re.I)
ANY_ARMOR = 'self.armor === "any"'
PERMANENT, TOGGLE = "permanent", "toggle"

# id особенности (o<N>) -> (название, [(вид, имя эффекта, счётчик, трата, изменения, флаги, иммунитеты к состояниям)])
EFFECTS = {
    'o39': ('Дьявольский взгляд', [(PERMANENT, 'Дьявольский взгляд', None, 1, [change('sense.darkvision', 120, 'upgrade')], [], [])]),  # ELDRITCH_INVOCATION
    'o56': ('Плащ мух', [(TOGGLE, 'Плащ мух', None, 1, [], ['skill.intimidation.advantage'], [])]),  # ELDRITCH_INVOCATION
    'o59': ('Призрачный взор', [(TOGGLE, 'Призрачный взор', None, 1, [change('sense.darkvision', 30, 'upgrade')], [], [])]),  # ELDRITCH_INVOCATION
    'o73': ('Оборона', [(PERMANENT, 'Оборона', None, 1, [change('armorClass', 1, condition=ANY_ARMOR)], [], [])]),  # FIGHTING_STYLE, FIGHTING_STYLE_PALADIN
    'o76': ('Стрельба', [(PERMANENT, 'Стрельба', None, 1, [change('attack.ranged', 2)], [], [])]),  # FIGHTING_STYLE, FIGHTING_STYLE_RANGER
    'o130': ('Сражение вслепую', [(PERMANENT, 'Сражение вслепую', None, 1, [change('sense.blindsight', 10, 'upgrade')], [], [])]),  # FIGHTING_STYLE, FIGHTING_STYLE_PALADIN
    'o149': ('Облачная руна', [(PERMANENT, 'Облачная руна', None, 1, [], ['skill.sleightOfHand.advantage', 'skill.deception.advantage'], [])]),  # RUNE
    'o151': ('Руна льда', [(PERMANENT, 'Руна льда', None, 1, [], ['skill.animalHandling.advantage', 'skill.intimidation.advantage'], []), (TOGGLE, 'Руна льда: стойкость', None, 1, [change('save.strength', 2), change('save.constitution', 2)], [], [])]),  # RUNE
    'o152': ('Каменная руна', [(PERMANENT, 'Каменная руна', None, 1, [change('sense.darkvision', 120, 'upgrade')], ['skill.insight.advantage'], [])]),  # RUNE
    'o153': ('Руна холмов', [(PERMANENT, 'Руна холмов', None, 1, [], ['resistance.poison'], []), (TOGGLE, 'Руна холмов: стойкость', None, 1, [], ['resistance.bludgeoning', 'resistance.piercing', 'resistance.slashing'], [])]),  # RUNE
    'o154': ('Руна бури', [(PERMANENT, 'Руна бури', None, 1, [], ['skill.arcana.advantage'], [])]),  # RUNE
    'o168': ('Знания', [(TOGGLE, 'Мутаген: знания', None, 1, [], ['abilityCheck.advantage.intelligence', 'abilityCheck.disadvantage.charisma'], [])]),  # MUTAGEN
    'o169': ('Мобильность', [(TOGGLE, 'Мутаген: мобильность', None, 1, [], [], ['grappled', 'restrained'])]),  # MUTAGEN
    'o171': ('Непроницаемость', [(TOGGLE, 'Мутаген: непроницаемость', None, 1, [], ['resistance.piercing', 'vulnerability.slashing'], [])]),  # MUTAGEN
    'o172': ('Неуязвимость', [(TOGGLE, 'Мутаген: неуязвимость', None, 1, [], ['resistance.bludgeoning', 'vulnerability.piercing'], [])]),  # MUTAGEN
    'o173': ('Ночное видение', [(TOGGLE, 'Мутаген: ночное видение', None, 1, [change('sense.darkvision', 60, 'upgrade')], [], [])]),  # MUTAGEN
    'o180': ('Эфирность', [(TOGGLE, 'Мутаген: эфирность', None, 1, [change('movement.fly', 20, 'upgrade')], ['abilityCheck.disadvantage.strength', 'abilityCheck.disadvantage.dexterity'], [])]),  # MUTAGEN
    'o229': ('Грубая сила', [(TOGGLE, 'Грубая сила: психофокус', None, 1, [], ['skill.athletics.advantage'], [])]),  # BONUS_DISCIPLINES
    'o230': ('Едкий метаболизм', [(TOGGLE, 'Едкий метаболизм: психофокус', None, 1, [], ['resistance.acid', 'resistance.poison'], [])]),  # BONUS_DISCIPLINES
    'o231': ('Железная стойкость', [(TOGGLE, 'Железная стойкость: психофокус', None, 1, [change('armorClass', 1)], [], [])]),  # BONUS_DISCIPLINES
    'o232': ('Звериная форма', [(TOGGLE, 'Звериная форма: психофокус', None, 1, [], ['skill.animalHandling.advantage'], []), (TOGGLE, 'Обострённые чувства', 'psi-points', 2, [], ['skill.perception.advantage'], []), (TOGGLE, 'Толстая кожа', 'psi-points', 2, [change('armorClass', 2)], [], [])]),  # BONUS_DISCIPLINES
    'o233': ('Крепость интеллекта', [(TOGGLE, 'Крепость интеллекта: психофокус', None, 1, [], ['resistance.psychic'], [])]),  # BONUS_DISCIPLINES
    'o235': ('Мастерство воздуха', [(TOGGLE, 'Создание ветра', 'psi-points', 5, [change('movement.fly', 60, 'upgrade')], [], []), (TOGGLE, 'Туманная форма', 'psi-points', 6, [], ['resistance.bludgeoning', 'resistance.piercing', 'resistance.slashing'], [])]),  # BONUS_DISCIPLINES
    'o236': ('Мастерство леса и земли', [(TOGGLE, 'Мастерство леса и земли: психофокус', None, 1, [change('armorClass', 1)], [], []), (TOGGLE, 'Бронированная форма', 'psi-points', 6, [], ['resistance.bludgeoning', 'resistance.piercing', 'resistance.slashing'], [])]),  # BONUS_DISCIPLINES
    'o237': ('Мастерство льда', [(TOGGLE, 'Мастерство льда: психофокус', None, 1, [], ['resistance.cold'], [])]),  # BONUS_DISCIPLINES
    'o238': ('Мастерство огня', [(TOGGLE, 'Мастерство огня: психофокус', None, 1, [], ['resistance.fire'], [])]),  # BONUS_DISCIPLINES
    'o241': ('Мастерство силы', [(TOGGLE, 'Инерциальная броня', 'psi-points', 1, [change('armorClass', '14+@mod.dex', 'upgrade', condition=NO_ARMOR)], ['resistance.force'], [])]),  # BONUS_DISCIPLINES
    'o243': ('Пик отчаяния', [(TOGGLE, 'Пик отчаяния: психофокус', None, 1, [], ['skill.intimidation.advantage'], [])]),  # BONUS_DISCIPLINES
    'o248': ('Покров страха', [(TOGGLE, 'Покров страха: психофокус', None, 1, [], ['skill.intimidation.advantage'], [])]),  # BONUS_DISCIPLINES
    'o249': ('Покров умиротворения', [(TOGGLE, 'Покров умиротворения: психофокус', None, 1, [], ['skill.persuasion.advantage'], [])]),  # BONUS_DISCIPLINES
    'o250': ('Покров ярости', [(TOGGLE, 'Покров ярости: психофокус', None, 1, [change('movement.walk', 5)], [], [])]),  # BONUS_DISCIPLINES
    'o251': ('Предвидение', [(TOGGLE, 'Предвидение: психофокус', None, 1, [], ['initiative.advantage'], []), (TOGGLE, 'Чувство опасности', 'psi-points', 5, [change('initiative', 10)], [], [])]),  # BONUS_DISCIPLINES
    'o252': ('Проворство', [(TOGGLE, 'Проворство: психофокус', None, 1, [change('movement.walk', 10)], [], [])]),  # BONUS_DISCIPLINES
    'o257': ('Психические иллюзии', [(TOGGLE, 'Психические иллюзии: психофокус', None, 1, [], ['skill.deception.advantage'], [])]),  # BONUS_DISCIPLINES
    'o258': ('Психический сбой', [(TOGGLE, 'Психический сбой: психофокус', None, 1, [], ['skill.deception.advantage'], [])]),  # BONUS_DISCIPLINES
    'o262': ('Странствующий хамелеон', [(TOGGLE, 'Странствующий хамелеон: психофокус', None, 1, [], ['skill.stealth.advantage'], [])]),  # BONUS_DISCIPLINES
    'o264': ('Третий глаз', [(TOGGLE, 'Третий глаз: психофокус', None, 1, [change('sense.darkvision', 60, 'upgrade')], [], []), (TOGGLE, 'Чувство вибрации', 'psi-points', 2, [change('sense.tremorsense', 30, 'upgrade')], [], []), (TOGGLE, 'Внимательный взгляд', 'psi-points', 2, [], ['abilityCheck.advantage.wisdom'], []), (TOGGLE, 'Истинное зрение', 'psi-points', 5, [change('sense.truesight', 30, 'upgrade')], [], [])]),  # BONUS_DISCIPLINES
    'o265': ('Уменьшение', [(TOGGLE, 'Уменьшение: психофокус', None, 1, [], ['skill.stealth.advantage'], []), (TOGGLE, 'Миниатюрная форма', 'psi-points', 2, [change('skill.stealth', 5)], [], []), (TOGGLE, 'Микроскопическая форма', 'psi-points', 7, [change('skill.stealth', 10), change('armorClass', 5)], [], [])]),  # BONUS_DISCIPLINES
    'o280': ('Адепт коагуляции', [(PERMANENT, 'Адепт коагуляции', None, 1, [change('hitPoints.max', '@classLevel+@mod.con')], [], [])]),  # DISCOVERIES
    'o314': ('Тотем горы', [(PERMANENT, 'Тотем горы', None, 1, [change('armorClass', '13+@mod.con', 'upgrade', condition=NO_ARMOR_NO_SHIELD)], [], [])]),  # TOTEMS
    'o318': ('Тотем дождей', [(PERMANENT, 'Тотем дождей', None, 1, [], ['resistance.acid', 'resistance.poison'], [])]),  # TOTEMS
    'o319': ('Тотем сумерек', [(PERMANENT, 'Тотем сумерек', None, 1, [change('sense.darkvision', 120, 'upgrade')], [], [])]),  # TOTEMS
    'o396': ('Пустое тело', [(TOGGLE, 'Пустое тело', 'ki', 4, [], ['resistance.slashing', 'resistance.piercing', 'resistance.bludgeoning', 'resistance.fire', 'resistance.cold', 'resistance.lightning', 'resistance.thunder', 'resistance.poison', 'resistance.acid', 'resistance.necrotic', 'resistance.radiant', 'resistance.psychic'], [])]),  # SIGNATURE_TECHNIQUES
    'o440': ('Героическая концентрация', [(TOGGLE, 'Героическая концентрация', 'maneuver-dice', 1, [change('armorClass', 2)], ['save.advantage.dexterity'], [])]),  # MARTIAL_EXPLOITS
}

# Кандидаты без эффекта: id -> почему
SKIP = {
    'o1': 'эффект на цель',  # ARCANE_SHOT: Изгоняющая стрела
    'o3': 'урон по цели',  # ARCANE_SHOT: Взрывная стрела
    'o7': 'урон/эффект на цель',  # ARCANE_SHOT: Ищущая стрела
    'o9': 'короче минуты',  # MANEUVER: Активное уклонение
    'o13': 'короче минуты',  # MANEUVER: Атака с финтом
    'o17': 'урон/эффект на цель',  # MANEUVER: Отвлекающий удар
    'o34': 'телепатия с фамильяром не выражается',  # ELDRITCH_INVOCATION: Глас цепного мастера
    'o37': 'скорость плавания равна ходьбе не выражается',  # ELDRITCH_INVOCATION: Дар глубин
    'o48': 'урон, трата ячейки — не эффект листа',  # ELDRITCH_INVOCATION: Мистическая кара
    'o54': 'короче минуты (до перемещения/действия)',  # ELDRITCH_INVOCATION: Один среди теней
    'o71': 'бонус к урону не считается',  # FIGHTING_STYLE, FIGHTING_STYLE_ALT_FIGHTER: Дуэлянт
    'o79': 'на предмет',  # ARTIFICER_INFUSION: Возвращающееся оружие
    'o84': 'на предмет',  # ARTIFICER_INFUSION: Отталкивающий щит
    'o85': 'на предмет',  # ARTIFICER_INFUSION: Копия магического предмета
    'o86': 'на предмет',  # ARTIFICER_INFUSION: Излучающее свет оружие
    'o87': 'на предмет',  # ARTIFICER_INFUSION: Повторный выстрел
    'o88': 'создание существа',  # ARTIFICER_INFUSION: Слуга-гомункул
    'o89': 'на предмет',  # ARTIFICER_INFUSION: Улучшенная защита
    'o90': 'на предмет',  # ARTIFICER_INFUSION: Улучшенная магическая фокусировка
    'o91': 'на предмет',  # ARTIFICER_INFUSION: Улучшенное оружие
    'o92': 'на предмет',  # ARTIFICER_INFUSION: Шлем осведомлённости
    'o110': 'на предмет',  # ARTIFICER_INFUSION: Возвращающееся оружие
    'o112': 'на предмет',  # ARTIFICER_INFUSION: Доспех сопротивления
    'o115': 'добавление кости к броску',  # MANEUVER: Засада
    'o117': 'короче минуты',  # MANEUVER: Заманить и поменяться
    'o122': 'преимущество только на концентрацию',  # ELDRITCH_INVOCATION: Мистический разум
    'o125': 'эффект на фамильяра',  # ELDRITCH_INVOCATION: Дар мастера цепи
    'o129': 'на предмет',  # ARTIFICER_INFUSION: Импульсная магическая броня
    'o134': 'боевой приём и кость превосходства — ресурсы/выбор',  # FIGHTING_STYLE: Превосходная техника
    'o146': 'оружие договора',  # BONE: Договор клинка
    'o157': 'только урон',  # FIGHTING_STYLE, FIGHTING_STYLE_ALT_FIGHTER: Сражение метательным оружием
    'o158': 'эффект на других',  # BLOOD_CURSE: Проклятье взаимного страдания
    'o159': 'короче минуты',  # BLOOD_CURSE: Проклятье метки
    'o160': 'реакция на одно заклинание, короче минуты',  # BLOOD_CURSE: Проклятье отражающего обряда
    'o165': 'реакция, эффект на других',  # BLOOD_CURSE: Проклятье слепоты
    'o170': 'увеличение характеристики не заполняется',  # MUTAGEN: Мощь
    'o174': 'зависит от уровня мутации — не выражается',  # MUTAGEN: Осторожность
    'o175': 'увеличение характеристики не заполняется',  # MUTAGEN: Проворство
    'o176': 'растёт ступенями (+10, с 15 уровня +15)',  # MUTAGEN: Скорость
    'o177': 'увеличение характеристики не заполняется',  # MUTAGEN: Сообразительность
    'o181': 'эффект на других',  # BLOOD_CURSE: Проклятье беспокойства
    'o182': 'эффект на других',  # BLOOD_CURSE: Проклятье воя
    'o184': 'короче минуты',  # BLOOD_CURSE: Проклятье пожирания души
    'o190': 'навыки не заполняются; преимущество только против очарованных',  # —: Светоч Сайфона
    'o193': 'оружие договора, условные эффекты',  # —: Коготь Акамара
    'o194': 'нет заданной длительности; преимущество Запугивания с помехой других проверок Харизмы не выражается',  # —: Плащ Вельзевула
    'o195': 'оружие договора, условные эффекты',  # —: Несущий проклятия
    'o202': 'оружие договора, условные эффекты',  # —: Булава Диспатера
    'o203': 'оружие договора, условные эффекты',  # —: Лунный лук
    'o224': 'формула бомбы, не лист',  # BOMB_FORMULA: Ударная бомба
    'o226': 'психофокус и эффекты на других или короче минуты; выбор типа урона',  # BONUS_DISCIPLINES: Адаптивное тело
    'o227': 'психофокус/траты пси-очков, условно; эффекты кратки или на других',  # BONUS_DISCIPLINES: Видение ауры
    'o234': 'скорость плавания равна ходьбе — не выражается; остальное на цели/мгновенное',  # BONUS_DISCIPLINES: Мастерство воды
    'o239': 'психофокус без явной длительности; сопротивление электричеству не включено, не точно определён срок',  # BONUS_DISCIPLINES: Мастерство погоды
    'o240': 'устранение помехи в темноте не выражается',  # BONUS_DISCIPLINES: Мастерство света и тьмы
    'o242': 'эффект на врагов',  # BONUS_DISCIPLINES: Пик отвращения
    'o244': 'эффекты на других',  # BONUS_DISCIPLINES: Пик ярости
    'o245': 'психофокус без длительности; эффекты на других',  # BONUS_DISCIPLINES: Покров благоговения
    'o246': 'эффекты на союзников',  # BONUS_DISCIPLINES: Покров командования
    'o247': 'преимущество против испуга — только notes; ауры для союзников',  # BONUS_DISCIPLINES: Покров отваги
    'o254': 'смена типа урона оружия не выражается; усиление на оружие',  # BONUS_DISCIPLINES: Псионическое оружие
    'o255': 'бонус к урону не считается',  # BONUS_DISCIPLINES: Психическая атака
    'o256': 'ничего для листа (ощущение лжи при телепатии не выражается)',  # BONUS_DISCIPLINES: Психическая инквизиция
    'o259': 'кратковременное +10 к скорости после телепортации',  # BONUS_DISCIPLINES: Странствование
    'o260': 'условное по дальнобойному оружию, снятие помехи не выражается',  # BONUS_DISCIPLINES: Странствующая стрела
    'o261': 'выбор навыка/инструмента/языка; остальное не для листа',  # BONUS_DISCIPLINES: Странствующий разум
    'o263': 'ничего для листа',  # BONUS_DISCIPLINES: Телепатическая связь
    'o271': 'до конца хода, короче минуты',  # PSIONIC_TALANT: Легкая поступь
    'o272': 'не даёт эффектов листу',  # PSIONIC_TALANT: Слияние с разумом
    'o273': 'действие, урон цели',  # PSIONIC_TALANT: Ментальный удар
    'o279': 'действие, урон цели',  # PSIONIC_TALANT: Психический молот
    'o293': 'эффект на союзников',  # DISCOVERIES: Обогащённая сыворотка
    'o301': 'касается слизи, не персонажа',  # DISCOVERIES: Слизневый наездник
    'o303': 'гомункул, не лист',  # DISCOVERIES: Создание гомункула
    'o310': 'преимущество только на зрение — условное; владение навыком уже есть на листе',  # TOTEMS: Тотем орла
    'o313': 'владение навыком не заполняется; преимущество только в природной среде',  # TOTEMS: Тотем гончей
    'o315': 'владение навыком не заполняется; преимущество только в природной среде',  # TOTEMS: Тотем пантеры
    'o316': 'условное преимущество, дыхание не выражается',  # TOTEMS: Тотем пруда
    'o317': 'не выражается',  # TOTEMS: Тотем трясины
    'o322': 'растёт ступенями',  # TOTEMS: Тотем ветров
    'o330': 'действие, эффект на других',  # TOTEMS: Тотем болота
    'o333': 'раз в ход, условие',  # TOTEMS: Тотем охоты
    'o335': 'скорость плавания равна скорости ходьбы не выражается; дыхание под водой не выражается',  # TOTEMS: Тотем реки
    'o336': 'условие касания земли не выражается',  # TOTEMS: Тотем пещеры
    'o342': 'сопротивление урону от заклинаний не выражается',  # TOTEMS: Тотем затмения
    'o345': 'скорость полёта равна скорости ходьбы не выражается',  # TOTEMS: Тотем неба
    'o347': 'спутник-сокол, не лист',  # ACADEMIC_DISCIPLINES: Соколиная охота
    'o348': 'владение оружием не заполняется; реакция',  # ACADEMIC_DISCIPLINES: Фехтование
    'o355': 'условное преимущество',  # ACADEMIC_DISCIPLINES: Традиции
    'o356': 'условное преимущество',  # ACADEMIC_DISCIPLINES: Сельское хозяйство
    'o358': 'владение навыком не заполняется; условное преимущество',  # ACADEMIC_DISCIPLINES: Конный спорт
    'o366': 'бонусное действие, временные хиты не выражаются',  # SIGNATURE_TECHNIQUES: Духовная броня
    'o372': 'трата ци, эффект на цель',  # SIGNATURE_TECHNIQUES: Усиленный удар
    'o374': 'внутри особенности выбор боевого стиля',  # SIGNATURE_TECHNIQUES: Адепт боевого стиля
    'o384': 'слепое зрение растёт ступенями',  # SIGNATURE_TECHNIQUES: Аура обнаружения
    'o393': 'трата ци, эффект на цель',  # SIGNATURE_TECHNIQUES: Изгоняющий удар
    'o394': 'иммунитет к эффектам, не выражается',  # SIGNATURE_TECHNIQUES: Мистическая целостность
    'o414': 'добавление кости к броску',  # MARTIAL_EXPLOITS: Лёгкий шаг
    'o418': 'реакция, кратко, условие оружия',  # MARTIAL_EXPLOITS: Ответная атака
    'o430': 'до начала следующего хода',  # MARTIAL_EXPLOITS: Защитная стойка
    'o436': 'эффект на цель',  # MARTIAL_EXPLOITS: Раздирающий удар
    'o439': 'эффект на цель',  # MARTIAL_EXPLOITS: Дезориентирующий удар
    'o441': 'скорость от мод. Силы с минимумом 5 не выражается; остальное не выражается',  # MARTIAL_EXPLOITS: Мифический атлетизм
    'o453': 'эффект на другого существа',  # —: Неожиданная атака
    'o456': 'эффект на союзника',  # —: Приказ о защите
    'o458': 'эффект на цель',  # MARTIAL_EXPLOITS: Арестирующий удар
    'o464': 'условие по оружию',  # FIGHTING_STYLE_ALT_FIGHTER: Классическое фехтование
    'o465': 'условие доспех или щит не выражается одним условием',  # FIGHTING_STYLE_ALT_FIGHTER: Оборонительная позиция
    'o466': 'условие по оружию, урон не считается',  # FIGHTING_STYLE_ALT_FIGHTER: Сильный лучник
    'o468': 'условие по оружию',  # FIGHTING_STYLE_ALT_FIGHTER: Сражение в лёгком весе
    'o477': 'кратко/на другое существо',  # MARTIAL_EXPLOITS: Рокировка
    'o489': 'эффект на цель',  # MARTIAL_EXPLOITS: Громоподобный удар
    'o493': 'реакция, эффект на других',  # MARTIAL_EXPLOITS: Дерзкое спасение
    'o496': 'эффект на других',  # MARTIAL_EXPLOITS: Вдохновляющая речь
    'o497': 'наёмник',  # MARTIAL_EXPLOITS: Нанять наемника
    'o502': 'эффект на цель',  # MARTIAL_EXPLOITS: Изгоняющий удар
    'o504': 'бонус к спасброскам броском кости, временные хиты и преимущество на атаки оружием не выражаются',  # MARTIAL_EXPLOITS: Мистическая концентрация
    'o505': 'эффект на цель',  # MARTIAL_EXPLOITS: Срубающий головы удар
}


def catalog(api):
    """Особенности классов: id -> (название, текст, эффекты заполнены)."""
    result = {}
    for option in api.post("/options", {"page": 0, "size": 5000}):
        detail = api.post(option["url"], {})
        if not detail:
            sys.exit(f"Нет карточки {option['url']}")
        result[f"o{detail['id']}"] = (
            detail["name"]["rus"], clean(detail.get("description")), bool(detail.get("activeEffects")))
    return result


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", default="https://5e14.ttg.club")
    parser.add_argument("--cache", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--delay", type=float, default=1.2)
    args = parser.parse_args()
    entries = catalog(Api(args.base, args.cache, False, args.delay))

    overlap = sorted(set(EFFECTS) & set(SKIP))
    if overlap:
        sys.exit(f"И в EFFECTS, и в SKIP: {overlap}")
    stale = sorted((set(EFFECTS) | set(SKIP)) - set(entries))
    if stale:
        sys.exit(f"Нет таких особенностей: {stale}")
    filled = sorted(i for i in EFFECTS if entries[i][2])
    if filled:
        sys.exit(f"Эффекты уже заполнены: {filled}")
    unreviewed = sorted(i for i, (_, body, has) in entries.items()
                        if i not in EFFECTS and i not in SKIP and not has
                        and (CANDIDATE.search(body) or EXTRA.search(body) or ATTACK.search(body)))
    if unreviewed:
        sys.exit(f"Не разобраны ({len(unreviewed)}): {unreviewed}")

    records = []
    for entry_id in sorted(EFFECTS, key=lambda i: int(i[1:])):
        name = entries[entry_id][0]
        name_check, effects = EFFECTS[entry_id]
        if norm(name) != norm(name_check):
            sys.exit(f"{entry_id}: название «{name}» не совпало с таблицей «{name_check}»")
        active = []
        for index, (kind, label, counter, amount, changes, flags, immunities) in enumerate(effects, 1):
            if kind not in (PERMANENT, TOGGLE):
                sys.exit(f"{entry_id}: вид эффекта {kind}")
            if not (changes or flags or immunities):
                sys.exit(f"{entry_id}: пустой эффект")
            if counter and kind != TOGGLE:
                sys.exit(f"{entry_id}: счётчик у постоянного эффекта")
            effect = {
                "id": f"option-{entry_id[1:]}" + (f"-{index}" if len(effects) > 1 else ""),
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
        records.append({"table": "options", "id": int(entry_id[1:]), "name": name, "activeEffects": active})

    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps({
        "description": "Эффекты особенностей классов: боевые стили, воззвания, манёвры, дисциплины. "
                       "Источник — gen_option_effects.py",
        "records": records,
    }, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"{len(records)} записей -> {args.out}")


if __name__ == "__main__":
    main()
