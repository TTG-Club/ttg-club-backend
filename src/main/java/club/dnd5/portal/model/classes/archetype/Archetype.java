package club.dnd5.portal.model.classes.archetype;

import club.dnd5.portal.model.TimestampedEntity;
import club.dnd5.portal.model.mechanics.ClassMechanics;
import club.dnd5.portal.model.effect.ActiveEffect;
import club.dnd5.portal.model.SpellcasterType;
import club.dnd5.portal.model.book.Book;
import club.dnd5.portal.model.book.TypeBook;
import club.dnd5.portal.model.classes.FeatureLevelDefinition;
import club.dnd5.portal.model.classes.HeroClass;
import club.dnd5.portal.model.classes.Option;
import club.dnd5.portal.model.classes.SpellLevelDefinition;
import club.dnd5.portal.util.StringUtil;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.*;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Entity
@Table(name = "archetypes")
@Getter
@Setter
public class Archetype extends TimestampedEntity {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Integer id;
	private String name;
	private String genitiveName;

	private String englishName;

	/** Разметка core-api, массив строк-блоков (см. db/changelog 0033). */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "jsonb", nullable = false)
	private List<String> description = new ArrayList<>();

	private byte level;

	@ManyToOne(targetEntity = HeroClass.class)
	@JoinColumn(name = "class_id")
	private HeroClass heroClass;

	@Column(nullable = true)
	@Enumerated(EnumType.STRING)
	private SpellcasterType spellcasterType;

	@JdbcTypeCode(SqlTypes.JSON) // jsonb, см. db/changelog 0015
	@Column(name = "level_definitions", columnDefinition = "jsonb", nullable = false)
	private List<SpellLevelDefinition> levelDefenitions = new ArrayList<>();

	@OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
	@JoinColumn(name = "archetype_id")
	@OrderBy("id") // порядок вставки, как в MySQL
	private List<FeatureLevelDefinition> featureLevelDefenitions;

	@OneToMany
	@JoinColumn(name = "archetype_id")
	@OrderBy("id") // порядок вставки, как в MySQL
	private List<ArchetypeTrait> feats;

	@OneToMany
	@JoinColumn(name = "archetype_id")
	@OrderBy("id") // порядок вставки, как в MySQL
	private List<ArchetypeSpell> spells;

	@Column(nullable = false, columnDefinition = "varchar(32) default 'CLASS_LEVEL'")
	@Enumerated(EnumType.STRING)
	private ArchetypeSpellLevelType spellLevelType = ArchetypeSpellLevelType.CLASS_LEVEL;

	@ManyToOne(fetch = FetchType.EAGER)
	@JoinColumn(name = "option_type", foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
	@org.hibernate.annotations.NotFound(action = org.hibernate.annotations.NotFoundAction.IGNORE)
	private club.dnd5.portal.model.classes.OptionTypeDefinition optionType;

	/** Механика для листа персонажа (модель core-api); {@code null} — не заполнена. См. db/changelog 0044. */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "jsonb")
	private ClassMechanics mechanics;

	/** Активные эффекты (модель Active Effects VTTG, как в core-api); {@code null} — нет. См. db/changelog 0044. */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "jsonb")
	private List<ActiveEffect> activeEffects;

	@ManyToOne
	@JoinColumn(name = "source")
	private Book book;
	private Short page;

	public Map<Integer, List<ArchetypeSpell>> getLevelSpells(){
		return spells.stream().filter(s -> s.getLevel() > 0)
				.collect(Collectors.groupingBy(ArchetypeSpell::getLevel, TreeMap::new,
						Collectors.mapping(a -> a, Collectors.toList())));
	}

	public boolean isOfficial() {
		return book.getType() != null && book.getType() == TypeBook.OFFICAL;
	}

	public boolean isSetting() {
		return book.getType() != null && book.getType() == TypeBook.SETTING;
	}

	public String getCapitalizeName() {
		return StringUtil.capitalizeWords(name.toLowerCase());
	}

	public List<ArchetypeTrait> getFeats(){
		return feats.stream().sorted(Comparator.comparing(ArchetypeTrait::getLevel)).collect(Collectors.toList());
	}

	public String getUrlName() {
		return StringUtil.getUrl(englishName);
	}

	/** jsonb-колонка NOT NULL: «нет значений» хранится как [], а не NULL. */
	@PrePersist
	@PreUpdate
	private void nullJsonListsToEmpty() {
		levelDefenitions = levelDefenitions == null ? new ArrayList<>() : levelDefenitions;
		description = description == null ? new ArrayList<>() : description;
	}
}
