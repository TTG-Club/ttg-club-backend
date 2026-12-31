package club.dnd5.portal.dto.api.charactersheet;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Сколько листов персонажей хранится на сайте. Поля те же, что у core-api (сайт D&D 2024):
 * админ-панель разбирает оба ответа одинаково.
 */
public record CharacterSheetStatisticsResponse(
	@Schema(description = "Все листы: активные и лежащие в истории удалённых", example = "120")
	long total,
	@Schema(description = "Активные листы", example = "100")
	long active
) {
}
