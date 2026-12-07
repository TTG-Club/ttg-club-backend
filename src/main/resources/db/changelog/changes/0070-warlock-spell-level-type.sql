--liquibase formatted sql

-- Таблица заклинаний покровителей колдуна идёт по уровням заклинаний (1–5), а не по уровням
-- класса. На MySQL это правил разовый скрипт db/2026-08-24-archetype-spell-level-type.sql, в
-- changelog он не попал, и после переезда на PostgreSQL архетипы колдуна снова получили
-- CLASS_LEVEL по умолчанию: на сайте над уровнями заклинаний стоит «Уровень колдуна».
--
-- Архетипы, где есть строка выше 5-го уровня, не трогаем: такую таблицу, видимо, действительно
-- ведут по уровням класса (homebrew). Откат не нужен: тип правится в мастерской, а прежнее
-- значение CLASS_LEVEL было ошибкой.

--changeset pg-migration:0070-warlock-spell-level-type
UPDATE archetypes a
SET spell_level_type = 'SPELL_LEVEL'
FROM classes c
WHERE c.id = a.class_id
  AND lower(c.english_name) = 'warlock'
  AND a.spell_level_type <> 'SPELL_LEVEL'
  AND NOT EXISTS (
      SELECT 1
      FROM archetype_spell s
      WHERE s.archetype_id = a.id
        AND s.level > 5
  );
--rollback not required
