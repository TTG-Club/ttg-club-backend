package club.dnd5.portal.service.spell;

import club.dnd5.portal.dto.api.spell.SpellLinkOptionsApi;
import club.dnd5.portal.dto.api.spell.SpellSaveApi;
import club.dnd5.portal.dto.api.spell.SpellSubclassLinkApi;
import club.dnd5.portal.model.classes.HeroClass;
import club.dnd5.portal.model.classes.archetype.Archetype;
import club.dnd5.portal.model.classes.archetype.ArchetypeSpell;
import club.dnd5.portal.model.races.Race;
import club.dnd5.portal.model.splells.Spell;
import club.dnd5.portal.repository.classes.ArchetypeRepository;
import club.dnd5.portal.repository.classes.ArchetypeSpellRepository;
import club.dnd5.portal.repository.classes.ClassRepository;
import club.dnd5.portal.repository.datatable.RaceRepository;
import club.dnd5.portal.repository.datatable.SpellRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Связи заклинания в мастерской: классы (spells_hero_class), таблицы заклинаний архетипов
 * (archetype_spell) и списки заклинаний рас (race_spells).
 */
@RequiredArgsConstructor
@Service
public class SpellLinkService {
	private final SpellRepository spellRepository;
	private final ClassRepository classRepository;
	private final ArchetypeRepository archetypeRepository;
	private final ArchetypeSpellRepository archetypeSpellRepository;
	private final RaceRepository raceRepository;

	/** Строка таблицы заклинаний архетипа вместе с архетипом: у самой строки ссылки на него нет. */
	private record SubclassRow(Archetype archetype, ArchetypeSpell entry) {
	}

	/** Дописывает в форму заклинания его архетипы и расы (классы форма берёт из самого заклинания). */
	public SpellSaveApi fillLinks(SpellSaveApi form, Spell spell) {
		form.setSubclasses(getSubclassRows(spell.getId()).stream()
			.map(row -> new SpellSubclassLinkApi(row.archetype().getId(), row.entry().getLevel()))
			.collect(Collectors.toList()));
		form.setRaceIds(spellRepository.findAllRaceBySpell(spell.getId()).stream()
			.map(Race::getId)
			.collect(Collectors.toList()));
		return form;
	}

	/** Связи из формы; не пришедший список ({@code null}) не меняется. */
	public void applyLinks(Spell spell, SpellSaveApi request) {
		if (request.getClassIds() != null) {
			spell.setHeroClass(findAllInOrder(request.getClassIds(), classRepository::findAllById, HeroClass::getId));
		}
		if (request.getSubclasses() != null) {
			applySubclassLinks(spell, request.getSubclasses());
		}
		if (request.getRaceIds() != null) {
			applyRaceLinks(spell, request.getRaceIds());
		}
	}

	/** Классы, архетипы и расы для выбора в редакторе. */
	public SpellLinkOptionsApi getOptions() {
		List<SpellLinkOptionsApi.ClassOption> classes = classRepository.findAll().stream()
			.map(SpellLinkOptionsApi.ClassOption::new)
			.sorted(Comparator.comparing(SpellLinkOptionsApi.ClassOption::getName))
			.collect(Collectors.toList());
		List<SpellLinkOptionsApi.SubclassOption> subclasses = archetypeRepository.findAll().stream()
			.filter(archetype -> archetype.getHeroClass() != null)
			.map(SpellLinkOptionsApi.SubclassOption::new)
			.sorted(Comparator.comparing(SpellLinkOptionsApi.SubclassOption::getClassName)
				.thenComparing(SpellLinkOptionsApi.SubclassOption::getName))
			.collect(Collectors.toList());
		// Разновидности — сразу после своей расы
		List<SpellLinkOptionsApi.RaceOption> races = raceRepository.findAll().stream()
			.map(SpellLinkOptionsApi.RaceOption::new)
			.sorted(Comparator.comparing((SpellLinkOptionsApi.RaceOption race) ->
					race.getParentName() == null ? race.getName() : race.getParentName())
				.thenComparing(race -> race.getParentName() != null)
				.thenComparing(SpellLinkOptionsApi.RaceOption::getName))
			.collect(Collectors.toList());
		return new SpellLinkOptionsApi(classes, subclasses, races);
	}

	/** Строки таблиц заклинаний архетипов с этим заклинанием, в порядке их добавления. */
	private List<SubclassRow> getSubclassRows(Integer spellId) {
		if (spellId == null) {
			return new ArrayList<>();
		}
		return archetypeSpellRepository.findAllBySpell(spellId).stream()
			.flatMap(archetype -> archetype.getSpells().stream()
				.filter(entry -> entry.getSpell() != null && spellId.equals(entry.getSpell().getId()))
				.map(entry -> new SubclassRow(archetype, entry)))
			.sorted(Comparator.comparing(row -> row.entry().getId()))
			.collect(Collectors.toList());
	}

	/**
	 * Таблицы заклинаний архетипов. Совпавшая строка (архетип и уровень) остаётся как есть, вместе
	 * с пометкой advenced; у другой строки того же архетипа меняется уровень; лишние удаляются.
	 */
	private void applySubclassLinks(Spell spell, List<SpellSubclassLinkApi> links) {
		List<SubclassRow> existing = new ArrayList<>(getSubclassRows(spell.getId()));
		List<SpellSubclassLinkApi> pending = new ArrayList<>();
		for (SpellSubclassLinkApi link : links) {
			Optional<SubclassRow> same = existing.stream()
				.filter(row -> row.archetype().getId().equals(link.getArchetypeId())
					&& row.entry().getLevel() == link.getLevel())
				.findFirst();
			if (same.isPresent()) {
				existing.remove(same.get());
			} else {
				pending.add(link);
			}
		}

		List<Archetype> archetypes = findAllInOrder(
			pending.stream().map(SpellSubclassLinkApi::getArchetypeId).collect(Collectors.toList()),
			archetypeRepository::findAllById, Archetype::getId);
		Map<Integer, Archetype> archetypesById = archetypes.stream()
			.collect(Collectors.toMap(Archetype::getId, Function.identity()));
		for (SpellSubclassLinkApi link : pending) {
			Optional<SubclassRow> sameArchetype = existing.stream()
				.filter(row -> row.archetype().getId().equals(link.getArchetypeId()))
				.findFirst();
			if (sameArchetype.isPresent()) {
				sameArchetype.get().entry().setLevel(link.getLevel());
				existing.remove(sameArchetype.get());
			} else {
				ArchetypeSpell entry = new ArchetypeSpell();
				entry.setSpell(spell);
				entry.setLevel(link.getLevel());
				Archetype archetype = archetypesById.get(link.getArchetypeId());
				if (archetype.getSpells() == null) {
					archetype.setSpells(new ArrayList<>());
				}
				archetype.getSpells().add(archetypeSpellRepository.save(entry));
			}
		}

		for (SubclassRow row : existing) {
			row.archetype().getSpells().remove(row.entry());
			archetypeSpellRepository.delete(row.entry());
		}
	}

	/** Списки заклинаний рас: новой расе заклинание добавляется в конец. */
	private void applyRaceLinks(Spell spell, List<Integer> raceIds) {
		Set<Integer> wanted = raceIds.stream().filter(Objects::nonNull)
			.collect(Collectors.toCollection(LinkedHashSet::new));
		if (spell.getId() != null) {
			for (Race race : spellRepository.findAllRaceBySpell(spell.getId())) {
				if (!wanted.remove(race.getId())) {
					race.getSpells().removeIf(item -> spell.getId().equals(item.getId()));
				}
			}
		}
		for (Race race : findAllInOrder(new ArrayList<>(wanted), raceRepository::findAllById, Race::getId)) {
			if (race.getSpells() == null) {
				race.setSpells(new ArrayList<>());
			}
			race.getSpells().add(spell);
		}
	}

	/** Записи по идентификаторам в порядке запроса, без повторов; неизвестный — ошибка 400. */
	private static <T> List<T> findAllInOrder(List<Integer> ids, Function<List<Integer>, List<T>> loader,
			Function<T, Integer> getId) {
		List<Integer> unique = ids.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
		if (unique.isEmpty()) {
			return new ArrayList<>();
		}
		Map<Integer, T> found = loader.apply(unique).stream()
			.collect(Collectors.toMap(getId, Function.identity()));
		if (found.size() != unique.size()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown id in " + unique);
		}
		return unique.stream().map(found::get).collect(Collectors.toList());
	}
}
