package club.dnd5.portal.config.liquibase;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class MechanicsDataTest {
	private static final ObjectMapper JSON = new ObjectMapper();
	private static final Path DATA = Path.of("src/main/resources/db/changelog/data/mechanics");

	/** Каждая партия в репозитории читается строго моделью: опечатка в поле — падение здесь, а не на проде. */
	@Test
	void everyBatchIsValid() throws IOException {
		if (!Files.isDirectory(DATA)) {
			return;
		}
		List<String> problems = new ArrayList<>();
		try (Stream<Path> files = Files.list(DATA)) {
			for (Path file : files.filter(f -> f.toString().endsWith(".json")).sorted().toList()) {
				for (String problem : MechanicsData.validate(JSON.readTree(file.toFile()))) {
					problems.add(file.getFileName() + ": " + problem);
				}
			}
		}
		assertThat(problems).isEmpty();
	}

	@Test
	void mergeKeepsExistingLeavesAndAddsMissing() {
		JsonNode existing = JSON.readTree("{\"proficiencies\":{\"savingThrows\":[\"STRENGTH\"]},\"choices\":[{\"key\":\"a\"}]}");
		JsonNode incoming = JSON.readTree("{\"proficiencies\":{\"savingThrows\":[\"DEXTERITY\"],\"armorCategories\":[\"LIGHT\"]},\"choices\":[{\"key\":\"a\",\"count\":9},{\"key\":\"b\"}],\"counters\":[{\"key\":\"rage\"}]}");
		JsonNode merged = MechanicsData.mergeKeepingExisting(existing, incoming);
		assertThat(merged.toString()).isEqualTo(
			"{\"proficiencies\":{\"savingThrows\":[\"STRENGTH\"],\"armorCategories\":[\"LIGHT\"]},\"choices\":[{\"key\":\"a\"},{\"key\":\"b\"}],\"counters\":[{\"key\":\"rage\"}]}");
	}

	@Test
	void mergeIntoEmptyTakesIncoming() {
		JsonNode incoming = JSON.readTree("{\"counters\":[{\"key\":\"rage\"}]}");
		assertThat(MechanicsData.mergeKeepingExisting(null, incoming)).isEqualTo(incoming);
	}

	@Test
	void validateRejectsTyposUnknownTablesAndDuplicates() {
		JsonNode root = JSON.readTree("""
			{"records": [
			  {"table": "classes", "id": 1, "name": "Варвар", "mechanics": {"proficiencis": {}}},
			  {"table": "nope", "id": 2, "name": "x", "mechanics": {}},
			  {"table": "spells", "id": 3, "name": "Огненный шар", "mechanics": {}},
			  {"table": "traits", "id": 4, "name": "Бдительный", "mechanics": {}},
			  {"table": "traits", "id": 4, "name": "Бдительный", "mechanics": {}}
			]}""");
		List<String> problems = MechanicsData.validate(root);
		assertThat(problems).hasSize(4);
		assertThat(problems.get(0)).contains("records[0].mechanics");
		assertThat(problems.get(1)).contains("неизвестная таблица");
		assertThat(problems.get(2)).contains("нет mechanics");
		assertThat(problems.get(3)).contains("повторяется");
	}

	@Test
	void planAddsToBackfilledMechanicsAndKeepsFilledEffects() {
		MechanicsData.Target classes = MechanicsData.TARGETS.get("classes");
		JsonNode record = JSON.readTree("""
			{"table": "classes", "id": 9, "name": "Варвар",
			 "mechanics": {"proficiencies": {"armorCategories": ["LIGHT"]}},
			 "activeEffects": [{"name": "Ярость"}]}""");
		java.util.Map<String, String> current = new java.util.HashMap<>();
		current.put("mechanics", "{\"proficiencies\": {\"savingThrows\": [\"STRENGTH\"]}}");
		current.put("active_effects", "[{\"name\": \"Своё\"}]");

		java.util.Map<String, String> next = MechanicsData.plan(classes, current, record);

		assertThat(next).containsOnlyKeys("mechanics");
		assertThat(JSON.readTree(next.get("mechanics")).toString())
			.isEqualTo("{\"proficiencies\":{\"savingThrows\":[\"STRENGTH\"],\"armorCategories\":[\"LIGHT\"]}}");
	}

	@Test
	void planWritesIntoEmptyColumnsAndSkipsWhenNothingChanges() {
		MechanicsData.Target classes = MechanicsData.TARGETS.get("classes");
		JsonNode record = JSON.readTree("""
			{"table": "classes", "id": 9, "name": "Варвар",
			 "mechanics": {"counters": [{"key": "rage"}]}, "activeEffects": [{"name": "Ярость"}]}""");
		java.util.Map<String, String> empty = new java.util.HashMap<>();
		empty.put("mechanics", null);
		empty.put("active_effects", "[]");
		assertThat(MechanicsData.plan(classes, empty, record)).containsOnlyKeys("mechanics", "active_effects");

		java.util.Map<String, String> filled = new java.util.HashMap<>();
		filled.put("mechanics", "{\"counters\": [{\"key\": \"rage\", \"max\": \"2\"}]}");
		filled.put("active_effects", "[{\"name\": \"Ярость\"}]");
		assertThat(MechanicsData.plan(classes, filled, record)).isEmpty();
	}

	@Test
	void validateChecksSpellDamageConstraints() {
		JsonNode root = JSON.readTree("""
			{"records": [
			  {"table": "spells", "id": 1, "name": "Огненный шар", "damage": {"rolls": [{"dice": "8d6", "types": ["FAIR"]}], "upcastDice": "1d6"}},
			  {"table": "spells", "id": 2, "name": "Молния", "damage": {"rolls": [{"dice": "8к6", "types": ["LIGHTNING"]}]}}
			]}""");
		List<String> problems = MechanicsData.validate(root);
		assertThat(problems).hasSize(1);
		assertThat(problems.get(0)).contains("records[1].damage").contains("dice");
	}

	@Test
	void namesCompareLoosely() {
		assertThat(MechanicsData.normalizeName("  Ёж  колючий ")).isEqualTo(MechanicsData.normalizeName("еж колючий"));
	}
}
