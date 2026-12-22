package club.dnd5.portal.model.background;

import club.dnd5.portal.model.TimestampedEntity;
import club.dnd5.portal.model.mechanics.FeatMechanics;
import club.dnd5.portal.model.effect.ActiveEffect;
import java.util.ArrayList;
import org.hibernate.type.SqlTypes;
import org.hibernate.annotations.JdbcTypeCode;
import club.dnd5.portal.model.Language;
import club.dnd5.portal.model.SkillType;
import club.dnd5.portal.model.book.Book;
import club.dnd5.portal.model.classes.StartingEquipmentLine;
import club.dnd5.portal.util.StringUtil;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import jakarta.persistence.*;
import java.util.List;

@NoArgsConstructor
@Getter
@Setter

@Entity
@Table(name = "backgrounds")
public class Background extends TimestampedEntity {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Integer id;

	private String name;
	private String englishName;
	private String altName;

	/** Владение инструментами. Разметка core-api, массив строк-блоков (см. db/changelog 0039); {@code null} — нет. */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "jsonb")
	private List<String> toolOwnership;

	/** Снаряжение (перечисление через запятую). Разметка core-api, массив строк-блоков (см. db/changelog 0039); {@code null} — нет. */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "jsonb")
	private List<String> equipmentsText;

	@JdbcTypeCode(SqlTypes.JSON) // jsonb, см. db/changelog 0017
	@Column(columnDefinition = "jsonb", nullable = false)
	private List<SkillType> skills = new ArrayList<>();

	@Column(columnDefinition = "TEXT")
	private String otherSkills;

	private String skillName;

	/** Разметка core-api, массив строк-блоков (см. db/changelog 0029); {@code null} — описания нет. */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "jsonb")
	private List<String> skillDescription;

	/** Разметка core-api, массив строк-блоков (см. db/changelog 0029). */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "jsonb", nullable = false)
	private List<String> description = new ArrayList<>();

	private String language;

	@ManyToMany
	@OrderColumn(name = "sort_order") // порядок как в MySQL, см. db/pg-migration/load
	private List<Language> languages;

	private int startMoney;

	/**
	 * Стартовое снаряжение структурой (строки с вариантами, как у класса), см. db/changelog 0074;
	 * {@code null} — не заполнено, тогда остаётся текст {@link #equipmentsText}.
	 */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "starting_equipment", columnDefinition = "jsonb")
	private List<StartingEquipmentLine> startingEquipment;

	@OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
	@JoinColumn(name = "background_id")
	@OrderBy("id") // порядок вставки, как в MySQL
	private List<Personalization> personalizations;

	/** Разметка core-api, массив строк-блоков; {@code null} — текста нет. */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "jsonb")
	private List<String> personalization;

	@Enumerated(EnumType.STRING)
	@Column(nullable = true)
	private LifeStyle lifeStyle;

	/** Механика для листа персонажа (модель core-api); {@code null} — не заполнена. См. db/changelog 0044. */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "jsonb")
	private FeatMechanics mechanics;

	/** Активные эффекты (модель Active Effects VTTG, как в core-api); {@code null} — нет. См. db/changelog 0044. */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "jsonb")
	private List<ActiveEffect> activeEffects;

	@ManyToOne
	@JoinColumn(name = "source")
	private Book book;
	private Short page;

	public String getCapitalazeName() {
		return StringUtil.capitalizeWords(name.toLowerCase());
	}

	public String getUrlName() {
		return StringUtil.getUrl(englishName);
	}

	/** jsonb-колонки NOT NULL: «нет значений» хранится как [], а не NULL. */
	@jakarta.persistence.PrePersist
	@jakarta.persistence.PreUpdate
	private void nullJsonListsToEmpty() {
		skills = skills == null ? new ArrayList<>() : skills;
		description = description == null ? new ArrayList<>() : description;
	}
}
