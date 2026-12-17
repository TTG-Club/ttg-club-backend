package club.dnd5.portal.dto.api.classes;

import club.dnd5.portal.model.mechanics.ClassMechanics;
import club.dnd5.portal.model.effect.ActiveEffect;
import jakarta.validation.Valid;
import java.util.List;
import jakarta.validation.constraints.NotEmpty;
import tools.jackson.databind.annotation.JsonDeserialize;
import club.dnd5.portal.util.markup.MarkupBlocksDeserializer;
import club.dnd5.portal.model.classes.FeatureOption;
import club.dnd5.portal.model.classes.FeatureOptionList;
import club.dnd5.portal.model.classes.FeatureOptionsChoice;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import lombok.AccessLevel;
import club.dnd5.portal.model.classes.FeatureScaling;
import club.dnd5.portal.model.classes.HeroClassTrait;
import club.dnd5.portal.model.classes.archetype.ArchetypeTrait;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

@NoArgsConstructor
@Getter
@Setter
public class ClassTraitSaveApi {
	private Integer id;
	@NotBlank
	private String name;
	private String suffix;
	@Min(1)
	@Max(20)
	private byte level;
	/** Блоки разметки core-api; HTML-строку старых ревизий аудита переводит десериализатор. */
	@NotEmpty
	@JsonDeserialize(using = MarkupBlocksDeserializer.class)
	private List<@NotBlank String> description;
	private boolean optional;
	private String child;
	/** Списки вариантов умения; {@code null} — оставить как есть, пустой — вариантов нет. */
	private List<@Valid FeatureOptionList> optionLists;
	/**
	 * Один список вариантов из снимков ревизий до db/changelog 0072 (поля optionsType, optionsName,
	 * options, optionsChoice): при восстановлении такой ревизии становится единственным списком.
	 */
	@JsonIgnore
	@Getter(AccessLevel.NONE)
	@Setter(AccessLevel.NONE)
	private FeatureOptionList legacyOptionList;
	/** Рост по уровням; {@code null} — оставить как есть. */
	private List<@Valid FeatureScaling> scaling;
	/** Механика для листа персонажа (модель core-api), сохраняется целиком; {@code null} — оставить как есть. */
	@Valid
	private ClassMechanics mechanics;
	/** Активные эффекты (Active Effects VTTG), сохраняются целиком; {@code null} — оставить как есть. */
	private List<@Valid ActiveEffect> activeEffects;

	public ClassTraitSaveApi(HeroClassTrait trait) {
		id = trait.getId();
		name = trait.getName();
		suffix = trait.getSuffix();
		level = trait.getLevel();
		description = trait.getDescription();
		optional = trait.getOptional() != 0;
		child = trait.getChild();
		scaling = trait.getScaling();
		optionLists = trait.getOptionLists();
		mechanics = trait.getMechanics();
		activeEffects = trait.getActiveEffects();
	}

	public ClassTraitSaveApi(ArchetypeTrait trait) {
		id = trait.getId();
		name = trait.getName();
		suffix = trait.getSuffix();
		level = trait.getLevel();
		description = trait.getDescription();
		child = trait.getChild();
		scaling = trait.getScaling();
		optionLists = trait.getOptionLists();
		mechanics = trait.getMechanics();
		activeEffects = trait.getActiveEffects();
	}

	/**
	 * Списки вариантов; у снимка ревизии до 0072 — его единственный список.
	 *
	 * @return списки; {@code null} — оставить как есть
	 */
	public List<FeatureOptionList> getOptionLists() {
		if (optionLists != null || legacyOptionList == null || legacyOptionList.getOptions() == null) {
			return optionLists;
		}
		return List.of(legacyOptionList);
	}

	@JsonSetter("optionsType")
	private void setLegacyOptionsType(String value) {
		legacyOptionList().setType(value);
	}

	@JsonSetter("optionsName")
	private void setLegacyOptionsName(String value) {
		legacyOptionList().setName(value);
	}

	@JsonSetter("options")
	private void setLegacyOptions(List<FeatureOption> value) {
		legacyOptionList().setOptions(value);
	}

	@JsonSetter("optionsChoice")
	private void setLegacyOptionsChoice(FeatureOptionsChoice value) {
		legacyOptionList().setChoice(value);
	}

	private FeatureOptionList legacyOptionList() {
		if (legacyOptionList == null) {
			legacyOptionList = new FeatureOptionList();
			legacyOptionList.setOptions(null);
		}
		return legacyOptionList;
	}
}
