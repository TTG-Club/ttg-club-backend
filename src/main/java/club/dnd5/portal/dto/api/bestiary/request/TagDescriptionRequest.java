package club.dnd5.portal.dto.api.bestiary.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Новое описание тега (группы существ). Тег общий: описание меняется у всех его существ. */
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
public class TagDescriptionRequest {
	@NotBlank
	@Schema(description = "Название тега", example = "Гноллы", required = true)
	private String name;
	@Schema(description = "Описание в HTML; пустое — убрать описание")
	private String description;
}
