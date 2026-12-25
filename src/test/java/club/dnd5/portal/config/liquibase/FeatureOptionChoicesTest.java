package club.dnd5.portal.config.liquibase;

import club.dnd5.portal.model.classes.FeatureOptionsChoice;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** Настройки выбора вариантов умений, залитые миграцией 0085. */
class FeatureOptionChoicesTest {
	private static final ObjectMapper JSON = JsonMapper.builder()
		.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
		.build();
	private static final Path MIGRATION =
		Path.of("src/main/resources/db/changelog/changes/0085-feature-option-choices.sql");
	private static final Pattern ROW = Pattern.compile("(?m)^\\s+\\((\\d+), '(\\w+)', '(\\{.*})'::jsonb\\),?$");
	private static final int LISTS = 23;

	/** Опечатка в поле или убывающий рост сломали бы выбор в листе молча: jsonb примет что угодно. */
	@Test
	void everyChoiceMatchesModelAndGrows() throws IOException {
		Matcher row = ROW.matcher(Files.readString(MIGRATION));
		Set<String> types = new HashSet<>();
		while (row.find()) {
			String type = row.group(2);
			assertThat(types.add(type)).as("тип %s повторяется", type).isTrue();
			JSON.readValue(row.group(3), FeatureOptionsChoice.class);

			JsonNode choice = JSON.readTree(row.group(3));
			int count = choice.get("count").asInt();
			int level = 1;
			assertThat(count).as(type).isPositive();
			for (JsonNode step : choice.get("scaling")) {
				assertThat(step.get("level").asInt()).as("уровни %s", type).isGreaterThan(level).isLessThanOrEqualTo(20);
				assertThat(step.get("count").asInt()).as("количество %s", type).isGreaterThan(count);
				level = step.get("level").asInt();
				count = step.get("count").asInt();
			}
		}
		assertThat(types).hasSize(LISTS);
	}
}
