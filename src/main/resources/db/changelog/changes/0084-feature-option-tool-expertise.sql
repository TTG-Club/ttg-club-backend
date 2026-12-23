--liquibase formatted sql

-- Партия 0083 меняет механику вариантов «Руна огня», «Искусная работа» и «Навигация» в разделе
-- «Особенности классов» (options), а вариант правится в самом умении (option_lists), и сохранение
-- класса переписало бы раздел прежними значениями — поэтому механика переносится и туда (см. 0082).
-- Раздел — копия умения плюс партия, так что правки мастерской перенос не теряет.
-- Отката нет: раздел откатывает 0083, а умение совпадёт с ним после сохранения класса.

--changeset mechanics-data:0084-hero_class_traits-option-tool-expertise
update hero_class_traits t
set option_lists = (
    select jsonb_agg(
        case when jsonb_typeof(l.list -> 'options') = 'array' and jsonb_array_length(l.list -> 'options') > 0
            then jsonb_set(l.list, '{options}', (
                select jsonb_agg(
                    case when o.mechanics is not null
                        then v.item || jsonb_build_object('mechanics', o.mechanics) else v.item end
                    order by v.position)
                from jsonb_array_elements(l.list -> 'options') with ordinality v(item, position)
                left join options o on o.english_name = (v.item ->> 'englishName') and o.id in (150, 357, 360)))
            else l.list end
        order by l.position)
    from jsonb_array_elements(t.option_lists) with ordinality l(list, position))
where exists (
    select 1
    from jsonb_array_elements(t.option_lists) l(list)
    cross join lateral jsonb_array_elements(
        case when jsonb_typeof(l.list -> 'options') = 'array' then l.list -> 'options' else '[]'::jsonb end) v(item)
    join options o on o.english_name = (v.item ->> 'englishName') and o.id in (150, 357, 360));
--rollback not required

--changeset mechanics-data:0084-hero_class_feats-option-tool-expertise
update hero_class_feats t
set option_lists = (
    select jsonb_agg(
        case when jsonb_typeof(l.list -> 'options') = 'array' and jsonb_array_length(l.list -> 'options') > 0
            then jsonb_set(l.list, '{options}', (
                select jsonb_agg(
                    case when o.mechanics is not null
                        then v.item || jsonb_build_object('mechanics', o.mechanics) else v.item end
                    order by v.position)
                from jsonb_array_elements(l.list -> 'options') with ordinality v(item, position)
                left join options o on o.english_name = (v.item ->> 'englishName') and o.id in (150, 357, 360)))
            else l.list end
        order by l.position)
    from jsonb_array_elements(t.option_lists) with ordinality l(list, position))
where exists (
    select 1
    from jsonb_array_elements(t.option_lists) l(list)
    cross join lateral jsonb_array_elements(
        case when jsonb_typeof(l.list -> 'options') = 'array' then l.list -> 'options' else '[]'::jsonb end) v(item)
    join options o on o.english_name = (v.item ->> 'englishName') and o.id in (150, 357, 360));
--rollback not required
