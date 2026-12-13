package club.dnd5.portal.controller.api;

import club.dnd5.portal.dto.api.FilterApi;
import club.dnd5.portal.dto.api.FilterValueApi;
import club.dnd5.portal.dto.api.RequestApi;
import club.dnd5.portal.dto.api.classes.FeatRequestApi;
import club.dnd5.portal.dto.api.classes.FeatApi;
import club.dnd5.portal.dto.api.classes.FeatDetailApi;
import club.dnd5.portal.dto.api.classes.FeatSaveApi;
import club.dnd5.portal.dto.api.audit.RevisionInfoApi;
import club.dnd5.portal.dto.api.spells.SearchRequest;
import club.dnd5.portal.model.audit.RevisionOperation;
import club.dnd5.portal.service.AuditService;
import club.dnd5.portal.service.BookResolver;
import club.dnd5.portal.service.WorkshopPreview;
import club.dnd5.portal.exception.PageNotFoundException;
import club.dnd5.portal.model.AbilityType;
import club.dnd5.portal.model.book.Book;
import club.dnd5.portal.model.book.TypeBook;
import club.dnd5.portal.model.trait.Trait;
import club.dnd5.portal.repository.datatable.FeatRepository;
import club.dnd5.portal.util.PageAndSortUtil;
import club.dnd5.portal.util.markup.Markup;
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
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@Tag(name = "Черты", description = "API по чертам")
@RestController
public class FeatApiController {
	private static final String ENTITY_TYPE = "FEAT";

	private final FeatRepository featRepository;
	private final BookResolver bookResolver;
	private final AuditService auditService;
	private final WorkshopPreview workshopPreview;

	@Operation(summary = "Получение краткого списка черт")
	@PostMapping(value = {"/api/v1/traits","/api/v1/feats"}, produces = MediaType.APPLICATION_JSON_VALUE)
	public List<FeatApi> getTraits(@RequestBody FeatRequestApi request) {
		Specification<Trait> specification = null;
		Optional<FeatRequestApi> spellRequest = Optional.ofNullable(request);
		if (!spellRequest.map(RequestApi::getSearch).map(SearchRequest::getValue).orElse("").isEmpty()) {
			specification = SpecificationUtil.getSearch(request);
		}
		if (spellRequest.map(FeatRequestApi::getFilter).isPresent()) {
			if (!request.getFilter().getBooks().isEmpty()) {
				specification = SpecificationUtil.getAndSpecification(specification, (root, query, cb) -> {
					Join<Book, Trait> join = root.join("book", JoinType.INNER);
					return join.get("source").in(request.getFilter().getBooks());
				});
			}
			if (!request.getFilter().getAbilities().isEmpty()) {
				specification = SpecificationUtil.getAndSpecification(specification, SpecificationUtil.jsonbContainsAny("abilities",
					request.getFilter().getAbilities().stream().map(AbilityType::valueOf).collect(Collectors.toList())));
			}
			if (request.getFilter().getRequirements() != null && !request.getFilter().getRequirements().isEmpty()) {
				if (request.getFilter().getRequirements().contains("level")) {
					if (request.getFilter().getRequirements().contains("no")) {
						specification = SpecificationUtil.getAndSpecification(
							specification,
							(root, query, cb) -> cb.like(root.get("requirement"), "% уровень")
						);
					} else {
						specification = SpecificationUtil.getAndSpecification(
							specification,
							(root, query, cb) -> cb.like(root.get("requirement"), "% уровень%")
						);
					}
				} else {
					if (request.getFilter().getRequirements().contains("yes") && !request.getFilter().getRequirements().contains("no")) {
						specification = SpecificationUtil.getAndSpecification(
							specification,
							(root, query, cb) -> cb.and(cb.notEqual(root.get("requirement"), "Нет"))
						);
					} else if (request.getFilter().getRequirements().contains("no") && !request.getFilter().getRequirements().contains("yes")) {
						specification = SpecificationUtil.getAndSpecification(
							specification,
							(root, query, cb) -> cb.or(cb.equal(root.get("requirement"), "Нет"))
						);
					}
				}
			}
		}
		Pageable pageable = PageAndSortUtil.getPageable(request, "id");
		return featRepository.findAll(SpecificationUtil.orAll(specification), pageable).toList()
			.stream()
			.map(FeatApi::new)
			.collect(Collectors.toList());

	}

	@Operation(summary = "Получение черты по английскому названию")
	@PostMapping(value = {"/api/v1/traits/{englishName}", "/api/v1/feats/{englishName}"}, produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<FeatDetailApi> getTrait(@PathVariable String englishName) {
		Trait trait = featRepository.findByEnglishName(englishName.replace('_', ' ')).orElseThrow(PageNotFoundException::new);
		return ResponseEntity.ok(new FeatDetailApi(trait));
	}

	@Operation(summary = "Создание черты в мастерской")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional
	@PostMapping(value = "/api/v1/workshop/feats", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<FeatDetailApi> createFeat(@Valid @RequestBody FeatSaveApi request) {
		if (featRepository.findByEnglishName(request.getEnglishName()).isPresent()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Feat with the same englishName already exists");
		}
		Trait trait = new Trait();
		trait.setBook(bookResolver.getCustomBook());
		applyFeatRequest(trait, request);
		Trait saved = featRepository.saveAndFlush(trait);
		auditService.record(ENTITY_TYPE, saved.getId(), RevisionOperation.CREATE, request);
		return ResponseEntity.ok(new FeatDetailApi(saved));
	}

	@Operation(summary = "Обновление черты в мастерской")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional
	@PatchMapping(value = "/api/v1/workshop/feats/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<FeatDetailApi> updateFeat(@PathVariable Integer id, @Valid @RequestBody FeatSaveApi request) {
		Trait trait = featRepository.findById(id).orElseThrow(PageNotFoundException::new);
		featRepository.findByEnglishName(request.getEnglishName())
			.filter(existing -> !existing.getId().equals(id))
			.ifPresent(existing -> {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Feat with the same englishName already exists");
			});
		auditService.record(ENTITY_TYPE, id, RevisionOperation.UPDATE, new FeatSaveApi(trait));
		applyFeatRequest(trait, request);
		trait.markUpdated();
		Trait saved = featRepository.saveAndFlush(trait);
		return ResponseEntity.ok(new FeatDetailApi(saved));
	}

	@Operation(summary = "Предпросмотр черты без сохранения")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@PostMapping(value = "/api/v1/workshop/feats/preview", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<FeatDetailApi> previewFeat(@RequestParam(required = false) Integer id, @Valid @RequestBody FeatSaveApi request) {
		return workshopPreview.render(
			() -> {
				if (id == null) {
					createFeat(request);
				} else {
					updateFeat(id, request);
				}
			},
			() -> getTrait(request.getEnglishName().trim()));
	}

	@Operation(summary = "История изменений черты")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@GetMapping(value = "/api/v1/workshop/feats/{id}/revisions", produces = MediaType.APPLICATION_JSON_VALUE)
	public List<RevisionInfoApi> getFeatRevisions(@PathVariable Integer id) {
		featRepository.findById(id).orElseThrow(PageNotFoundException::new);
		return auditService.getRevisions(ENTITY_TYPE, id);
	}

	@Operation(summary = "Состояние черты на указанной ревизии")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@GetMapping(value = "/api/v1/workshop/feats/{id}/revisions/{revision}", produces = MediaType.APPLICATION_JSON_VALUE)
	public FeatSaveApi getFeatRevision(@PathVariable Integer id, @PathVariable Integer revision) {
		featRepository.findById(id).orElseThrow(PageNotFoundException::new);
		return auditService.getSnapshot(ENTITY_TYPE, id, revision, FeatSaveApi.class);
	}

	@Operation(summary = "Восстановление черты из ревизии")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional
	@PostMapping(value = "/api/v1/workshop/feats/{id}/revisions/{revision}/restore", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<FeatDetailApi> restoreFeatRevision(@PathVariable Integer id, @PathVariable Integer revision) {
		FeatSaveApi snapshot = auditService.getSnapshot(ENTITY_TYPE, id, revision, FeatSaveApi.class);
		return updateFeat(id, snapshot);
	}

	@Operation(summary = "Получение фильтров для черт")
	@PostMapping({"/api/v1/filters/traits", "/api/v1/filters/feats"})
	public FilterApi getTraitFilter() {
		FilterApi filters = new FilterApi();
		List<FilterApi> sources = new ArrayList<>();
		for (TypeBook typeBook : TypeBook.values()) {
			Collection<Book> books = featRepository.findBook(typeBook);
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
		FilterApi abilitiesFilter = new FilterApi("Характеристики", "abilities");
		abilitiesFilter.setValues(
			AbilityType.getBaseAbility().stream()
				.map(ability -> new FilterValueApi(ability.getCyrilicName(), ability.name()))
				.collect(Collectors.toList()));
		otherFilters.add(abilitiesFilter);

		FilterApi requirementFilter = new FilterApi("Дополнительные требования", "requirements");

		List<FilterValueApi> values = new ArrayList<>(3);

		values.add(new FilterValueApi("да", "yes"));
		values.add(new FilterValueApi("нет", "no"));
		values.add(new FilterValueApi("уровень", "level"));

		requirementFilter.setValues(values);
		otherFilters.add(requirementFilter);

		filters.setOther(otherFilters);
		return filters;
	}

	private void applyFeatRequest(Trait trait, FeatSaveApi request) {
		trait.setName(request.getName().trim());
		trait.setEnglishName(request.getEnglishName().trim());
		trait.setAltName(trimToNull(request.getAltName()));
		trait.setLevel(request.getLevel());
		String requirement = trimToNull(request.getRequirement());
		trait.setRequirement(requirement == null ? "Нет" : requirement);
		trait.setDescription(Markup.trimBlocks(request.getDescription()));
		trait.setAbilities(request.getAbilities() == null ? new ArrayList<>() : new ArrayList<>(request.getAbilities()));
		trait.setSkills(request.getSkills() == null ? new ArrayList<>() : new ArrayList<>(request.getSkills()));
		// механика: присланная заменяет сохранённую целиком; null — оставить как есть (редактор без механики её не стирает)
		if (request.getMechanics() != null) {
			trait.setMechanics(request.getMechanics());
		}
		if (request.getActiveEffects() != null) {
			trait.setActiveEffects(request.getActiveEffects());
		}
		bookResolver.find(request.getSource()).ifPresent(trait::setBook);
	}

	private String trimToNull(String value) {
		return StringUtils.hasText(value) ? value.trim() : null;
	}
}
