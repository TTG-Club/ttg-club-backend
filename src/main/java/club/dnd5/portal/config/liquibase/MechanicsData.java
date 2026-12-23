package club.dnd5.portal.config.liquibase;

import club.dnd5.portal.model.classes.StartingEquipmentLine;
import club.dnd5.portal.model.effect.ActiveEffect;
import club.dnd5.portal.model.mechanics.ClassMechanics;
import club.dnd5.portal.model.mechanics.FeatMechanics;
import club.dnd5.portal.model.mechanics.MagicItemMechanics;
import club.dnd5.portal.model.mechanics.RaceMechanics;
import club.dnd5.portal.model.splells.SpellDamage;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Формат партии механики ({@code db/changelog/data/mechanics/*.json}) и правила слияния.
 * Без базы — проверяется {@code MechanicsDataTest}.
 */
final class MechanicsData {
	/** Таблица, её jsonb-колонки и класс модели {@code mechanics}. */
	record Target(List<String> columns, Class<?> mechanics) {
	}

	private static final List<String> FULL = List.of("mechanics", "active_effects");

	static final Map<String, Target> TARGETS = Map.ofEntries(
		Map.entry("classes", new Target(FULL, ClassMechanics.class)),
		Map.entry("archetypes", new Target(FULL, ClassMechanics.class)),
		Map.entry("hero_class_traits", new Target(FULL, ClassMechanics.class)),
		Map.entry("hero_class_feats", new Target(FULL, ClassMechanics.class)),
		Map.entry("options", new Target(FULL, ClassMechanics.class)),
		Map.entry("races", new Target(FULL, RaceMechanics.class)),
		Map.entry("race_features", new Target(FULL, RaceMechanics.class)),
		Map.entry("backgrounds",
			new Target(List.of("mechanics", "active_effects", "starting_equipment"), FeatMechanics.class)),
		Map.entry("traits", new Target(FULL, FeatMechanics.class)),
		Map.entry("artifactes", new Target(List.of("mechanics"), MagicItemMechanics.class)),
		Map.entry("spells", new Target(List.of("damage"), null)));

	/** Строгое чтение: опечатка в имени поля — ошибка проверки, а не молча потерянное значение. */
	private static final ObjectMapper STRICT = JsonMapper.builder()
		.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
		.build();

	private static final ObjectMapper LENIENT = new ObjectMapper();

	private MechanicsData() {
	}

	/** Валидатор Bean Validation создаётся при первой проверке урона, а не при загрузке класса. */
	private static final class Validators {
		static final Validator INSTANCE = Validation.buildDefaultValidatorFactory().getValidator();
	}

	/** Ошибки партии; пусто — партию можно заливать. */
	static List<String> validate(JsonNode root) {
		List<String> problems = new ArrayList<>();
		JsonNode records = root == null ? null : root.get("records");
		if (records == null || !records.isArray()) {
			problems.add("нет массива records");
			return problems;
		}
		Set<String> seen = new HashSet<>();
		int index = 0;
		for (JsonNode record : records) {
			String at = "records[" + index++ + "]";
			String table = record.path("table").asString("");
			Target target = TARGETS.get(table);
			int id = record.path("id").asInt(0);
			if (target == null) {
				problems.add(at + ": неизвестная таблица «" + table + "»");
				continue;
			}
			if (id <= 0) {
				problems.add(at + ": нет id");
			}
			if (record.path("name").asString("").isBlank()) {
				problems.add(at + ": нет name (по нему сверяется запись)");
			}
			if (!seen.add(table + "#" + id)) {
				problems.add(at + ": " + table + " #" + id + " повторяется");
			}
			boolean payload = false;
			if (record.has("mechanics")) {
				payload = true;
				if (!target.columns().contains("mechanics")) {
					problems.add(at + ": у " + table + " нет mechanics");
				} else {
					check(problems, at + ".mechanics", () -> STRICT.treeToValue(record.get("mechanics"), target.mechanics()));
				}
			}
			if (record.has("previous")) {
				if (!target.columns().contains("mechanics") || !record.has("mechanics")) {
					problems.add(at + ": previous заменяет mechanics прежней партии, а mechanics нет");
				} else {
					check(problems, at + ".previous", () -> STRICT.treeToValue(record.get("previous"), target.mechanics()));
				}
			}
			if (record.has("activeEffects")) {
				payload = true;
				if (!target.columns().contains("active_effects")) {
					problems.add(at + ": у " + table + " нет active_effects (у предметов эффекты — внутри mechanics)");
				} else {
					check(problems, at + ".activeEffects",
						() -> STRICT.readValue(STRICT.writeValueAsString(record.get("activeEffects")), new TypeReference<List<ActiveEffect>>() {
						}));
				}
			}
			if (record.has("damage")) {
				payload = true;
				if (!target.columns().contains("damage")) {
					problems.add(at + ": у " + table + " нет damage");
				} else {
					check(problems, at + ".damage", () -> {
						// ограничения модели (кости «8d6», бонус ±99, длина условия) проверяет и мастерская
						for (ConstraintViolation<SpellDamage> violation
							: Validators.INSTANCE.validate(STRICT.treeToValue(record.get("damage"), SpellDamage.class))) {
							throw new IllegalArgumentException(violation.getPropertyPath() + " " + violation.getMessage());
						}
					});
				}
			}
			if (record.has("startingEquipment")) {
				payload = true;
				if (!target.columns().contains("starting_equipment")) {
					problems.add(at + ": у " + table + " нет startingEquipment");
				} else {
					check(problems, at + ".startingEquipment", () -> checkStartingEquipment(record.get("startingEquipment")));
				}
			}
			if (!payload) {
				problems.add(at + ": нечего заливать");
			}
		}
		return problems;
	}

	/** Те же правила, что у мастерской; в файле — уже хранимый вид, без отличий после нормализации. */
	private static void checkStartingEquipment(JsonNode node) {
		List<StartingEquipmentLine> lines = STRICT.readValue(STRICT.writeValueAsString(node), new TypeReference<>() {
		});
		if (lines == null || lines.isEmpty()) {
			throw new IllegalArgumentException("нет строк снаряжения");
		}
		if (!lines.equals(StartingEquipmentLine.normalize(lines))) {
			throw new IllegalArgumentException("снаряжение не в хранимом виде (лишние поля, пробелы или нулевые монеты)");
		}
	}

	private static void check(List<String> problems, String at, Runnable parse) {
		try {
			parse.run();
		} catch (RuntimeException e) {
			problems.add(at + ": " + e.getMessage().lines().findFirst().orElse(e.getClass().getSimpleName()));
		}
	}

	/**
	 * Глубокое слияние: объекты сливаются по ключам, массивы элементов с {@code key} (выборы,
	 * счётчики) — по key; при совпадении ключа с иным значением (число, строка, массив) остаётся
	 * значение из базы. {@code existing == null} — берётся новое целиком.
	 */
	static JsonNode mergeKeepingExisting(JsonNode existing, JsonNode incoming) {
		if (existing == null || existing.isNull()) {
			return incoming.deepCopy();
		}
		if (existing.isArray() && incoming.isArray() && keyed(existing) && keyed(incoming)) {
			// выборы и счётчики: объединение по key, при совпадении остаётся элемент из базы
			ArrayNode result = ((ArrayNode) existing).deepCopy();
			Set<String> keys = new HashSet<>();
			existing.forEach(item -> keys.add(item.get("key").asString()));
			incoming.forEach(item -> {
				if (keys.add(item.get("key").asString())) {
					result.add(item.deepCopy());
				}
			});
			return result;
		}
		if (!existing.isObject() || !incoming.isObject()) {
			return existing;
		}
		ObjectNode result = ((ObjectNode) existing).deepCopy();
		for (Map.Entry<String, JsonNode> entry : incoming.properties()) {
			JsonNode current = result.get(entry.getKey());
			result.set(entry.getKey(), current == null || current.isNull()
				? entry.getValue().deepCopy()
				: mergeKeepingExisting(current, entry.getValue()));
		}
		return result;
	}

	/**
	 * Убирает значения прежней партии, которые новая заменяет: объекты — по ключам, массивы элементов
	 * с {@code key} — по элементам, остальное целиком. Значение, изменённое в мастерской, с прежним
	 * не совпадает и остаётся. Опустевшие объекты и массивы убираются.
	 *
	 * @return остаток; {@code null}, если ничего не осталось
	 */
	static JsonNode withoutPrevious(JsonNode existing, JsonNode previous) {
		if (existing == null || previous == null || existing.equals(previous)) {
			return previous == null ? existing : null;
		}
		if (existing.isArray() && previous.isArray() && keyed(existing) && keyed(previous)) {
			ArrayNode result = ((ArrayNode) existing).arrayNode();
			for (JsonNode item : existing) {
				boolean replaced = false;
				for (JsonNode old : previous) {
					replaced |= item.equals(old);
				}
				if (!replaced) {
					result.add(item.deepCopy());
				}
			}
			return result.isEmpty() ? null : result;
		}
		if (!existing.isObject() || !previous.isObject()) {
			return existing;
		}
		ObjectNode result = ((ObjectNode) existing).deepCopy();
		for (Map.Entry<String, JsonNode> entry : previous.properties()) {
			JsonNode rest = withoutPrevious(result.get(entry.getKey()), entry.getValue());
			if (rest == null) {
				result.remove(entry.getKey());
			} else {
				result.set(entry.getKey(), rest);
			}
		}
		return result.isEmpty() ? null : result;
	}

	/** Запись для отката: прежние и новые значения меняются местами. */
	static JsonNode reversed(JsonNode record) {
		ObjectNode result = ((ObjectNode) record).deepCopy();
		JsonNode previous = record.get("previous");
		result.set("mechanics", previous == null ? result.objectNode() : previous.deepCopy());
		result.set("previous", record.path("mechanics").deepCopy());
		return result;
	}

	/**
	 * Что записать в строку: колонка -> новый jsonb ({@code null} — очистить). Пусто — менять нечего.
	 *
	 * @param current текущие значения jsonb-колонок строки (текстом, {@code null} — NULL)
	 * @param record  запись партии
	 */
	static Map<String, String> plan(Target target, Map<String, String> current, JsonNode record) {
		Map<String, String> next = new LinkedHashMap<>();
		if (record.has("mechanics") && target.columns().contains("mechanics")) {
			String raw = current.get("mechanics");
			JsonNode existing = isEmptyJson(raw) ? null : LENIENT.readTree(raw);
			JsonNode merged = mergeKeepingExisting(withoutPrevious(existing, record.get("previous")), record.get("mechanics"));
			if (!merged.equals(existing)) {
				if (!merged.isEmpty()) {
					next.put("mechanics", LENIENT.writeValueAsString(merged));
				} else if (existing != null) {
					next.put("mechanics", null);
				}
			}
		}
		if (record.has("activeEffects") && target.columns().contains("active_effects")
			&& isEmptyJson(current.get("active_effects"))) {
			next.put("active_effects", LENIENT.writeValueAsString(record.get("activeEffects")));
		}
		if (record.has("damage") && target.columns().contains("damage") && isEmptyJson(current.get("damage"))) {
			next.put("damage", LENIENT.writeValueAsString(record.get("damage")));
		}
		if (record.has("startingEquipment") && target.columns().contains("starting_equipment")
			&& isEmptyJson(current.get("starting_equipment"))) {
			next.put("starting_equipment", LENIENT.writeValueAsString(record.get("startingEquipment")));
		}
		return next;
	}

	/** Массив объектов, у каждого из которых есть строковый key. */
	private static boolean keyed(JsonNode array) {
		for (JsonNode item : array) {
			if (!item.isObject() || !item.path("key").isString()) {
				return false;
			}
		}
		return true;
	}

	/** jsonb колонки пуст: NULL, {@code null}, {@code []} или {@code {}}. */
	static boolean isEmptyJson(String value) {
		if (value == null) {
			return true;
		}
		String trimmed = value.strip();
		return trimmed.equals("null") || trimmed.equals("[]") || trimmed.equals("{}");
	}

	/** Название для сверки: без регистра, лишних пробелов и разницы ё/е. */
	static String normalizeName(String name) {
		return name == null ? null : name.strip().replaceAll("\\s+", " ").replace('ё', 'е').replace('Ё', 'Е').toLowerCase(java.util.Locale.ROOT);
	}
}
