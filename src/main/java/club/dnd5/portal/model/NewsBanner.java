package club.dnd5.portal.model;

import java.time.Instant;
import org.hibernate.annotations.UpdateTimestamp;
import lombok.*;

import jakarta.persistence.*;
import java.time.LocalDateTime;


@Getter
@Setter
@Entity
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class NewsBanner {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Integer id;

	private String name;

	private String description;

	private boolean active;

	private String image;

	private String url;

	@Column(name = "created_at")
	private LocalDateTime createdAt;

	@PrePersist
	public void prePersist() {
		this.createdAt = LocalDateTime.now();
	}

	/** Время последнего изменения; Hibernate проставляет при вставке и каждом UPDATE строки. */
	@UpdateTimestamp
	@Column(name = "updated_at")
	private Instant updatedAt;
}
