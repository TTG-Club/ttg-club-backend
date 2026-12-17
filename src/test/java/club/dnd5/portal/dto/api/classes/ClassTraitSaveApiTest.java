package club.dnd5.portal.dto.api.classes;

import club.dnd5.portal.model.classes.FeatureOptionList;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Чтение умения из запроса мастерской и из снимков ревизий до db/changelog 0072. */
class ClassTraitSaveApiTest {
	private static final JsonMapper JSON = JsonMapper.builder().build();

	@Test
	void readsSeveralOptionLists() {
		ClassTraitSaveApi trait = JSON.readValue("""
			{"name": "Псионика", "level": 1, "description": ["Текст"],
			 "optionLists": [
			   {"type": "PSIONIC_TALANT", "name": "Таланты", "options": []},
			   {"type": "BONUS_DISCIPLINES", "name": "Дисциплины", "options": [], "choice": {"count": 1, "scaling": []}}
			 ]}
			""", ClassTraitSaveApi.class);

		assertThat(trait.getOptionLists()).extracting(FeatureOptionList::getType)
			.containsExactly("PSIONIC_TALANT", "BONUS_DISCIPLINES");
		assertThat(trait.getOptionLists().get(1).getChoice().getCount()).isEqualTo(1);
	}

	@Test
	void readsSingleListOfOldRevision() {
		ClassTraitSaveApi trait = JSON.readValue("""
			{"name": "Таинственные воззвания", "level": 2, "description": ["Текст"],
			 "optionsType": "ELDRITCH_INVOCATION", "optionsName": "Воззвания",
			 "options": [{"name": "Мучительный взрыв", "englishName": "Agonizing Blast", "description": ["Текст"]}],
			 "optionsChoice": {"count": 2, "scaling": []}}
			""", ClassTraitSaveApi.class);

		List<FeatureOptionList> lists = trait.getOptionLists();
		assertThat(lists).hasSize(1);
		assertThat(lists.get(0).getType()).isEqualTo("ELDRITCH_INVOCATION");
		assertThat(lists.get(0).getName()).isEqualTo("Воззвания");
		assertThat(lists.get(0).getOptions()).hasSize(1);
		assertThat(lists.get(0).getChoice().getCount()).isEqualTo(2);
	}

	@Test
	void oldClientWithoutOptionsKeepsListsAsIs() {
		ClassTraitSaveApi trait = JSON.readValue("""
			{"name": "Ярость", "level": 1, "description": ["Текст"]}
			""", ClassTraitSaveApi.class);

		assertThat(trait.getOptionLists()).isNull();
	}

	@Test
	void writesOnlyOptionLists() {
		ClassTraitSaveApi trait = JSON.readValue("""
			{"name": "Ярость", "level": 1, "description": ["Текст"], "optionLists": []}
			""", ClassTraitSaveApi.class);

		String json = JSON.writeValueAsString(trait);

		assertThat(json).contains("\"optionLists\":[]").doesNotContain("legacy").doesNotContain("optionsType");
	}
}
