package club.dnd5.portal.model.screen;

import club.dnd5.portal.model.TimestampedEntity;
import club.dnd5.portal.model.book.Book;
import club.dnd5.portal.util.StringUtil;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor

@Entity
@Table(name = "screens")
public class Screen extends TimestampedEntity {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Integer id;
	private String name;
	private String altName;
	private String englishName;
	private String category;

	@ManyToOne(cascade = { CascadeType.ALL })
	@JoinColumn(name = "parent_id")
	private Screen parent;

	@OneToMany(mappedBy = "parent", orphanRemoval = true)
	@OrderBy("id") // порядок вставки, как в MySQL
	private List<Screen> chields;

	/** Разметка core-api: массив строк-блоков (jsonb, см. db/changelog 0025/0026); у раздела-родителя может не быть. */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "jsonb")
	private List<String> description;
	private String icon;
	private int ordering;

	@ManyToOne
	@JoinColumn(name = "source")
	private Book book;

	public String getUrlName() {
		return StringUtil.getUrl(englishName);
	}
}
