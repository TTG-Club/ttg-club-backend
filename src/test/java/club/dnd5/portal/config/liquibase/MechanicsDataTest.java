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
	void validateChecksStartingEquipment() {
		JsonNode root = JSON.readTree("""
			{"records": [
			  {"table": "backgrounds", "id": 1, "name": "Прислужник", "startingEquipment": [{"options": [{"items": [
			    {"kind": "ITEM", "section": "ITEM", "url": "/items/pouch", "name": "Кошель", "quantity": 1}]}]}]},
			  {"table": "backgrounds", "id": 2, "name": "Шарлатан", "startingEquipment": [{"options": [{"items": [
			    {"kind": "ITEM", "section": "ITEM", "url": "/weapons/club", "name": "Дубинка", "quantity": 1}]}]}]},
			  {"table": "backgrounds", "id": 3, "name": "Мудрец", "startingEquipment": [{"options": [{"items": [
			    {"kind": "ITEM", "name": " Перо ", "quantity": 1}]}]}]},
			  {"table": "backgrounds", "id": 4, "name": "Солдат", "startingEquipment": []},
			  {"table": "traits", "id": 5, "name": "Бдительный", "startingEquipment": []}
			]}""");
		List<String> problems = MechanicsData.validate(root);
		assertThat(problems).hasSize(4);
		assertThat(problems.get(0)).contains("records[1].startingEquipment").contains("/items/");
		assertThat(problems.get(1)).contains("records[2].startingEquipment").contains("хранимом виде");
		assertThat(problems.get(2)).contains("records[3].startingEquipment").contains("нет строк");
		assertThat(problems.get(3)).contains("нет startingEquipment");
	}

	@Test
	void planKeepsStartingEquipmentFilledInWorkshop() {
		MechanicsData.Target backgrounds = MechanicsData.TARGETS.get("backgrounds");
		JsonNode record = JSON.readTree("""
			{"table": "backgrounds", "id": 1, "name": "Прислужник",
			 "startingEquipment": [{"options": [{"items": [{"kind": "ITEM", "name": "Перо", "quantity": 1}]}]}]}""");
		java.util.Map<String, String> current = new java.util.HashMap<>();
		current.put("starting_equipment", null);
		assertThat(MechanicsData.plan(backgrounds, current, record)).containsOnlyKeys("starting_equipment");

		current.put("starting_equipment", "[{\"options\": [{\"coins\": 5, \"items\": []}]}]");
		assertThat(MechanicsData.plan(backgrounds, current, record)).isEmpty();
	}

	@Test
	void namesCompareLoosely() {
		assertThat(MechanicsData.normalizeName("  Ёж  колючий ")).isEqualTo(MechanicsData.normalizeName("еж колючий"));
	}

	private static String planReplacing(String current) {
		JsonNode record = JSON.readTree("""
			{"table": "hero_class_feats", "id": 1, "name": "Дополнительные навыки",
			 "previous": {"proficiencies": {"tools": [{"name": "Кости"}]}, "choices": [{"key": "skill", "count": 1}]},
			 "mechanics": {"proficiencies": {"otherLanguages": ["Акван"]},
			               "choices": [{"key": "skill", "count": 1, "types": ["SKILL", "LANGUAGE"]}]}}""");
		java.util.Map<String, String> row = new java.util.HashMap<>();
		row.put("mechanics", current);
		String next = MechanicsData.plan(MechanicsData.TARGETS.get("hero_class_feats"), row, record).get("mechanics");
		return next == null ? null : JSON.readTree(next).toString();
	}

	@Test
	void planReplacesValuesOfPreviousBatch() {
		String expected = "{\"proficiencies\":{\"skills\":[\"STEALTH\"],\"otherLanguages\":[\"Акван\"]},"
			+ "\"choices\":[{\"key\":\"own\"},{\"key\":\"skill\",\"count\":1,\"types\":[\"SKILL\",\"LANGUAGE\"]}]}";
		assertThat(planReplacing("""
			{"proficiencies": {"tools": [{"name": "Кости"}], "skills": ["STEALTH"]},
			 "choices": [{"key": "skill", "count": 1}, {"key": "own"}]}""")).isEqualTo(expected);
		// прежней партии в базе нет или она уже заменена
		assertThat(planReplacing(null)).contains("\"types\":[\"SKILL\",\"LANGUAGE\"]");
		assertThat(planReplacing(expected)).isNull();
	}

	@Test
	void planKeepsWorkshopEditsOfPreviousBatch() {
		assertThat(planReplacing("""
			{"proficiencies": {"tools": [{"name": "Карты"}]}, "choices": [{"key": "skill", "count": 2}]}"""))
			.isEqualTo("{\"proficiencies\":{\"tools\":[{\"name\":\"Карты\"}],\"otherLanguages\":[\"Акван\"]},"
				+ "\"choices\":[{\"key\":\"skill\",\"count\":2}]}");
	}

	@Test
	void reversedRecordRestoresPreviousValues() {
		JsonNode record = JSON.readTree("""
			{"table": "options", "id": 1, "name": "Навигация",
			 "previous": {"proficiencies": {"tools": [{"name": "Карты"}]}},
			 "mechanics": {"proficiencies": {"toolExpertise": [{"name": "Карты"}]}}}""");
		JsonNode added = JSON.readTree("""
			{"table": "options", "id": 2, "name": "Руна огня",
			 "mechanics": {"proficiencies": {"allToolsExpertise": true}}}""");

		assertThat(rolledBack(record)).isEqualTo(record.get("previous").toString());
		assertThat(rolledBack(added)).isNull();
	}

	private static String rolledBack(JsonNode record) {
		java.util.Map<String, String> row = new java.util.HashMap<>();
		row.put("mechanics", record.get("mechanics").toString());
		java.util.Map<String, String> next = MechanicsData.plan(MechanicsData.TARGETS.get("options"), row,
			MechanicsData.reversed(record));
		assertThat(next).containsKey("mechanics");
		return next.get("mechanics");
	}

	/** Changelog партии-замены разбирается Liquibase, и откат идёт той же заливкой в обратную сторону. */
	@Test
	void replacingBatchRollsBackInReverse() throws Exception {
		String path = "db/changelog/changes/0083-mechanics-mixed-choices-tool-expertise.yaml";
		liquibase.resource.ResourceAccessor resources = new liquibase.resource.ClassLoaderResourceAccessor();
		liquibase.changelog.ChangeSet changeSet = liquibase.parser.ChangeLogParserFactory.getInstance()
			.getParser(path, resources)
			.parse(path, new liquibase.changelog.ChangeLogParameters(), resources)
			.getChangeSets().get(0);

		liquibase.change.custom.CustomChangeWrapper rollback =
			(liquibase.change.custom.CustomChangeWrapper) changeSet.getRollback().getChanges().get(0);
		assertThat(rollback.getClassName()).isEqualTo(MechanicsDataChange.class.getName());
		assertThat(rollback.getParamValue("reverse")).isEqualTo("true");
		assertThat(rollback.getParamValue("file")).endsWith("0083-mixed-choices-tool-expertise.json");
	}
}
