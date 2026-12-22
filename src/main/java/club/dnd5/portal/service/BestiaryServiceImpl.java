package club.dnd5.portal.service;

import club.dnd5.portal.dto.api.bestiary.request.LegendaryRequest;
import java.util.Collection;
import java.util.Objects;
import club.dnd5.portal.util.markup.Markup;
import club.dnd5.portal.dto.api.RequestApi;
import club.dnd5.portal.dto.api.NameValueApi;
import club.dnd5.portal.dto.api.bestiary.BeastApi;
import club.dnd5.portal.dto.api.bestiary.BeastDetailApi;
import club.dnd5.portal.dto.api.bestiary.BeastFilter;
import club.dnd5.portal.dto.api.bestiary.BeastRequesApi;
import club.dnd5.portal.dto.api.bestiary.request.BeastDetailRequest;
import club.dnd5.portal.dto.api.bestiary.request.DescriptionRequest;
import club.dnd5.portal.dto.api.bestiary.request.TagDescriptionRequest;
import club.dnd5.portal.dto.api.spells.SearchRequest;
import club.dnd5.portal.exception.PageNotFoundException;
import club.dnd5.portal.model.AbilityType;
import club.dnd5.portal.model.ArmorType;
import club.dnd5.portal.model.DamageType;
import club.dnd5.portal.model.Language;
import club.dnd5.portal.model.SkillType;
import club.dnd5.portal.model.book.Book;
import club.dnd5.portal.model.creature.Action;
import club.dnd5.portal.model.creature.ActionType;
import club.dnd5.portal.model.creature.Condition;
import club.dnd5.portal.model.creature.Creature;
import club.dnd5.portal.model.creature.CreatureFeat;
import club.dnd5.portal.model.creature.CreatureRace;
import club.dnd5.portal.model.creature.SavingThrow;
import club.dnd5.portal.model.creature.Skill;
import club.dnd5.portal.model.image.ImageType;
import club.dnd5.portal.model.splells.Spell;
import club.dnd5.portal.repository.ImageRepository;
import club.dnd5.portal.repository.LanguageRepository;
import club.dnd5.portal.repository.TokenRepository;
import club.dnd5.portal.repository.datatable.BestiaryRepository;
import club.dnd5.portal.repository.datatable.TagBestiaryDatatableRepository;
import club.dnd5.portal.util.ChallengeRating;
import club.dnd5.portal.util.PageAndSortUtil;
import club.dnd5.portal.service.bestiary.CreaturePredicateBuilder;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

@AllArgsConstructor
@Service
public class BestiaryServiceImpl implements BestiaryService {
    private final BestiaryRepository beastRepository;
    private final ImageRepository imageRepository;
    private final TokenRepository tokenRepository;
    private final BookResolver bookResolver;
    private final LanguageRepository languageRepository;
    private final TagBestiaryDatatableRepository tagRepository;

    @Override
    public List<BeastApi> findAll(BeastRequesApi request) {
        // Фильтры — в CreaturePredicateBuilder (QueryDSL, jsonb).
        Pageable pageable = PageAndSortUtil.getPageable(request, "id");
        return beastRepository.findAll(CreaturePredicateBuilder.build(request), pageable).toList()
                .stream()
                .map(BeastApi::new)
                .collect(Collectors.toList());
    }

    @Override
    public BeastDetailApi findOne(String englishName) {
        Creature beast = beastRepository.findByEnglishName(englishName.replace('_', ' '))
                .orElseThrow(PageNotFoundException::new);
        BeastDetailApi beastApi = new BeastDetailApi(beast);
        Collection<String> images = new ArrayList<>();
        tokenRepository.findByRefIdAndType(beast.getId(), "круглый")
                .stream()
                .findFirst()
                .ifPresent(token -> images.add(token.getUrl()));
        images.addAll(imageRepository.findAllByTypeAndRefId(ImageType.CREATURE, beast.getId()));
        if (!images.isEmpty()) {
            beastApi.setImages(images);
        }
        return beastApi;
    }

    @Transactional
    @Override
    public BeastDetailApi create(BeastDetailRequest request) {
        Creature beast = new Creature();
        Optional<Creature> exist = beastRepository.findByEnglishName(request.getName().getEng());
        if (exist.isPresent()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Creature with the same englishName already exists");
        }
        mapping(beast, request);
        if (beast.getBook() == null) {
            beast.setBook(bookResolver.getCustomBook());
        }
        return new BeastDetailApi(beastRepository.saveAndFlush(beast));
    }

    @Transactional
    @Override
    public BeastDetailApi update(BeastDetailRequest request) {
        Creature beast = beastRepository.findById(request.getId())
                .orElseThrow(PageNotFoundException::new);
        beastRepository.findByEnglishName(request.getName().getEng())
                .filter(existing -> !existing.getId().equals(request.getId()))
                .ifPresent(existing -> {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Creature with the same englishName already exists");
                });
        mapping(beast, request);
        return new BeastDetailApi(beastRepository.saveAndFlush(beast));
    }

    private void mapping(Creature beast, BeastDetailRequest request) {
        beast.setName(request.getName().getRus().trim());
        beast.setEnglishName(request.getName().getEng().trim());
        beast.setAltName(trimToNull(request.getName().getAlt()));
        beast.setSize(request.getSize());
        beast.setType(request.getType());
        if (request.getTypeClarification() != null) {
            beast.setRaceName(trimToNull(request.getTypeClarification()));
        }
        beast.setAlignment(request.getAlignment());
        beast.setAC(request.getArmorClass());
        beast.setBonusAC(trimToNull(request.getArmorText()));

        beast.setCountDiceHp(request.getHits().getDiceCount());
        beast.setAverageHp((short) 0);
        beast.setDiceHp(null);
        beast.setBonusHP(null);
        beast.setSuffixHP(trimToNull(request.getHits().getText()));
        beast.setChallengeRating(trimToNull(request.getChallengeRating()));
        beast.setExp(ChallengeRating.getExp(beast.getChallengeRating()));
        beast.setRaceId(request.isNpc() ? 102 : 0);
        beast.setDescription(Markup.emptyToNull(Markup.trimBlocks(request.getDescription())));
        beast.setReaction(Markup.emptyToNull(Markup.trimBlocks(request.getReaction())));
        beast.setLegendary(request.getLegendary() == null ? null
                : Markup.emptyToNull(Markup.trimBlocks(request.getLegendary().getDescription())));

        if (request.getAbility() != null) {
            beast.setStrength((byte) request.getAbility().getStr());
            beast.setDexterity((byte) request.getAbility().getDex());
            beast.setConstitution((byte) request.getAbility().getCon());
            beast.setIntellect((byte) request.getAbility().getIntellect());
            beast.setWizdom((byte) request.getAbility().getWiz());
            beast.setCharisma((byte) request.getAbility().getCha());
        }

        mapSpeed(beast, request);
        mapSenses(beast, request);
        beast.setArmorTypes(new ArrayList<>(nullToEmpty(request.getArmors()).stream()
                .map(ArmorType::valueOf)
                .collect(Collectors.toList())));
        beast.setResistanceDamages(new ArrayList<>(nullToEmpty(request.getDamageResistances())));
        beast.setImmunityDamages(new ArrayList<>(nullToEmpty(request.getDamageImmunities())));
        beast.setVulnerabilityDamages(new ArrayList<>(nullToEmpty(request.getDamageVulnerabilities())));
        beast.setImmunityStates(nullToEmpty(request.getConditionImmunities()).stream()
                .map(Condition::valueOf)
                .collect(Collectors.toList()));
        beast.setHabitates(new ArrayList<>(nullToEmpty(request.getEnvironment())));
        beast.setSavingThrows(replaceAll(beast.getSavingThrows(), mapSavingThrows(request.getSavingThrows())));
        beast.setSkills(replaceAll(beast.getSkills(), mapSkills(request.getSkills())));
        beast.setFeats(replaceAll(beast.getFeats(), mapFeats(request.getFeats())));
        beast.setActions(mapActions(request));
        mapLanguages(beast, request);
        beast.setRaces(mapTags(request.getTags()));
        updateTagDescriptions(beast.getRaces(), request.getTagDescriptions());
        bookResolver.find(request.getSource()).ifPresent(beast::setBook);
    }

    private void mapSpeed(Creature beast, BeastDetailRequest request) {
        beast.setSpeed(toByteSpeed(getSpeedValue(request, null)));
        beast.setFlySpeed(getShortSpeedValue(request, "летая"));
        beast.setHover(hasAdditional(request, "летая", "парит") ? beast.getFlySpeed() : null);
        beast.setSwimmingSpped(getShortSpeedValue(request, "плавая"));
        beast.setClimbingSpeed(getShortSpeedValue(request, "лазая"));
        beast.setDiggingSpeed(getShortSpeedValue(request, "копая"));
        beast.setSpeedText(nullToEmpty(request.getSpeed()).stream()
                .filter(speed -> !(speed.getValue() instanceof Number))
                .map(NameValueApi::getName)
                .filter(StringUtils::hasText)
                .findFirst()
                .orElse(null));
    }

    private BigDecimal getSpeedValue(BeastDetailRequest request, String name) {
        return nullToEmpty(request.getSpeed()).stream()
                .filter(speed -> Objects.equals(speed.getName(), name))
                .map(NameValueApi::getValue)
                .filter(Number.class::isInstance)
                .map(Number.class::cast)
                .map(this::toBigDecimal)
                .findFirst()
                .orElse(BigDecimal.valueOf(30));
    }

    private Short getShortSpeedValue(BeastDetailRequest request, String name) {
        BigDecimal value = getSpeedValue(request, name);
        return value.compareTo(BigDecimal.valueOf(30)) == 0 ? null : toShortSpeed(value);
    }

    private BigDecimal toBigDecimal(Number value) {
        try {
            return new BigDecimal(value.toString());
        } catch (NumberFormatException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Speed must be a finite number", exception);
        }
    }

    private byte toByteSpeed(BigDecimal value) {
        try {
            return value.byteValueExact();
        } catch (ArithmeticException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Speed must be an integer in byte range", exception);
        }
    }

    private short toShortSpeed(BigDecimal value) {
        try {
            return value.shortValueExact();
        } catch (ArithmeticException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Speed must be an integer in short range", exception);
        }
    }

    private boolean hasAdditional(BeastDetailRequest request, String name, String additional) {
        return nullToEmpty(request.getSpeed()).stream()
                .filter(speed -> Objects.equals(speed.getName(), name))
                .map(NameValueApi::getAdditional)
                .filter(Objects::nonNull)
                .map(Object::toString)
                .anyMatch(additional::equalsIgnoreCase);
    }

    private void mapSenses(Creature beast, BeastDetailRequest request) {
        beast.setPassivePerception(parsePassivePerception(request));
        beast.setPassivePerceptionBonus(null);
        beast.setDarkvision(getSenseValue(request, "тёмное зрение"));
        beast.setTrysight(getSenseValue(request, "истинное зрение"));
        beast.setBlindsight(getSenseValue(request, "слепое зрение"));
        beast.setBlindsightRadius(hasSenseAdditional(request, "слепое зрение") ? 1 : null);
        beast.setVibration(getSenseValue(request, "чувство вибрации"));
    }

    private byte parsePassivePerception(BeastDetailRequest request) {
        if (request.getSenses() == null || !StringUtils.hasText(request.getSenses().getPassivePerception())) {
            return 10;
        }
        String passivePerception = request.getSenses().getPassivePerception();
        int valueEnd = 0;
        while (valueEnd < passivePerception.length()) {
            char current = passivePerception.charAt(valueEnd);
            if (current != '-' && !Character.isDigit(current)) {
                break;
            }
            valueEnd++;
        }
        String value = passivePerception.substring(0, valueEnd);
        return StringUtils.hasText(value) ? Byte.parseByte(value) : 10;
    }

    private Integer getSenseValue(BeastDetailRequest request, String name) {
        if (request.getSenses() == null) {
            return null;
        }
        return nullToEmpty(request.getSenses().getSenses()).stream()
                .filter(sense -> name.equalsIgnoreCase(sense.getName()))
                .map(NameValueApi::getValue)
                .filter(Number.class::isInstance)
                .map(Number.class::cast)
                .map(Number::intValue)
                .findFirst()
                .orElse(null);
    }

    private boolean hasSenseAdditional(BeastDetailRequest request, String name) {
        if (request.getSenses() == null) {
            return false;
        }
        return nullToEmpty(request.getSenses().getSenses()).stream()
                .filter(sense -> name.equalsIgnoreCase(sense.getName()))
                .map(NameValueApi::getAdditional)
                .anyMatch(Objects::nonNull);
    }

    private List<SavingThrow> mapSavingThrows(Collection<NameValueApi> request) {
        Map<AbilityType, SavingThrow> savingThrows = new LinkedHashMap<>();
        nullToEmpty(request).forEach(value -> {
            SavingThrow savingThrow = new SavingThrow();
            savingThrow.setAbility(AbilityType.valueOf(value.getKey().toString()));
            savingThrow.setBonus(toByte(value.getValue()));
            savingThrow.setAdditionalBonus(value.getAdditional() == null ? null : value.getAdditional().toString());
            savingThrows.put(savingThrow.getAbility(), savingThrow);
        });
        return new ArrayList<>(savingThrows.values());
    }

    /**
     * Обновляет коллекцию, помеченную orphanRemoval, не подменяя её экземпляр:
     * Hibernate удалит исчезнувшие элементы только если менять ту же коллекцию.
     */
    private <T> List<T> replaceAll(List<T> current, List<T> values) {
        if (current == null) {
            return new ArrayList<>(values);
        }
        current.clear();
        current.addAll(values);
        return current;
    }

    private List<Skill> mapSkills(Collection<NameValueApi> request) {
        return nullToEmpty(request).stream()
                .map(value -> {
                    Skill skill = new Skill();
                    skill.setType(SkillType.valueOf(value.getKey().toString()));
                    skill.setBonus(toByte(value.getValue()));
                    skill.setAdditionalBonus(value.getAdditional() == null ? null : value.getAdditional().toString());
                    return skill;
                })
                .collect(Collectors.toList());
    }

    private List<CreatureFeat> mapFeats(Collection<DescriptionRequest> request) {
        return nullToEmpty(request).stream()
                .filter(item -> item.getName() != null && StringUtils.hasText(item.getName().getRus()))
                .map(item -> {
                    CreatureFeat feat = new CreatureFeat();
                    feat.setName(item.getName().getRus().trim());
                    feat.setEnglishName(trimToNull(item.getName().getEng()));
                    feat.setDescription(blocksOrEmpty(item.getDescription()));
                    return feat;
                })
                .collect(Collectors.toList());
    }

    private List<Action> mapActions(BeastDetailRequest request) {
        List<Action> actions = new ArrayList<>();
        actions.addAll(mapActions(request.getActions(), ActionType.ACTION));
        actions.addAll(mapActions(request.getReactions(), ActionType.REACTION));
        actions.addAll(mapActions(request.getBonusActions(), ActionType.BONUS));
        actions.addAll(mapActions(request.getMysticalActions(), ActionType.MYSTICAL));
        if (request.getLegendary() != null) {
            actions.addAll(mapLegendaryActions(request.getLegendary().getList()));
        }
        return actions;
    }

    private List<Action> mapActions(Collection<DescriptionRequest> request, ActionType type) {
        return nullToEmpty(request).stream()
                .filter(item -> item.getName() != null && StringUtils.hasText(item.getName().getRus()))
                .map(item -> createAction(item.getName().getRus(), item.getName().getEng(), item.getDescription(), type))
                .collect(Collectors.toList());
    }

    private List<Action> mapLegendaryActions(Collection<LegendaryRequest.LegendaryActionRequest> request) {
        return nullToEmpty(request).stream()
                .filter(item -> StringUtils.hasText(item.getName()))
                .map(item -> createAction(item.getName(), null, item.getValue(), ActionType.LEGENDARY))
                .collect(Collectors.toList());
    }

    private Action createAction(String name, String englishName, List<String> description, ActionType type) {
        Action action = new Action();
        action.setName(name.trim());
        action.setEnglishName(trimToNull(englishName));
        action.setDescription(blocksOrEmpty(description));
        action.setActionType(type);
        return action;
    }

    /** Блоки без пустых; описания действия и умения хранятся всегда, пустое — {@code []}. */
    private static List<String> blocksOrEmpty(List<String> blocks) {
        List<String> trimmed = Markup.trimBlocks(blocks);
        return trimmed == null ? new ArrayList<>() : trimmed;
    }

    private void mapLanguages(Creature beast, BeastDetailRequest request) {
        List<String> requestedLanguages = nullToEmpty(request.getLanguages()).stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .distinct()
                .collect(Collectors.toList());
        List<Language> knownLanguages = requestedLanguages.isEmpty()
                ? new ArrayList<>()
                : languageRepository.findByNameIn(requestedLanguages);
        Set<String> knownNames = knownLanguages.stream()
                .map(Language::getName)
                .collect(Collectors.toSet());
        List<String> customLanguages = requestedLanguages.stream()
                .filter(language -> !knownNames.contains(language))
                .collect(Collectors.toList());
        if (StringUtils.hasText(request.getLanguage())) {
            customLanguages.add(0, request.getLanguage().trim());
        }
        beast.setLanguages(knownLanguages);
        beast.setLanguage(customLanguages.isEmpty() ? null : String.join(", ", customLanguages));
    }

    private List<CreatureRace> mapTags(Collection<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return new ArrayList<>();
        }
        return new ArrayList<>(tagRepository.findByNameIn(tags));
    }

    /**
     * Меняет описания тегов существа. Теги загружены в той же транзакции, поэтому правка
     * сохраняется вместе с существом (а при предпросмотре откатывается). Чужие теги не трогаем.
     */
    private void updateTagDescriptions(Collection<CreatureRace> tags, Collection<TagDescriptionRequest> descriptions) {
        for (TagDescriptionRequest description : nullToEmpty(descriptions)) {
            tags.stream()
                    .filter(tag -> tag.getName().equalsIgnoreCase(description.getName().trim()))
                    .forEach(tag -> tag.setDescription(trimToNull(description.getDescription())));
        }
    }

    private byte toByte(Object value) {
        if (value instanceof Number) {
            return ((Number) value).byteValue();
        }
        return Byte.parseByte(value.toString());
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private <T> Collection<T> nullToEmpty(Collection<T> collection) {
        return collection == null ? Collections.emptyList() : collection;
    }
}
