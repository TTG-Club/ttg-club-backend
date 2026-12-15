package club.dnd5.portal.controller.api.wiki;

import club.dnd5.portal.util.markup.Markup;
import club.dnd5.portal.dto.api.FilterApi;
import club.dnd5.portal.dto.api.FilterValueApi;
import club.dnd5.portal.dto.api.RequestApi;
import club.dnd5.portal.dto.api.audit.RevisionInfoApi;
import club.dnd5.portal.dto.api.spells.SearchRequest;
import club.dnd5.portal.dto.api.wiki.GodApi;
import club.dnd5.portal.dto.api.wiki.GodDetailApi;
import club.dnd5.portal.dto.api.wiki.GodEditApi;
import club.dnd5.portal.dto.api.wiki.GodRequestApi;
import club.dnd5.portal.dto.api.wiki.GodSaveApi;
import club.dnd5.portal.exception.PageNotFoundException;
import club.dnd5.portal.model.Alignment;
import club.dnd5.portal.model.audit.RevisionOperation;
import club.dnd5.portal.model.book.Book;
import club.dnd5.portal.model.book.TypeBook;
import club.dnd5.portal.model.god.Domain;
import club.dnd5.portal.model.god.God;
import club.dnd5.portal.model.god.Pantheon;
import club.dnd5.portal.model.god.Rank;
import club.dnd5.portal.model.image.ImageType;
import club.dnd5.portal.repository.ImageRepository;
import club.dnd5.portal.repository.datatable.GodRepository;
import club.dnd5.portal.repository.datatable.PantheonGodRepository;
import club.dnd5.portal.service.AuditService;
import club.dnd5.portal.service.BookResolver;
import club.dnd5.portal.service.WorkshopPreview;
import club.dnd5.portal.util.PageAndSortUtil;
import club.dnd5.portal.util.SpecificationUtil;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.validation.Valid;
import java.util.*;
import java.util.stream.Collectors;

@Tag(name = "Боги", description = "API богов")
@RequiredArgsConstructor
@RestController
public class GodApiController {
	private static final String ENTITY_TYPE = "GOD";

	private final GodRepository godRepository;
	private final PantheonGodRepository pantheonRepository;
	private final ImageRepository imageRepository;
	private final BookResolver bookResolver;
	private final AuditService auditService;
	private final WorkshopPreview workshopPreview;

	@PostMapping(value = "/api/v1/gods", produces = MediaType.APPLICATION_JSON_VALUE)
	public List<GodApi> getGods(@RequestBody GodRequestApi request) {
		Specification<God> specification = null;
		Optional<RequestApi> optionalRequest = Optional.ofNullable(request);
		if (!optionalRequest.map(RequestApi::getSearch).map(SearchRequest::getValue).orElse("").isEmpty()) {
			specification = SpecificationUtil.getSearch(request);
		}
		if (request.getFilter() != null) {
			if (!request.getFilter().getBooks().isEmpty()) {
				specification = SpecificationUtil.getAndSpecification(specification, (root, query, cb) -> {
					Join<Book, God> join = root.join("book", JoinType.INNER);
					return join.get("source").in(request.getFilter().getBooks());
				});
			}
			if (!request.getFilter().getAlignment().isEmpty()) {
				specification = SpecificationUtil.getAndSpecification(specification,
						(root, query, cb) -> root.get("aligment").in(request.getFilter().getAlignment().stream().map(Alignment::valueOf).collect(Collectors.toList())));
			}
			if (!request.getFilter().getDomain().isEmpty()) {
				specification = SpecificationUtil.getAndSpecification(specification, SpecificationUtil.jsonbContainsAny("domains",
					request.getFilter().getDomain().stream().map(Domain::valueOf).collect(Collectors.toList())));
			}
			if (!request.getFilter().getRank().isEmpty()) {
				specification = SpecificationUtil.getAndSpecification(
						specification, (root, query, cb) -> root.get("rank").in(request.getFilter().getRank().stream().map(Rank::valueOf).collect(Collectors.toList())));
			}
				if (!request.getFilter().getPantheon().isEmpty()) {
				specification = SpecificationUtil.getAndSpecification(specification, (root, query, cb) -> {
					Join<Pantheon, God> pantheon = root.join("pantheon", JoinType.LEFT);
					return cb.and(pantheon.get("id").in(request.getFilter().getPantheon()));
				});
			}
		}
		Pageable pageable = PageAndSortUtil.getPageable(request, "id");
		return godRepository.findAll(SpecificationUtil.orAll(specification), pageable).toList()
			.stream()
			.map(GodApi::new)
			.collect(Collectors.toList());
	}

	@PostMapping(value = "/api/v1/gods/{englishName}", produces = MediaType.APPLICATION_JSON_VALUE)
	public GodDetailApi getGod(@PathVariable String englishName) {
		God god = godRepository.findByEnglishName(englishName.replace('_', ' ')).orElseThrow(PageNotFoundException::new);
		GodDetailApi godApi = new GodDetailApi(god);
		Collection<String> images = imageRepository.findAllByTypeAndRefId(ImageType.GOD, god.getId());
		if (!images.isEmpty()) {
			godApi.setImages(images);
		}
		return godApi;
	}

	@GetMapping(value = "/api/v1/workshop/gods/{englishName}", produces = MediaType.APPLICATION_JSON_VALUE)
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	public GodEditApi getGodForEdit(@PathVariable String englishName) {
		God god = godRepository.findByEnglishName(englishName.replace('_', ' ')).orElseThrow(PageNotFoundException::new);
		return new GodEditApi(god);
	}

	@PatchMapping(value = "/api/v1/workshop/gods/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional
	public GodEditApi updateGod(@PathVariable Integer id, @Valid @RequestBody GodSaveApi request) {
		God god = godRepository.findById(id).orElseThrow(PageNotFoundException::new);
		godRepository.findByEnglishName(request.getEnglishName().trim())
			.filter(existing -> !existing.getId().equals(id))
			.ifPresent(existing -> {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "God with the same englishName already exists");
			});
		Pantheon pantheon = pantheonRepository.findById(request.getPantheonId()).orElseThrow(PageNotFoundException::new);
		auditService.record(ENTITY_TYPE, id, RevisionOperation.UPDATE, new GodSaveApi(god));
		applyGodRequest(god, request, pantheon);
		god.markUpdated();
		return new GodEditApi(godRepository.saveAndFlush(god));
	}

	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@PostMapping(value = "/api/v1/workshop/gods/preview", produces = MediaType.APPLICATION_JSON_VALUE)
	public GodDetailApi previewGod(@RequestParam Integer id, @Valid @RequestBody GodSaveApi request) {
		return workshopPreview.render(
			() -> {
				updateGod(id, request);
			},
			() -> getGod(request.getEnglishName().trim()));
	}

	@GetMapping(value = "/api/v1/workshop/gods/{id}/revisions", produces = MediaType.APPLICATION_JSON_VALUE)
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	public List<RevisionInfoApi> getGodRevisions(@PathVariable Integer id) {
		godRepository.findById(id).orElseThrow(PageNotFoundException::new);
		return auditService.getRevisions(ENTITY_TYPE, id);
	}

	@GetMapping(value = "/api/v1/workshop/gods/{id}/revisions/{revision}", produces = MediaType.APPLICATION_JSON_VALUE)
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	public GodSaveApi getGodRevision(@PathVariable Integer id, @PathVariable Integer revision) {
		godRepository.findById(id).orElseThrow(PageNotFoundException::new);
		return auditService.getSnapshot(ENTITY_TYPE, id, revision, GodSaveApi.class);
	}

	@PostMapping(value = "/api/v1/workshop/gods/{id}/revisions/{revision}/restore", produces = MediaType.APPLICATION_JSON_VALUE)
	@PreAuthorize("hasAnyRole('MODERATOR', 'ADMIN')")
	@Transactional
	public GodEditApi restoreGodRevision(@PathVariable Integer id, @PathVariable Integer revision) {
		GodSaveApi snapshot = auditService.getSnapshot(ENTITY_TYPE, id, revision, GodSaveApi.class);
		return updateGod(id, snapshot);
	}

	@PostMapping("/api/v1/filters/gods")
	public FilterApi getFilter() {
		FilterApi filters = new FilterApi();
		List<FilterApi> sources = new ArrayList<>();
		for (TypeBook typeBook : TypeBook.values()) {
			List<Book> books = godRepository.findBook(typeBook);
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

		FilterApi alignmentFilter = new FilterApi("Мировоззрение", "alignment");
		alignmentFilter.setValues(
				Alignment.getGods().stream()
				 .map(value -> new FilterValueApi(value.getCyrillicName(), value.name()))
				 .collect(Collectors.toList()));
		otherFilters.add(alignmentFilter);

		FilterApi domainFilter = new FilterApi("Домены", "domain");
		domainFilter.setValues(
				Arrays.stream(Domain.values())
				 .map(value -> new FilterValueApi(value.getCyrilicName(), value.name()))
				 .collect(Collectors.toList()));
		otherFilters.add(domainFilter);


		FilterApi rankFilter = new FilterApi("Ранг", "rank");
		rankFilter.setValues(
				Arrays.stream(Rank.values())
				 .map(value -> new FilterValueApi(value.getName(), value.name()))
				 .collect(Collectors.toList()));
		otherFilters.add(rankFilter);

		FilterApi pantheonFilter = new FilterApi("Пантеоны", "pantheon");
		pantheonFilter.setValues(
				pantheonRepository.findAll().stream()
				 .map(value -> new FilterValueApi(value.getName(), value.getId()))
				 .collect(Collectors.toList()));
		otherFilters.add(pantheonFilter);

		filters.setOther(otherFilters);
		return filters;
	}

	private void applyGodRequest(God god, GodSaveApi request, Pantheon pantheon) {
		god.setName(request.getName().trim());
		god.setEnglishName(request.getEnglishName().trim());
		god.setAltName(trimToNull(request.getAltName()));
		god.setCommitment(trimToNull(request.getCommitment()));
		god.setSex(request.getSex());
		god.setRank(request.getRank());
		god.setAligment(request.getAlignment());
		god.setDescription(Markup.emptyToNull(Markup.trimBlocks(request.getDescription())));
		god.setAlternativeDescription(Markup.emptyToNull(Markup.trimBlocks(request.getAlternativeDescription())));
		god.setSymbol(trimToNull(request.getSymbol()));
		god.setNicknames(trimToNull(request.getNicknames()));
		god.setDomains(new ArrayList<>(request.getDomains()));
		god.setPantheon(pantheon);
		god.setPage(request.getPage());
		bookResolver.find(request.getSource()).ifPresent(god::setBook);
	}

	private String trimToNull(String value) {
		return StringUtils.hasText(value) ? value.trim() : null;
	}
}
