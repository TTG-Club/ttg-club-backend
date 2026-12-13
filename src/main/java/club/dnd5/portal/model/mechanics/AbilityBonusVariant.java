package club.dnd5.portal.model.mechanics;

import lombok.EqualsAndHashCode;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/**
 * Вариант повышения характеристик расы, из которых игрок выбирает один: «Выберите одно из:
 * (а) одна характеристика +2, другая +1; (б) три различные характеристики +1».
 *
 * <p>Внутри варианта элементы {@link #abilityBonuses} складываются, как у самой расы, а
 * выбранные в них характеристики различны: «другой», «различных». Вариант (а) — два
 * элемента {@code {bonus: 2}} и {@code {bonus: 1}} по всем характеристикам, (б) — один
 * {@code {bonus: 1, count: 3}}.</p>
 */
@Getter
@Setter
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@EqualsAndHashCode
public class AbilityBonusVariant {
    @Schema(description = "Подпись варианта для игрока", example = "+2 к одной и +1 к другой")
    private String name;

    @Schema(description = "Повышения характеристик варианта; складываются, характеристики различны")
    private List<AbilityBonus> abilityBonuses;
}
