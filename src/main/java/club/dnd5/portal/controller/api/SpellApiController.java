package club.dnd5.portal.controller.api;

import club.dnd5.portal.util.markup.Markup;
import club.dnd5.portal.dto.api.FilterApi;
import club.dnd5.portal.dto.api.FilterValueApi;
import club.dnd5.portal.dto.api.RequestApi;
import club.dnd5.portal.dto.api.spell.ReferenceClassApi;
import club.dnd5.portal.dto.api.spell.SpellApi;
import club.dnd5.portal.dto.api.spell.SpellDetailApi;
import club.dnd5.portal.dto.api.spell.SpellLinkOptionsApi;
import club.dnd5.portal.dto.api.spell.SpellRequestApi;
import club.dnd5.portal.dto.api.spell.SpellSaveApi;
import club.dnd5.portal.dto.api.audit.RevisionInfoApi;
import club.dnd5.portal.dto.api.spells.SearchRequest;
import club.dnd5.portal.model.audit.RevisionOperation;
import club.dnd5.portal.service.AuditService;
import club.dnd5.portal.service.BookResolver;
import club.dnd5.portal.service.WorkshopPreview;
import club.dnd5.portal.exception.PageNotFoundException;
import club.dnd5.portal.model.AbilityType;
import club.dnd5.portal.model.DamageType;
import club.dnd5.portal.model.HealType;
import club.dnd5.portal.model.TimeUnit;
import club.dnd5.portal.model.book.Book;
import club.dnd5.portal.model.book.TypeBook;
import club.dnd5.portal.model.classes.HeroClass;
import club.dnd5.portal.model.classes.archetype.Archetype;
import club.dnd5.portal.model.races.Race;
import club.dnd5.portal.model.splells.MagicSchool;
import club.dnd5.portal.model.splells.Spell;
import club.dnd5.portal.model.splells.SpellDamage;
import club.dnd5.portal.model.splells.TimeCast;
import club.dnd5.portal.repository.classes.ArchetypeSpellRepository;
import club.dnd5.portal.repository.classes.ClassRepository;
import club.dnd5.portal.repository.datatable.SpellRepository;
import club.dnd5.portal.util.PageAndSortUtil;
import club.dnd5.portal.service.spell.SpellLinkService;
import club.dnd5.portal.service.spell.SpellPredicateBuilder;
import club.dnd5.portal.util.SpecificationUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.Valid;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Tag(name = "Заклинания", description = "API по заклинаниям")
@RequiredArgsConstructor
@RestController
public class SpellApiController {
	private static final String[][] classesMap = {{"1", "Бард"}, {"2", "Волшебник"}, {"3", "Друид"},
		{"4", "Жрец"}, {"5", "Колдун"}, {"6", "Паладин"}, {"7", "Следопыт"}, {"8", "Чародей"},
		{"14", "Изобретатель"}, {"22", "Шаман"}, {"23", "Магус"}};

	private static final String ENTITY_TYPE = "SPELL";

	private final SpellRepository spellRepository;
	private final ClassRepository classRepository;
	private final ArchetypeSpellRepository archetypeSpellRepository;
	private final BookResolver bookResolver;
	private final AuditService auditService;
	private final WorkshopPreview workshopPreview;
	private final SpellLinkService spellLinkService;

	@Operation(summary = "Получение краткого списка заклинаний")
	@PostMapping(value = "/api/v1/spells", produces = MediaType.APPLICATION_JSON_VALUE)
	public List<SpellApi> getSpells(@RequestBody SpellRequestApi request) {
		// Фильтры — в SpellPredicateBuilder (QueryDSL, jsonb).
		Pageable pageable = PageAndSortUtil.getPageable(request, "id");
		return spellRepository.findAll(SpellPredicateBuilder.build(request), pageable).toList()
			.stream()
			.map(SpellApi::new)
			.collect(Collectors.toList());
	}

	@Operation(summary = "Получение заклинания по английскому названию")
	@ApiResponses(value = {
		@ApiResponse(responseCode = "200", description = "Found the spell",
			content = {@Content(mediaType = "application/json",
				schema = @Schema(implementation = SpellDetailApi.class))}),
		@ApiResponse(responseCode = "400", description = "Invalid id supplied",
			content = @Content),
		@ApiResponse(responseCode = "404", description = "Spell not found",
			content = @Content)})
	@PostMapping(value = "/api/v1/spells/{englishName}", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<SpellDetailApi> getSpell(@PathVariable String englishName) {
		Spell spell = spellRepository.findByEnglishName(englishName.replace('_', ' ')).orElseThrow(PageNotFoundException::new);
		SpellDetailApi spellApi = getSpellDetail(spell);
		return ResponseEntity.ok(spellApi);
	}

	@Operation(summary = "Создание заклинания в мастерской")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional
	@PostMapping(value = "/api/v1/workshop/spells", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<SpellDetailApi> createSpell(@Valid @RequestBody SpellSaveApi request) {
		if (spellRepository.findByEnglishName(request.getEnglishName()).isPresent()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Spell with the same englishName already exists");
		}

		Spell spell = new Spell();
		spell.setBook(bookResolver.getCustomBook());
		applySpellRequest(spell, request);
		saveTimeCast(spell, request);
		Spell saved = spellRepository.saveAndFlush(spell);
		spellLinkService.applyLinks(saved, request);
		spellRepository.flush();
		auditService.record(ENTITY_TYPE, saved.getId(), RevisionOperation.CREATE, request);
		return ResponseEntity.ok(getSpellDetail(saved));
	}

	@Operation(summary = "Обновление заклинания в мастерской")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional
	@PatchMapping(value = "/api/v1/workshop/spells/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<SpellDetailApi> updateSpell(@PathVariable Integer id, @Valid @RequestBody SpellSaveApi request) {
		Spell spell = spellRepository.findById(id).orElseThrow(PageNotFoundException::new);
		if (spellRepository.findByEnglishName(request.getEnglishName())
			.filter(existing -> !existing.getId().equals(id))
			.isPresent()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Spell with the same englishName already exists");
		}

		auditService.record(ENTITY_TYPE, id, RevisionOperation.UPDATE, spellLinkService.fillLinks(new SpellSaveApi(spell), spell));
		applySpellRequest(spell, request);
		saveTimeCast(spell, request);
		spellLinkService.applyLinks(spell, request);
		spell.markUpdated();
		Spell saved = spellRepository.saveAndFlush(spell);
		return ResponseEntity.ok(getSpellDetail(saved));
	}

	@Operation(summary = "Заклинание в виде формы мастерской, со связями с классами, архетипами и расами")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional(readOnly = true)
	@GetMapping(value = "/api/v1/workshop/spells/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
	public SpellSaveApi getWorkshopSpell(@PathVariable Integer id) {
		Spell spell = spellRepository.findById(id).orElseThrow(PageNotFoundException::new);
		return spellLinkService.fillLinks(new SpellSaveApi(spell), spell);
	}

	@Operation(summary = "Классы, архетипы и расы, к которым можно привязать заклинание")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional(readOnly = true)
	@GetMapping(value = "/api/v1/workshop/spells/link-options", produces = MediaType.APPLICATION_JSON_VALUE)
	public SpellLinkOptionsApi getSpellLinkOptions() {
		return spellLinkService.getOptions();
	}

	@Operation(summary = "Предпросмотр заклинания без сохранения")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@PostMapping(value = "/api/v1/workshop/spells/preview", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<SpellDetailApi> previewSpell(@RequestParam(required = false) Integer id, @Valid @RequestBody SpellSaveApi request) {
		return workshopPreview.render(
			() -> {
				if (id == null) {
					createSpell(request);
				} else {
					updateSpell(id, request);
				}
			},
			() -> getSpell(request.getEnglishName().trim()));
	}

	@Operation(summary = "История изменений заклинания")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@GetMapping(value = "/api/v1/workshop/spells/{id}/revisions", produces = MediaType.APPLICATION_JSON_VALUE)
	public List<RevisionInfoApi> getSpellRevisions(@PathVariable Integer id) {
		spellRepository.findById(id).orElseThrow(PageNotFoundException::new);
		return auditService.getRevisions(ENTITY_TYPE, id);
	}

	@Operation(summary = "Состояние заклинания на указанной ревизии")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@GetMapping(value = "/api/v1/workshop/spells/{id}/revisions/{revision}", produces = MediaType.APPLICATION_JSON_VALUE)
	public SpellSaveApi getSpellRevision(@PathVariable Integer id, @PathVariable Integer revision) {
		spellRepository.findById(id).orElseThrow(PageNotFoundException::new);
		return auditService.getSnapshot(ENTITY_TYPE, id, revision, SpellSaveApi.class);
	}

	@Operation(summary = "Восстановление заклинания из ревизии")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional
	@PostMapping(value = "/api/v1/workshop/spells/{id}/revisions/{revision}/restore", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<SpellDetailApi> restoreSpellRevision(@PathVariable Integer id, @PathVariable Integer revision) {
		SpellSaveApi snapshot = auditService.getSnapshot(ENTITY_TYPE, id, revision, SpellSaveApi.class);
		return updateSpell(id, snapshot);
	}

	private SpellDetailApi getSpellDetail(Spell spell) {
		SpellDetailApi spellApi = new SpellDetailApi(spell);
		List<Archetype> archetypes = archetypeSpellRepository.findAllBySpell(spell.getId());
		if (!archetypes.isEmpty()) {
			spellApi.setSubclasses(archetypes.stream().map(ReferenceClassApi::new).collect(Collectors.toList()));
		}
		List<Race> races = spellRepository.findAllRaceBySpell(spell.getId());
		if (!races.isEmpty()) {
			spellApi.setRaces(races.stream().map(ReferenceClassApi::new).collect(Collectors.toList()));
		}
		return spellApi;
	}

	private void applySpellRequest(Spell spell, SpellSaveApi request) {
		spell.setName(request.getName().trim());
		spell.setEnglishName(request.getEnglishName().trim());
		spell.setLevel(request.getLevel());
		spell.setSchool(request.getSchool());
		spell.setAdditionalType(trimToNull(request.getAdditionalType()));
		spell.setRitual(Boolean.TRUE.equals(request.getRitual()));
		spell.setConcentration(Boolean.TRUE.equals(request.getConcentration()));
		spell.setVerbalComponent(request.isVerbalComponent());
		spell.setSomaticComponent(request.isSomaticComponent());
		spell.setConsumable(Boolean.TRUE.equals(request.getConsumable()));
		spell.setAdditionalMaterialComponent(trimToNull(request.getMaterialComponent()));
		spell.setDistance(request.getRange().trim());
		spell.setDuration(request.getDuration().trim());
		// редактор мастерской присылает разметку core-api — как она хранится в базе
		spell.setDescription(Markup.trimBlocks(request.getDescription()));
		spell.setUpperLevel(Markup.emptyToNull(Markup.trimBlocks(request.getUpper())));
		spell.setDamage(SpellDamage.normalize(request.getDamage()));
		spell.setSrd(Boolean.FALSE);
		if (request.getDamageType() != null) {
			spell.setDamageType(new ArrayList<>(new LinkedHashSet<>(request.getDamageType())));
		}
		if (spell.getDamageType() == null) {
			spell.setDamageType(new ArrayList<>());
		}
		if (spell.getHealType() == null) {
			spell.setHealType(new ArrayList<>());
		}
		if (spell.getSavingthrows() == null) {
			spell.setSavingthrows(new ArrayList<>());
		}
		if (spell.getHeroClass() == null) {
			spell.setHeroClass(new ArrayList<>());
		}
		bookResolver.find(request.getSource()).ifPresent(spell::setBook);
	}

	private void saveTimeCast(Spell spell, SpellSaveApi request) {
		if (spell.getTimes() == null) {
			spell.setTimes(new ArrayList<>());
		}
		TimeCast timeCast;
		if (spell.getTimes().isEmpty()) {
			timeCast = new TimeCast();
			spell.getTimes().add(timeCast);
		} else {
			timeCast = spell.getTimes().get(0);
		}
		timeCast.setNumber(request.getTimeNumber());
		timeCast.setUnit(request.getTimeUnit());
		timeCast.setCondition(trimToNull(request.getTimeCondition()));
	}

	private String trimToNull(String value) {
		if (!StringUtils.hasText(value)) {
			return null;
		}
		return value.trim();
	}

	@Operation(summary = "Фильтры для заклинаний")
	@PostMapping("/api/v1/filters/spells")
	public FilterApi getFilter() {
		FilterApi filters = new FilterApi();
		List<FilterApi> sources = new ArrayList<>();
		for (TypeBook typeBook : TypeBook.values()) {
			List<Book> books = spellRepository.findBook(typeBook);
			if (!books.isEmpty()) {
				FilterApi filter = new FilterApi(typeBook.getName(), typeBook.name());
				filter.setValues(books.stream()
					.map(book -> new FilterValueApi(book.getSource(), book.getSource(), Boolean.TRUE, book.getName()))
					.collect(Collectors.toList()));
				sources.add(filter);
			}
		}
		filters.setSources(sources);

		List<FilterApi> otherFilters = new ArrayList<>();

		otherFilters.add(getLevelsFilter(9));

		FilterApi spellClassFilter = new FilterApi("Классы", "class");
		spellClassFilter.setValues(Arrays.stream(classesMap).map(strings -> new FilterValueApi(strings[1], strings[0]))
			.collect(Collectors.toList()));
		otherFilters.add(spellClassFilter);

		FilterApi schoolSpellFilter = new FilterApi("Школа", "school");
		schoolSpellFilter.setValues(
			Arrays.stream(MagicSchool.values())
				.map(school -> new FilterValueApi(school.getName(), school.name()))
				.collect(Collectors.toList()));
		otherFilters.add(getSchoolsFilter());

		FilterApi ritualFilter = new FilterApi("Ритуал", "ritual");
		List<FilterValueApi> values = new ArrayList<>(2);
		values.add(new FilterValueApi("да", "yes"));
		values.add(new FilterValueApi("нет", "no"));
		ritualFilter.setValues(values);
		otherFilters.add(ritualFilter);

		FilterApi concentrationFilter = new FilterApi("Концентрация", "concentration");
		values = new ArrayList<>(2);
		values.add(new FilterValueApi("требуется", "yes"));
		values.add(new FilterValueApi("не требуется", "no"));
		concentrationFilter.setValues(values);
		otherFilters.add(concentrationFilter);

		FilterApi damageTypeFilter = new FilterApi("Тип урона", "damageType");
		damageTypeFilter.setValues(
			DamageType.getSpellDamage().stream()
				.map(value -> new FilterValueApi(value.getCyrillicName(), value.name()))
				.collect(Collectors.toList()));
		otherFilters.add(damageTypeFilter);

		FilterApi healTypeFilter = new FilterApi("Лечение", "healType");
		healTypeFilter.setValues(Arrays.stream(HealType.values())
				.map(t -> new FilterValueApi(t.getName(), t.name()))
				.collect(Collectors.toList()));
		otherFilters.add(healTypeFilter);

		FilterApi savingthrowFilter = new FilterApi("Спасбросок", "savingThrow");
		savingthrowFilter.setValues(AbilityType.getBaseAbility().stream()
				.map(t -> new FilterValueApi(t.getCyrilicName(), t.name()))
				.collect(Collectors.toList()));
		otherFilters.add(savingthrowFilter);

		FilterApi timecastFilter = new FilterApi("Время накладывания", "timecast");
		values = new ArrayList<>();
		values.add(new FilterValueApi("бонусное действие", "1 BONUS"));
		values.add(new FilterValueApi("реакция", "1 REACTION"));
		values.add(new FilterValueApi("действие", "1 ACTION"));
		values.add(new FilterValueApi("ход", "1 ROUND"));
		values.add(new FilterValueApi("1 минута", "1 MINUTE"));
		values.add(new FilterValueApi("10 минут", "10 MINUTE"));
		values.add(new FilterValueApi("1 час", "1 HOUR"));
		values.add(new FilterValueApi("8 час", "8 HOUR"));
		values.add(new FilterValueApi("12 час", "12 HOUR"));
		values.add(new FilterValueApi("24 час", "24 HOUR"));
		timecastFilter.setValues(values);
		otherFilters.add(timecastFilter);

		FilterApi distanceFilter = new FilterApi("Дистанция", "distance");
		values = new ArrayList<>();
		values.add(new FilterValueApi("на себя", "На себя"));
		values.add(new FilterValueApi("касание", "Касание"));
		values.add(new FilterValueApi("5 футов", "5 футов"));
		values.add(new FilterValueApi("10 футов", "10 футов"));
		values.add(new FilterValueApi("20 футов", "20 футов"));
		values.add(new FilterValueApi("25 футов", "25 футов"));
		values.add(new FilterValueApi("30 футов", "30 футов"));
		values.add(new FilterValueApi("40 футов", "40 футов"));
		values.add(new FilterValueApi("50 футов", "50 футов"));
		values.add(new FilterValueApi("60 футов", "60 футов"));
		values.add(new FilterValueApi("90 футов", "90 футов"));
		values.add(new FilterValueApi("100 футов", "100 футов"));
		values.add(new FilterValueApi("120 футов", "120 футов"));
		values.add(new FilterValueApi("150 футов", "150 футов"));
		values.add(new FilterValueApi("300 футов", "300 футов"));
		values.add(new FilterValueApi("400 футов", "400 футов"));
		values.add(new FilterValueApi("1000 футов", "1000 футов"));
		values.add(new FilterValueApi("1 миля", "1 миля"));
		values.add(new FilterValueApi("500 миль", "500 миль"));
		distanceFilter.setValues(values);
		otherFilters.add(distanceFilter);

		FilterApi durationFilter = new FilterApi("Длительность", "duration");
		values = new ArrayList<>();
		values.add(new FilterValueApi("Мгновенная", "Мгновенная"));
		values.add(new FilterValueApi("1 раунд", "1 раунд"));
		values.add(new FilterValueApi("1 минута", "1 минута"));
		values.add(new FilterValueApi("10 минут", "10 минут"));
		values.add(new FilterValueApi("1 час", "1 час"));
		values.add(new FilterValueApi("8 часов", "8 часов"));
		values.add(new FilterValueApi("12 часов", "12 часов"));
		values.add(new FilterValueApi("24 часа", "24 часа"));
		values.add(new FilterValueApi("1 день", "1 день"));
		values.add(new FilterValueApi("7 дней", "7 дней"));
		values.add(new FilterValueApi("10 дней", "10 дней"));
		values.add(new FilterValueApi("1 год", "1 год"));
		durationFilter.setValues(values);
		otherFilters.add(durationFilter);

		otherFilters.add(getComponentsFilter());

		filters.setOther(otherFilters);
		return filters;
	}

	@Operation(summary = "Получение фильтров заклинаний для класса")
	@PostMapping("/api/v1/filters/spells/{englishClassName}")
	public FilterApi getByClassFilter(@PathVariable String englishClassName) {
		FilterApi filters = new FilterApi();

		HeroClass heroClass = classRepository.findByEnglishName(englishClassName.replace('_', ' ')).orElseThrow(PageNotFoundException::new);
		List<FilterApi> otherFilters = new ArrayList<>();
		if (heroClass.getEnglishName().equals("Warlock")) {
			otherFilters.add(getLevelsFilter(Spell.MAX_LEVEL));
		} else {
			otherFilters.add(getLevelsFilter(heroClass.getSpellcasterType().getMaxSpellLevel()));
		}
		otherFilters.add(getComponentsFilter());
		otherFilters.add(getSchoolsFilter());

		List<FilterApi> customFilters = new ArrayList<>();
		FilterApi customFilter = new FilterApi();
		customFilter.setName("Классы");
		customFilter.setKey("class");
		customFilter.setHidden(Boolean.TRUE);
		FilterValueApi customValue = new FilterValueApi();
		customValue.setLabel(heroClass.getCapitalazeName());
		customValue.setDefaultValue(Boolean.TRUE);
		customValue.setKey(String.valueOf(heroClass.getId()));
		customFilter.setValues(Collections.singletonList(customValue));
		customFilters.add(customFilter);
		otherFilters.add(customFilter);

		filters.setOther(otherFilters);
		return filters;
	}

	@Operation(summary = "Получение фильтров заклинаний для архетипа")
	@PostMapping("/api/v1/filters/spells/{englishClassName}/{englishArchetypeName}")
	public FilterApi getByClassFilter(@PathVariable String englishClassName, @PathVariable String englishArchetypeName) {
		FilterApi filters = new FilterApi();

		HeroClass heroClass = classRepository.findByEnglishName(englishClassName.replace('_', ' ')).orElseThrow(PageNotFoundException::new);
		List<FilterApi> otherFilters = new ArrayList<>();
		if (heroClass.getEnglishName().equals("Warlock")) {
			otherFilters.add(getLevelsFilter(Spell.MAX_LEVEL));
		} else {
			otherFilters.add(getLevelsFilter(heroClass.getSpellcasterType().getMaxSpellLevel()));
		}
		otherFilters.add(getComponentsFilter());
		otherFilters.add(getSchoolsFilter());

		List<FilterApi> customFilters = new ArrayList<>();
		FilterApi customFilter = new FilterApi();
		customFilter.setName("Классы");
		customFilter.setKey("class");
		customFilter.setHidden(Boolean.TRUE);

		FilterValueApi customValue = new FilterValueApi();
		customValue.setLabel(heroClass.getCapitalazeName());
		customValue.setDefaultValue(Boolean.TRUE);
		if ("Eldritch_Knight".equalsIgnoreCase(englishArchetypeName) ||
			"Arcane_Trickster".equalsIgnoreCase(englishArchetypeName)) {
			customValue.setKey(String.valueOf(2));
		} else {
			customValue.setKey(String.valueOf(heroClass.getId()));
		}
		customFilter.setValues(Collections.singletonList(customValue));
		customFilters.add(customFilter);
		otherFilters.add(customFilter);

		filters.setOther(otherFilters);

		return filters;
	}

	private FilterApi getLevelsFilter(int maxLevel) {
		FilterApi levelFilter = new FilterApi("Уровень", "level");
		levelFilter.setValues(IntStream.rangeClosed(0, maxLevel)
			.mapToObj(level -> new FilterValueApi(level == 0 ? "заговор" : String.valueOf(level), String.valueOf(level)))
			.collect(Collectors.toList()));
		return levelFilter;
	}

	private FilterApi getSchoolsFilter() {
		FilterApi schoolSpellFilter = new FilterApi("Школа", "school");
		schoolSpellFilter.setValues(
			Arrays.stream(MagicSchool.values())
				.map(school -> new FilterValueApi(school.getName(), school.name()))
				.collect(Collectors.toList()));
		return schoolSpellFilter;
	}

	private FilterApi getComponentsFilter() {
		FilterApi componentsSpellFilter = new FilterApi("Компоненты", "components");
		List<FilterValueApi> componentValues = new ArrayList<>();
		componentValues.add(new FilterValueApi("вербальный", "1"));
		componentValues.add(new FilterValueApi("соматический", "2"));
		componentValues.add(new FilterValueApi("материальный", "3"));
		componentValues.add(new FilterValueApi("расходуемый", "4"));
		componentValues.add(new FilterValueApi("не расходуемый", "5"));

		componentsSpellFilter.setValues(componentValues);
		return componentsSpellFilter;
	}
}
