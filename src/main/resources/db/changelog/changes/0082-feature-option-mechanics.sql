--liquibase formatted sql

-- Механика и эффекты вариантов — в самих умениях. Вариант правится в умении класса или архетипа
-- (option_lists, 0072), а запись раздела «Особенности классов» (options) — его копия, которую
-- FeatureOptionProjection переписывает при сохранении класса. Партии механик (0067, 0077, 0080,
-- 0081) заполняли только options, и первое же сохранение класса стирало их пустыми значениями
-- умения. Здесь пустые mechanics и activeEffects вариантов берутся из записи раздела с тем же
-- английским названием; заполненное в умении не меняется.
-- Отката нет: перенесённое неотличимо от заполненного в мастерской и совпадает с разделом.
-- Следующие партии для options должны повторять этот перенос.

--changeset mechanics-data:0082-hero_class_traits-option-mechanics
update hero_class_traits t
set option_lists = (
    select jsonb_agg(
        case when jsonb_typeof(l.list -> 'options') = 'array' and jsonb_array_length(l.list -> 'options') > 0
            then jsonb_set(l.list, '{options}', (
                select jsonb_agg(
                    v.item
                    || case when coalesce(v.item -> 'mechanics', 'null'::jsonb) in ('null'::jsonb, '{}'::jsonb)
                                 and o.mechanics is not null
                        then jsonb_build_object('mechanics', o.mechanics) else '{}'::jsonb end
                    || case when coalesce(v.item -> 'activeEffects', 'null'::jsonb) in ('null'::jsonb, '[]'::jsonb)
                                 and o.active_effects is not null
                        then jsonb_build_object('activeEffects', o.active_effects) else '{}'::jsonb end
                    order by v.position)
                from jsonb_array_elements(l.list -> 'options') with ordinality v(item, position)
                left join options o on o.english_name = (v.item ->> 'englishName')))
            else l.list end
        order by l.position)
    from jsonb_array_elements(t.option_lists) with ordinality l(list, position))
where jsonb_array_length(t.option_lists) > 0;
--rollback not required

--changeset mechanics-data:0082-hero_class_feats-option-mechanics
update hero_class_feats t
set option_lists = (
    select jsonb_agg(
        case when jsonb_typeof(l.list -> 'options') = 'array' and jsonb_array_length(l.list -> 'options') > 0
            then jsonb_set(l.list, '{options}', (
                select jsonb_agg(
                    v.item
                    || case when coalesce(v.item -> 'mechanics', 'null'::jsonb) in ('null'::jsonb, '{}'::jsonb)
                                 and o.mechanics is not null
                        then jsonb_build_object('mechanics', o.mechanics) else '{}'::jsonb end
                    || case when coalesce(v.item -> 'activeEffects', 'null'::jsonb) in ('null'::jsonb, '[]'::jsonb)
                                 and o.active_effects is not null
                        then jsonb_build_object('activeEffects', o.active_effects) else '{}'::jsonb end
                    order by v.position)
                from jsonb_array_elements(l.list -> 'options') with ordinality v(item, position)
                left join options o on o.english_name = (v.item ->> 'englishName')))
            else l.list end
        order by l.position)
    from jsonb_array_elements(t.option_lists) with ordinality l(list, position))
where jsonb_array_length(t.option_lists) > 0;
--rollback not required
