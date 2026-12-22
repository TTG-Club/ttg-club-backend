package club.dnd5.portal.dto.api.classes;

import club.dnd5.portal.model.mechanics.FeatMechanics;
import club.dnd5.portal.model.effect.ActiveEffect;
import club.dnd5.portal.model.SkillType;
import club.dnd5.portal.model.background.LifeStyle;
import club.dnd5.portal.model.background.Background;
import club.dnd5.portal.model.Language;
import club.dnd5.portal.model.background.Personalization;
import club.dnd5.portal.model.background.PersonalizationType;
import club.dnd5.portal.model.classes.StartingEquipmentLine;
import club.dnd5.portal.util.markup.MarkupBlocksDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@NoArgsConstructor
@Getter
@Setter
public class BackgroundSaveApi {
	@NotBlank
	private String name;
	@NotBlank
	private String englishName;
	private String altName;
	private List<SkillType> skills;
	private String otherSkills;
	/** Блоки разметки core-api; HTML-строку переводит десериализатор. */
	@JsonDeserialize(using = MarkupBlocksDeserializer.class)
	private List<@NotBlank String> toolOwnership;
	/** Блоки разметки core-api; HTML-строку переводит десериализатор. */
	@JsonDeserialize(using = MarkupBlocksDeserializer.class)
	private List<@NotBlank String> equipments;
	private Integer startGold;
	/**
	 * Стартовое снаряжение структурой; проверяется при сохранении. {@code null} — оставить как
	 * есть, пустой список — очистить.
	 */
	private List<StartingEquipmentLine> startingEquipment;
	/** Блоки разметки core-api; HTML-строку старых ревизий аудита переводит десериализатор. */
	@NotEmpty
	@JsonDeserialize(using = MarkupBlocksDeserializer.class)
	private List<@NotBlank String> description;
	private String skillName;
	/** Блоки разметки core-api; HTML-строку старых ревизий аудита переводит десериализатор. */
	@JsonDeserialize(using = MarkupBlocksDeserializer.class)
	private List<@NotBlank String> skillDescription;
	/** Блоки разметки core-api; HTML-строку старых ревизий аудита переводит десериализатор. */
	@JsonDeserialize(using = MarkupBlocksDeserializer.class)
	private List<@NotBlank String> personalization;
	private List<@Valid BackgroundPersonalizationTableSaveApi> personalizationTables;
	private String language;
	private List<String> languages;
	private LifeStyle lifeStyle;

	/** Механика для листа персонажа (модель core-api), сохраняется целиком; {@code null} — оставить как есть. */
	@Valid
	private FeatMechanics mechanics;
	/** Активные эффекты (Active Effects VTTG), сохраняются целиком; {@code null} — оставить как есть. */
	private List<@Valid ActiveEffect> activeEffects;

	/** Аббревиатура книги-источника, например MM. Пусто — самодельный контент. */
	private String source;

	public BackgroundSaveApi(Background background) {
		name = background.getName();
		englishName = background.getEnglishName();
		altName = background.getAltName();
		skills = background.getSkills();
		otherSkills = background.getOtherSkills();
		toolOwnership = background.getToolOwnership();
		equipments = background.getEquipmentsText();
		startGold = background.getStartMoney();
		startingEquipment = background.getStartingEquipment();
		description = background.getDescription();
		skillName = background.getSkillName();
		skillDescription = background.getSkillDescription();
		personalization = background.getPersonalization();
		personalizationTables = new ArrayList<>();
		if (background.getPersonalizations() != null) {
			Map<PersonalizationType, List<Personalization>> tables = background.getPersonalizations().stream()
				.collect(Collectors.groupingBy(
					Personalization::getType,
					() -> new EnumMap<>(PersonalizationType.class),
					Collectors.toList()
				));
			personalizationTables = tables.entrySet().stream()
				.map(entry -> new BackgroundPersonalizationTableSaveApi(entry.getKey(), entry.getValue()))
				.collect(Collectors.toList());
		}
		language = background.getLanguage();
		languages = background.getLanguages() == null ? java.util.Collections.emptyList()
			: background.getLanguages().stream().map(Language::getName).collect(java.util.stream.Collectors.toList());
		lifeStyle = background.getLifeStyle();
		mechanics = background.getMechanics();
		activeEffects = background.getActiveEffects();
		source = background.getBook() == null ? null : background.getBook().getSource();
	}
}
