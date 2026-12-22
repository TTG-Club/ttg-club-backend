package club.dnd5.portal.controller.api;

import club.dnd5.portal.util.markup.Markup;
import club.dnd5.portal.dto.api.FilterApi;
import club.dnd5.portal.dto.api.FilterValueApi;
import club.dnd5.portal.dto.api.RequestApi;
import club.dnd5.portal.dto.api.classes.BackgroundApi;
import club.dnd5.portal.dto.api.classes.BackgroundDetailApi;
import club.dnd5.portal.dto.api.classes.BackgroundSaveApi;
import club.dnd5.portal.dto.api.classes.FeatRequestApi;
import club.dnd5.portal.dto.api.audit.RevisionInfoApi;
import club.dnd5.portal.dto.api.spells.SearchRequest;
import club.dnd5.portal.model.audit.RevisionOperation;
import club.dnd5.portal.service.AuditService;
import club.dnd5.portal.service.BookResolver;
import club.dnd5.portal.service.WorkshopPreview;
import club.dnd5.portal.exception.PageNotFoundException;
import club.dnd5.portal.model.SkillType;
import club.dnd5.portal.model.background.Background;
import club.dnd5.portal.model.background.Personalization;
import club.dnd5.portal.model.book.Book;
import club.dnd5.portal.model.book.TypeBook;
import club.dnd5.portal.model.classes.StartingEquipmentLine;
import club.dnd5.portal.model.splells.Spell;
import club.dnd5.portal.repository.LanguageRepository;
import club.dnd5.portal.repository.datatable.BackgroundRepository;
import club.dnd5.portal.util.PageAndSortUtil;
import club.dnd5.portal.util.SpecificationUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.Valid;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import java.util.*;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@Tag(name = "Предыстории", description = "API по предысториям")
@RestController
public class BackgroundApiController {
	private static final String ENTITY_TYPE = "BACKGROUND";

	private final BackgroundRepository backgroundRepository;
	private final BookResolver bookResolver;
	private final LanguageRepository languageRepository;
	private final AuditService auditService;
	private final WorkshopPreview workshopPreview;

	@Operation(summary = "Получения краткого списка предисторий")
	@PostMapping(value = "/api/v1/backgrounds", produces = MediaType.APPLICATION_JSON_VALUE)
	public List<BackgroundApi> getBackgrounds(@RequestBody FeatRequestApi request) {
		Specification<Background> specification = null;
		Optional<FeatRequestApi> backgroundRequest = Optional.ofNullable(request);
		if (!backgroundRequest.map(RequestApi::getSearch).map(SearchRequest::getValue).orElse("").isEmpty()) {
			specification = SpecificationUtil.getSearch(request);
		}
		if (request.getFilter() != null) {
			if (!request.getFilter().getBooks().isEmpty()) {
				specification = SpecificationUtil.getAndSpecification(specification, (root, query, cb) -> {
					Join<Book, Spell> join = root.join("book", JoinType.INNER);
					return join.get("source").in(request.getFilter().getBooks());
				});
			}
			if (!request.getFilter().getSkills().isEmpty()) {
				specification = SpecificationUtil.getAndSpecification(specification, SpecificationUtil.jsonbContainsAny("skills",
					request.getFilter().getSkills().stream().map(SkillType::valueOf).collect(Collectors.toList())));
			}
		}
		// пользовательская сортировка и последний ключ id — в pageable (без ORDER BY порядок строк в PostgreSQL не гарантирован)
		Pageable pageable = PageAndSortUtil.getPageableWithOrders(request, "id");
		return backgroundRepository.findAll(SpecificationUtil.orAll(specification), pageable).toList()
			.stream()
			.map(BackgroundApi::new)
			.collect(Collectors.toList());

	}

	@PostMapping(value = "/api/v1/backgrounds/{englishName}", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<BackgroundDetailApi> getBackground(@PathVariable String englishName) {
		Background background = backgroundRepository.findByEnglishName(englishName.replace('_', ' ')).orElseThrow(PageNotFoundException::new);
		return ResponseEntity.ok(new BackgroundDetailApi(background));
	}

	@Operation(summary = "Создание предыстории в мастерской")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional
	@PostMapping(value = "/api/v1/workshop/backgrounds", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<BackgroundDetailApi> createBackground(@Valid @RequestBody BackgroundSaveApi request) {
		if (backgroundRepository.findByEnglishName(request.getEnglishName()).isPresent()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Background with the same englishName already exists");
		}
		Background background = new Background();
		background.setBook(bookResolver.getCustomBook());
		applyBackgroundRequest(background, request);
		Background saved = backgroundRepository.saveAndFlush(background);
		auditService.record(ENTITY_TYPE, saved.getId(), RevisionOperation.CREATE, request);
		return ResponseEntity.ok(new BackgroundDetailApi(saved));
	}

	@Operation(summary = "Обновление предыстории в мастерской")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional
	@PatchMapping(value = "/api/v1/workshop/backgrounds/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<BackgroundDetailApi> updateBackground(@PathVariable Integer id, @Valid @RequestBody BackgroundSaveApi request) {
		Background background = backgroundRepository.findById(id).orElseThrow(PageNotFoundException::new);
		backgroundRepository.findByEnglishName(request.getEnglishName())
			.filter(existing -> !existing.getId().equals(id))
			.ifPresent(existing -> {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Background with the same englishName already exists");
			});
		auditService.record(ENTITY_TYPE, id, RevisionOperation.UPDATE, new BackgroundSaveApi(background));
		applyBackgroundRequest(background, request);
		background.markUpdated();
		Background saved = backgroundRepository.saveAndFlush(background);
		return ResponseEntity.ok(new BackgroundDetailApi(saved));
	}

	@Operation(summary = "Предпросмотр предыстории без сохранения")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@PostMapping(value = "/api/v1/workshop/backgrounds/preview", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<BackgroundDetailApi> previewBackground(@RequestParam(required = false) Integer id, @Valid @RequestBody BackgroundSaveApi request) {
		return workshopPreview.render(
			() -> {
				if (id == null) {
					createBackground(request);
				} else {
					updateBackground(id, request);
				}
			},
			() -> getBackground(request.getEnglishName().trim()));
	}

	@Operation(summary = "История изменений предыстории")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@GetMapping(value = "/api/v1/workshop/backgrounds/{id}/revisions", produces = MediaType.APPLICATION_JSON_VALUE)
	public List<RevisionInfoApi> getBackgroundRevisions(@PathVariable Integer id) {
		backgroundRepository.findById(id).orElseThrow(PageNotFoundException::new);
		return auditService.getRevisions(ENTITY_TYPE, id);
	}

	@Operation(summary = "Состояние предыстории на указанной ревизии")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@GetMapping(value = "/api/v1/workshop/backgrounds/{id}/revisions/{revision}", produces = MediaType.APPLICATION_JSON_VALUE)
	public BackgroundSaveApi getBackgroundRevision(@PathVariable Integer id, @PathVariable Integer revision) {
		backgroundRepository.findById(id).orElseThrow(PageNotFoundException::new);
		return auditService.getSnapshot(ENTITY_TYPE, id, revision, BackgroundSaveApi.class);
	}

	@Operation(summary = "Восстановление предыстории из ревизии")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional
	@PostMapping(value = "/api/v1/workshop/backgrounds/{id}/revisions/{revision}/restore", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<BackgroundDetailApi> restoreBackgroundRevision(@PathVariable Integer id, @PathVariable Integer revision) {
		BackgroundSaveApi snapshot = auditService.getSnapshot(ENTITY_TYPE, id, revision, BackgroundSaveApi.class);
		return updateBackground(id, snapshot);
	}

	@PostMapping("/api/v1/filters/backgrounds")
	public FilterApi getBackgroundFilter() {
		FilterApi filters = new FilterApi();
		List<FilterApi> sources = new ArrayList<>();
		for (TypeBook typeBook : TypeBook.values()) {
			List<Book> books = backgroundRepository.findBook(typeBook);
			if (!books.isEmpty()) {
				FilterApi filter = new FilterApi(typeBook.getName(), typeBook.name());
				filter.setValues(books.stream()
						.map(book -> new FilterValueApi(book.getSource(), book.getSource(),	Boolean.TRUE, book.getName()))
						.collect(Collectors.toList()));
				sources.add(filter);
			}
		}
		filters.setSources(sources);

		List<FilterApi> otherFilters = new ArrayList<>();
		FilterApi schoolSpellFilter = new FilterApi("Навыки", "skills");
		schoolSpellFilter.setValues(
				Arrays.stream(SkillType.values())
				 .sorted(Comparator.comparing(SkillType::getCyrilicName))
				 .map(ability -> new FilterValueApi(ability.getCyrilicName(), ability.name()))
				 .collect(Collectors.toList()));

		otherFilters.add(schoolSpellFilter);
		filters.setOther(otherFilters);
		return filters;
	}

	private void applyBackgroundRequest(Background background, BackgroundSaveApi request) {
		background.setName(request.getName().trim());
		background.setEnglishName(request.getEnglishName().trim());
		background.setAltName(trimToNull(request.getAltName()));
		background.setSkills(request.getSkills() == null ? new ArrayList<>() : new ArrayList<>(request.getSkills()));
		background.setOtherSkills(trimToNull(request.getOtherSkills()));
		background.setToolOwnership(Markup.emptyToNull(Markup.trimBlocks(request.getToolOwnership())));
		background.setEquipmentsText(Markup.emptyToNull(Markup.trimBlocks(request.getEquipments())));
		background.setStartMoney(request.getStartGold() == null ? 0 : request.getStartGold());
		// стартовое снаряжение: null — оставить как есть (старый редактор его не присылает), [] — очистить
		if (request.getStartingEquipment() != null) {
			background.setStartingEquipment(StartingEquipmentLine.normalize(request.getStartingEquipment()));
		}
		background.setDescription(Markup.trimBlocks(request.getDescription()));
		background.setSkillName(trimToNull(request.getSkillName()));
		background.setSkillDescription(Markup.emptyToNull(Markup.trimBlocks(request.getSkillDescription())));
		background.setPersonalization(Markup.emptyToNull(Markup.trimBlocks(request.getPersonalization())));
		if (request.getPersonalizationTables() != null) {
			List<Personalization> personalizations = request.getPersonalizationTables().stream()
				.flatMap(table -> table.toPersonalizations().stream())
				.collect(Collectors.toList());
			if (background.getPersonalizations() == null) {
				background.setPersonalizations(personalizations);
			} else {
				background.getPersonalizations().clear();
				background.getPersonalizations().addAll(personalizations);
			}
		}
		background.setLanguage(trimToNull(request.getLanguage()));
		background.setLifeStyle(request.getLifeStyle());
		background.setLanguages(request.getLanguages() == null || request.getLanguages().isEmpty()
			? new ArrayList<>()
			: languageRepository.findByNameIn(request.getLanguages()));
		// механика: присланная заменяет сохранённую целиком; null — оставить как есть (редактор без механики её не стирает)
		if (request.getMechanics() != null) {
			background.setMechanics(request.getMechanics());
		}
		if (request.getActiveEffects() != null) {
			background.setActiveEffects(request.getActiveEffects());
		}
		bookResolver.find(request.getSource()).ifPresent(background::setBook);
	}

	private String trimToNull(String value) {
		return StringUtils.hasText(value) ? value.trim() : null;
	}
}
