package club.dnd5.portal.dto.api.spell;

import club.dnd5.portal.util.markup.MarkupBlocksDeserializer;
import club.dnd5.portal.model.DamageType;
import club.dnd5.portal.model.TimeUnit;
import club.dnd5.portal.model.classes.HeroClass;
import club.dnd5.portal.model.splells.MagicSchool;
import club.dnd5.portal.model.splells.Spell;
import club.dnd5.portal.model.splells.SpellDamage;
import club.dnd5.portal.model.splells.TimeCast;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tools.jackson.databind.annotation.JsonDeserialize;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Getter
@NoArgsConstructor
@Setter
public class SpellSaveApi {
	@NotBlank
	private String name;

	@NotBlank
	private String englishName;

	@Min(0)
	@Max(9)
	private byte level;

	@NotNull
	private MagicSchool school;

	private String additionalType;
	private Boolean ritual;
	private Boolean concentration;

	private boolean verbalComponent;
	private boolean somaticComponent;
	private Boolean consumable;
	private String materialComponent;

	@Min(1)
	private int timeNumber = 1;

	@NotNull
	private TimeUnit timeUnit = TimeUnit.ACTION;

	private String timeCondition;

	@NotBlank
	private String range;

	@NotBlank
	private String duration;

	/** Блоки разметки core-api. */
	@NotEmpty
	@JsonDeserialize(using = MarkupBlocksDeserializer.class)
	private List<@NotBlank String> description;

	/** Блоки разметки «На больших уровнях»; пусто — нет. */
	@JsonDeserialize(using = MarkupBlocksDeserializer.class)
	private List<@NotBlank String> upper;

	/** Урон для листа персонажа; {@code null} или без бросков — урона нет. */
	@Valid
	private SpellDamage damage;

	/**
	 * Типы урона для фильтра списка заклинаний (коды фильтра: NECTOTIC, SOUND, NO_DAMAGE…).
	 * {@code null} — не меняются (так приходят ревизии, снятые до появления поля).
	 */
	private List<@NotNull DamageType> damageType;

	/** Аббревиатура книги-источника, например MM. Пусто — самодельный контент. */
	private String source;

	/**
	 * Классы, в списке заклинаний которых есть это заклинание, в порядке показа.
	 * {@code null} — связи не меняются (так приходят ревизии, снятые до появления поля).
	 */
	private List<Integer> classIds;

	/** Архетипы с этим заклинанием в таблице заклинаний; {@code null} — не меняются. */
	@Valid
	private List<@NotNull SpellSubclassLinkApi> subclasses;

	/** Расы и разновидности, дающие это заклинание; {@code null} — не меняются. */
	private List<Integer> raceIds;

	public SpellSaveApi(Spell spell) {
		name = spell.getName();
		englishName = spell.getEnglishName();
		level = spell.getLevel();
		school = spell.getSchool();
		additionalType = spell.getAdditionalType();
		ritual = spell.getRitual();
		concentration = spell.getConcentration();
		verbalComponent = spell.isVerbalComponent();
		somaticComponent = spell.isSomaticComponent();
		consumable = spell.getConsumable();
		materialComponent = spell.getAdditionalMaterialComponent();
		if (spell.getTimes() != null && !spell.getTimes().isEmpty()) {
			TimeCast time = spell.getTimes().get(0);
			timeNumber = time.getNumber();
			timeUnit = time.getUnit();
			timeCondition = time.getCondition();
		}
		range = spell.getDistance();
		duration = spell.getDuration();
		description = spell.getDescription();
		upper = spell.getUpperLevel();
		damage = spell.getDamage();
		damageType = spell.getDamageType() == null ? new ArrayList<>() : new ArrayList<>(spell.getDamageType());
		source = spell.getBook() == null ? null : spell.getBook().getSource();
		classIds = spell.getHeroClass() == null
			? new ArrayList<>()
			: spell.getHeroClass().stream().map(HeroClass::getId).collect(Collectors.toList());
	}
}
