package club.dnd5.portal.model;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.io.Serializable;
import java.time.Instant;

/**
 * Даты создания и последнего изменения записи. Hibernate проставляет их сам:
 * {@code createdAt} — при первой вставке (дальше колонка не обновляется, даже если
 * сохраняется новый объект с тем же id), {@code updatedAt} — при вставке и каждом UPDATE строки.
 * <p>
 * У записей, созданных до появления колонок, даты пустые (кроме восстановленных из истории правок).
 */
@Getter
@MappedSuperclass
public abstract class TimestampedEntity implements Serializable {
	@CreationTimestamp
	@Column(name = "created_at", updatable = false)
	private Instant createdAt;

	@UpdateTimestamp
	@Column(name = "updated_at")
	private Instant updatedAt;

	/**
	 * Отметить запись изменённой, даже если поменялись только связи (коллекции), а не колонки
	 * самой строки: без этого Hibernate не делает UPDATE и {@code updatedAt} остаётся прежним.
	 * Вызывать при сохранении формы редактирования.
	 */
	public void markUpdated() {
		updatedAt = Instant.now();
	}
}
