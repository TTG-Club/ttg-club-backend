package club.dnd5.portal.model.mechanics;

import lombok.EqualsAndHashCode;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/**
 * Механика влияния вида на лист персонажа — по образцу {@code FeatMechanics}: те же
 * блоки, потому что лист применяет их одинаково, независимо от того, пришли они от
 * вида или от черты.
 *
 * <p>Одна модель на два места. У самой записи ({@code species.mechanics}) — то, что даёт
 * выбор вида или происхождения целиком: сопротивление инфернального тифлинга, скорость
 * лесного эльфа. У умения ({@code species.features[].mechanics}) — то, что даёт
 * конкретное умение: дварфийская стойкость, владение навыком.</p>
 *
 * <p>Две точки, а не одна, потому что происхождения справочника умений не имеют вовсе:
 * их правило целиком лежит в описании, и приписать сопротивление там было бы некуда.
 * Виду с умениями обычно нужна вторая точка — она показывает игроку, какое именно умение
 * дало эффект.</p>
 *
 * <p>Порт {@code SpeciesMechanics} core-api для расы 5e 2014 (раса и разновидность — одна
 * модель, умения расы — тоже). В отличие от 2024 года, раса 2014 поднимает характеристики,
 * поэтому добавлен блок {@link #abilityBonuses}, которого у вида core-api нет.</p>
 *
 * <p>Врождённые заклинания ({@link #spells}) — тоже здесь: таблицы {@code innateSpells}, где
 * их хранит core-api, у расы 2014 нет. Расширение списка ({@link #spellList}) — другая
 * механика: не знание, а доступность.</p>
 *
 * <p>{@code null} — у записей, сохранённых до появления поля, и у тех, чьё действие
 * описано только текстом. Условные и разовые эффекты сюда не идут по тем же причинам,
 * что и у черт: «преимущество на проверки Силы, пока длится превращение» — это не число
 * в шапке листа, и лист показывает такое справкой.</p>
 */
@Getter
@Setter
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@EqualsAndHashCode
public class RaceMechanics implements GrantingMechanics {
    /**
     * Повышения характеристик расы (разновидности). Модель элемента та же, что у черты
     * ({@link AbilityBonus}), но смысл списка другой: у черты элементы — варианты «или/или»,
     * а у расы они <b>складываются</b>. Фиксированная прибавка — элемент с одной
     * характеристикой ({@code {abilities: [CONSTITUTION], bonus: 2}}), выбор — элемент с пулом
     * и количеством ({@code {abilities: [...], count: 2, bonus: 1}}: «+1 к двум другим»).
     *
     * <p>У разновидности здесь только её собственные прибавки: прибавки основной расы лежат в
     * механике основной расы, и лист складывает обе.</p>
     */
    @Schema(description = "Повышения характеристик расы; элементы складываются (не «или»)",
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private List<AbilityBonus> abilityBonuses;

    /**
     * Варианты повышения характеристик, из которых игрок выбирает один: «Выберите одно из:
     * (а) +2 к одной и +1 к другой; (б) +1 к трём различным» (расы MPMM и «Настройка
     * происхождения»). Складываются с {@link #abilityBonuses}: постоянная прибавка расы
     * лежит там, а выбор варианта — здесь.
     */
    @Schema(description = "Варианты повышения характеристик; игрок выбирает один",
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private List<AbilityBonusVariant> abilityBonusVariants;

    /**
     * Постоянные модификаторы листа: чувства, сопротивления, скорости, хиты, КД,
     * тип существа. Тёмное зрение — тоже чувство здесь ({@code senses}, тип
     * {@code DARKVISION}): его дарит умение, своего поля у записи нет, а деталь
     * отдаёт в {@code properties.darkVision} вычисленный максимум по механике.
     */
    @Schema(description = "Постоянные модификаторы листа персонажа",
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private SheetModifiers modifiers;

    /**
     * Владения, которые выдаются без выбора: «Вы получаете владение навыком
     * Внимательность». Выбираемые владения живут в {@link #choices}.
     */
    @Schema(description = "Владения, которые выдаются без выбора",
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private ProficiencyGrant proficiencies;

    /**
     * Выборы, которые игрок делает при выборе вида или происхождения: навык, тип урона,
     * заклинательная характеристика.
     */
    @Schema(description = "Выборы, которые игрок делает при выборе вида",
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private List<MechanicChoice> choices;

    /**
     * Ресурсы со своим счётчиком на листе: «Дыхание дракона» — бонус мастерства раз до
     * продолжительного отдыха, «Исцеляющие руки» аасимара. Та же модель, что у черты и
     * умения класса: лист и выгрузка VTTG заводят счётчик одинаково, откуда бы он ни пришёл.
     */
    @Schema(description = "Ресурсы со своим счётчиком на листе",
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private List<ResourceCounter> counters;

    /**
     * Врождённые заклинания, которые раса или её умение даёт знать без выбора: «Магия дроу»,
     * «Дьявольское наследие» тифлинга. Та же модель, что у черты: у каждого заклинания свой
     * уровень персонажа. Выбираемый заговор («Заговор» высшего эльфа) живёт в {@link #choices}.
     */
    @Schema(description = "Врождённые заклинания, выданные без выбора",
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private SpellGrant spells;

    /**
     * Расширение списка заклинаний класса: заклинания, которые вид или его умение добавляет
     * к списку персонажа, — он может их выучить или подготовить, но готовыми не знает. Той
     * же моделью, что у черты и умения класса: лист и выгрузка VTTG читают её одним кодом.
     */
    @Schema(description = "Расширение списка заклинаний класса",
            requiredMode = Schema.RequiredMode.NOT_REQUIRED)
    private SpellListExpansion spellList;
}
