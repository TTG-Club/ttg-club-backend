package club.dnd5.portal.dto.api.classes;

import club.dnd5.portal.model.mechanics.FeatMechanics;
import club.dnd5.portal.model.effect.ActiveEffect;
import club.dnd5.portal.util.markup.Markup;
import club.dnd5.portal.model.SkillType;
import club.dnd5.portal.model.Language;
import club.dnd5.portal.model.background.Background;
import club.dnd5.portal.model.classes.StartingEquipmentLine;
import club.dnd5.portal.model.background.Personalization;
import club.dnd5.portal.model.background.PersonalizationType;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Arrays;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@JsonInclude(Include.NON_NULL)

@NoArgsConstructor
@Getter
@Setter
public class BackgroundDetailApi extends BackgroundApi {
	private Integer id;
	private Collection<String> skills;
	/** Блоки разметки core-api. */
	private List<String> toolOwnership;
	private String language;
	private Collection<String> languages;
	private Collection<String> equipments;
	private Integer startGold;
	/** Стартовое снаряжение структурой; {@code null} — не заполнено, тогда используется {@link #equipments}. */
	private List<StartingEquipmentLine> startingEquipment;
	/** Блоки разметки core-api. */
	private List<String> description;
	private String skillName;
	/** Блоки разметки core-api. */
	private List<String> skillDescription;
	/** Блоки разметки core-api. */
	private List<String> personalization;
	private Collection<BackgroundPersonalizationTableApi> personalizationTables;
	/** Механика для листа персонажа (модель core-api); {@code null} — не заполнена. */
	private FeatMechanics mechanics;
	/** Активные эффекты (Active Effects VTTG); {@code null} — нет. */
	private List<ActiveEffect> activeEffects;
	
	public BackgroundDetailApi(Background background) {
		super(background);
		id = background.getId();
		skills = background.getSkills().stream().map(SkillType::getCyrilicName).collect(Collectors.toList());
		if (background.getOtherSkills() != null) {
			skills.add(background.getOtherSkills());
		}
		toolOwnership = background.getToolOwnership();
		language = background.getLanguage();
		if (background.getLanguages() != null && !background.getLanguages().isEmpty()) {
			languages = background.getLanguages().stream().map(Language::getName).collect(Collectors.toList());
		}
		if (background.getEquipmentsText() != null) {
			// перечисление разметкой, по запятым вне маркеров {@…}
			equipments = Markup.splitInline(background.getEquipmentsText(), ", ");
		}
		startGold = background.getStartMoney();
		startingEquipment = background.getStartingEquipment();
		description = background.getDescription();
		mechanics = background.getMechanics();
		activeEffects = background.getActiveEffects();
		skillName = background.getSkillName();
		skillDescription = background.getSkillDescription();
		if (background.getPersonalization() != null) {
			personalization = background.getPersonalization();
		}
		if (background.getPersonalizations() != null && !background.getPersonalizations().isEmpty()) {
			Map<PersonalizationType, List<Personalization>> tables = background.getPersonalizations().stream()
				.collect(Collectors.groupingBy(
					Personalization::getType,
					() -> new EnumMap<>(PersonalizationType.class),
					Collectors.toList()
				));
			personalizationTables = tables.entrySet().stream()
				.map(entry -> new BackgroundPersonalizationTableApi(entry.getKey(), entry.getValue()))
				.collect(Collectors.toList());
		}
	}
}
