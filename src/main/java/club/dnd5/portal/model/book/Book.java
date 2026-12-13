package club.dnd5.portal.model.book;

import club.dnd5.portal.model.TimestampedEntity;
import club.dnd5.portal.util.StringUtil;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import jakarta.persistence.*;
import java.io.Serializable;
import java.util.List;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;


@NoArgsConstructor
@Getter
@Setter

@Entity
@Table(name = "books")
public class Book extends TimestampedEntity implements Serializable, Comparable<Book>{
	private static final long serialVersionUID = 1L;

	@Id
	@Column(unique = true, nullable = false)
	private String source;
	private String name;
	private String altName;
	private String englishName;

	/** Разметка core-api, массив строк-блоков (см. db/changelog 0037); {@code null} — описания нет. */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "jsonb")
	private List<String> description;

	@Enumerated(EnumType.STRING)
	private TypeBook type;

	private Integer year;

	/** Адрес обложки ({@code /s3/5e14/books/covers/...}) или {@code null}, если её нет. */
	private String cover;

	public Book(String source) {
		this.source = source;
	}

	@Override
	public int compareTo(Book b) {
		return type.compareTo(b.getType());
	}

	@Override
	public String toString() {
		return source;
	}

	@Override
	public int hashCode() {
		final int prime = 31;
		int result = 1;
		result = prime * result + ((source == null) ? 0 : source.hashCode());
		return result;
	}

	@Override
	public boolean equals(Object obj) {
		if (this == obj)
			return true;
		if (obj == null)
			return false;
		if (getClass() != obj.getClass())
			return false;
		Book other = (Book) obj;
		if (source == null) {
			if (other.source != null)
				return false;
		} else if (!source.equals(other.source))
			return false;
		return true;
	}

	public String getUrlName() {
		return StringUtil.getUrl(englishName);
	}
}
