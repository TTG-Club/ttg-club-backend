package club.dnd5.portal.config.liquibase;

import club.dnd5.portal.model.classes.FeatureOptionList;
import club.dnd5.portal.model.mechanics.ClassMechanics;
import club.dnd5.portal.model.mechanics.GrantedSpellRef;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** Варианты умений, залитые миграцией 0089: опечатку в jsonb база приняла бы молча. */
class FeatureOptionsFillTest {
	private static final ObjectMapper JSON = JsonMapper.builder()
		.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
		.build();
	private static final Path MIGRATION =
		Path.of("src/main/resources/db/changelog/changes/0089-feature-options-fill.sql");
	/** Строка SQL; без возвратов — на длинных описаниях обычный повтор переполняет стек. */
	private static final String TEXT = "'([^']*+(?:''[^']*+)*+)'";
	/** Строка values: название, английское название, уровень, требование, книга, описание, механика. */
	private static final Pattern ROW = Pattern.compile(
		"(?m)^    \\(" + TEXT + ", " + TEXT + ", (null::integer|\\d+), " + TEXT + ", " + TEXT + ", "
			+ TEXT + "::jsonb, (?:null|" + TEXT + ")::jsonb\\),?$");
	private static final int EXPLOITS = 53;
	private static final int LANDS = 8;

	private record Row(String name, String englishName, String level, String description, String mechanics) {
	}

	private static String sql;
	private static List<Row> rows;

	@BeforeAll
	static void readMigration() throws IOException {
		sql = Files.readString(MIGRATION);
		rows = ROW.matcher(sql).results()
			.map(row -> new Row(unquote(row.group(1)), unquote(row.group(2)), row.group(3),
				unquote(row.group(6)), unquote(row.group(7))))
			.toList();
	}

	private static String unquote(String literal) {
		return literal == null ? null : literal.replace("''", "'");
	}

	@Test
	void everyRowIsReadableAndUnique() {
		assertThat(rows).hasSize(EXPLOITS + LANDS);
		assertThat(rows).extracting(row -> row.englishName().toLowerCase()).doesNotHaveDuplicates();
		assertThat(rows).allSatisfy(row -> {
			assertThat(row.name()).as(row.englishName()).isNotBlank().doesNotContain("{@");
			List<String> description = JSON.readValue(row.description(), new TypeReference<>() {
			});
			assertThat(description).as(row.englishName()).isNotEmpty();
		});
	}

	@Test
	void exploitsOpenByDegree() {
		assertThat(rows.stream().filter(row -> row.mechanics() == null)).hasSize(EXPLOITS)
			.allSatisfy(row -> assertThat(row.level()).isIn("null::integer", "5", "9", "13", "17"));
	}

	/** Каждая земля круга даёт по два заклинания на 3, 5, 7 и 9 уровнях друида. */
	@Test
	void landsGrantPreparedSpellsByLevel() {
		assertThat(rows.stream().filter(row -> row.mechanics() != null)).hasSize(LANDS).allSatisfy(row -> {
			ClassMechanics mechanics = JSON.readValue(row.mechanics(), ClassMechanics.class);
			assertThat(mechanics.getSpells().getAlwaysPrepared()).isTrue();
			assertThat(mechanics.getSpells().getSpells()).extracting(GrantedSpellRef::getRequiredLevel)
				.containsExactly(3, 3, 5, 5, 7, 7, 9, 9);
		});
	}

	@Test
	void circleFeatureAsksForOneLand() {
		Matcher list = Pattern.compile("jsonb_set\\('(\\[\\{\"type\": \"CIRCLE_LAND\".*?)'::jsonb").matcher(sql);
		assertThat(list.find()).isTrue();
		List<FeatureOptionList> lists = JSON.readValue(unquote(list.group(1)), new TypeReference<>() {
		});
		assertThat(lists).singleElement()
			.satisfies(options -> assertThat(options.getChoice().getCount()).isEqualTo(1));
	}
}
