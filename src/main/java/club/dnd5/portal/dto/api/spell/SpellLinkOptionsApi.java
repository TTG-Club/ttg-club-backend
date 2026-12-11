package club.dnd5.portal.dto.api.spell;

import club.dnd5.portal.model.classes.HeroClass;
import club.dnd5.portal.model.classes.archetype.Archetype;
import club.dnd5.portal.model.classes.archetype.ArchetypeSpellLevelType;
import club.dnd5.portal.model.races.Race;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

/** Классы, архетипы и расы, к которым в мастерской можно привязать заклинание. */
@Getter
@AllArgsConstructor
public class SpellLinkOptionsApi {
	private final List<ClassOption> classes;
	private final List<SubclassOption> subclasses;
	private final List<RaceOption> races;

	@Getter
	public static class ClassOption {
		private final Integer id;
		private final String name;
		private final String englishName;
		private final String source;

		public ClassOption(HeroClass heroClass) {
			id = heroClass.getId();
			englishName = heroClass.getEnglishName();
			name = heroClass.getCapitalazeName();
			source = heroClass.getBook() == null ? null : heroClass.getBook().getSource();
		}
	}

	@Getter
	public static class SubclassOption {
		private final Integer id;
		private final String name;
		private final String englishName;
		private final Integer classId;
		private final String className;
		private final ArchetypeSpellLevelType spellLevelType;
		private final String source;

		public SubclassOption(Archetype archetype) {
			id = archetype.getId();
			englishName = archetype.getEnglishName();
			name = archetype.getCapitalizeName();
			classId = archetype.getHeroClass().getId();
			className = archetype.getHeroClass().getCapitalazeName();
			spellLevelType = archetype.getSpellLevelType() == null
				? ArchetypeSpellLevelType.CLASS_LEVEL
				: archetype.getSpellLevelType();
			source = archetype.getBook() == null ? null : archetype.getBook().getSource();
		}
	}

	@Getter
	public static class RaceOption {
		private final Integer id;
		private final String name;
		private final String englishName;
		/** Название основной расы у разновидности. */
		private final String parentName;
		private final String source;

		public RaceOption(Race race) {
			id = race.getId();
			englishName = race.getEnglishName();
			name = race.getCapitalazeName();
			parentName = race.getParent() == null ? null : race.getParent().getCapitalazeName();
			source = race.getBook() == null ? null : race.getBook().getSource();
		}
	}
}
