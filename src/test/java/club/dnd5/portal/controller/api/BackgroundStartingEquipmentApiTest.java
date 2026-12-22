package club.dnd5.portal.controller.api;

import club.dnd5.portal.dto.api.classes.BackgroundSaveApi;
import club.dnd5.portal.model.background.Background;
import club.dnd5.portal.model.book.Book;
import club.dnd5.portal.model.book.TypeBook;
import club.dnd5.portal.model.classes.StartingEquipmentLine;
import club.dnd5.portal.model.classes.StartingEquipmentOption;
import club.dnd5.portal.repository.LanguageRepository;
import club.dnd5.portal.repository.datatable.BackgroundRepository;
import club.dnd5.portal.service.AuditService;
import club.dnd5.portal.service.BookResolver;
import club.dnd5.portal.service.WorkshopPreview;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Стартовое снаряжение предыстории: мастерская сохраняет и возвращает структуру (формат как у
 * класса), карточка предыстории отдаёт её в {@code startingEquipment} рядом с текстом
 * {@code equipments} и {@code startGold}, неверные данные — 400.
 */
class BackgroundStartingEquipmentApiTest {
	private static final String UPDATE_URL = "/api/v1/workshop/backgrounds/1";
	private static final String STARTING_EQUIPMENT = """
		[
		  {"options": [{"items": [
		    {"kind": "ITEM", "section": "ITEM", "url": "/items/holy-symbol", "name": "Священный символ"},
		    {"kind": "ITEM", "name": "Молитвенник", "description": "или чётки"},
		    {"kind": "ITEM", "section": "ITEM", "url": "/items/incense", "name": "Палочки благовоний", "quantity": 5}],
		   "coins": 15}]},
		  {"options": [
		    {"items": [{"kind": "CHOICE", "name": "Музыкальный инструмент", "category": "instrument"}]},
		    {"items": [{"kind": "CHOICE", "name": "Инструменты ремесленников", "category": "ARTISAN_TOOLS"}]}
		  ]}
		]""";

	private BackgroundRepository backgroundRepository;
	private AuditService auditService;
	private Background background;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		backgroundRepository = mock(BackgroundRepository.class);
		auditService = mock(AuditService.class);
		BackgroundApiController controller = new BackgroundApiController(
			backgroundRepository,
			mock(BookResolver.class),
			mock(LanguageRepository.class),
			auditService,
			mock(WorkshopPreview.class));
		mockMvc = MockMvcBuilders.standaloneSetup(controller)
			.setControllerAdvice(new ApiExceptionHandler())
			.build();

		background = baseBackground();
		when(backgroundRepository.findById(1)).thenReturn(Optional.of(background));
		when(backgroundRepository.findByEnglishName("Acolyte")).thenReturn(Optional.of(background));
		when(backgroundRepository.saveAndFlush(any(Background.class))).thenAnswer(invocation -> invocation.getArgument(0));
	}

	@Test
	void workshopSavesAndReturnsStartingEquipment() throws Exception {
		mockMvc.perform(patch(UPDATE_URL).contentType(MediaType.APPLICATION_JSON)
				.content(request("\"startingEquipment\": " + STARTING_EQUIPMENT)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.equipments[0]").value("Священный символ"))
			.andExpect(jsonPath("$.startGold").value(15))
			.andExpect(jsonPath("$.startingEquipment.length()").value(2))
			.andExpect(jsonPath("$.startingEquipment[0].options[0].coins").value(15))
			.andExpect(jsonPath("$.startingEquipment[0].options[0].items[0].url").value("/items/holy-symbol"))
			.andExpect(jsonPath("$.startingEquipment[0].options[0].items[0].quantity").value(1))
			.andExpect(jsonPath("$.startingEquipment[0].options[0].items[1].url").isEmpty())
			.andExpect(jsonPath("$.startingEquipment[0].options[0].items[2].quantity").value(5))
			.andExpect(jsonPath("$.startingEquipment[1].options[0].items[0].category").value("INSTRUMENT"))
			.andExpect(jsonPath("$.startingEquipment[1].options[1].items[0].kind").value("CHOICE"));

		List<StartingEquipmentLine> saved = background.getStartingEquipment();
		assertThat(saved).hasSize(2);
		assertThat(saved.get(0).getOptions().get(0).getItems().get(1).getDescription()).isEqualTo("или чётки");

		// карточка предыстории — тот же ответ, что загружает редактор
		mockMvc.perform(post("/api/v1/backgrounds/Acolyte"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.startingEquipment[0].options[0].items[2].url").value("/items/incense"))
			.andExpect(jsonPath("$.startingEquipment[1].options[1].items[0].category").value("ARTISAN_TOOLS"));
	}

	@Test
	void missingStartingEquipmentKeepsSaved() throws Exception {
		background.setStartingEquipment(List.of(coinsLine(15)));

		mockMvc.perform(patch(UPDATE_URL).contentType(MediaType.APPLICATION_JSON).content(request(null)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.startingEquipment[0].options[0].coins").value(15));

		assertThat(background.getStartingEquipment()).hasSize(1);
	}

	@Test
	void emptyStartingEquipmentClearsSaved() throws Exception {
		background.setStartingEquipment(List.of(coinsLine(15)));

		mockMvc.perform(patch(UPDATE_URL).contentType(MediaType.APPLICATION_JSON)
				.content(request("\"startingEquipment\": []")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.startingEquipment").doesNotExist());

		assertThat(background.getStartingEquipment()).isNull();
	}

	@Test
	void invalidStartingEquipmentIsBadRequest() throws Exception {
		background.setStartingEquipment(List.of(coinsLine(15)));
		String invalid = """
			"startingEquipment": [{"options": [{"items": [
			  {"kind": "CHOICE", "name": "Что-нибудь", "category": "ANYTHING"}]}]}]""";

		mockMvc.perform(patch(UPDATE_URL).contentType(MediaType.APPLICATION_JSON).content(request(invalid)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message")
				.value("Стартовое снаряжение, строка 1, вариант 1, предмет 1: неизвестная категория выбора «ANYTHING»"));

		assertThat(background.getStartingEquipment().get(0).getOptions().get(0).getCoins()).isEqualTo(15);
		verify(backgroundRepository, never()).saveAndFlush(any(Background.class));
	}

	@Test
	void revisionSnapshotIncludesStartingEquipment() throws Exception {
		background.setStartingEquipment(List.of(coinsLine(15)));

		mockMvc.perform(patch(UPDATE_URL).contentType(MediaType.APPLICATION_JSON)
				.content(request("\"startingEquipment\": []")))
			.andExpect(status().isOk());

		ArgumentCaptor<Object> snapshot = ArgumentCaptor.forClass(Object.class);
		verify(auditService).record(any(), any(), any(), snapshot.capture());
		assertThat(((BackgroundSaveApi) snapshot.getValue()).getStartingEquipment()).hasSize(1);
	}

	private static String request(String extraField) {
		return """
			{"name": "Прислужник", "englishName": "Acolyte", "description": ["Описание"],
			 "equipments": ["Священный символ"], "startGold": 15%s}""".formatted(extraField == null ? "" : ", " + extraField);
	}

	private static StartingEquipmentLine coinsLine(int coins) {
		StartingEquipmentOption option = new StartingEquipmentOption();
		option.setCoins(coins);
		StartingEquipmentLine line = new StartingEquipmentLine();
		line.getOptions().add(option);
		return line;
	}

	private static Background baseBackground() {
		Book book = new Book("TEST");
		book.setName("Test Book");
		book.setType(TypeBook.OFFICAL);
		Background background = new Background();
		background.setId(1);
		background.setName("Прислужник");
		background.setEnglishName("Acolyte");
		background.setDescription(new ArrayList<>(List.of("Описание")));
		background.setBook(book);
		return background;
	}
}
