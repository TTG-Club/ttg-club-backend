package club.dnd5.portal.controller.api.item;

import club.dnd5.portal.dto.api.FilterApi;
import club.dnd5.portal.dto.api.FilterValueApi;
import club.dnd5.portal.dto.api.RequestApi;
import club.dnd5.portal.dto.api.item.MagicItemApi;
import club.dnd5.portal.dto.api.item.MagicItemDetailApi;
import club.dnd5.portal.dto.api.item.MagicItemRequestApi;
import club.dnd5.portal.dto.api.item.MagicItemSaveApi;
import club.dnd5.portal.dto.api.audit.RevisionInfoApi;
import club.dnd5.portal.dto.api.spells.SearchRequest;
import club.dnd5.portal.model.audit.RevisionOperation;
import club.dnd5.portal.service.AuditService;
import club.dnd5.portal.service.BookResolver;
import club.dnd5.portal.service.WorkshopPreview;
import club.dnd5.portal.dto.fvtt.export.FCreature;
import club.dnd5.portal.exception.PageNotFoundException;
import club.dnd5.portal.model.book.Book;
import club.dnd5.portal.model.book.TypeBook;
import club.dnd5.portal.model.image.ImageType;
import club.dnd5.portal.model.items.MagicItem;
import club.dnd5.portal.model.items.MagicThingType;
import club.dnd5.portal.model.items.Rarity;
import club.dnd5.portal.model.splells.Spell;
import club.dnd5.portal.repository.ImageRepository;
import club.dnd5.portal.repository.datatable.ArmorRepository;
import club.dnd5.portal.repository.datatable.MagicItemRepository;
import club.dnd5.portal.repository.datatable.WeaponRepository;
import club.dnd5.portal.util.PageAndSortUtil;
import club.dnd5.portal.util.SpecificationUtil;
import club.dnd5.portal.util.markup.Markup;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.Valid;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.servlet.http.HttpServletResponse;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@Tag(name = "Магические предметы", description = "The Magic Item API")
@RestController
public class MagicItemApiController {
	private static final String ENTITY_TYPE = "MAGIC_ITEM";

	private final MagicItemRepository magicItemRepository;
	private final ImageRepository imageRepository;
	private final BookResolver bookResolver;
	private final AuditService auditService;
	private final WorkshopPreview workshopPreview;
	private final WeaponRepository weaponRepository;
	private final ArmorRepository armorRepository;

	@Operation(summary = "Получение краткого списка магических предметов и артефактов")
	@PostMapping(value = "/api/v1/items/magic", produces = MediaType.APPLICATION_JSON_VALUE)
	public List<MagicItemApi> getItems(@RequestBody MagicItemRequestApi request) {
		Specification<MagicItem> specification = null;
		Optional<RequestApi> optionalRequest = Optional.ofNullable(request);
		if (!optionalRequest.map(RequestApi::getSearch).map(SearchRequest::getValue).orElse("").isEmpty()) {
			specification = SpecificationUtil.getSearch(request);
		}

		if (request.getFilter() != null) {
			if (!request.getFilter().getBooks().isEmpty()) {
				specification = SpecificationUtil.getAndSpecification(specification, (root, query, cb) -> {
					Join<Book, Spell> join = root.join("book", JoinType.INNER);
					return join.get("source").in(request.getFilter().getBooks());
				});
			}
			if (!request.getFilter().getRarity().isEmpty()) {
				specification = SpecificationUtil.getAndSpecification(specification,
					(root, query, cb) -> root.get("rarity").in(request.getFilter().getRarity().stream().map(Rarity::valueOf).collect(Collectors.toList())));
			}
			if (!request.getFilter().getType().isEmpty()) {
				specification = SpecificationUtil.getAndSpecification(specification,
					(root, query, cb) -> root.get("type").in(request.getFilter().getType()
						.stream()
						.map(MagicThingType::valueOf)
						.collect(Collectors.toList())));
			}
			if (!request.getFilter().getCustomization().isEmpty()) {
				if (request.getFilter().getCustomization().contains("1")) {
					specification = SpecificationUtil.getAndSpecification(specification, (root, query, cb) -> cb.isTrue(root.get("customization")));
				}
				if (request.getFilter().getCustomization().contains("2")) {
					specification = SpecificationUtil.getAndSpecification(specification, (root, query, cb) -> cb.isFalse(root.get("customization")));
				}
			}
			if (!request.getFilter().getConsumable().isEmpty()) {
				if (request.getFilter().getConsumable().contains("1")) {
					specification = SpecificationUtil.getAndSpecification(specification, (root, query, cb) -> cb.isTrue(root.get("consumed")));
				}
				if (request.getFilter().getConsumable().contains("2")) {
					specification = SpecificationUtil.getAndSpecification(specification, (root, query, cb) -> cb.isFalse(root.get("consumed")));
				}
			}
			if (!request.getFilter().getCharge().isEmpty()) {
				if (request.getFilter().getCharge().contains("1")) {
					specification = SpecificationUtil.getAndSpecification(specification, (root, query, cb) -> cb.isNotNull(root.get("charge")));
				}
				if (request.getFilter().getCharge().contains("2")) {
					specification = SpecificationUtil.getAndSpecification(specification, (root, query, cb) -> cb.isNull(root.get("charge")));
				}
			}
			if (!request.getFilter().getCurse().isEmpty()) {
				if (request.getFilter().getCurse().contains("1")) {
					specification = SpecificationUtil.getAndSpecification(specification, (root, query, cb) -> cb.isTrue(root.get("curse")));
				}
				if (request.getFilter().getCurse().contains("2")) {
					specification = SpecificationUtil.getAndSpecification(specification, (root, query, cb) -> cb.isFalse(root.get("curse")));
				}
			}
		}
		Pageable pageable = PageAndSortUtil.getPageable(request);
		return magicItemRepository.findAll(SpecificationUtil.orAll(specification), pageable).toList()
			.stream()
			.map(MagicItemApi::new)
			.collect(Collectors.toList());
	}

	@Operation(summary = "Получение магического предмета по английскому имени")
	@PostMapping(value = "/api/v1/items/magic/{englishName}", produces = MediaType.APPLICATION_JSON_VALUE)
	public MagicItemDetailApi getItem(@PathVariable String englishName) {
		MagicItem item = magicItemRepository.findByEnglishName(englishName.replace('_', ' ')).orElseThrow(PageNotFoundException::new);
		MagicItemDetailApi itemApi = new MagicItemDetailApi(item);
		Collection<String> images = imageRepository.findAllByTypeAndRefId(ImageType.MAGIC_ITEM, item.getId());
		if (!images.isEmpty()) {
			itemApi.setImages(images);
		}
		return itemApi;
	}

	@Operation(summary = "Создание магического предмета в мастерской")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional
	@PostMapping(value = "/api/v1/workshop/items/magic", produces = MediaType.APPLICATION_JSON_VALUE)
	public MagicItemDetailApi createItem(@Valid @RequestBody MagicItemSaveApi request) {
		if (magicItemRepository.findByEnglishName(request.getEnglishName()).isPresent()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Magic item with the same englishName already exists");
		}
		MagicItem item = new MagicItem();
		item.setBook(bookResolver.getCustomBook());
		item.setCustClasses(new ArrayList<>());
		item.setWeapons(new ArrayList<>());
		item.setArmors(new ArrayList<>());
		applyItemRequest(item, request);
		MagicItem saved = magicItemRepository.saveAndFlush(item);
		auditService.record(ENTITY_TYPE, saved.getId(), RevisionOperation.CREATE, request);
		return new MagicItemDetailApi(saved);
	}

	@Operation(summary = "Обновление магического предмета в мастерской")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional
	@PatchMapping(value = "/api/v1/workshop/items/magic/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
	public MagicItemDetailApi updateItem(@PathVariable Integer id, @Valid @RequestBody MagicItemSaveApi request) {
		MagicItem item = magicItemRepository.findById(id).orElseThrow(PageNotFoundException::new);
		magicItemRepository.findByEnglishName(request.getEnglishName())
			.filter(existing -> !existing.getId().equals(id))
			.ifPresent(existing -> {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Magic item with the same englishName already exists");
			});
		auditService.record(ENTITY_TYPE, id, RevisionOperation.UPDATE, new MagicItemSaveApi(item));
		applyItemRequest(item, request);
		item.markUpdated();
		MagicItem saved = magicItemRepository.saveAndFlush(item);
		return new MagicItemDetailApi(saved);
	}

	@Operation(summary = "Предпросмотр магического предмета без сохранения")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@PostMapping(value = "/api/v1/workshop/items/magic/preview", produces = MediaType.APPLICATION_JSON_VALUE)
	public MagicItemDetailApi previewItem(@RequestParam(required = false) Integer id, @Valid @RequestBody MagicItemSaveApi request) {
		return workshopPreview.render(
			() -> {
				if (id == null) {
					createItem(request);
				} else {
					updateItem(id, request);
				}
			},
			() -> getItem(request.getEnglishName().trim()));
	}

	@Operation(summary = "История изменений магического предмета")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@GetMapping(value = "/api/v1/workshop/items/magic/{id}/revisions", produces = MediaType.APPLICATION_JSON_VALUE)
	public List<RevisionInfoApi> getItemRevisions(@PathVariable Integer id) {
		magicItemRepository.findById(id).orElseThrow(PageNotFoundException::new);
		return auditService.getRevisions(ENTITY_TYPE, id);
	}

	@Operation(summary = "Состояние магического предмета на указанной ревизии")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@GetMapping(value = "/api/v1/workshop/items/magic/{id}/revisions/{revision}", produces = MediaType.APPLICATION_JSON_VALUE)
	public MagicItemSaveApi getItemRevision(@PathVariable Integer id, @PathVariable Integer revision) {
		magicItemRepository.findById(id).orElseThrow(PageNotFoundException::new);
		return auditService.getSnapshot(ENTITY_TYPE, id, revision, MagicItemSaveApi.class);
	}

	@Operation(summary = "Восстановление магического предмета из ревизии")
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional
	@PostMapping(value = "/api/v1/workshop/items/magic/{id}/revisions/{revision}/restore", produces = MediaType.APPLICATION_JSON_VALUE)
	public MagicItemDetailApi restoreItemRevision(@PathVariable Integer id, @PathVariable Integer revision) {
		MagicItemSaveApi snapshot = auditService.getSnapshot(ENTITY_TYPE, id, revision, MagicItemSaveApi.class);
		return updateItem(id, snapshot);
	}

	private void applyItemRequest(MagicItem item, MagicItemSaveApi request) {
		item.setName(request.getName().trim());
		item.setEnglishName(request.getEnglishName().trim());
		item.setAltName(trimToNull(request.getAltName()));
		item.setRarity(request.getRarity());
		item.setType(request.getType());
		item.setCustomization(Boolean.TRUE.equals(request.getCustomization()));
		item.setCustSpecial(Markup.emptyToNull(Markup.trimBlocks(request.getCustSpecial())));
		item.setSpecial(Markup.emptyToNull(Markup.trimBlocks(request.getSpecial())));
		item.setDescription(Markup.trimBlocks(request.getDescription()));
		item.setConsumed(Boolean.TRUE.equals(request.getConsumed()));
		item.setCharge(request.getCharge());
		item.setCurse(Boolean.TRUE.equals(request.getCurse()));
		item.setCost(request.getCost());
		item.setBonus(request.getBonus());
		// механика: присланная заменяет сохранённую целиком; null — оставить как есть (редактор без механики её не стирает)
		if (request.getMechanics() != null) {
			item.setMechanics(request.getMechanics());
		}
		bookResolver.find(request.getSource()).ifPresent(item::setBook);
		// немагическая основа: присланный список заменяет сохранённый; null — оставить как есть
		// (старый редактор и ревизии до появления поля его не присылают)
		if (request.getWeapons() != null) {
			item.setWeapons(resolveBaseItems(request.getWeapons(), weaponRepository::findByEnglishName, "weapon"));
		}
		if (request.getArmors() != null) {
			item.setArmors(resolveBaseItems(request.getArmors(), armorRepository::findByEnglishName, "armor"));
		}
	}

	/**
	 * Находит оружие или доспехи по адресам страниц ({@code long_sword} → «long sword») с сохранением порядка
	 * и без повторов; неизвестный адрес — 400, чтобы опечатка не стирала связь молча.
	 */
	private <T> List<T> resolveBaseItems(List<String> urls, Function<String, Optional<T>> finder, String kind) {
		List<T> resolved = new ArrayList<>();
		for (String url : urls.stream().map(String::trim).collect(Collectors.toCollection(LinkedHashSet::new))) {
			T found = finder.apply(url.replace('_', ' '))
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown " + kind + ": " + url));
			resolved.add(found);
		}
		return resolved;
	}

	private String trimToNull(String value) {
		return StringUtils.hasText(value) ? value.trim() : null;
	}

	@Operation(summary = "Получение фильтра для магических предметов")
	@PostMapping("/api/v1/filters/items/magic")
	public FilterApi getMagicItemsFilter() {
		FilterApi filters = new FilterApi();
		List<FilterApi> sources = new ArrayList<>();
		for (TypeBook typeBook : TypeBook.values()) {
			List<Book> books = magicItemRepository.findBook(typeBook);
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

		FilterApi rarityFilter = new FilterApi("Редкость", "rarity");
		rarityFilter.setValues(
				Arrays.stream(Rarity.values())
				 .map(value -> new FilterValueApi(value.getNames()[1], value.name()))
				 .collect(Collectors.toList()));
		otherFilters.add(rarityFilter);

		FilterApi typeFilter = new FilterApi("Тип предмета", "type");
		typeFilter.setValues(
				Arrays.stream(MagicThingType.values())
				 .map(value -> new FilterValueApi(value.getCyrilicName(), value.name()))
				 .collect(Collectors.toList()));
		otherFilters.add(typeFilter);

		FilterApi attumentFilter = new FilterApi("Настройка", "customization");
		List<FilterValueApi> values = new ArrayList<>(2);
		values.add(new FilterValueApi("требуется", 1));
		values.add(new FilterValueApi("не требуется", 2));
		attumentFilter.setValues(values);
		otherFilters.add(attumentFilter);

		FilterApi consumableFilter = new FilterApi("Расходуемый при использовании", "consumable");
		values = new ArrayList<>(2);
		values.add(new FilterValueApi("да", 1));
		values.add(new FilterValueApi("нет", 2));
		consumableFilter.setValues(values);
		otherFilters.add(consumableFilter);

		FilterApi chargeFilter = new FilterApi("Есть заряды", "charge");
		values = new ArrayList<>(2);
		values.add(new FilterValueApi("да", 1));
		values.add(new FilterValueApi("нет", 2));
		chargeFilter.setValues(values);
		otherFilters.add(chargeFilter);

		FilterApi curseFilter = new FilterApi("Проклятие", "curse");
		List<FilterValueApi> curseValues = new ArrayList<>(2);
		curseValues.add(new FilterValueApi("есть", 1));
		curseValues.add(new FilterValueApi("нет", 2));
		curseFilter.setValues(curseValues);
		otherFilters.add(curseFilter);

		filters.setOther(otherFilters);
		return filters;
	}

	@Operation(summary = "Получение json магического предмета в формате FVTT по id")
	@GetMapping("/api/fvtt/v1/magic-item/{id}")
	public ResponseEntity<FCreature> getCreature(HttpServletResponse response, @PathVariable Integer id){
		MagicItem item = magicItemRepository.findById(id).orElseThrow(PageNotFoundException::new);
		response.setContentType("application/json");
		String file = String.format("attachment; filename=\"%s.json\"", item.getEnglishName());
		response.setHeader("Content-Disposition", file);
		return null;//ResponseEntity.ok(new FCreature(creature));
	}
}
