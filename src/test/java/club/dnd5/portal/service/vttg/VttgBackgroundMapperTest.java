package club.dnd5.portal.service.vttg;

import club.dnd5.portal.model.SkillType;
import club.dnd5.portal.model.background.Background;
import club.dnd5.portal.model.background.Personalization;
import club.dnd5.portal.model.background.PersonalizationType;
import club.dnd5.portal.model.book.Book;
import club.dnd5.portal.model.classes.StartingEquipmentItem;
import club.dnd5.portal.model.classes.StartingEquipmentLine;
import club.dnd5.portal.model.classes.StartingEquipmentOption;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class VttgBackgroundMapperTest {
	private final VttgBackgroundMapper mapper = new VttgBackgroundMapper();

	@Test
	void acolyteHasSkillsFeatureAndNoFeatOrAbilities() {
		Background acolyte = new Background();
		acolyte.setName("Прислужник");
		acolyte.setEnglishName("Acolyte");
		acolyte.setBook(new Book("PHB"));
		acolyte.setSkills(Arrays.asList(SkillType.INSIGHT, SkillType.RELIGION));
		acolyte.setToolOwnership(List.of("Нет"));
		acolyte.setLanguage("Два языка на ваш выбор");
		acolyte.setEquipmentsText(List.of("Священный символ, молитвенник"));
		acolyte.setStartMoney(15);
		acolyte.setSkillName("Приют для верующих");
		acolyte.setSkillDescription(List.of("Вас и ваших спутников примут в храме."));
		acolyte.setDescription(List.of("Вы служили в храме."));
		Personalization trait = new Personalization();
		trait.setType(PersonalizationType.TRAIT);
		trait.setText("Я цитирую молитвы.");
		acolyte.setPersonalizations(Arrays.asList(trait));

		Map<String, Object> data = mapper.toVttg(acolyte);

		assertThat(data).containsEntry("type", "background")
			.containsEntry("id", "acolyte")
			.containsEntry("section", "backgrounds")
			.doesNotContainKeys("featGrant", "abilityGrant");
		assertThat(asMap(data.get("skillGrant"))).containsEntry("skills", Arrays.asList("insight", "religion"));
		assertThat(asMap(data.get("feature"))).containsEntry("name", "Приют для верующих");
		Map<String, Object> option = asMap(((List<?>) data.get("equipmentOptions")).get(0));
		assertThat(option).containsEntry("coins", 15);
		Map<String, Object> choice = asMap(((List<?>) asMap(data.get("featData")).get("choices")).get(0));
		assertThat(choice).containsEntry("type", "language").containsEntry("count", 2);
		assertThat((String) data.get("description"))
			.contains("<strong>Владение навыками:</strong> Проницательность, Религия")
			.contains("<h3>Черта характера</h3>")
			.contains("<td>Я цитирую молитвы.</td>");
	}

	private static StartingEquipmentLine line(StartingEquipmentOption... options) {
		StartingEquipmentLine line = new StartingEquipmentLine();
		line.setOptions(List.of(options));
		return line;
	}

	private static StartingEquipmentOption option(String name, int quantity) {
		StartingEquipmentItem item = new StartingEquipmentItem();
		item.setKind(StartingEquipmentItem.KIND_ITEM);
		item.setName(name);
		item.setQuantity(quantity);
		StartingEquipmentOption option = new StartingEquipmentOption();
		option.setItems(List.of(item));
		return option;
	}

	private List<?> equipment(StartingEquipmentLine... lines) {
		Background background = new Background();
		background.setName("Прислужник");
		background.setEnglishName("Acolyte");
		background.setBook(new Book("PHB"));
		background.setEquipmentsText(List.of("Снаряжение текстом"));
		background.setStartMoney(15);
		background.setStartingEquipment(List.of(lines));
		return (List<?>) mapper.toVttg(background).get("equipmentOptions");
	}

	@Test
	void structuredEquipmentGoesAsItems() {
		List<?> options = equipment(line(option("Облачение", 1)), line(option("Палочка благовоний", 5)));

		assertThat(options).hasSize(1);
		assertThat(asMap(options.get(0))).containsEntry("description", "Снаряжение текстом")
			.containsEntry("coins", 15).containsEntry("coin", "GC")
			.containsEntry("items", List.of(Map.of("name", "Облачение"), Map.of("name", "Палочка благовоний", "quantity", 5)));
	}

	@Test
	void equipmentChoicesBecomeVariants() {
		List<?> options = equipment(line(option("Облачение", 1)),
			line(option("Молитвенник", 1), option("Молитвенный барабан", 1)));

		assertThat(options).extracting(option -> asMap(option).get("description"))
			.containsExactly("Облачение, Молитвенник, 15 зм", "Облачение, Молитвенный барабан, 15 зм");
	}

	@Test
	void tooManyEquipmentVariantsStayInOneOption() {
		StartingEquipmentLine choice = line(option("А", 1), option("Б", 2), option("В", 1));

		List<?> options = equipment(choice, choice);

		assertThat(options).hasSize(1);
		assertThat(asMap(options.get(0)).get("items"))
			.isEqualTo(List.of(Map.of("name", "А или 2 Б или В"), Map.of("name", "А или 2 Б или В")));
	}

	@Test
	void languageChoiceCount() {
		assertThat(VttgBackgroundMapper.languageChoiceCount("Один язык на ваш выбор")).isEqualTo(1);
		assertThat(VttgBackgroundMapper.languageChoiceCount("Любой экзотический язык на выбор")).isEqualTo(1);
		assertThat(VttgBackgroundMapper.languageChoiceCount("Два языка на ваш выбор")).isEqualTo(2);
		assertThat(VttgBackgroundMapper.languageChoiceCount("Дварфийский")).isZero();
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> asMap(Object value) {
		return (Map<String, Object>) value;
	}
}
