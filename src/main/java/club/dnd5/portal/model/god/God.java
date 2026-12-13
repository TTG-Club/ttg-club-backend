package club.dnd5.portal.model.god;

import club.dnd5.portal.model.TimestampedEntity;
import java.util.ArrayList;
import org.hibernate.type.SqlTypes;
import org.hibernate.annotations.JdbcTypeCode;
import club.dnd5.portal.model.Alignment;
import club.dnd5.portal.model.book.Book;
import club.dnd5.portal.util.StringUtil;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import jakarta.persistence.*;
import java.util.List;

@Getter
@Setter
@ToString

@Entity
@Table(name = "gods")
public class God extends TimestampedEntity {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Integer id;
	private String name;
	private String altName;
	private String englishName;
	private String commitment;

	@Enumerated(EnumType.STRING)
	private GodSex sex;

	@Enumerated(EnumType.STRING)
	@Column(name = "`rank`")
	private Rank rank;

	@Enumerated(EnumType.STRING)
	private Alignment aligment;

	/** Разметка core-api, массив строк-блоков (см. db/changelog 0029); {@code null} — описания нет. */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "jsonb")
	private List<String> description;

	/** Разметка core-api, массив строк-блоков; {@code null} — описания нет. */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "jsonb")
	private List<String> alternativeDescription;

	private String symbol;
	private String nicknames;

	@JdbcTypeCode(SqlTypes.JSON) // jsonb, см. db/changelog 0017
	@Column(columnDefinition = "jsonb", nullable = false)
	private List<Domain> domains = new ArrayList<>();

	@ManyToOne
	@JoinColumn(name = "pantheon_id")
	private Pantheon pantheon;

	@ManyToOne
	@JoinColumn(name = "source")
	private Book book;
	private Short page;

	@Column(columnDefinition = "integer default 1")
	private int version = 1;

	public String getPrefixName() {
		return rank == null ? sex.getCyrilicName() : rank.getName(sex) + " " + sex.getCyrilicName();
	}

	public String getRank() {
		return rank.getName(sex);
	}

	public Rank getRankValue() {
		return rank;
	}

	public String getUrlName() {
		return StringUtil.getUrl(englishName);
	}

	/** jsonb-колонки NOT NULL: «нет значений» хранится как [], а не NULL. */
	@jakarta.persistence.PrePersist
	@jakarta.persistence.PreUpdate
	private void nullJsonListsToEmpty() {
		domains = domains == null ? new ArrayList<>() : domains;
	}
}
