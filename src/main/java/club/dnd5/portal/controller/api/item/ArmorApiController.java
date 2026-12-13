package club.dnd5.portal.controller.api.item;

import club.dnd5.portal.dto.api.FilterApi;
import club.dnd5.portal.dto.api.FilterValueApi;
import club.dnd5.portal.dto.api.RequestApi;
import club.dnd5.portal.dto.api.item.ArmorApi;
import club.dnd5.portal.dto.api.item.ArmorDetailApi;
import club.dnd5.portal.dto.api.item.ArmorFilter;
import club.dnd5.portal.dto.api.item.ArmorRequestApi;
import club.dnd5.portal.dto.api.item.ArmorSaveApi;
import club.dnd5.portal.dto.api.audit.RevisionInfoApi;
import club.dnd5.portal.dto.api.spells.SearchRequest;
import club.dnd5.portal.model.audit.RevisionOperation;
import club.dnd5.portal.service.AuditService;
import club.dnd5.portal.service.BookResolver;
import club.dnd5.portal.service.WorkshopPreview;
import club.dnd5.portal.exception.PageNotFoundException;
import club.dnd5.portal.model.book.Book;
import club.dnd5.portal.model.book.TypeBook;
import club.dnd5.portal.model.items.Armor;
import club.dnd5.portal.model.items.ArmorCategory;
import club.dnd5.portal.repository.datatable.ArmorRepository;
import club.dnd5.portal.util.PageAndSortUtil;
import club.dnd5.portal.util.SpecificationUtil;
import club.dnd5.portal.util.markup.Markup;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.MediaType;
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
@Tag(name = "Доспехи (броня)", description = "The Armor API")
@RestController
public class ArmorApiController {
	private static final String ENTITY_TYPE = "ARMOR";

	private final ArmorRepository armorRepository;
	private final BookResolver bookResolver;
	private final AuditService auditService;
	private final WorkshopPreview workshopPreview;

	@Operation(summary = "Получение краткого списка доспехов")
	@PostMapping(value = "/api/v1/armors", produces = MediaType.APPLICATION_JSON_VALUE)
	public List<ArmorApi> getItem(@RequestBody ArmorRequestApi request) {
		Specification<Armor> specification = null;
		Optional<RequestApi> optionalRequest = Optional.ofNullable(request);
		if (!optionalRequest.map(RequestApi::getSearch).map(SearchRequest::getValue).orElse("").isEmpty()) {
			specification = SpecificationUtil.getSearch(request);
		}
		Optional<ArmorFilter> filter = Optional.ofNullable(request).map(ArmorRequestApi::getFilter);
		if (filter.isPresent()) {
			ArmorFilter armorFilter = request.getFilter();
			if (!filter.map(ArmorFilter::getBooks).orElse(Collections.emptySet()).isEmpty()) {
				specification = SpecificationUtil.getAndSpecification(specification, (root, query, cb) -> {
					Join<Book, Armor> join = root.join("book", JoinType.INNER);
					return join.get("source").in(request.getFilter().getBooks());
				});
			}
			if (!filter.map(ArmorFilter::getDisadvantage).orElse(Collections.emptySet()).isEmpty()) {
				int disadvantage = filter.map(ArmorFilter::getDisadvantage)
						.orElse(Collections.emptySet()).contains("yes") ? 1 : 0;
				specification = SpecificationUtil.getAndSpecification(specification,
					(root, query, cb) -> cb.equal(root.get("stelsHindrance"), disadvantage));
			}
			if (!filter.map(ArmorFilter::getStrengthRequirements).orElse(Collections.emptySet()).isEmpty()) {
				specification = SpecificationUtil.getAndSpecification(specification,
					(root, query, cb) -> root.get("forceRequirements").in(armorFilter.getStrengthRequirements()));
			}
			if (!filter.map(ArmorFilter::getTypeArmor).orElse(Collections.emptySet()).isEmpty()) {
				specification = SpecificationUtil.getAndSpecification(specification,
					(root, query, cb) -> root.get("type").in(armorFilter.getTypeArmor()));
			}
		}
		Pageable pageable = PageAndSortUtil.getPageable(request);
		return armorRepository.findAll(SpecificationUtil.orAll(specification), pageable)
			.stream()
			.map(ArmorApi::new)
			.collect(Collectors.toList());
	}

	@Operation(summary = "Получение доспеха по английскому имени")
	@PostMapping(value = "/api/v1/armors/{englishName}", produces = MediaType.APPLICATION_JSON_VALUE)
	public ArmorDetailApi getOption(@PathVariable String englishName) {
		return new ArmorDetailApi(armorRepository.findByEnglishName(englishName.replace('_', ' '))
				.orElseThrow(PageNotFoundException::new));
	}

	@Operation(summary = "Создание доспеха в мастерской")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional
	@PostMapping(value = "/api/v1/workshop/armors", produces = MediaType.APPLICATION_JSON_VALUE)
	public ArmorDetailApi createArmor(@Valid @RequestBody ArmorSaveApi request) {
		if (armorRepository.findByEnglishName(request.getEnglishName()).isPresent()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Armor with the same englishName already exists");
		}
		Armor armor = new Armor();
		armor.setBook(bookResolver.getCustomBook());
		applyArmorRequest(armor, request);
		Armor saved = armorRepository.saveAndFlush(armor);
		auditService.record(ENTITY_TYPE, saved.getId(), RevisionOperation.CREATE, request);
		return new ArmorDetailApi(saved);
	}

	@Operation(summary = "Обновление доспеха в мастерской")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional
	@PatchMapping(value = "/api/v1/workshop/armors/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
	public ArmorDetailApi updateArmor(@PathVariable Integer id, @Valid @RequestBody ArmorSaveApi request) {
		Armor armor = armorRepository.findById(id).orElseThrow(PageNotFoundException::new);
		armorRepository.findByEnglishName(request.getEnglishName())
			.filter(existing -> !existing.getId().equals(id))
			.ifPresent(existing -> {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Armor with the same englishName already exists");
			});
		auditService.record(ENTITY_TYPE, id, RevisionOperation.UPDATE, new ArmorSaveApi(armor));
		applyArmorRequest(armor, request);
		armor.markUpdated();
		Armor saved = armorRepository.saveAndFlush(armor);
		return new ArmorDetailApi(saved);
	}

	@Operation(summary = "Предпросмотр доспеха без сохранения")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@PostMapping(value = "/api/v1/workshop/armors/preview", produces = MediaType.APPLICATION_JSON_VALUE)
	public ArmorDetailApi previewArmor(@RequestParam(required = false) Integer id, @Valid @RequestBody ArmorSaveApi request) {
		return workshopPreview.render(
			() -> {
				if (id == null) {
					createArmor(request);
				} else {
					updateArmor(id, request);
				}
			},
			() -> getOption(request.getEnglishName().trim()));
	}

	@Operation(summary = "История изменений доспеха")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@GetMapping(value = "/api/v1/workshop/armors/{id}/revisions", produces = MediaType.APPLICATION_JSON_VALUE)
	public List<RevisionInfoApi> getArmorRevisions(@PathVariable Integer id) {
		armorRepository.findById(id).orElseThrow(PageNotFoundException::new);
		return auditService.getRevisions(ENTITY_TYPE, id);
	}

	@Operation(summary = "Состояние доспеха на указанной ревизии")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@GetMapping(value = "/api/v1/workshop/armors/{id}/revisions/{revision}", produces = MediaType.APPLICATION_JSON_VALUE)
	public ArmorSaveApi getArmorRevision(@PathVariable Integer id, @PathVariable Integer revision) {
		armorRepository.findById(id).orElseThrow(PageNotFoundException::new);
		return auditService.getSnapshot(ENTITY_TYPE, id, revision, ArmorSaveApi.class);
	}

	@Operation(summary = "Восстановление доспеха из ревизии")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional
	@PostMapping(value = "/api/v1/workshop/armors/{id}/revisions/{revision}/restore", produces = MediaType.APPLICATION_JSON_VALUE)
	public ArmorDetailApi restoreArmorRevision(@PathVariable Integer id, @PathVariable Integer revision) {
		ArmorSaveApi snapshot = auditService.getSnapshot(ENTITY_TYPE, id, revision, ArmorSaveApi.class);
		return updateArmor(id, snapshot);
	}

	@Operation(summary = "Получение фильтра для снаряжение")
	@PostMapping("/api/v1/filters/armors")
	public FilterApi getArmorFilter() {
		FilterApi filters = new FilterApi();
		List<FilterApi> sources = new ArrayList<>();
		for (TypeBook typeBook : TypeBook.values()) {
			List<Book> books = armorRepository.findBook(typeBook);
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

		FilterApi typeFilter = new FilterApi("Тип брони", "type");
		typeFilter.setValues(
			Arrays.stream(ArmorCategory.values())
				.map(value -> new FilterValueApi(value.getName(), value.name()))
				.collect(Collectors.toList()));
		otherFilters.add(typeFilter);

		FilterApi strengthFilter = new FilterApi("Требование к силе", "strength requirements");
		List<FilterValueApi> values = armorRepository.findAll().stream()
			.filter(armor -> armor.getForceRequirements() != null)
			.map(armor -> {
				int requirements = armor.getForceRequirements();
				return new FilterValueApi(requirements + " силы", requirements + " strength");
			})
			.distinct()
			.collect(Collectors.toList());
		strengthFilter.setValues(values);
		otherFilters.add(strengthFilter);

		FilterApi disadvantageFilter = new FilterApi("Помеха при ношение", "disadvantage");
		List<FilterValueApi> disadvantageValues = new ArrayList<>(2);
		disadvantageValues.add(new FilterValueApi("Есть", "yes"));
		disadvantageValues.add(new FilterValueApi("Нету", "no"));
		disadvantageFilter.setValues(disadvantageValues);
		otherFilters.add(disadvantageFilter);

		filters.setOther(otherFilters);
		return filters;
	}

	private void applyArmorRequest(Armor armor, ArmorSaveApi request) {
		armor.setName(request.getName().trim());
		armor.setEnglishName(request.getEnglishName().trim());
		armor.setAltName(trimToNull(request.getAltName()));
		armor.setAC(request.getArmorClass() == null ? 0 : request.getArmorClass());
		armor.setCost(request.getCost() == null ? 0 : request.getCost());
		armor.setWeight(request.getWeight() == null ? 0 : request.getWeight());
		armor.setForceRequirements(request.getForceRequirements());
		armor.setStelsHindrance(Boolean.TRUE.equals(request.getStealthHindrance()));
		armor.setType(request.getType());
		armor.setDescription(Markup.emptyToNull(Markup.trimBlocks(request.getDescription())));
		bookResolver.find(request.getSource()).ifPresent(armor::setBook);
	}

	private String trimToNull(String value) {
		return StringUtils.hasText(value) ? value.trim() : null;
	}
}
