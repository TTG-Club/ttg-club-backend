package club.dnd5.portal.controller.api;

import club.dnd5.portal.util.markup.Markup;
import club.dnd5.portal.dto.api.FilterApi;
import club.dnd5.portal.dto.api.FilterValueApi;
import club.dnd5.portal.dto.api.classes.ClassApi;
import club.dnd5.portal.dto.api.classes.ClassDetailApi;
import club.dnd5.portal.dto.api.classes.ClassRequestApi;
import club.dnd5.portal.dto.api.classes.ClassSaveApi;
import club.dnd5.portal.dto.api.classes.ArchetypeEditApi;
import club.dnd5.portal.dto.api.classes.ArchetypeSaveApi;
import club.dnd5.portal.dto.api.classes.FeatureLevelSaveApi;
import club.dnd5.portal.dto.api.audit.RevisionInfoApi;
import club.dnd5.portal.exception.PageNotFoundException;
import club.dnd5.portal.model.audit.RevisionOperation;
import club.dnd5.portal.service.AuditService;
import club.dnd5.portal.service.BookResolver;
import club.dnd5.portal.service.FeatureOptionProjection;
import club.dnd5.portal.service.OptionTypeResolver;
import club.dnd5.portal.service.WorkshopPreview;
import club.dnd5.portal.model.Dice;
import club.dnd5.portal.model.book.Book;
import club.dnd5.portal.model.book.TypeBook;
import club.dnd5.portal.model.classes.FeatureScaling;
import club.dnd5.portal.model.classes.HeroClass;
import club.dnd5.portal.model.classes.HeroClassTrait;
import club.dnd5.portal.model.classes.FeatureLevelDefinition;
import club.dnd5.portal.model.classes.StartingEquipmentLine;
import club.dnd5.portal.model.classes.archetype.Archetype;
import club.dnd5.portal.model.classes.archetype.ArchetypeSpellLevelType;
import club.dnd5.portal.model.classes.archetype.ArchetypeTrait;
import club.dnd5.portal.model.image.ImageType;
import club.dnd5.portal.repository.ImageRepository;
import club.dnd5.portal.repository.classes.ArchetypeRepository;
import club.dnd5.portal.repository.classes.ArchetypeTraitRepository;
import club.dnd5.portal.repository.classes.ClassRepository;
import club.dnd5.portal.repository.classes.HeroClassTraitRepository;
import club.dnd5.portal.util.SpecificationUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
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

import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Tag(name = "Класс", description = "API классов")
@RequiredArgsConstructor
@RestController
public class ClassApiController {
	private static final String ENTITY_TYPE_CLASS = "CLASS";
	private static final String ENTITY_TYPE_ARCHETYPE = "ARCHETYPE";

	private final ClassRepository classRepo;
	private final ArchetypeRepository archetypeRepository;
	private final ImageRepository imageRepository;
	private final BookResolver bookResolver;
	private final HeroClassTraitRepository heroClassTraitRepository;
	private final ArchetypeTraitRepository archetypeTraitRepository;
	private final AuditService auditService;
	private final WorkshopPreview workshopPreview;
	private final OptionTypeResolver optionTypeResolver;
	private final FeatureOptionProjection featureOptionProjection;

	@PostMapping(value = "/api/v1/classes", produces = MediaType.APPLICATION_JSON_VALUE)
	public List<ClassApi> getClasses(@RequestBody ClassRequestApi request) {
		Specification<HeroClass> specification = null;
		if (request.getFilter() != null) {
			if (!CollectionUtils.isEmpty(request.getFilter().getHitdice())) {
				specification = SpecificationUtil.getAndSpecification(null,
						(root, query, cb) -> root.get("diceHp").in(request.getFilter().getHitdice()));
			}
		}
		String search = ClassApi.getSearch(request);
		// порядок по id, как отдавал MySQL (в PostgreSQL порядок строк без ORDER BY не гарантирован)
		return classRepo.findAll(SpecificationUtil.orAll(specification), Sort.by("id"))
				.stream()
				.map(classObject -> new ClassApi(classObject, request))
				// Поиск находит класс по его названию или по названию подкласса
				.filter(classApi -> search == null || ClassApi.matches(classApi.getName().getRus(), classApi.getName().getEng(), search)
						|| !classApi.getArchetypes().isEmpty())
				.filter(classApi -> request.getFilter() == null || request.getFilter().getBooks()
						.contains(classApi.getSource().getShortName()) || (classApi.isSidekick() && request.getFilter().getBooks().contains("TCE")))
				.collect(Collectors.toList());
	}

	@PostMapping(value = "/api/v1/classes/{englishName}", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<ClassDetailApi> getClassInfo(@RequestBody(required = false) ClassRequestApi request, @PathVariable String englishName) {
		HeroClass heroClass = classRepo.findByEnglishName(englishName.replace('_', ' ')).orElseThrow(PageNotFoundException::new);
		Collection<String> images = imageRepository.findAllByTypeAndRefId(ImageType.CLASS, heroClass.getId());
		return ResponseEntity.ok(new ClassDetailApi(heroClass, images, request == null ? new ClassRequestApi() : request));
	}

	@PostMapping(value = "/api/v1/classes/{className}/{archetypeName}", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<ClassDetailApi> getArchetypeInfo(@RequestBody(required = false) ClassRequestApi request, @PathVariable String className,
			@PathVariable String archetypeName) {
		HeroClass heroClass = classRepo.findByEnglishName(className.replace('_', ' ')).orElseThrow(PageNotFoundException::new);
		Archetype archetype = heroClass.getArchetypes().stream().filter(a -> a.getEnglishName().equalsIgnoreCase(archetypeName.replace('_', ' '))).findFirst().get();
		Collection<String> images = imageRepository.findAllByTypeAndRefId(ImageType.SUBCLASS, archetype.getId());
		return ResponseEntity.ok(new ClassDetailApi(archetype, images, request == null ? new ClassRequestApi() : request));
	}

	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional
	@PostMapping(value = "/api/v1/workshop/classes", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<ClassDetailApi> createClass(@Valid @RequestBody ClassSaveApi request) {
		if (classRepo.findByEnglishName(request.getEnglishName()).isPresent()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Class with the same englishName already exists");
		}
		HeroClass heroClass = new HeroClass();
		heroClass.setBook(bookResolver.getCustomBook());
		heroClass.setLevelDefenitions(Collections.emptyList());
		heroClass.setFeatureLevelDefenitions(new ArrayList<>());
		heroClass.setSpells(Collections.emptyList());
		heroClass.setTraits(Collections.emptyList());
		heroClass.setArchetypes(Collections.emptyList());
		applyClassRequest(heroClass, request);
		syncFeatureLevelDefinitions(heroClass.getFeatureLevelDefenitions(), request.getTableColumns());
		HeroClass saved = classRepo.saveAndFlush(heroClass);
		syncClassTraits(saved, request);
		saved.setTraits(heroClassTraitRepository.findAllByHeroClassIdAndArchitypeFalse(saved.getId()));
		auditService.record(ENTITY_TYPE_CLASS, saved.getId(), RevisionOperation.CREATE, request);
		return ResponseEntity.ok(new ClassDetailApi(saved, Collections.emptyList(), new ClassRequestApi()));
	}

	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional
	@PatchMapping(value = "/api/v1/workshop/classes/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<ClassDetailApi> updateClass(@PathVariable Integer id, @Valid @RequestBody ClassSaveApi request) {
		HeroClass heroClass = classRepo.findById(id).orElseThrow(PageNotFoundException::new);
		classRepo.findByEnglishName(request.getEnglishName())
			.filter(existing -> !existing.getId().equals(id))
			.ifPresent(existing -> {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Class with the same englishName already exists");
		});
		auditService.record(ENTITY_TYPE_CLASS, id, RevisionOperation.UPDATE,
			new ClassSaveApi(heroClass, heroClassTraitRepository.findAllByHeroClassIdAndArchitypeFalse(id)));
		applyClassRequest(heroClass, request);
		if (heroClass.getFeatureLevelDefenitions() == null) {
			heroClass.setFeatureLevelDefenitions(new ArrayList<>());
		}
		syncFeatureLevelDefinitions(heroClass.getFeatureLevelDefenitions(), request.getTableColumns());
		heroClass.markUpdated();
		HeroClass saved = classRepo.saveAndFlush(heroClass);
		syncClassTraits(saved, request);
		saved.setTraits(heroClassTraitRepository.findAllByHeroClassIdAndArchitypeFalse(saved.getId()));
		Collection<String> images = imageRepository.findAllByTypeAndRefId(ImageType.CLASS, saved.getId());
		return ResponseEntity.ok(new ClassDetailApi(saved, images, new ClassRequestApi()));
	}

	@Operation(summary = "Предпросмотр класса без сохранения")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@PostMapping(value = "/api/v1/workshop/classes/preview", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<ClassDetailApi> previewClass(@RequestParam(required = false) Integer id, @Valid @RequestBody ClassSaveApi request) {
		return workshopPreview.render(
			() -> {
				if (id == null) {
					createClass(request);
				} else {
					updateClass(id, request);
				}
			},
			() -> getClassInfo(null, request.getEnglishName().trim()));
	}

	@Operation(summary = "История изменений класса")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@GetMapping(value = "/api/v1/workshop/classes/{id}/revisions", produces = MediaType.APPLICATION_JSON_VALUE)
	public List<RevisionInfoApi> getClassRevisions(@PathVariable Integer id) {
		classRepo.findById(id).orElseThrow(PageNotFoundException::new);
		return auditService.getRevisions(ENTITY_TYPE_CLASS, id);
	}

	@Operation(summary = "Состояние класса на указанной ревизии")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@GetMapping(value = "/api/v1/workshop/classes/{id}/revisions/{revision}", produces = MediaType.APPLICATION_JSON_VALUE)
	public ClassSaveApi getClassRevision(@PathVariable Integer id, @PathVariable Integer revision) {
		classRepo.findById(id).orElseThrow(PageNotFoundException::new);
		return auditService.getSnapshot(ENTITY_TYPE_CLASS, id, revision, ClassSaveApi.class);
	}

	@Operation(summary = "Восстановление класса из ревизии")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional
	@PostMapping(value = "/api/v1/workshop/classes/{id}/revisions/{revision}/restore", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<ClassDetailApi> restoreClassRevision(@PathVariable Integer id, @PathVariable Integer revision) {
		ClassSaveApi snapshot = auditService.getSnapshot(ENTITY_TYPE_CLASS, id, revision, ClassSaveApi.class);
		return updateClass(id, snapshot);
	}

	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@PostMapping(value = "/api/v1/workshop/classes/{className}/{archetypeName}", produces = MediaType.APPLICATION_JSON_VALUE)
	public ArchetypeEditApi getArchetypeForEdit(@PathVariable String className, @PathVariable String archetypeName) {
		HeroClass heroClass = classRepo.findByEnglishName(className.replace('_', ' ')).orElseThrow(PageNotFoundException::new);
		Archetype archetype = archetypeRepository.findByHeroClassIdAndEnglishNameIgnoreCase(heroClass.getId(), archetypeName.replace('_', ' '))
			.orElseThrow(PageNotFoundException::new);
		return new ArchetypeEditApi(archetype, archetypeTraitRepository.findAllByArchetypeId(archetype.getId()));
	}

	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional
	@PatchMapping(value = "/api/v1/workshop/classes/archetypes/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
	public ArchetypeEditApi updateArchetype(@PathVariable Integer id, @Valid @RequestBody ArchetypeSaveApi request) {
		Archetype archetype = archetypeRepository.findById(id).orElseThrow(PageNotFoundException::new);
		archetypeRepository.findByHeroClassIdAndEnglishNameIgnoreCase(archetype.getHeroClass().getId(), request.getEnglishName().trim())
			.filter(existing -> !existing.getId().equals(id)).ifPresent(existing -> {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Archetype with the same englishName already exists");
			});
		auditService.record(ENTITY_TYPE_ARCHETYPE, id, RevisionOperation.UPDATE,
			new ArchetypeSaveApi(archetype, archetypeTraitRepository.findAllByArchetypeId(id)));
		archetype.setName(request.getName().trim()); archetype.setEnglishName(request.getEnglishName().trim());
		archetype.setGenitiveName(trimToNull(request.getGenitiveName())); archetype.setDescription(Markup.trimBlocks(request.getDescription()));
		archetype.setLevel(request.getLevel()); archetype.setSpellcasterType(request.getSpellcasterType());
		archetype.setOptionType(optionTypeResolver.resolve(request.getOptionType()));
		archetype.setSpellLevelType(request.getSpellLevelType() == null
			? ArchetypeSpellLevelType.CLASS_LEVEL
			: request.getSpellLevelType());
		archetype.setPage(request.getPage());
		// механика: присланная заменяет сохранённую целиком; null — оставить как есть (редактор без механики её не стирает)
		if (request.getMechanics() != null) {
			archetype.setMechanics(request.getMechanics());
		}
		if (request.getActiveEffects() != null) {
			archetype.setActiveEffects(request.getActiveEffects());
		}
		if (archetype.getFeatureLevelDefenitions() == null) {
			archetype.setFeatureLevelDefenitions(new ArrayList<>());
		}
		syncFeatureLevelDefinitions(archetype.getFeatureLevelDefenitions(), request.getTableColumns());
		archetype.markUpdated();
		Archetype saved = archetypeRepository.saveAndFlush(archetype);
		syncArchetypeTraits(saved, request);
		return new ArchetypeEditApi(saved, archetypeTraitRepository.findAllByArchetypeId(saved.getId()));
	}

	@Operation(summary = "Предпросмотр архетипа без сохранения")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@PostMapping(value = "/api/v1/workshop/classes/archetypes/preview", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<ClassDetailApi> previewArchetype(@RequestParam Integer id, @Valid @RequestBody ArchetypeSaveApi request) {
		return workshopPreview.render(
			() -> {
				updateArchetype(id, request);
			},
			() -> getArchetypePreview(id));
	}

	@Operation(summary = "История изменений архетипа")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@GetMapping(value = "/api/v1/workshop/classes/archetypes/{id}/revisions", produces = MediaType.APPLICATION_JSON_VALUE)
	public List<RevisionInfoApi> getArchetypeRevisions(@PathVariable Integer id) {
		archetypeRepository.findById(id).orElseThrow(PageNotFoundException::new);
		return auditService.getRevisions(ENTITY_TYPE_ARCHETYPE, id);
	}

	@Operation(summary = "Состояние архетипа на указанной ревизии")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@GetMapping(value = "/api/v1/workshop/classes/archetypes/{id}/revisions/{revision}", produces = MediaType.APPLICATION_JSON_VALUE)
	public ArchetypeSaveApi getArchetypeRevision(@PathVariable Integer id, @PathVariable Integer revision) {
		archetypeRepository.findById(id).orElseThrow(PageNotFoundException::new);
		return auditService.getSnapshot(ENTITY_TYPE_ARCHETYPE, id, revision, ArchetypeSaveApi.class);
	}

	@Operation(summary = "Восстановление архетипа из ревизии")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional
	@PostMapping(value = "/api/v1/workshop/classes/archetypes/{id}/revisions/{revision}/restore", produces = MediaType.APPLICATION_JSON_VALUE)
	public ArchetypeEditApi restoreArchetypeRevision(@PathVariable Integer id, @PathVariable Integer revision) {
		ArchetypeSaveApi snapshot = auditService.getSnapshot(ENTITY_TYPE_ARCHETYPE, id, revision, ArchetypeSaveApi.class);
		return updateArchetype(id, snapshot);
	}

	/**
	 * Карточка архетипа, как на странице архетипа.
	 */
	private ResponseEntity<ClassDetailApi> getArchetypePreview(Integer id) {
		Archetype archetype = archetypeRepository.findById(id).orElseThrow(PageNotFoundException::new);
		return getArchetypeInfo(null, archetype.getHeroClass().getEnglishName(), archetype.getEnglishName());
	}

	private void syncArchetypeTraits(Archetype archetype, ArchetypeSaveApi request) {
		if (request.getTraits() == null) return;
		Map<Integer, ArchetypeTrait> existing = archetypeTraitRepository.findAllByArchetypeId(archetype.getId()).stream()
			.collect(Collectors.toMap(ArchetypeTrait::getId, trait -> trait));
		List<ArchetypeTrait> traits = request.getTraits().stream()
			.filter(trait -> StringUtils.hasText(trait.getName()) && !CollectionUtils.isEmpty(Markup.trimBlocks(trait.getDescription())))
			.map(value -> {
				ArchetypeTrait trait = value.getId() == null ? new ArchetypeTrait() : existing.getOrDefault(value.getId(), new ArchetypeTrait());
				trait.setName(value.getName().trim()); trait.setSuffix(trimToNull(value.getSuffix())); trait.setLevel(value.getLevel());
				trait.setDescription(Markup.trimBlocks(value.getDescription())); trait.setChild(trimToNull(value.getChild()));
				trait.setArchetype(archetype); trait.setBook(archetype.getBook());
				// варианты: старый клиент их не присылает (null) — тогда и тип, и выбор остаются как есть
				if (value.getOptions() != null) {
					String optionsType = trimToNull(value.getOptionsType());
					optionTypeResolver.resolve(optionsType);
					trait.setOptionsType(optionsType);
					trait.setOptionsName(trimToNull(value.getOptionsName()));
					trait.setOptions(FeatureOptionProjection.normalize(value.getOptions()));
					trait.setOptionsChoice(value.getOptionsChoice());
				}
				// рост: присланный заменяет сохранённый; null — оставить как есть
				if (value.getScaling() != null) {
					trait.setScaling(FeatureScaling.normalize(value.getScaling(), false));
				}
				// механика: присланная заменяет сохранённую целиком; null — оставить как есть (редактор без механики её не стирает)
				if (value.getMechanics() != null) {
					trait.setMechanics(value.getMechanics());
				}
				if (value.getActiveEffects() != null) {
					trait.setActiveEffects(value.getActiveEffects());
				}
				return trait;
			}).collect(Collectors.toList());
		archetypeTraitRepository.saveAll(traits); archetypeTraitRepository.flush();
		// раздел «Особенности классов» — копия вариантов умений
		traits.forEach(trait -> featureOptionProjection.sync(trait.getOptionsType(), trait.getOptions(), archetype.getBook()));
		List<Integer> retained = traits.stream().map(ArchetypeTrait::getId).collect(Collectors.toList());
		existing.values().stream().filter(trait -> !retained.contains(trait.getId())).forEach(archetypeTraitRepository::delete);
	}

	@PostMapping("/api/v1/filters/classes")
	public FilterApi getClassFilter() {
		return getClassFilters();
	}
	private FilterApi getClassFilters() {
		FilterApi filters = new FilterApi();
		List<FilterApi> classSources = new ArrayList<>();
		for (TypeBook typeBook : TypeBook.values()) {
			List<Book> books = Stream.concat(classRepo.findBook(typeBook).stream(), archetypeRepository.findBook(typeBook).stream()).distinct().collect(Collectors.toList());
			if (!books.isEmpty()) {
				FilterApi filter = new FilterApi(typeBook.getName(), typeBook.name());
				filter.setValues(books.stream()
						.map(book -> new FilterValueApi(book.getSource(), book.getSource(),	Boolean.TRUE, book.getName()))
						.collect(Collectors.toList()));
				classSources.add(filter);
			}
		}
		filters.setSources(classSources);

		List<FilterApi> others = new ArrayList<>();
		FilterApi hillDiceFilter = new FilterApi("Кость хитов", "hitdice");
		hillDiceFilter.setValues(
				Stream.of(Dice.d6, Dice.d8, Dice.d10, Dice.d12)
				.map(dice -> new FilterValueApi(dice.getName(), dice.getMaxValue()))
				.collect(Collectors.toList())
		);
		others.add(hillDiceFilter);
		filters.setOther(others);
		return filters;
	}

	private void applyClassRequest(HeroClass heroClass, ClassSaveApi request) {
		heroClass.setName(request.getName().trim());
		heroClass.setEnglishName(request.getEnglishName().trim());
		heroClass.setAccusativeName(trimToNull(request.getAccusativeName()));
		heroClass.setDescription(Markup.trimBlocks(request.getDescription()));
		heroClass.setDiceHp(request.getDiceHp());
		heroClass.setArmor(Markup.emptyToNull(Markup.trimBlocks(request.getArmor())));
		heroClass.setWeapon(Markup.emptyToNull(Markup.trimBlocks(request.getWeapon())));
		heroClass.setTools(Markup.emptyToNull(Markup.trimBlocks(request.getTools())));
		heroClass.setSavingThrows(trimToNull(request.getSavingThrows()));
		heroClass.setArchetypeName(trimToNull(request.getArchetypeName()));
		heroClass.setEquipment(Markup.emptyToNull(Markup.trimBlocks(request.getEquipment())));
		// стартовое снаряжение: null — оставить как есть (старый редактор его не присылает), [] — очистить
		if (request.getStartingEquipment() != null) {
			heroClass.setStartingEquipment(StartingEquipmentLine.normalize(request.getStartingEquipment()));
		}
		heroClass.setSpellAbility(request.getSpellAbility());
		heroClass.setSpellcasterType(request.getSpellcasterType());
		heroClass.setPrimaryAbilities(request.getPrimaryAbilities() == null ? new ArrayList<>() : new ArrayList<>(request.getPrimaryAbilities()));
		heroClass.setEnabledArhitypeLevel(request.getEnabledArhitypeLevel());
		heroClass.setSkillAvailableCount(request.getSkillAvailableCount());
		heroClass.setAvailableSkills(request.getAvailableSkills() == null ? new ArrayList<>() : new ArrayList<>(request.getAvailableSkills()));
		heroClass.setOptionType(optionTypeResolver.resolve(request.getOptionType()));
		heroClass.setSlotsReset(request.getSlotsReset());
		heroClass.setSidekick(request.isSidekick());
		heroClass.setIcon(trimToNull(request.getIcon()));
		heroClass.setPage(request.getPage());
		// механика: присланная заменяет сохранённую целиком; null — оставить как есть (редактор без механики её не стирает)
		if (request.getMechanics() != null) {
			heroClass.setMechanics(request.getMechanics());
		}
		if (request.getActiveEffects() != null) {
			heroClass.setActiveEffects(request.getActiveEffects());
		}
		bookResolver.find(request.getSource()).ifPresent(heroClass::setBook);
	}

	private void syncFeatureLevelDefinitions(List<FeatureLevelDefinition> definitions, List<FeatureLevelSaveApi> requests) {
		if (requests == null) {
			return;
		}
		Map<Integer, FeatureLevelDefinition> existingById = definitions.stream()
			.filter(definition -> definition.getId() != null)
			.collect(Collectors.toMap(FeatureLevelDefinition::getId, definition -> definition));
		List<FeatureLevelDefinition> updated = requests.stream()
			.filter(request -> StringUtils.hasText(request.getName()))
			.map(request -> {
				FeatureLevelDefinition definition = request.getId() == null
					? new FeatureLevelDefinition()
					: existingById.getOrDefault(request.getId(), new FeatureLevelDefinition());
				applyFeatureLevelDefinition(definition, request);
				return definition;
			})
			.collect(Collectors.toList());
		definitions.clear();
		definitions.addAll(updated);
	}

	private void applyFeatureLevelDefinition(FeatureLevelDefinition definition, FeatureLevelSaveApi request) {
		List<Byte> levels = request.getLevels();
		definition.setName(request.getName().trim());
		definition.setPrefix(trimToNull(request.getPrefix()));
		definition.setSufix(trimToNull(request.getSuffix()));
		definition.setL1(levelValue(levels, 0)); definition.setL2(levelValue(levels, 1));
		definition.setL3(levelValue(levels, 2)); definition.setL4(levelValue(levels, 3));
		definition.setL5(levelValue(levels, 4)); definition.setL6(levelValue(levels, 5));
		definition.setL7(levelValue(levels, 6)); definition.setL8(levelValue(levels, 7));
		definition.setL9(levelValue(levels, 8)); definition.setL10(levelValue(levels, 9));
		definition.setL11(levelValue(levels, 10)); definition.setL12(levelValue(levels, 11));
		definition.setL13(levelValue(levels, 12)); definition.setL14(levelValue(levels, 13));
		definition.setL15(levelValue(levels, 14)); definition.setL16(levelValue(levels, 15));
		definition.setL17(levelValue(levels, 16)); definition.setL18(levelValue(levels, 17));
		definition.setL19(levelValue(levels, 18)); definition.setL20(levelValue(levels, 19));
	}

	private byte levelValue(List<Byte> levels, int index) {
		return levels == null || levels.size() <= index || levels.get(index) == null ? 0 : levels.get(index);
	}

	private void syncClassTraits(HeroClass heroClass, ClassSaveApi request) {
		if (request.getClassTraits() == null) {
			return;
		}
		List<HeroClassTrait> existingTraits = heroClassTraitRepository.findAllByHeroClassIdAndArchitypeFalse(heroClass.getId());
		Map<Integer, HeroClassTrait> existingById = existingTraits.stream()
			.collect(Collectors.toMap(HeroClassTrait::getId, trait -> trait));
		List<HeroClassTrait> traits = request.getClassTraits().stream()
			.filter(traitRequest -> StringUtils.hasText(traitRequest.getName()))
			.filter(traitRequest -> !CollectionUtils.isEmpty(Markup.trimBlocks(traitRequest.getDescription())))
			.map(traitRequest -> {
				HeroClassTrait trait = traitRequest.getId() == null
					? new HeroClassTrait()
					: existingById.getOrDefault(traitRequest.getId(), new HeroClassTrait());
				trait.setName(traitRequest.getName().trim());
				trait.setSuffix(trimToNull(traitRequest.getSuffix()));
				trait.setLevel(traitRequest.getLevel());
				trait.setDescription(Markup.trimBlocks(traitRequest.getDescription()));
				trait.setOptional(traitRequest.isOptional() ? 1 : 0);
				trait.setChild(trimToNull(traitRequest.getChild()));
				trait.setArchitype(false);
				trait.setHeroClass(heroClass);
				// варианты: старый клиент их не присылает (null) — тогда и тип, и выбор остаются как есть
				if (traitRequest.getOptions() != null) {
					String optionsType = trimToNull(traitRequest.getOptionsType());
					optionTypeResolver.resolve(optionsType);
					trait.setOptionsType(optionsType);
					trait.setOptionsName(trimToNull(traitRequest.getOptionsName()));
					trait.setOptions(FeatureOptionProjection.normalize(traitRequest.getOptions()));
					trait.setOptionsChoice(traitRequest.getOptionsChoice());
				}
				// рост: присланный заменяет сохранённый; null — оставить как есть
				if (traitRequest.getScaling() != null) {
					trait.setScaling(FeatureScaling.normalize(traitRequest.getScaling(), true));
				}
				// механика: присланная заменяет сохранённую целиком; null — оставить как есть (редактор без механики её не стирает)
				if (traitRequest.getMechanics() != null) {
					trait.setMechanics(traitRequest.getMechanics());
				}
				if (traitRequest.getActiveEffects() != null) {
					trait.setActiveEffects(traitRequest.getActiveEffects());
				}
				trait.setBook(heroClass.getBook());
				return trait;
			})
			.collect(Collectors.toList());
		heroClassTraitRepository.saveAll(traits);
		heroClassTraitRepository.flush();
		// раздел «Особенности классов» — копия вариантов умений
		traits.forEach(trait -> featureOptionProjection.sync(trait.getOptionsType(), trait.getOptions(), heroClass.getBook()));
		List<Integer> ids = traits.stream()
			.map(HeroClassTrait::getId)
			.collect(Collectors.toList());
		if (ids.isEmpty()) {
			heroClassTraitRepository.deleteClassTraits(heroClass.getId());
		} else {
			heroClassTraitRepository.deleteClassTraitsNotIn(heroClass.getId(), ids);
		}
	}

	private String trimToNull(String value) {
		return StringUtils.hasText(value) ? value.trim() : null;
	}
}
