--liquibase formatted sql

-- Сколько вариантов умения выбирает персонаж и как их число растёт с уровнем класса (choice списка в
-- option_lists, FeatureOptionsChoice): боевые стили, воззвания, метамагия, манёвры, инфузии. Поле
-- появилось в 0048, но не заполнялось, и лист персонажа эти варианты не спрашивал.
--
-- Числа — из текста умений и колонок «Известные …» таблиц классов; count — на уровне самого умения,
-- scaling — сколько всего к уровню. Заполняется только пустой выбор: настроенное в мастерской остаётся.
-- «Дикий облик» друида не заполняется: формы ограничены показателем опасности, а не выбором из списка.
-- У списков без вариантов (DEGREE_EXPLOITS, FIGHTING_STYLE_BLOODHANTER, PHILOSOPHICAL_SCHOOL) лист
-- начнёт спрашивать выбор, когда варианты добавят в мастерской.
-- Откат снимает только те настройки, что совпадают с залитыми.

--changeset mechanics-data:0085-hero_class_traits-option-choices
update hero_class_traits t
set option_lists = (
    select jsonb_agg(
        case when l.list ->> 'type' = c.type and coalesce(l.list -> 'choice', 'null'::jsonb) = 'null'::jsonb
            then jsonb_set(l.list, '{choice}', c.choice) else l.list end
        order by l.position)
    from jsonb_array_elements(t.option_lists) with ordinality l(list, position))
from (values
    -- Воин: Боевой стиль
    (84, 'FIGHTING_STYLE', '{"label": null, "count": 1, "scaling": []}'::jsonb),
    -- Паладин: Боевой стиль
    (40, 'FIGHTING_STYLE_PALADIN', '{"label": null, "count": 1, "scaling": []}'::jsonb),
    -- Следопыт: Боевой стиль
    (53, 'FIGHTING_STYLE_RANGER', '{"label": null, "count": 1, "scaling": []}'::jsonb),
    -- Чародей: Метамагия
    (67, 'METAMAGIC', '{"label": null, "count": 2, "scaling": [{"level": 10, "count": 3}, {"level": 17, "count": 4}]}'::jsonb),
    -- Колдун: Таинственные воззвания
    (33, 'ELDRITCH_INVOCATION', '{"label": null, "count": 2, "scaling": [{"level": 5, "count": 3}, {"level": 7, "count": 4}, {"level": 9, "count": 5}, {"level": 12, "count": 6}, {"level": 15, "count": 7}, {"level": 18, "count": 8}]}'::jsonb),
    -- Колдун: Предмет договора
    (34, 'BONE', '{"label": null, "count": 1, "scaling": []}'::jsonb),
    -- Изобретатель: Инфузирование предметов
    (264, 'ARTIFICER_INFUSION', '{"label": null, "count": 4, "scaling": [{"level": 6, "count": 6}, {"level": 10, "count": 8}, {"level": 14, "count": 10}, {"level": 18, "count": 12}]}'::jsonb),
    -- Кровавый охотник: Проклятая кровь
    (309, 'BLOOD_CURSE', '{"label": null, "count": 1, "scaling": [{"level": 6, "count": 2}, {"level": 10, "count": 3}, {"level": 14, "count": 4}, {"level": 18, "count": 5}]}'::jsonb),
    -- Кровавый охотник: Боевой стиль
    (308, 'FIGHTING_STYLE_BLOODHANTER', '{"label": null, "count": 1, "scaling": []}'::jsonb),
    -- Алхимик: Формулы бомб
    (410, 'BOMB_FORMULA', '{"label": null, "count": 3, "scaling": [{"level": 5, "count": 4}, {"level": 7, "count": 5}, {"level": 9, "count": 6}, {"level": 11, "count": 7}, {"level": 13, "count": 8}, {"level": 15, "count": 9}, {"level": 17, "count": 10}, {"level": 19, "count": 11}]}'::jsonb),
    -- Алхимик: Открытия
    (416, 'DISCOVERIES', '{"label": null, "count": 2, "scaling": [{"level": 6, "count": 3}, {"level": 9, "count": 4}, {"level": 13, "count": 5}, {"level": 17, "count": 6}]}'::jsonb),
    -- Савант: Научные исследования
    (452, 'ACADEMIC_DISCIPLINES', '{"label": null, "count": 2, "scaling": [{"level": 4, "count": 3}, {"level": 8, "count": 4}, {"level": 12, "count": 5}, {"level": 16, "count": 6}]}'::jsonb),
    -- Шаман: Тотемы
    (474, 'TOTEMS', '{"label": null, "count": 2, "scaling": [{"level": 4, "count": 3}, {"level": 6, "count": 4}, {"level": 9, "count": 5}, {"level": 12, "count": 6}, {"level": 15, "count": 7}, {"level": 18, "count": 8}]}'::jsonb),
    -- Альтернативный воин: Боевой стиль
    (534, 'FIGHTING_STYLE_ALT_FIGHTER', '{"label": null, "count": 1, "scaling": []}'::jsonb),
    -- Альтернативный воин: Боевые приёмы
    (536, 'MARTIAL_EXPLOITS', '{"label": null, "count": 2, "scaling": [{"level": 3, "count": 3}, {"level": 5, "count": 4}, {"level": 7, "count": 5}, {"level": 9, "count": 6}, {"level": 11, "count": 7}, {"level": 13, "count": 8}, {"level": 15, "count": 9}, {"level": 17, "count": 10}]}'::jsonb),
    -- Альтернативный варвар: Дикие приёмы
    (636, 'SAVAGE_EXPLOITS', '{"label": null, "count": 2, "scaling": [{"level": 5, "count": 3}, {"level": 7, "count": 4}, {"level": 9, "count": 5}, {"level": 11, "count": 6}, {"level": 13, "count": 7}, {"level": 17, "count": 8}]}'::jsonb),
    -- Альтернативный плут: Коварные приёмы
    (661, 'DEGREE_EXPLOITS', '{"label": null, "count": 2, "scaling": [{"level": 5, "count": 3}, {"level": 7, "count": 4}, {"level": 9, "count": 5}, {"level": 11, "count": 6}, {"level": 13, "count": 7}, {"level": 17, "count": 8}]}'::jsonb)
) as c(id, type, choice)
where t.id = c.id
  and exists (
    select 1
    from jsonb_array_elements(t.option_lists) l(list)
    where l.list ->> 'type' = c.type and coalesce(l.list -> 'choice', 'null'::jsonb) = 'null'::jsonb);
--rollback update hero_class_traits t set option_lists = (select jsonb_agg(case when l.list ->> 'type' = c.type and l.list -> 'choice' = c.choice then jsonb_set(l.list, '{choice}', 'null'::jsonb) else l.list end order by l.position) from jsonb_array_elements(t.option_lists) with ordinality l(list, position)) from (values (84, 'FIGHTING_STYLE', '{"label": null, "count": 1, "scaling": []}'::jsonb), (40, 'FIGHTING_STYLE_PALADIN', '{"label": null, "count": 1, "scaling": []}'::jsonb), (53, 'FIGHTING_STYLE_RANGER', '{"label": null, "count": 1, "scaling": []}'::jsonb), (67, 'METAMAGIC', '{"label": null, "count": 2, "scaling": [{"level": 10, "count": 3}, {"level": 17, "count": 4}]}'::jsonb), (33, 'ELDRITCH_INVOCATION', '{"label": null, "count": 2, "scaling": [{"level": 5, "count": 3}, {"level": 7, "count": 4}, {"level": 9, "count": 5}, {"level": 12, "count": 6}, {"level": 15, "count": 7}, {"level": 18, "count": 8}]}'::jsonb), (34, 'BONE', '{"label": null, "count": 1, "scaling": []}'::jsonb), (264, 'ARTIFICER_INFUSION', '{"label": null, "count": 4, "scaling": [{"level": 6, "count": 6}, {"level": 10, "count": 8}, {"level": 14, "count": 10}, {"level": 18, "count": 12}]}'::jsonb), (309, 'BLOOD_CURSE', '{"label": null, "count": 1, "scaling": [{"level": 6, "count": 2}, {"level": 10, "count": 3}, {"level": 14, "count": 4}, {"level": 18, "count": 5}]}'::jsonb), (308, 'FIGHTING_STYLE_BLOODHANTER', '{"label": null, "count": 1, "scaling": []}'::jsonb), (410, 'BOMB_FORMULA', '{"label": null, "count": 3, "scaling": [{"level": 5, "count": 4}, {"level": 7, "count": 5}, {"level": 9, "count": 6}, {"level": 11, "count": 7}, {"level": 13, "count": 8}, {"level": 15, "count": 9}, {"level": 17, "count": 10}, {"level": 19, "count": 11}]}'::jsonb), (416, 'DISCOVERIES', '{"label": null, "count": 2, "scaling": [{"level": 6, "count": 3}, {"level": 9, "count": 4}, {"level": 13, "count": 5}, {"level": 17, "count": 6}]}'::jsonb), (452, 'ACADEMIC_DISCIPLINES', '{"label": null, "count": 2, "scaling": [{"level": 4, "count": 3}, {"level": 8, "count": 4}, {"level": 12, "count": 5}, {"level": 16, "count": 6}]}'::jsonb), (474, 'TOTEMS', '{"label": null, "count": 2, "scaling": [{"level": 4, "count": 3}, {"level": 6, "count": 4}, {"level": 9, "count": 5}, {"level": 12, "count": 6}, {"level": 15, "count": 7}, {"level": 18, "count": 8}]}'::jsonb), (534, 'FIGHTING_STYLE_ALT_FIGHTER', '{"label": null, "count": 1, "scaling": []}'::jsonb), (536, 'MARTIAL_EXPLOITS', '{"label": null, "count": 2, "scaling": [{"level": 3, "count": 3}, {"level": 5, "count": 4}, {"level": 7, "count": 5}, {"level": 9, "count": 6}, {"level": 11, "count": 7}, {"level": 13, "count": 8}, {"level": 15, "count": 9}, {"level": 17, "count": 10}]}'::jsonb), (636, 'SAVAGE_EXPLOITS', '{"label": null, "count": 2, "scaling": [{"level": 5, "count": 3}, {"level": 7, "count": 4}, {"level": 9, "count": 5}, {"level": 11, "count": 6}, {"level": 13, "count": 7}, {"level": 17, "count": 8}]}'::jsonb), (661, 'DEGREE_EXPLOITS', '{"label": null, "count": 2, "scaling": [{"level": 5, "count": 3}, {"level": 7, "count": 4}, {"level": 9, "count": 5}, {"level": 11, "count": 6}, {"level": 13, "count": 7}, {"level": 17, "count": 8}]}'::jsonb)) as c(id, type, choice) where t.id = c.id and exists (select 1 from jsonb_array_elements(t.option_lists) l(list) where l.list ->> 'type' = c.type and l.list -> 'choice' = c.choice);

--changeset mechanics-data:0085-hero_class_feats-option-choices
update hero_class_feats t
set option_lists = (
    select jsonb_agg(
        case when l.list ->> 'type' = c.type and coalesce(l.list -> 'choice', 'null'::jsonb) = 'null'::jsonb
            then jsonb_set(l.list, '{choice}', c.choice) else l.list end
        order by l.position)
    from jsonb_array_elements(t.option_lists) with ordinality l(list, position))
from (values
    -- Коллегия мечей: Боевой стиль
    (31, 'FIGHTING_STYLE_BARD', '{"label": null, "count": 1, "scaling": []}'::jsonb),
    -- Мастер боевых искусств: Боевое превосходство
    (116, 'MANEUVER', '{"label": null, "count": 3, "scaling": [{"level": 7, "count": 5}, {"level": 10, "count": 7}, {"level": 15, "count": 9}]}'::jsonb),
    -- Мистический лучник: Магический выстрел
    (141, 'ARCANE_SHOT', '{"label": null, "count": 2, "scaling": [{"level": 7, "count": 3}, {"level": 10, "count": 4}, {"level": 15, "count": 5}, {"level": 18, "count": 6}]}'::jsonb),
    -- Путь четырёх стихий: Адепт стихий
    (160, 'ELEMENTAL_DISCIPLINE', '{"label": "Стихийные практики (одна из них — Родство со стихией)", "count": 2, "scaling": [{"level": 6, "count": 3}, {"level": 11, "count": 4}, {"level": 17, "count": 5}]}'::jsonb),
    -- Рунический рыцарь: Резчик рун
    (708, 'RUNE', '{"label": null, "count": 2, "scaling": [{"level": 7, "count": 3}, {"level": 10, "count": 4}, {"level": 15, "count": 5}]}'::jsonb),
    -- Академия философа: Философская школа
    (977, 'PHILOSOPHICAL_SCHOOL', '{"label": null, "count": 1, "scaling": []}'::jsonb)
) as c(id, type, choice)
where t.id = c.id
  and exists (
    select 1
    from jsonb_array_elements(t.option_lists) l(list)
    where l.list ->> 'type' = c.type and coalesce(l.list -> 'choice', 'null'::jsonb) = 'null'::jsonb);
--rollback update hero_class_feats t set option_lists = (select jsonb_agg(case when l.list ->> 'type' = c.type and l.list -> 'choice' = c.choice then jsonb_set(l.list, '{choice}', 'null'::jsonb) else l.list end order by l.position) from jsonb_array_elements(t.option_lists) with ordinality l(list, position)) from (values (31, 'FIGHTING_STYLE_BARD', '{"label": null, "count": 1, "scaling": []}'::jsonb), (116, 'MANEUVER', '{"label": null, "count": 3, "scaling": [{"level": 7, "count": 5}, {"level": 10, "count": 7}, {"level": 15, "count": 9}]}'::jsonb), (141, 'ARCANE_SHOT', '{"label": null, "count": 2, "scaling": [{"level": 7, "count": 3}, {"level": 10, "count": 4}, {"level": 15, "count": 5}, {"level": 18, "count": 6}]}'::jsonb), (160, 'ELEMENTAL_DISCIPLINE', '{"label": "Стихийные практики (одна из них — Родство со стихией)", "count": 2, "scaling": [{"level": 6, "count": 3}, {"level": 11, "count": 4}, {"level": 17, "count": 5}]}'::jsonb), (708, 'RUNE', '{"label": null, "count": 2, "scaling": [{"level": 7, "count": 3}, {"level": 10, "count": 4}, {"level": 15, "count": 5}]}'::jsonb), (977, 'PHILOSOPHICAL_SCHOOL', '{"label": null, "count": 1, "scaling": []}'::jsonb)) as c(id, type, choice) where t.id = c.id and exists (select 1 from jsonb_array_elements(t.option_lists) l(list) where l.list ->> 'type' = c.type and l.list -> 'choice' = c.choice);
