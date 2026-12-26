--liquibase formatted sql

-- Уровень выбора подкласса у колдуна и чародея: покровитель и происхождение берутся на 1 уровне
-- (PHB), а в записях стоял 2. Лист персонажа предлагал подкласс на уровень позже и не выдавал его
-- умения 1 уровня. Исправляется только ошибочное значение.

--changeset mechanics-data:0087-subclass-level
update classes set enabled_arhitype_level = 1
where english_name in ('Warlock', 'Sorcerer') and enabled_arhitype_level = 2;
--rollback update classes set enabled_arhitype_level = 2 where english_name in ('Warlock', 'Sorcerer') and enabled_arhitype_level = 1;
