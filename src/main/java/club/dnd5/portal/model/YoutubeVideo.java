package club.dnd5.portal.model;

import java.time.Instant;
import org.hibernate.annotations.UpdateTimestamp;
import club.dnd5.portal.model.user.User;
import lombok.Getter;
import lombok.Setter;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Getter
@Setter

@Entity
@Table(name = "youtube_videos")
public class YoutubeVideo {
	@Id
	@Column(columnDefinition="varchar(12)")
	private String id;
	private String name;
	@ManyToOne
	@JoinColumn(name = "user_id")
	private User user;
	private boolean active;
	@Column(name = "`order`")
	private int order;
	@JoinColumn(updatable = false)
	private LocalDateTime created;

	public void setCreated(LocalDateTime created) {
		this.created = LocalDateTime.now();
	}

	public YoutubeVideo() {
		this.created = LocalDateTime.now();
	}

	/** Время последнего изменения; Hibernate проставляет при вставке и каждом UPDATE строки. */
	@UpdateTimestamp
	@Column(name = "updated_at")
	private Instant updatedAt;
}
