package club.dnd5.portal.model;

import java.time.Instant;
import org.hibernate.annotations.UpdateTimestamp;
import club.dnd5.portal.model.user.UserParty;
import lombok.Data;

import jakarta.persistence.*;
import java.util.Date;

@Entity
@Data
@Table(
	name = "invitation",
	uniqueConstraints = {
		@UniqueConstraint(columnNames = {"link", "code"})
	}
)
public class Invitation {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(unique = true)
	private String link;

	@Column(unique = true)
	private String code;

	@Column(unique = true)
	private String uniqueIdentifier;

	private Date generationDate;

	@OneToOne
	@JoinColumn(name = "user_party_id")
	private UserParty userParty;

	private Long expirationTime;

	public boolean isExpired() {
		// Calculate expiration date by adding expirationTime milliseconds to generationDate
		Date expirationDate = new Date(generationDate.getTime() + expirationTime);

		// Check if current date is after the expiration date
		return new Date().after(expirationDate);
	}

	/** Время последнего изменения; Hibernate проставляет при вставке и каждом UPDATE строки. */
	@UpdateTimestamp
	@Column(name = "updated_at")
	private Instant updatedAt;
}
