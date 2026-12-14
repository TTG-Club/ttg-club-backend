--liquibase formatted sql

-- Даты создания и последнего изменения у всех сущностей (TimestampedEntity и updated_at у тех,
-- где дата создания уже была своя). Проставляет Hibernate (@CreationTimestamp/@UpdateTimestamp).
-- Колонки nullable: у существующих записей даты неизвестны.

--changeset pg-migration:0071-created-updated-at
ALTER TABLE action_damage ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE archetype_spell ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE archetypes ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE armors ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE artifactes ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE background_personalizations ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE backgrounds ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE bookmarks ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE books ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE classes ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE classes_feature_level_definitions ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE conditions ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE creature_races ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE creature_spells ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE creatures ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE equipments ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE god_pantheons ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE gods ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE hero_class_feats ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE hero_class_traits ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE hero_madness ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE images ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE info_pages ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE json_storage ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE lairs ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE languages ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE magic_things_random ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE menu ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE name_owners ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE option_type_definitions ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE options ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE partners ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE race_bonuses ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE race_features ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE race_names ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE race_nicknames ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE races ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE random_encounter_tables ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE random_encounters ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE roles ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE rules ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE screens ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE site_configuration ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE spell_source ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE spells ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE tavern_owner_secret ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE tavern_owner_traits ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE tavern_owner_weaknesses ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE taverna_atmosphera ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE taverna_dishes ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE taverna_drink_effects ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE taverna_drinks ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE taverna_events ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE taverna_names ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE taverna_prefixes ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE taverna_race_habitates ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE taverna_topics ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE taverna_visitor_chances ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE taverna_visitors ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE token_borders ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE tokens ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE traits ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE treasures ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE user_sources ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE verification_token ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE weapon_properties ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE weapons ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE wild_magics ADD COLUMN created_at timestamp(6) with time zone, ADD COLUMN updated_at timestamp(6) with time zone;
--rollback ALTER TABLE action_damage DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE archetype_spell DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE archetypes DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE armors DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE artifactes DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE background_personalizations DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE backgrounds DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE bookmarks DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE books DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE classes DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE classes_feature_level_definitions DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE conditions DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE creature_races DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE creature_spells DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE creatures DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE equipments DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE god_pantheons DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE gods DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE hero_class_feats DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE hero_class_traits DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE hero_madness DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE images DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE info_pages DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE json_storage DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE lairs DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE languages DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE magic_things_random DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE menu DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE name_owners DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE option_type_definitions DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE options DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE partners DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE race_bonuses DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE race_features DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE race_names DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE race_nicknames DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE races DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE random_encounter_tables DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE random_encounters DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE roles DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE rules DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE screens DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE site_configuration DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE spell_source DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE spells DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE tavern_owner_secret DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE tavern_owner_traits DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE tavern_owner_weaknesses DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE taverna_atmosphera DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE taverna_dishes DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE taverna_drink_effects DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE taverna_drinks DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE taverna_events DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE taverna_names DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE taverna_prefixes DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE taverna_race_habitates DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE taverna_topics DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE taverna_visitor_chances DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE taverna_visitors DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE token_borders DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE tokens DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE traits DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE treasures DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE user_sources DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE verification_token DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE weapon_properties DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE weapons DROP COLUMN created_at, DROP COLUMN updated_at; ALTER TABLE wild_magics DROP COLUMN created_at, DROP COLUMN updated_at;

--changeset pg-migration:0071-updated-at
ALTER TABLE character_sheet_editors ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE character_sheet_saved ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE invitation ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE news_banner ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE users ADD COLUMN updated_at timestamp(6) with time zone;
ALTER TABLE youtube_videos ADD COLUMN updated_at timestamp(6) with time zone;
--rollback ALTER TABLE character_sheet_editors DROP COLUMN updated_at; ALTER TABLE character_sheet_saved DROP COLUMN updated_at; ALTER TABLE invitation DROP COLUMN updated_at; ALTER TABLE news_banner DROP COLUMN updated_at; ALTER TABLE users DROP COLUMN updated_at; ALTER TABLE youtube_videos DROP COLUMN updated_at;

-- Для записей мастерской даты восстанавливаются по истории правок (revision_history):
-- создание — время ревизии CREATE, изменение — время последней ревизии. Остальным — NULL.
--changeset pg-migration:0071-backfill-from-revisions
UPDATE backgrounds e SET created_at = h.created, updated_at = h.updated FROM (
    SELECT entity_id, min(created_at) FILTER (WHERE operation = 'CREATE') AS created, max(created_at) AS updated
    FROM revision_history WHERE entity_type = 'BACKGROUND' GROUP BY entity_id
) h WHERE e.id = h.entity_id;
UPDATE classes e SET created_at = h.created, updated_at = h.updated FROM (
    SELECT entity_id, min(created_at) FILTER (WHERE operation = 'CREATE') AS created, max(created_at) AS updated
    FROM revision_history WHERE entity_type = 'CLASS' GROUP BY entity_id
) h WHERE e.id = h.entity_id;
UPDATE archetypes e SET created_at = h.created, updated_at = h.updated FROM (
    SELECT entity_id, min(created_at) FILTER (WHERE operation = 'CREATE') AS created, max(created_at) AS updated
    FROM revision_history WHERE entity_type = 'ARCHETYPE' GROUP BY entity_id
) h WHERE e.id = h.entity_id;
UPDATE traits e SET created_at = h.created, updated_at = h.updated FROM (
    SELECT entity_id, min(created_at) FILTER (WHERE operation = 'CREATE') AS created, max(created_at) AS updated
    FROM revision_history WHERE entity_type = 'FEAT' GROUP BY entity_id
) h WHERE e.id = h.entity_id;
UPDATE armors e SET created_at = h.created, updated_at = h.updated FROM (
    SELECT entity_id, min(created_at) FILTER (WHERE operation = 'CREATE') AS created, max(created_at) AS updated
    FROM revision_history WHERE entity_type = 'ARMOR' GROUP BY entity_id
) h WHERE e.id = h.entity_id;
UPDATE equipments e SET created_at = h.created, updated_at = h.updated FROM (
    SELECT entity_id, min(created_at) FILTER (WHERE operation = 'CREATE') AS created, max(created_at) AS updated
    FROM revision_history WHERE entity_type = 'ITEM' GROUP BY entity_id
) h WHERE e.id = h.entity_id;
UPDATE artifactes e SET created_at = h.created, updated_at = h.updated FROM (
    SELECT entity_id, min(created_at) FILTER (WHERE operation = 'CREATE') AS created, max(created_at) AS updated
    FROM revision_history WHERE entity_type = 'MAGIC_ITEM' GROUP BY entity_id
) h WHERE e.id = h.entity_id;
UPDATE weapons e SET created_at = h.created, updated_at = h.updated FROM (
    SELECT entity_id, min(created_at) FILTER (WHERE operation = 'CREATE') AS created, max(created_at) AS updated
    FROM revision_history WHERE entity_type = 'WEAPON' GROUP BY entity_id
) h WHERE e.id = h.entity_id;
UPDATE options e SET created_at = h.created, updated_at = h.updated FROM (
    SELECT entity_id, min(created_at) FILTER (WHERE operation = 'CREATE') AS created, max(created_at) AS updated
    FROM revision_history WHERE entity_type = 'OPTION' GROUP BY entity_id
) h WHERE e.id = h.entity_id;
UPDATE races e SET created_at = h.created, updated_at = h.updated FROM (
    SELECT entity_id, min(created_at) FILTER (WHERE operation = 'CREATE') AS created, max(created_at) AS updated
    FROM revision_history WHERE entity_type = 'RACE' GROUP BY entity_id
) h WHERE e.id = h.entity_id;
UPDATE spells e SET created_at = h.created, updated_at = h.updated FROM (
    SELECT entity_id, min(created_at) FILTER (WHERE operation = 'CREATE') AS created, max(created_at) AS updated
    FROM revision_history WHERE entity_type = 'SPELL' GROUP BY entity_id
) h WHERE e.id = h.entity_id;
UPDATE gods e SET created_at = h.created, updated_at = h.updated FROM (
    SELECT entity_id, min(created_at) FILTER (WHERE operation = 'CREATE') AS created, max(created_at) AS updated
    FROM revision_history WHERE entity_type = 'GOD' GROUP BY entity_id
) h WHERE e.id = h.entity_id;
UPDATE rules e SET created_at = h.created, updated_at = h.updated FROM (
    SELECT entity_id, min(created_at) FILTER (WHERE operation = 'CREATE') AS created, max(created_at) AS updated
    FROM revision_history WHERE entity_type = 'RULE' GROUP BY entity_id
) h WHERE e.id = h.entity_id;
UPDATE screens e SET created_at = h.created, updated_at = h.updated FROM (
    SELECT entity_id, min(created_at) FILTER (WHERE operation = 'CREATE') AS created, max(created_at) AS updated
    FROM revision_history WHERE entity_type = 'SCREEN' GROUP BY entity_id
) h WHERE e.id = h.entity_id;
--rollback SELECT 1;
