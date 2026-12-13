package club.dnd5.portal.model.tavern;

import club.dnd5.portal.model.TimestampedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import club.dnd5.portal.model.races.Sex;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "tavern_owner_weaknesses")
@Getter
@Setter
public class OwnerWeakness extends TimestampedEntity {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Integer id;

	@Column(columnDefinition = "TEXT")
	private String description;

	// null — подходит для любого пола хозяина
	@Enumerated(EnumType.STRING)
	private Sex sex;
}
