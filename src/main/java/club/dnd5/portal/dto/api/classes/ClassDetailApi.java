package club.dnd5.portal.dto.api.classes;

import club.dnd5.portal.model.mechanics.ClassMechanics;
import club.dnd5.portal.model.effect.ActiveEffect;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;

import club.dnd5.portal.dto.api.SourceApi;
import club.dnd5.portal.dto.api.spells.SpellFilter;
import club.dnd5.portal.model.AbilityType;
import club.dnd5.portal.model.Rest;
import club.dnd5.portal.model.SkillType;
import club.dnd5.portal.model.SpellcasterType;
import club.dnd5.portal.model.book.Book;
import club.dnd5.portal.model.classes.FeatureOption;
import club.dnd5.portal.model.classes.FeatureOptionList;
import club.dnd5.portal.model.classes.FeatureOptionsChoice;
import club.dnd5.portal.model.classes.FeatureScaling;
import club.dnd5.portal.model.classes.FeatureLevelDefinition;
import club.dnd5.portal.model.classes.HeroClass;
import club.dnd5.portal.model.classes.HeroClassTrait;
import club.dnd5.portal.model.classes.Option;
import club.dnd5.portal.model.classes.SpellLevelDefinition;
import club.dnd5.portal.model.classes.StartingEquipmentLine;
import club.dnd5.portal.model.classes.archetype.Archetype;
import club.dnd5.portal.model.classes.archetype.ArchetypeSpell;
import club.dnd5.portal.model.classes.archetype.ArchetypeSpellLevelType;
import club.dnd5.portal.model.classes.archetype.ArchetypeTrait;
import club.dnd5.portal.model.splells.Spell;
import lombok.Getter;
import lombok.Setter;

@JsonInclude(Include.NON_NULL)

@Getter
@Setter
public class ClassDetailApi extends ClassApi {
	private Collection<ClassTabAp> tabs = new ArrayList<>(5);
	private Collection<String> images;
	private SpellFilter customFilter;
	private String archetypeName;
	private ClassTraitsApi traits;
	/** Блоки разметки core-api. */
	private List<String> description;
	private String accusativeName;
	private AbilityType spellAbility;
	private SpellcasterType spellcasterType;
	private Collection<AbilityType> primaryAbilities;
	private Collection<SkillType> availableSkillsRaw;
	private String optionType;
	private Rest slotsReset;
	private int enabledArhitypeLevel;
	private Short page;
	private Collection<ClassTraitApi> classTraits;
	private Collection<FeatureLevelSaveApi> tableColumns;
	private ArchetypeSpellTableApi archetypeSpellTable;
	/** Механика для листа персонажа (модель core-api): у класса — класса, у архетипа — архетипа. */
	private ClassMechanics mechanics;
	/** Активные эффекты (Active Effects VTTG): у класса — класса, у архетипа — архетипа. */
	private List<ActiveEffect> activeEffects;

	public ClassDetailApi(HeroClass heroClass, Collection<String> images, ClassRequestApi request) {
		super(heroClass, request);
		this.images = images;
		description = heroClass.getDescription();
		accusativeName = heroClass.getAccusativeName();
		spellAbility = heroClass.getSpellAbility();
		spellcasterType = heroClass.getSpellcasterType();
		primaryAbilities = heroClass.getPrimaryAbilities() == null ? Collections.emptyList() : heroClass.getPrimaryAbilities();
		availableSkillsRaw = heroClass.getAvailableSkills() == null ? Collections.emptyList() : heroClass.getAvailableSkills();
		optionType = heroClass.getOptionType() == null ? null : heroClass.getOptionType().getCode();
		slotsReset = heroClass.getSlotsReset();
		enabledArhitypeLevel = heroClass.getEnabledArhitypeLevel();
		page = heroClass.getPage();
		mechanics = heroClass.getMechanics();
		activeEffects = heroClass.getActiveEffects();
		classTraits = heroClass.getTraits() == null
			? Collections.emptyList()
			: heroClass.getTraits()
				.stream()
				.filter(trait -> !trait.isArchitype())
				.map(ClassTraitApi::new)
				.collect(Collectors.toList());
		tableColumns = heroClass.getFeatureLevelDefenitions() == null
			? Collections.emptyList()
			: heroClass.getFeatureLevelDefenitions().stream().map(FeatureLevelSaveApi::new).collect(Collectors.toList());
		// вкладки с raw=true фронтенд строит из этого же ответа; url — страница класса
		String classUrl = String.format("/classes/%s", heroClass.getUrlName());
		tabs.add(new ClassTabAp("Навыки", classUrl, "traits", 0, true));
		tabs.add(new ClassTabAp("Описание", classUrl, "description", 1, true));
		if (heroClass.getSpellcasterType() != null && heroClass.getSpellcasterType() != SpellcasterType.NONE) {
			tabs.add(new ClassTabAp("Заклинания", String.format("/filters/spells/%s", heroClass.getUrlName()), "spells", 2, false));
		}
		if (heroClass.getOptionType() != null) {
			tabs.add(new ClassTabAp(heroClass.getOptionType().getDisplayName(), String.format("/filters/options/%s", heroClass.getUrlName()), "options", 3, false));
		}
		if (heroClass.getArchetypeName() != null) {
			archetypeName = heroClass.getArchetypeName();
		}
		traits = new ClassTraitsApi(heroClass, null);
	}

	public ClassDetailApi(Archetype archetype, Collection<String> images, ClassRequestApi request) {
		super(archetype.getHeroClass(), request);
		name.setRus(name.getRus() + " " + archetype.getCapitalizeName());
		name.setEng(name.getEng() + " " + archetype.getEnglishName());
		// У архетипа своя книга: бейдж источника в шапке — по ней, а не по классу
		setSource(new SourceApi(archetype.getBook(), archetype.getPage()));
		HeroClass heroClass = archetype.getHeroClass();
		this.images = images;
		archetypeSpellTable = toArchetypeSpellTable(archetype);
		mechanics = archetype.getMechanics();
		activeEffects = archetype.getActiveEffects();
		String archetypeUrl = String.format("/classes/%s/%s", heroClass.getUrlName(), archetype.getUrlName());
		tabs.add(new ClassTabAp("Навыки", archetypeUrl, "traits", 0, true));
		tabs.add(new ClassTabAp("Описание", archetypeUrl, "description", 1, true));
		if (heroClass.getSpellcasterType() != SpellcasterType.NONE || archetype.getSpellcasterType() != null) {
			tabs.add(new ClassTabAp("Заклинания", String.format("/filters/spells/%s/%s", heroClass.getUrlName(), archetype.getUrlName()), "spells", 2, false));
		}
		if (heroClass.getOptionType() != null) {
			tabs.add(new ClassTabAp(heroClass.getOptionType().getDisplayName(), String.format("/filters/options/%s", heroClass.getUrlName()), "options", 3, false));
		}
		if (archetype.getOptionType() != null) {
			tabs.add(new ClassTabAp(archetype.getOptionType().getDisplayName(), String.format("/filters/options/%s/%s", heroClass.getUrlName(), archetype.getUrlName()), "options", 4, false));
		}
		traits = new ClassTraitsApi(heroClass, archetype);
	}

	private ArchetypeSpellTableApi toArchetypeSpellTable(Archetype archetype) {
		return new ArchetypeSpellTableApi(
			archetype.getSpellLevelType() == null
				? ArchetypeSpellLevelType.CLASS_LEVEL
				: archetype.getSpellLevelType(),
			archetype.getHeroClass().getGenitiveName(),
			toArchetypeSpellLevels(archetype)
		);
	}

	private Collection<ArchetypeSpellLevelApi> toArchetypeSpellLevels(Archetype archetype) {
		if (archetype.getSpells() == null) {
			return Collections.emptyList();
		}
		return archetype.getSpells()
			.stream()
			.filter(archetypeSpell -> archetypeSpell.getLevel() > 0 && archetypeSpell.getSpell() != null)
			.collect(Collectors.groupingBy(ArchetypeSpell::getLevel))
			.entrySet()
			.stream()
			.sorted(java.util.Map.Entry.comparingByKey())
			.map(entry -> new ArchetypeSpellLevelApi(entry.getKey(), entry.getValue()))
			.collect(Collectors.toList());
	}

	@Getter
	public static class ArchetypeSpellTableApi {
		private final ArchetypeSpellLevelType levelType;
		private final String classNameGenitive;
		private final Collection<ArchetypeSpellLevelApi> levels;

		private ArchetypeSpellTableApi(
			ArchetypeSpellLevelType levelType,
			String classNameGenitive,
			Collection<ArchetypeSpellLevelApi> levels
		) {
			this.levelType = levelType;
			this.classNameGenitive = classNameGenitive;
			this.levels = levels;
		}
	}

	@Getter
	public static class ArchetypeSpellLevelApi {
		private final int level;
		private final Collection<ArchetypeSpellApi> spells;

		private ArchetypeSpellLevelApi(int level, Collection<ArchetypeSpell> spells) {
			this.level = level;
			this.spells = spells.stream()
				.sorted(Comparator.comparing(archetypeSpell -> archetypeSpell.getSpell().getName()))
				.map(ArchetypeSpellApi::new)
				.collect(Collectors.toList());
		}
	}

	@Getter
	public static class ArchetypeSpellApi {
		private final String name;
		private final String englishName;
		private final String url;
		private final String advanced;

		private ArchetypeSpellApi(ArchetypeSpell archetypeSpell) {
			Spell spell = archetypeSpell.getSpell();
			name = spell.getName();
			englishName = spell.getEnglishName();
			url = String.format("/spells/%s", spell.getUrlName());
			advanced = archetypeSpell.getAdvenced();
		}
	}

	@Getter
	public static class ClassTraitApi {
		private final Integer id;
		private final String name;
		private final String suffix;
		private final int level;
		/** Блоки разметки core-api. */
		private final List<String> description;
		private final boolean optional;
		private final String child;
		/** Рост по уровням. */
		private final List<FeatureScaling> scaling;
		/** Списки вариантов умения и их настройка (форма мастерской). */
		private final List<FeatureOptionList> optionLists;
		/** Механика для листа персонажа (модель core-api); {@code null} — не заполнена. */
		@JsonInclude(JsonInclude.Include.NON_NULL)
		private final ClassMechanics mechanics;
		/** Активные эффекты (Active Effects VTTG); {@code null} — нет. */
		@JsonInclude(JsonInclude.Include.NON_NULL)
		private final List<ActiveEffect> activeEffects;

		private ClassTraitApi(HeroClassTrait trait) {
			id = trait.getId();
			name = trait.getName();
			suffix = trait.getSuffix();
			level = trait.getLevel();
			description = trait.getDescription();
			optional = trait.getOptional() == 1;
			child = trait.getChild();
			scaling = scalingOf(trait.getScaling());
			optionLists = trait.getOptionLists() == null ? Collections.emptyList() : trait.getOptionLists();
			mechanics = trait.getMechanics();
			activeEffects = trait.getActiveEffects();
		}
	}

	/**
	 * Списки вариантов умения для страницы класса и листа: варианты — с адресом в разделе
	 * «Особенности классов»; на странице подкласса скрытые варианты умений класса не показываются.
	 *
	 * @param lists списки умения
	 * @param hideHidden убрать варианты «скрывать в подклассе»
	 * @return списки для ответа
	 */
	private static List<FeatureOptionListApi> optionListApisOf(List<FeatureOptionList> lists, boolean hideHidden) {
		if (lists == null) {
			return Collections.emptyList();
		}
		return lists.stream()
			.map(list -> new FeatureOptionListApi(list, hideHidden))
			.collect(Collectors.toList());
	}

	/** Список вариантов умения на странице класса и в листе. */
	@Getter
	public static class FeatureOptionListApi {
		/** Тип списка: по нему лист различает списки одного умения; {@code null} — без типа. */
		@JsonInclude(JsonInclude.Include.NON_NULL)
		private final String type;
		/** Название списка. */
		@JsonInclude(JsonInclude.Include.NON_NULL)
		private final String name;
		/** Варианты. */
		private final List<FeatureOptionApi> options;
		/** Выбор из вариантов для листа; {@code null} — справка. */
		@JsonInclude(JsonInclude.Include.NON_NULL)
		private final FeatureOptionsChoice choice;

		private FeatureOptionListApi(FeatureOptionList list, boolean hideHidden) {
			type = list.getType();
			name = list.getName();
			options = (list.getOptions() == null ? Collections.<FeatureOption>emptyList() : list.getOptions()).stream()
				.filter(option -> !hideHidden || !option.isHideInSubclasses())
				.map(FeatureOptionApi::new)
				.collect(Collectors.toList());
			choice = list.getChoice();
		}
	}

	/** Вариант умения на странице класса: поля варианта и адрес в разделе «Особенности классов». */
	@Getter
	public static class FeatureOptionApi {
		private final String name;
		private final String englishName;
		private final String url;
		private final Integer level;
		private final String prerequisite;
		private final String additional;
		private final List<String> description;
		private final boolean repeatable;
		/** Механика для листа персонажа; {@code null} — не заполнена. */
		@JsonInclude(JsonInclude.Include.NON_NULL)
		private final ClassMechanics mechanics;
		/** Активные эффекты; {@code null} — нет. */
		@JsonInclude(JsonInclude.Include.NON_NULL)
		private final List<ActiveEffect> activeEffects;

		private FeatureOptionApi(FeatureOption option) {
			name = option.getName();
			englishName = option.getEnglishName();
			url = option.url();
			level = option.getLevel();
			prerequisite = option.getPrerequisite();
			additional = option.getAdditional();
			description = option.getDescription();
			repeatable = option.isRepeatable();
			mechanics = option.getMechanics();
			activeEffects = option.getActiveEffects();
		}
	}

	/**
	 * Рост умения: {@code null} старых строк — пустой список.
	 *
	 * @param scaling рост из сущности
	 * @return рост для ответа
	 */
	private static List<FeatureScaling> scalingOf(List<FeatureScaling> scaling) {
		return scaling == null ? Collections.emptyList() : scaling;
	}

	@Getter
	public static class ClassTraitsApi {
		private final int diceHp;
		/** Блоки разметки core-api. */
		private final List<String> armor;
		/** Блоки разметки core-api. */
		private final List<String> weapon;
		/** Блоки разметки core-api. */
		private final List<String> tools;
		private final String savingThrows;
		private final int skillAvailableCount;
		private final Collection<String> availableSkills;
		/** Блоки разметки core-api. */
		private final List<String> equipment;
		/** Стартовое снаряжение структурой; {@code null} — не заполнено, показывается текст {@code equipment}. */
		private final List<StartingEquipmentLine> startingEquipment;
		private final Collection<FeatureLevelApi> classFeatureLevels;
		private final Collection<FeatureLevelApi> archetypeFeatureLevels;
		private final Collection<LevelRowApi> levels;
		private final Collection<TraitApi> features;
		private final TraitApi archetype;

		private ClassTraitsApi(HeroClass heroClass, Archetype archetype) {
			diceHp = heroClass.getDiceHp();
			armor = heroClass.getArmor();
			weapon = heroClass.getWeapon();
			tools = heroClass.getTools();
			savingThrows = heroClass.getSavingThrows();
			skillAvailableCount = heroClass.getSkillAvailableCount();
			availableSkills = heroClass.getAvailableSkills() == null
				? Collections.emptyList()
				: heroClass.getAvailableSkills()
				.stream()
				.map(SkillType::getCyrilicName)
				.collect(Collectors.toList());
			equipment = heroClass.getEquipment();
			startingEquipment = heroClass.getStartingEquipment();
			classFeatureLevels = toFeatureLevels(heroClass.getFeatureLevelDefenitions());
			archetypeFeatureLevels = archetype == null
				? Collections.emptyList()
				: toFeatureLevels(archetype.getFeatureLevelDefenitions());
			this.archetype = archetype == null ? null : new TraitApi(archetype);
			levels = IntStream.rangeClosed(1, 20)
				.mapToObj(level -> new LevelRowApi(heroClass, archetype, level))
				.collect(Collectors.toList());
			features = buildFeatures(heroClass, archetype);
		}

		private Collection<FeatureLevelApi> toFeatureLevels(List<FeatureLevelDefinition> definitions) {
			if (definitions == null) {
				return Collections.emptyList();
			}
			return definitions.stream().map(FeatureLevelApi::new).collect(Collectors.toList());
		}

		private Collection<TraitApi> buildFeatures(HeroClass heroClass, Archetype archetype) {
			Collection<TraitApi> result = new ArrayList<>();
			heroClass.getTraits()
				.stream()
				.filter(trait -> trait.getChild() == null)
				.filter(trait -> archetype == null || !trait.isArchitype())
				.forEach(trait -> result.add(new TraitApi(trait, archetype != null)));
			if (archetype != null) {
				archetype.getFeats()
					.stream()
					.filter(trait -> trait.getChild() == null)
					.forEach(trait -> result.add(new TraitApi(trait, archetype)));
			}
			return result.stream()
				.sorted(Comparator.comparingInt(TraitApi::getLevel))
				.collect(Collectors.toList());
		}
	}

	@Getter
	public static class FeatureLevelApi {
		private final String name;
		private final String prefix;
		private final String suffix;

		private FeatureLevelApi(FeatureLevelDefinition definition) {
			name = definition.getName();
			prefix = definition.getPrefix();
			suffix = definition.getSufix();
		}
	}

	@Getter
	public static class LevelRowApi {
		private final int level;
		private final int proficiencyBonus;
		private final Collection<TraitLinkApi> traits;
		private final Collection<String> classFeatureValues;
		private final Collection<String> archetypeFeatureValues;
		private final Collection<String> spellSlots;

		private LevelRowApi(HeroClass heroClass, Archetype archetype, int level) {
			this.level = level;
			proficiencyBonus = proficiencyBonus(level);
			traits = buildTraitLinks(heroClass, archetype, level);
			classFeatureValues = toFeatureValues(heroClass.getFeatureLevelDefenitions(), level);
			archetypeFeatureValues = archetype == null
				? Collections.emptyList()
				: toFeatureValues(archetype.getFeatureLevelDefenitions(), level);
			spellSlots = toSpellSlots(heroClass, archetype, level);
		}

		private int proficiencyBonus(int level) {
			if (level < 5) {
				return 2;
			}
			if (level < 9) {
				return 3;
			}
			if (level < 13) {
				return 4;
			}
			if (level < 17) {
				return 5;
			}
			return 6;
		}

		private Collection<TraitLinkApi> buildTraitLinks(HeroClass heroClass, Archetype archetype, int level) {
			Collection<TraitLinkApi> result = new ArrayList<>();
			if (archetype != null) {
				archetype.getFeats()
					.stream()
					.filter(trait -> trait.getLevel() == level)
					.sorted(Comparator.comparing(ArchetypeTrait::getName))
					.forEach(trait -> result.add(new TraitLinkApi(trait)));
				archetype.getFeats()
					.forEach(trait -> scalingOf(trait.getScaling()).stream()
						.filter(row -> row.getLevel() == level)
						.forEach(row -> result.add(new TraitLinkApi(trait, row))));
			}
			heroClass.getTraits(level)
				.stream()
				.filter(trait -> !trait.isArchitype())
				.forEach(trait -> result.add(new TraitLinkApi(trait)));
			heroClass.getTraits()
				.stream()
				.filter(trait -> !trait.isArchitype())
				.forEach(trait -> scalingOf(trait.getScaling()).stream()
					.filter(row -> row.getLevel() == level)
					.filter(row -> archetype == null || !row.isHideInSubclasses())
					.forEach(row -> result.add(new TraitLinkApi(trait, row))));
			return result;
		}

		private Collection<String> toFeatureValues(List<FeatureLevelDefinition> definitions, int level) {
			if (definitions == null) {
				return Collections.emptyList();
			}
			return definitions.stream()
				.map(definition -> formatFeatureValue(definition, level))
				.collect(Collectors.toList());
		}

		private String formatFeatureValue(FeatureLevelDefinition definition, int level) {
			byte value = definition.getByLevel(level);
			if (value == 0) {
				return "—";
			}
			if (value == -1) {
				return "∞";
			}
			return String.format("%s%d%s",
				Objects.toString(definition.getPrefix(), ""),
				value,
				Objects.toString(definition.getSufix(), ""));
		}

		private Collection<String> toSpellSlots(HeroClass heroClass, Archetype archetype, int level) {
			if (archetype != null && archetype.getLevelDefenitions() != null && !archetype.getLevelDefenitions().isEmpty()) {
				return toSpellSlots(archetype.getLevelDefenitions(), level, SpellcasterType.PARTLY.getMaxSpellLevel());
			}
			if (heroClass.getSpellcasterType() == null || heroClass.getSpellcasterType() == SpellcasterType.NONE || heroClass.getSpellcasterType() == SpellcasterType.PARTLY) {
				return Collections.emptyList();
			}
			return toSpellSlots(heroClass.getLevelDefenitions(), level, heroClass.getSpellcasterType().getMaxSpellLevel());
		}

		private Collection<String> toSpellSlots(List<SpellLevelDefinition> definitions, int level, int maxSpellLevel) {
			if (definitions == null || definitions.size() < level) {
				return Collections.emptyList();
			}
			List<SpellLevelDefinition> sortedDefinitions = definitions.stream()
				.sorted(Comparator.comparing(SpellLevelDefinition::getLevel))
				.collect(Collectors.toList());
			SpellLevelDefinition definition = sortedDefinitions.get(level - 1);
			List<Byte> slots = Arrays.asList(
				definition.getSlot1(),
				definition.getSlot2(),
				definition.getSlot3(),
				definition.getSlot4(),
				definition.getSlot5(),
				definition.getSlot6(),
				definition.getSlot7(),
				definition.getSlot8(),
				definition.getSlot9());
			return slots.stream()
				.limit(maxSpellLevel)
				.map(slot -> slot == null || slot == 0 ? "—" : slot.toString())
				.collect(Collectors.toList());
		}
	}

	@Getter
	public static class TraitLinkApi {
		private final String name;
		private final String anchor;
		private final boolean archetypeFeature;

		private TraitLinkApi(HeroClassTrait trait) {
			name = normalizeTraitName(trait.getName(), trait.getSuffix());
			String child = trait.getChild() == null ? trait.getId().toString() : trait.getChild();
			anchor = String.format("#c%s", child);
			archetypeFeature = false;
		}

		private TraitLinkApi(ArchetypeTrait trait) {
			name = normalizeTraitName(trait.getName(), trait.getSuffix());
			anchor = String.format("#a%d", trait.getId());
			archetypeFeature = true;
		}

		/** Строка роста умения класса: ссылка ведёт на само умение. */
		private TraitLinkApi(HeroClassTrait trait, FeatureScaling row) {
			name = normalizeTraitName(row.displayName(trait.getName()), scalingSuffix(row));
			String child = trait.getChild() == null ? trait.getId().toString() : trait.getChild();
			anchor = String.format("#c%s", child);
			archetypeFeature = false;
		}

		/** Строка роста умения архетипа. */
		private TraitLinkApi(ArchetypeTrait trait, FeatureScaling row) {
			name = normalizeTraitName(row.displayName(trait.getName()), scalingSuffix(row));
			anchor = String.format("#a%d", trait.getId());
			archetypeFeature = true;
		}

		private static String scalingSuffix(FeatureScaling row) {
			return row.getAdditional() == null ? "" : " " + row.getAdditional();
		}

		private static String normalizeTraitName(String name, String suffix) {
			return String.format("%s%s",
				Objects.toString(name, "").toLowerCase().trim(),
				Objects.toString(suffix, ""));
		}
	}

	@Getter
	public static class TraitApi {
		private final String id;
		private final String name;
		private final int level;
		private final String type;
		/** Блоки разметки core-api. */
		private final List<String> description;
		private final Source source;
		private final boolean optional;
		private final boolean archetypeFeature;
		private final boolean archetypeRoot;
		/** Рост по уровням. */
		private final List<FeatureScaling> scaling;
		/** Списки вариантов умения; пусто — вариантов нет. */
		private final List<FeatureOptionListApi> optionLists;
		/** Механика для листа персонажа (модель core-api); {@code null} — не заполнена. */
		@JsonInclude(JsonInclude.Include.NON_NULL)
		private final ClassMechanics mechanics;
		/** Активные эффекты (Active Effects VTTG); {@code null} — нет. */
		@JsonInclude(JsonInclude.Include.NON_NULL)
		private final List<ActiveEffect> activeEffects;

		private TraitApi(HeroClassTrait trait) {
			this(trait, false);
		}

		private TraitApi(HeroClassTrait trait, boolean isSubclassPage) {
			id = String.format("c%d", trait.getId());
			name = trait.getName();
			level = trait.getLevel();
			type = String.format("%d-й уровень", trait.getLevel());
			description = trait.getDescription();
			source = new Source(trait.getBook());
			optional = trait.getOptional() == 1;
			archetypeFeature = false;
			archetypeRoot = false;
			scaling = scalingOf(trait.getScaling());
			optionLists = optionListApisOf(trait.getOptionLists(), isSubclassPage);
			mechanics = trait.getMechanics();
			activeEffects = trait.getActiveEffects();
		}

		private TraitApi(Archetype archetype) {
			id = String.format("ad%d", archetype.getId());
			name = archetype.getCapitalizeName();
			level = archetype.getLevel();
			type = archetype.getHeroClass().getArchetypeName();
			description = archetype.getDescription();
			source = new Source(archetype.getBook());
			optional = false;
			archetypeFeature = true;
			archetypeRoot = true;
			scaling = Collections.emptyList();
			optionLists = Collections.emptyList();
			mechanics = archetype.getMechanics();
			activeEffects = archetype.getActiveEffects();
		}

		private TraitApi(ArchetypeTrait trait, Archetype archetype) {
			id = String.format("a%d", trait.getId());
			name = trait.getName();
			level = trait.getLevel();
			type = String.format("%d-й уровень, умение %s", trait.getLevel(), archetype.getGenitiveName());
			description = trait.getDescription();
			source = new Source(trait.getBook());
			optional = false;
			archetypeFeature = true;
			archetypeRoot = false;
			scaling = scalingOf(trait.getScaling());
			optionLists = optionListApisOf(trait.getOptionLists(), false);
			mechanics = trait.getMechanics();
			activeEffects = trait.getActiveEffects();
		}
	}

	@Getter
	public static class Source {
		private final String name;
		private final String shortName;

		private Source(Book book) {
			name = book == null ? null : book.getName();
			shortName = book == null ? null : book.getSource();
		}
	}
}
