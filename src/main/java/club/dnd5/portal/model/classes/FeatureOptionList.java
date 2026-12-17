package club.dnd5.portal.model.classes;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonAutoDetect.Visibility;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * Список вариантов умения класса — элемент jsonb-списка {@code option_lists} у умений класса и
 * архетипа (db/changelog 0072). У умения их может быть несколько: «Псионика» мистика даёт и
 * псионические таланты, и псионические дисциплины — у каждого списка свой тип, свои варианты и свой
 * выбор в листе персонажа.
 */
@Getter
@Setter
@NoArgsConstructor
@JsonAutoDetect(fieldVisibility = Visibility.ANY, getterVisibility = Visibility.NONE,
	isGetterVisibility = Visibility.NONE, setterVisibility = Visibility.NONE)
@EqualsAndHashCode
public class FeatureOptionList {
	/** Тип списка (option_type_definitions.code): по нему обновляется раздел /options; пусто — раздел не трогается. */
	@Size(max = 64)
	private String type;

	/** Название списка: «Воззвания», «Псионические таланты». */
	@Size(max = 255)
	private String name;

	/** Варианты — единственное место их правки (раздел /options обновляется из них). */
	@NotNull
	private List<@Valid FeatureOption> options = new ArrayList<>();

	/** Выбор из вариантов для листа персонажа; {@code null} — варианты только справка. */
	@Valid
	private FeatureOptionsChoice choice;
}
