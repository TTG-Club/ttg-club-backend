package club.dnd5.portal.config.liquibase;

import club.dnd5.portal.model.mechanics.ChoiceOption;
import club.dnd5.portal.model.mechanics.ChoiceType;
import club.dnd5.portal.model.mechanics.ClassMechanics;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** Вопрос о предмете у инфузии «Копия магического предмета», залитый миграцией 0090. */
class ReplicateMagicItemTest {
	private static final ObjectMapper JSON = JsonMapper.builder()
		.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
		.build();
	private static final Path MIGRATION =
		Path.of("src/main/resources/db/changelog/changes/0090-replicate-magic-item.sql");
	private static final Pattern MECHANICS = Pattern.compile("(?m)^    \\|\\| '(\\{\"choices\".*})'::jsonb$");
	/** Предметы четырёх таблиц описания и «обычный магический предмет». */
	private static final int ITEMS = 54;

	/** Опечатку в поле jsonb принял бы молча, а повтор ключа слил бы два предмета в один. */
	@Test
	void infusionAsksForOneItem() throws IOException {
		Matcher matcher = MECHANICS.matcher(Files.readString(MIGRATION));
		assertThat(matcher.find()).isTrue();
		ClassMechanics mechanics = JSON.readValue(matcher.group(1).replace("''", "'"), ClassMechanics.class);

		assertThat(mechanics.getChoices()).singleElement().satisfies(choice -> {
			assertThat(choice.resolveType()).isEqualTo(ChoiceType.OPTION);
			assertThat(choice.resolveCount()).isEqualTo(1);
			assertThat(choice.getOptions()).hasSize(ITEMS)
				.allSatisfy(option -> assertThat(option.getName()).isNotBlank());
			// Значение с «/» лист принял бы за адрес записи справочника и попытался бы её загрузить
			assertThat(choice.getOptions()).extracting(ChoiceOption::getValue)
				.doesNotHaveDuplicates()
				.allSatisfy(value -> assertThat(value).matches("[a-z-]+"));
		});
	}
}
