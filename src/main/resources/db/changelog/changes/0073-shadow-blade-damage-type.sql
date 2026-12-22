--liquibase formatted sql

-- «Теневой клинок» (Shadow Blade) наносит только психический урон, но в старой базе у него в
-- damage_type стоял ещё и некротический (NECTOTIC — легаси-код, которым пользуется фильтр), и
-- заклинание находилось фильтром «Тип урона: некротическая энергия».
--
-- Запрос идемпотентен: если некротики в списке уже нет, строка не меняется.

--changeset pg-migration:0073-shadow-blade-damage-type
UPDATE spells
SET damage_type = damage_type - 'NECTOTIC'
WHERE lower(english_name) = 'shadow blade'
  AND damage_type @> '["NECTOTIC"]'::jsonb;
--rollback UPDATE spells SET damage_type = damage_type || '["NECTOTIC"]'::jsonb WHERE lower(english_name) = 'shadow blade' AND NOT damage_type @> '["NECTOTIC"]'::jsonb;
