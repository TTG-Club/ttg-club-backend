--liquibase formatted sql

-- Несколько списков вариантов у одного умения класса: «Псионика» мистика даёт и псионические
-- таланты, и псионические дисциплины. Четыре колонки одного списка из 0048 (options_type,
-- options_name, options, options_choice) сворачиваются в jsonb-список option_lists, элемент —
-- FeatureOptionList {type, name, options, choice}. Умение без вариантов — пустой список.

--changeset pg-migration:0072-hero_class_traits-option-lists
alter table hero_class_traits add column option_lists jsonb not null default '[]'::jsonb;

update hero_class_traits
set option_lists = jsonb_build_array(jsonb_build_object(
    'type', options_type,
    'name', options_name,
    'options', coalesce(options, '[]'::jsonb),
    'choice', options_choice
))
where options_type is not null
   or options_choice is not null
   or jsonb_array_length(coalesce(options, '[]'::jsonb)) > 0;

alter table hero_class_traits
    drop column options_type,
    drop column options_name,
    drop column options,
    drop column options_choice;
--rollback alter table hero_class_traits add column options_type varchar(64) collate ci, add column options_name varchar(255) collate ci, add column options jsonb not null default '[]'::jsonb, add column options_choice jsonb;
--rollback update hero_class_traits set options_type = option_lists->0->>'type', options_name = option_lists->0->>'name', options = coalesce(option_lists->0->'options', '[]'::jsonb), options_choice = nullif(option_lists->0->'choice', 'null'::jsonb) where jsonb_array_length(option_lists) > 0;
--rollback alter table hero_class_traits drop column option_lists;

--changeset pg-migration:0072-hero_class_feats-option-lists
alter table hero_class_feats add column option_lists jsonb not null default '[]'::jsonb;

update hero_class_feats
set option_lists = jsonb_build_array(jsonb_build_object(
    'type', options_type,
    'name', options_name,
    'options', coalesce(options, '[]'::jsonb),
    'choice', options_choice
))
where options_type is not null
   or options_choice is not null
   or jsonb_array_length(coalesce(options, '[]'::jsonb)) > 0;

alter table hero_class_feats
    drop column options_type,
    drop column options_name,
    drop column options,
    drop column options_choice;
--rollback alter table hero_class_feats add column options_type varchar(64) collate ci, add column options_name varchar(255) collate ci, add column options jsonb not null default '[]'::jsonb, add column options_choice jsonb;
--rollback update hero_class_feats set options_type = option_lists->0->>'type', options_name = option_lists->0->>'name', options = coalesce(option_lists->0->'options', '[]'::jsonb), options_choice = nullif(option_lists->0->'choice', 'null'::jsonb) where jsonb_array_length(option_lists) > 0;
--rollback alter table hero_class_feats drop column option_lists;
