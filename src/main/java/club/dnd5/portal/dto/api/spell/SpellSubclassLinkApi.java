package club.dnd5.portal.dto.api.spell;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Заклинание в таблице заклинаний архетипа (строка archetype_spell). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class SpellSubclassLinkApi {
	@NotNull
	private Integer archetypeId;

	/** Уровень класса или заклинания — смотря по spellLevelType архетипа. */
	@Min(1)
	@Max(20)
	private int level;
}
