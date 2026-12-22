--liquibase formatted sql

-- Стартовое снаряжение предыстории структурой — тот же формат, что classes.starting_equipment
-- (0054): массив строк, у строки — варианты, у варианта — предметы и монеты. NULL — не
-- заполнено, тогда показывается текст equipments_text, который остаётся без изменений.

--changeset pg-migration:0074-backgrounds-starting_equipment
ALTER TABLE backgrounds ADD COLUMN starting_equipment jsonb;
--rollback ALTER TABLE backgrounds DROP COLUMN starting_equipment;
