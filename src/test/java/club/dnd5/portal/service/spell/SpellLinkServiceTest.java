package club.dnd5.portal.service.spell;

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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SpellLinkServiceTest {
	private SpellRepository spellRepository;
	private ClassRepository classRepository;
	private ArchetypeRepository archetypeRepository;
	private ArchetypeSpellRepository archetypeSpellRepository;
	private RaceRepository raceRepository;
	private SpellLinkService service;
	private Spell spell;

	@BeforeEach
	void setUp() {
		spellRepository = mock(SpellRepository.class);
		classRepository = mock(ClassRepository.class);
		archetypeRepository = mock(ArchetypeRepository.class);
		archetypeSpellRepository = mock(ArchetypeSpellRepository.class);
		raceRepository = mock(RaceRepository.class);
		service = new SpellLinkService(spellRepository, classRepository, archetypeRepository,
			archetypeSpellRepository, raceRepository);
		spell = new Spell();
		spell.setId(10);
		spell.setHeroClass(new ArrayList<>());
		when(archetypeSpellRepository.save(any(ArchetypeSpell.class))).thenAnswer(call -> call.getArgument(0));
	}

	@Test
	void shouldKeepClassOrderFromRequest() {
		HeroClass wizard = heroClass(2);
		HeroClass bard = heroClass(1);
		when(classRepository.findAllById(List.of(2, 1))).thenReturn(List.of(bard, wizard));

		SpellSaveApi request = new SpellSaveApi();
		request.setClassIds(List.of(2, 1, 2));
		service.applyLinks(spell, request);

		assertThat(spell.getHeroClass()).containsExactly(wizard, bard);
	}

	@Test
	void shouldNotTouchLinksMissingInRequest() {
		List<HeroClass> classes = new ArrayList<>(List.of(heroClass(1)));
		spell.setHeroClass(classes);

		service.applyLinks(spell, new SpellSaveApi());

		assertThat(spell.getHeroClass()).isSameAs(classes);
		verify(archetypeSpellRepository, never()).findAllBySpell(10);
		verify(spellRepository, never()).findAllRaceBySpell(10);
	}

	@Test
	void shouldSyncArchetypeSpellRows() {
		ArchetypeSpell kept = entry(100, 3, "с пометкой");
		ArchetypeSpell moved = entry(101, 5, null);
		ArchetypeSpell removed = entry(102, 1, null);
		ArchetypeSpell foreign = new ArchetypeSpell();
		foreign.setId(103);
		foreign.setLevel(1);
		Spell other = new Spell();
		other.setId(11);
		foreign.setSpell(other);
		Archetype life = archetype(1, kept, foreign);
		Archetype light = archetype(2, moved);
		Archetype war = archetype(3, removed);
		Archetype tempest = archetype(4);
		when(archetypeSpellRepository.findAllBySpell(10)).thenReturn(List.of(life, light, war));
		when(archetypeRepository.findAllById(List.of(2, 4))).thenReturn(List.of(light, tempest));

		SpellSaveApi request = new SpellSaveApi();
		request.setSubclasses(List.of(
			new SpellSubclassLinkApi(1, 3),
			new SpellSubclassLinkApi(2, 7),
			new SpellSubclassLinkApi(4, 5)));
		service.applyLinks(spell, request);

		assertThat(life.getSpells()).containsExactly(kept, foreign);
		assertThat(kept.getLevel()).isEqualTo(3);
		assertThat(kept.getAdvenced()).isEqualTo("с пометкой");
		assertThat(light.getSpells()).containsExactly(moved);
		assertThat(moved.getLevel()).isEqualTo(7);
		assertThat(war.getSpells()).isEmpty();
		verify(archetypeSpellRepository).delete(removed);
		assertThat(tempest.getSpells()).hasSize(1);
		assertThat(tempest.getSpells().get(0).getSpell()).isSameAs(spell);
		assertThat(tempest.getSpells().get(0).getLevel()).isEqualTo(5);
	}

	@Test
	void shouldSyncRaceSpellLists() {
		Spell other = new Spell();
		other.setId(11);
		Race tiefling = race(1, other, spell);
		Race drow = race(2);
		when(spellRepository.findAllRaceBySpell(10)).thenReturn(List.of(tiefling));
		when(raceRepository.findAllById(List.of(2))).thenReturn(List.of(drow));

		SpellSaveApi request = new SpellSaveApi();
		request.setRaceIds(List.of(2));
		service.applyLinks(spell, request);

		assertThat(tiefling.getSpells()).containsExactly(other);
		assertThat(drow.getSpells()).containsExactly(spell);
	}

	@Test
	void shouldRejectUnknownIds() {
		when(classRepository.findAllById(List.of(99))).thenReturn(List.of());

		SpellSaveApi request = new SpellSaveApi();
		request.setClassIds(List.of(99));

		assertThatThrownBy(() -> service.applyLinks(spell, request))
			.isInstanceOf(ResponseStatusException.class);
	}

	@Test
	void shouldFillArchetypesAndRacesIntoForm() {
		ArchetypeSpell entry = entry(100, 3, null);
		when(archetypeSpellRepository.findAllBySpell(10)).thenReturn(List.of(archetype(1, entry)));
		when(spellRepository.findAllRaceBySpell(10)).thenReturn(List.of(race(5)));

		SpellSaveApi form = service.fillLinks(new SpellSaveApi(), spell);

		assertThat(form.getSubclasses()).singleElement()
			.satisfies(link -> {
				assertThat(link.getArchetypeId()).isEqualTo(1);
				assertThat(link.getLevel()).isEqualTo(3);
			});
		assertThat(form.getRaceIds()).containsExactly(5);
	}

	private static HeroClass heroClass(int id) {
		HeroClass heroClass = new HeroClass();
		heroClass.setId(id);
		return heroClass;
	}

	private ArchetypeSpell entry(int id, int level, String advenced) {
		ArchetypeSpell entry = new ArchetypeSpell();
		entry.setId(id);
		entry.setLevel(level);
		entry.setAdvenced(advenced);
		entry.setSpell(spell);
		return entry;
	}

	private static Archetype archetype(int id, ArchetypeSpell... entries) {
		Archetype archetype = new Archetype();
		archetype.setId(id);
		archetype.setSpells(new ArrayList<>(List.of(entries)));
		return archetype;
	}

	private static Race race(int id, Spell... spells) {
		Race race = new Race();
		race.setId(id);
		race.setSpells(new ArrayList<>(List.of(spells)));
		return race;
	}
}
