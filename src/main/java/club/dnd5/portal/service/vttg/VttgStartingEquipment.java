package club.dnd5.portal.service.vttg;

import club.dnd5.portal.model.classes.StartingEquipmentItem;
import club.dnd5.portal.model.classes.StartingEquipmentLine;
import club.dnd5.portal.model.classes.StartingEquipmentOption;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Стартовое снаряжение в формате VTTG ({@code equipmentOptions}): игрок берёт ОДИН вариант целиком,
 * и его позиции мастер настройки кладёт в инвентарь.
 *
 * <p>На сайте снаряжение 2014 года устроено иначе: выдаются ВСЕ строки, а выбор — внутри строки
 * («молитвенник или молитвенный барабан»). Поэтому варианты VTTG — все сочетания выборов. Когда их
 * больше {@link #MAX_VARIANTS}, вариант один, а выбор остаётся позицией «А или Б»: перебирать
 * десятки почти одинаковых наборов хуже, чем поправить одну позицию в инвентаре.</p>
 *
 * <p>Адрес предмета не отдаётся: раздела предметов в выгрузке 2014 нет, и VTTG заводит позицию по
 * названию.</p>
 */
final class VttgStartingEquipment {
	static final int MAX_VARIANTS = 6;
	private static final String GOLD = "GC";
	private static final String OR = " или ";

	/** Подписи категорий выбора ({@link StartingEquipmentLine#CATEGORIES}). */
	private static final Map<String, String> CATEGORIES = Map.ofEntries(
		Map.entry("SIMPLE_WEAPON", "Простое оружие на выбор"),
		Map.entry("MARTIAL_WEAPON", "Воинское оружие на выбор"),
		Map.entry("SIMPLE_MELEE_WEAPON", "Простое рукопашное оружие на выбор"),
		Map.entry("MARTIAL_MELEE_WEAPON", "Воинское рукопашное оружие на выбор"),
		Map.entry("SIMPLE_RANGED_WEAPON", "Простое дальнобойное оружие на выбор"),
		Map.entry("MARTIAL_RANGED_WEAPON", "Воинское дальнобойное оружие на выбор"),
		Map.entry("ARMOR_LIGHT", "Лёгкий доспех на выбор"),
		Map.entry("ARMOR_MEDIUM", "Средний доспех на выбор"),
		Map.entry("ARMOR_HEAVY", "Тяжёлый доспех на выбор"),
		Map.entry("INSTRUMENT", "Музыкальный инструмент на выбор"),
		Map.entry("ARTISAN_TOOLS", "Инструменты ремесленника на выбор"));

	private VttgStartingEquipment() {
	}

	/**
	 * Варианты снаряжения.
	 *
	 * @param lines      строки снаряжения; {@code null} — структурного снаряжения нет
	 * @param startMoney золотые предыстории: добавляются к каждому варианту
	 * @param text       снаряжение текстом сайта: описание единственного варианта
	 * @return варианты; пусто, если структурного снаряжения нет
	 */
	static List<Map<String, Object>> options(List<StartingEquipmentLine> lines, int startMoney, String text) {
		List<List<StartingEquipmentOption>> choices = lines == null ? List.of() : lines.stream()
			.filter(Objects::nonNull)
			.map(line -> line.getOptions().stream().filter(Objects::nonNull).toList())
			.filter(options -> !options.isEmpty())
			.toList();
		if (choices.isEmpty()) {
			return List.of();
		}
		long variants = choices.stream().mapToLong(List::size).reduce(1, (left, right) -> Math.min(left * right, 1_000));
		boolean expanded = variants > 1 && variants <= MAX_VARIANTS;

		List<Variant> result = new ArrayList<>(List.of(new Variant(List.of(), Math.max(startMoney, 0))));
		for (List<StartingEquipmentOption> options : choices) {
			if (options.size() > 1 && !expanded) {
				Map<String, Object> item = item(options.stream()
					.map(VttgStartingEquipment::label).collect(Collectors.joining(OR)), 1, null);
				result.replaceAll(variant -> variant.with(List.of(item), 0));
				continue;
			}
			List<Variant> next = new ArrayList<>();
			for (Variant variant : result) {
				for (StartingEquipmentOption option : options) {
					next.add(variant.with(items(option), option.getCoins() == null ? 0 : option.getCoins()));
				}
			}
			result = next;
		}
		return result.stream()
			.map(variant -> variant.toVttg(expanded || VttgText.isBlank(text) ? null : text))
			.toList();
	}

	private static List<Map<String, Object>> items(StartingEquipmentOption option) {
		return option.getItems().stream()
			.map(item -> item(name(item), item.getQuantity() == null ? 1 : item.getQuantity(), item.getDescription()))
			.toList();
	}

	private static Map<String, Object> item(String name, int quantity, String description) {
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("name", name);
		if (quantity > 1) {
			result.put("quantity", quantity);
		}
		if (!VttgText.isBlank(description)) {
			result.put("description", description.trim());
		}
		return result;
	}

	private static String name(StartingEquipmentItem item) {
		return StartingEquipmentItem.KIND_CHOICE.equals(item.getKind())
			? CATEGORIES.getOrDefault(item.getCategory(), VttgText.orEmpty(item.getName()))
			: VttgText.orEmpty(item.getName()).trim();
	}

	/** Вариант строки одной подписью: «2 Кинжал, 10 зм». */
	private static String label(StartingEquipmentOption option) {
		return describe(items(option), option.getCoins() == null ? 0 : option.getCoins());
	}

	private static String describe(List<Map<String, Object>> items, int coins) {
		List<String> parts = new ArrayList<>();
		for (Map<String, Object> item : items) {
			String quantity = item.containsKey("quantity") ? item.get("quantity") + " " : "";
			String note = item.containsKey("description") ? " (" + item.get("description") + ")" : "";
			parts.add(quantity + item.get("name") + note);
		}
		if (coins > 0) {
			parts.add(coins + " зм");
		}
		return String.join(", ", parts);
	}

	private record Variant(List<Map<String, Object>> items, int coins) {
		Variant with(List<Map<String, Object>> added, int addedCoins) {
			List<Map<String, Object>> all = new ArrayList<>(items);
			all.addAll(added);
			return new Variant(all, coins + addedCoins);
		}

		Map<String, Object> toVttg(String text) {
			Map<String, Object> option = new LinkedHashMap<>();
			option.put("description", text == null ? VttgText.escape(describe(items, coins)) : text);
			if (!items.isEmpty()) {
				option.put("items", items);
			}
			if (coins > 0) {
				option.put("coins", coins);
				option.put("coin", GOLD);
			}
			return option;
		}
	}
}
