--liquibase formatted sql

-- Инфузия изобретателя «Копия магического предмета»: её изучают несколько раз и каждый раз называют
-- предмет, а лист персонажа брал её один раз и о предмете не спрашивал.
--
-- Вариант правится в умении (option_lists), раздел «Особенности классов» (options) — его копия: лист
-- берёт пометку «можно взять повторно» из умения, а вопрос о предмете — из раздела, поэтому механика
-- пишется в оба места. Предметы — из таблиц «Реплицируемые предметы» в описании инфузии; уровень
-- изобретателя назван в подписи. Механика с выборами, настроенная в мастерской, остаётся.

--changeset mechanics-data:0090-replicate-magic-item-section splitStatements:false stripComments:false
update options
set mechanics = case when jsonb_typeof(mechanics) = 'object' then mechanics else '{}'::jsonb end
    || '{"choices":[{"key":"replicated-item","type":"OPTION","label":"Копируемый предмет","count":1,"options":[{"value":"alchemy-jug","name":"Алхимический сосуд"},{"value":"rope-of-climbing","name":"Верёвка лазания"},{"value":"wand-of-magic-detection","name":"Волшебная палочка обнаружения магии"},{"value":"wand-of-secrets","name":"Волшебная палочка секретов"},{"value":"sending-stones","name":"Камни послания"},{"value":"goggles-of-night","name":"Ночные очки"},{"value":"prosthetic-limb","name":"Протез"},{"value":"arm-blade","name":"Рука-клинок"},{"value":"bag-of-holding","name":"Сумка хранения"},{"value":"cap-of-water-breathing","name":"Шапка подводного дыхания"},{"value":"wand-sheath","name":"Чехол для волшебных палочек (с 6 уровня)"},{"value":"ring-of-water-walking","name":"Кольцо хождения по воде (с 6 уровня)"},{"value":"eyes-of-charming","name":"Очки очарования (с 6 уровня)"},{"value":"gloves-of-thievery","name":"Перчатки воровства (с 6 уровня)"},{"value":"cloak-of-the-manta-ray","name":"Плащ ската (с 6 уровня)"},{"value":"pipes-of-haunting","name":"Свирель ужаса (с 6 уровня)"},{"value":"lantern-of-revealing","name":"Фонарь обнаружения (с 6 уровня)"},{"value":"boots-of-elvenkind","name":"Эльфийские сапоги (с 6 уровня)"},{"value":"cloak-of-elvenkind","name":"Эльфийский плащ (с 6 уровня)"},{"value":"brooch-of-shielding","name":"Брошь защиты (с 10 уровня)"},{"value":"ventilating-lungs","name":"Вентилируемые лёгкие (с 10 уровня)"},{"value":"boots-of-the-winterlands","name":"Заполярные сапоги (с 10 уровня)"},{"value":"quiver-of-ehlonna","name":"Колчан Элонны (с 10 уровня)"},{"value":"ring-of-mind-shielding","name":"Кольцо защиты разума (с 10 уровня)"},{"value":"ring-of-jumping","name":"Кольцо прыжков (с 10 уровня)"},{"value":"winged-boots","name":"Крылатые сапоги (с 10 уровня)"},{"value":"periapt-of-wound-closure","name":"Медальон затягивающихся ран (с 10 уровня)"},{"value":"medallion-of-thoughts","name":"Медальон мыслей (с 10 уровня)"},{"value":"bracers-of-archery","name":"Наручи стрельбы из лука (с 10 уровня)"},{"value":"eyes-of-the-eagle","name":"Очки орлиного зрения (с 10 уровня)"},{"value":"gloves-of-missile-snaring","name":"Перчатки ловли снарядов (с 10 уровня)"},{"value":"gloves-of-swimming-and-climbing","name":"Перчатки плавания и лазания (с 10 уровня)"},{"value":"cloak-of-protection","name":"Плащ защиты (с 10 уровня)"},{"value":"headband-of-intellect","name":"Повязка интеллекта (с 10 уровня)"},{"value":"gauntlets-of-ogre-power","name":"Рукавицы силы огра (с 10 уровня)"},{"value":"boots-of-striding-and-springing","name":"Сапоги ходьбы и прыжков (с 10 уровня)"},{"value":"pipes-of-the-sewers","name":"Свирель канализации (с 10 уровня)"},{"value":"slippers-of-spider-climbing","name":"Туфли паука (с 10 уровня)"},{"value":"hat-of-disguise","name":"Шапка маскировки (с 10 уровня)"},{"value":"helm-of-telepathy","name":"Шлем телепатии (с 10 уровня)"},{"value":"amulet-of-health","name":"Амулет здоровья (с 14 уровня)"},{"value":"arcane-propulsion-arm","name":"Волшебная отстреливающаяся рука (с 14 уровня)"},{"value":"gem-of-seeing","name":"Камень зрения (с 14 уровня)"},{"value":"ring-of-protection","name":"Кольцо защиты (с 14 уровня)"},{"value":"ring-of-free-action","name":"Кольцо свободных действий (с 14 уровня)"},{"value":"ring-of-the-ram","name":"Кольцо тарана (с 14 уровня)"},{"value":"bracers-of-defense","name":"Наручи защиты (с 14 уровня)"},{"value":"dimensional-shackles","name":"Оковы измерений (с 14 уровня)"},{"value":"cloak-of-the-bat","name":"Плащ летучей мыши (с 14 уровня)"},{"value":"belt-of-hill-giant-strength-hill","name":"Пояс силы холмового великана (с 14 уровня)"},{"value":"horn-of-blasting","name":"Рог взрыва (с 14 уровня)"},{"value":"boots-of-levitation","name":"Сапоги левитации (с 14 уровня)"},{"value":"boots-of-speed","name":"Сапоги скорости (с 14 уровня)"},{"value":"common-magic-item","name":"Обычный магический предмет (кроме зелий и свитков)"}]}]}'::jsonb
where english_name = 'Replicate Magic Item'
  and coalesce(mechanics -> 'choices', 'null'::jsonb) in ('null'::jsonb, '[]'::jsonb);
--rollback update options set mechanics = mechanics - 'choices' where english_name = 'Replicate Magic Item' and mechanics #>> '{choices,0,key}' = 'replicated-item';

--changeset mechanics-data:0090-replicate-magic-item-feature splitStatements:false stripComments:false
update hero_class_traits t
set option_lists = (
    select jsonb_agg(
        case when l.list ->> 'type' = 'ARTIFICER_INFUSION' and jsonb_typeof(l.list -> 'options') = 'array'
            then jsonb_set(l.list, '{options}', coalesce((
                select jsonb_agg(
                    case when v.item ->> 'englishName' = 'Replicate Magic Item'
                        then v.item || jsonb_build_object(
                            'repeatable', true,
                            'mechanics', coalesce(o.mechanics, v.item -> 'mechanics'))
                        else v.item end
                    order by v.position)
                from jsonb_array_elements(l.list -> 'options') with ordinality v(item, position)
                left join options o on o.english_name = 'Replicate Magic Item'
                    and o.english_name = v.item ->> 'englishName'), '[]'::jsonb))
            else l.list end
        order by l.position)
    from jsonb_array_elements(t.option_lists) with ordinality l(list, position))
where t.id = 264
  and exists (
    select 1 from jsonb_array_elements(t.option_lists) l(list) where l.list ->> 'type' = 'ARTIFICER_INFUSION');
--rollback update hero_class_traits t set option_lists = (select jsonb_agg(case when l.list ->> 'type' = 'ARTIFICER_INFUSION' then jsonb_set(l.list, '{options}', (select jsonb_agg(case when v.item ->> 'englishName' = 'Replicate Magic Item' then jsonb_set(v.item, '{repeatable}', 'false'::jsonb) #- '{mechanics,choices}' else v.item end order by v.position) from jsonb_array_elements(l.list -> 'options') with ordinality v(item, position))) else l.list end order by l.position) from jsonb_array_elements(t.option_lists) with ordinality l(list, position)) where t.id = 264 and jsonb_array_length(t.option_lists) > 0;
