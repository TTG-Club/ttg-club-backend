package club.dnd5.portal.dto.api;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class SearchApiTest {
	private final JsonMapper json = JsonMapper.builder().build();

	@Test
	void resultWithoutEnglishNameIsSerializedWithoutIt() {
		SearchApi result = new SearchApi("Спутник стимфай", null, "Умение следопыта",
			"/classes/ranger/conclave_of_the_amazons", null, null);

		JsonNode node = json.valueToTree(result);

		assertThat(node.get("name").asString()).isEqualTo("Спутник стимфай");
		assertThat(node.has("englishName")).isFalse();
	}
}
