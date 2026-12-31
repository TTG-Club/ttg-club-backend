package club.dnd5.portal.controller.api;

import club.dnd5.portal.dto.api.charactersheet.CharacterSheetStatisticsResponse;
import club.dnd5.portal.service.StatisticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Статистика", description = "API по статистике сайта")
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/statistics")
public class StatisticsApiController {
	private final StatisticsService statisticsService;

	@Operation(summary = "Общее число материалов сайта")
	@GetMapping("/count-all")
	public Long countAllMaterials() {
		return statisticsService.countAllMaterials();
	}

	/**
	 * Открыта без входа: только суммарные числа, без владельцев и содержимого листов.
	 * Читают её счётчик на главной и админ-панель нового сайта.
	 */
	@Operation(summary = "Число листов персонажей: всего (с историей удалённых) и активных")
	@GetMapping("/character-sheets")
	public CharacterSheetStatisticsResponse countCharacterSheets() {
		return statisticsService.countCharacterSheets();
	}
}
