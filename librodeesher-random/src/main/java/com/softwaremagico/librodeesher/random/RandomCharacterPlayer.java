package com.softwaremagico.librodeesher.random;

import com.softwaremagico.librodeesher.category.Category;
import com.softwaremagico.librodeesher.character.CharacterPlayer;
import com.softwaremagico.librodeesher.character.SexType;
import com.softwaremagico.librodeesher.characteristic.Characteristic;
import com.softwaremagico.librodeesher.characteristic.CharacteristicAbbreviation;
import com.softwaremagico.librodeesher.characteristic.Characteristics;
import com.softwaremagico.librodeesher.culture.Culture;
import com.softwaremagico.librodeesher.culture.CultureLanguageRank;
import com.softwaremagico.librodeesher.decision.Decision;
import com.softwaremagico.librodeesher.decision.DecisionKey;
import com.softwaremagico.librodeesher.decision.DecisionKind;
import com.softwaremagico.librodeesher.dice.Roll;
import com.softwaremagico.librodeesher.exceptions.InvalidXmlElementException;
import com.softwaremagico.librodeesher.magic.RealmOfMagic;
import com.softwaremagico.librodeesher.profession.Profession;
import com.softwaremagico.librodeesher.profession.RealmOfMagicGrant;
import com.softwaremagico.librodeesher.race.Race;
import com.softwaremagico.librodeesher.race.RaceLanguage;
import com.softwaremagico.librodeesher.rules.RulesCatalog;
import com.softwaremagico.librodeesher.skill.Skill;
import com.softwaremagico.librodeesher.training.ChoiceGroup;
import com.softwaremagico.librodeesher.training.Training;
import com.softwaremagico.librodeesher.training.TrainingCategoryGrant;
import com.softwaremagico.librodeesher.training.TrainingSkillGrant;
import com.softwaremagico.librodeesher.training.TrainingSpellListGrant;
import com.softwaremagico.librodeesher.training.TrainingSpecialItem;
import com.softwaremagico.librodeesher.weapon.Weapon;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Builds a random character up to {@code finalLevel}, mirroring the legacy
 * {@code RandomCharacterPlayer}: every level picks random trainings through
 * {@link TrainingProbability} and category/skill ranks through
 * {@link CategoryProbability}/{@link SkillProbability} until the development
 * points (or {@link #MAX_TRIES}) run out.
 *
 * <p>
 * The wrapped character must already have its race, culture and profession selected. All downstream
 * creation steps are implemented here (see {@link #createRandomValues()}): sex and name, deterministic
 * magic realm, temporal characteristics, culture adolescence/hobby ranks and optional languages,
 * perks with paired weaknesses, and leftover background points, followed by level development.
 * </p>
 *
 * <p>
 * Everything this class rolls goes through the seedable {@link RandomValues}, so two runs with the
 * same {@link RandomValues#setRandomSeed(long) seed} produce the exact same character (per-level
 * ranks and trainings, weapon-cost tiers, remaining development points, equipment, name and
 * characteristics), which the accompanying test asserts. The training characteristic-upgrade rolls
 * (legacy {@code TrainingProbability#setRandomCharacteristicsUpgrades}) draw their 2d10 through the
 * same seedable stream (see {@link #addRandomTrainingCharacteristicUpgrades}).
 * </p>
 */
public class RandomCharacterPlayer {

    /** Maximum number of spend/roll attempts per level before the generator gives up. */
    public static final int MAX_TRIES = 5;

    /** Categories whose next rank costs more than this are never rolled into. */
    private static final int MAX_RANDOM_COST = 20;

    /** Culture hobby skills whose first rank costs more than this are never picked (legacy {@code MAX_HOBBY_COST}). */
    private static final int MAX_HOBBY_COST = 40;

    private final CharacterPlayer characterPlayer;
    private final int finalLevel;
    private int specializationLevel;
    private final Map<String, Integer> suggestedSkillsRanks = new HashMap<>();
    private final Map<String, Integer> suggestedCategoriesRanks = new HashMap<>();
    private final List<String> suggestedTrainings = new ArrayList<>();
    private final List<String> suggestedPerks = new ArrayList<>();

    /**
     * Wraps {@code characterPlayer} to spend its currently available development points (the level
     * it is on right now).
     */
    public RandomCharacterPlayer(CharacterPlayer characterPlayer) {
        this(characterPlayer, characterPlayer.getLevels().size());
    }

    /**
     * Wraps {@code characterPlayer} and builds it up to {@code finalLevel} (levels beyond the
     * current one are appended through {@link CharacterPlayer#increaseLevel()}).
     *
     * @param finalLevel the level to generate the character up to; must be at least the character's
     *                   current number of levels.
     */
    public RandomCharacterPlayer(CharacterPlayer characterPlayer, int finalLevel) {
        this.characterPlayer = characterPlayer;
        this.finalLevel = finalLevel;
    }

    /** The character this generator fills in. */
    public CharacterPlayer getCharacterPlayer() {
        return characterPlayer;
    }

    /**
     * The specialization level in the range [-3..3] (0 = fully random, 3 = specialize up to skills,
     * -3 = generalize): recycled by {@link CategoryProbability}/{@link SkillProbability},
     * {@link #sortSkillsBySpecialization} and the per-training category selection.
     */
    public void setSpecializationLevel(Integer specializationLevel) {
        this.specializationLevel = specializationLevel == null ? 0 : specializationLevel;
    }

    public int getSpecializationLevel() {
        return specializationLevel;
    }

    /**
     * Sets the desired total ranks for {@code categoryId} (a value {@code <= 0} forgets the
     * suggestion), recycled by {@link CategoryProbability#rankProbability()} instead of the
     * generic heuristics.
     */
    public void setSuggestedCategoryRanks(String categoryId, int ranks) {
        if (ranks <= 0) {
            suggestedCategoriesRanks.remove(categoryId);
        } else {
            suggestedCategoriesRanks.put(categoryId, ranks);
        }
    }

    public Map<String, Integer> getSuggestedCategoriesRanks() {
        return suggestedCategoriesRanks;
    }

    /**
     * Sets the desired total ranks for {@code skillId} (a value {@code <= 0} forgets the
     * suggestion), recycled by {@link SkillProbability#getRankProbability()} instead of the generic
     * heuristics. Only the skill map is consumed by the development-core roll; the category map
     * remains caller-facing metadata and is not read by the creation steps either.
     */
    public void setSuggestedSkillRanks(String skillId, int ranks) {
        if (ranks <= 0) {
            suggestedSkillsRanks.remove(skillId);
        } else {
            suggestedSkillsRanks.put(skillId, ranks);
        }
    }

    public Map<String, Integer> getSuggestedSkillsRanks() {
        return suggestedSkillsRanks;
    }

    public void setSuggestedTrainings(List<String> suggestedTrainings) {
        this.suggestedTrainings.clear();
        if (suggestedTrainings != null) {
            this.suggestedTrainings.addAll(suggestedTrainings);
        }
    }

    public List<String> getSuggestedTrainings() {
        return suggestedTrainings;
    }

    /**
     * The perk ids to grant first, in that order (the legacy suggested perks).
     */
    public void setSuggestedPerks(List<String> suggestedPerks) {
        this.suggestedPerks.clear();
        if (suggestedPerks != null) {
            this.suggestedPerks.addAll(suggestedPerks);
        }
    }

    public List<String> getSuggestedPerks() {
        return suggestedPerks;
    }

    /**
     * Builds the wrapped character up to {@code finalLevel}: assigns the profession's weapon-cost
     * tiers first (if not decided yet), fills in the creation steps upstream of the development
     * points (sex, name, magic realm and initial temporal characteristic values), then spends every
     * level's development points. The race, culture and profession themselves must already be
     * selected on the wrapped character.
     */
    public void createRandomValues() throws InvalidXmlElementException {
        if (!characterPlayer.isWeaponCategoryCostTierAssigned(0)) {
            setWeaponCosts(characterPlayer);
        }
        setCharacterInfo();
        setMagicRealm();
        setRandomCharacteristics(characterPlayer, specializationLevel);
        setRandomCulture();
        setRandomPerks();
        setRandomBackgroundPoints();
        setDevelopmentPoints();
        setLevels();
    }

    private void setCharacterInfo() throws InvalidXmlElementException {
        final Race race = characterPlayer.getRace();
        if (race == null) {
            return;
        }
        if (characterPlayer.getSex() == null) {
            characterPlayer.setSex(RandomValues.random() < 0.5 ? SexType.MALE : SexType.FEMALE);
        }
        if (characterPlayer.getName() == null) {
            characterPlayer.setName(race.getRandomName(characterPlayer.getSex(), RandomValues.getRandom()));
        }
    }

    /**
     * Selects the spell-casting realm with the highest characteristic bonus, matching the legacy
     * {@code setMagicRealm()} exactly: for every realm grant of the selected profession, the
     * offered realm whose own characteristic sums the highest total bonus wins (ties keep the last
     * one, as in the legacy {@code >=} comparison). This is a deterministic choice, so it never
     * consumes randomness.
     */
    private void setMagicRealm() throws InvalidXmlElementException {
        final Profession profession = characterPlayer.getProfession();
        if (profession == null) {
            return;
        }
        final List<RealmOfMagicGrant> grants = profession.getMagicRealms();
        if (grants.isEmpty()) {
            return;
        }
        final Map<Integer, RealmOfMagic> realmSelections = new HashMap<>();
        for (int i = 0; i < grants.size(); i++) {
            RealmOfMagic chosenRealm = null;
            int maxCharValue = -100;
            for (final RealmOfMagic realm : grants.get(i).getOptions()) {
                final int charValue = characterPlayer.getCharacteristicTotalBonus(realm.getCharacteristic());
                if (charValue >= maxCharValue) {
                    maxCharValue = charValue;
                    chosenRealm = realm;
                }
            }
            if (chosenRealm != null) {
                realmSelections.put(i, chosenRealm);
            }
        }
        characterPlayer.applyProfessionMagicRealms(realmSelections);
        // A profession with an assigned realm casts spells: mirror the legacy rule that having a
        // realm selected implies magic is allowed (the flag gates spell-list category/perk access).
        if (!grants.isEmpty()) {
            characterPlayer.setMagicAllowed(true);
        }
    }

    /**
     * Spends the creation temporal points into the profession's preferred characteristics, matching
     * the legacy {@code setCharacteristics} heuristics exactly: preferred characteristics get a
     * higher (index-driven) raise probability and, through {@code setCharacteristicInitialTemporalValue},
     * are guaranteed to start at least at 90; the raise amount and the current-value cap follow the
     * temporal cost tables defined by {@link Characteristic#getTemporalCost}. Everything is drawn
     * from {@link RandomValues}, so the whole distribution is reproducible seed by seed. Freezes the
     * result in as confirmed (see {@link CharacterPlayer#setCharacteristicsAsConfirmed()}).
     */
    public static void setRandomCharacteristics(CharacterPlayer characterPlayer, int specializationLevel)
            throws InvalidXmlElementException {
        final Profession profession = characterPlayer.getProfession();
        if (profession == null) {
            characterPlayer.setCharacteristicsAsConfirmed();
            return;
        }
        final List<CharacteristicAbbreviation> preferences = profession.getCharacteristicPreferences();
        if (preferences.isEmpty()) {
            characterPlayer.setCharacteristicsAsConfirmed();
            return;
        }
        final List<CharacteristicAbbreviation> reversedPreferences = new ArrayList<>(preferences);
        Collections.reverse(reversedPreferences);
        int loop = 0;
        final int totalPoints = characterPlayer.getCharacteristicsTemporalTotalPoints();
        while (characterPlayer.getCharacteristicsTemporalPointsSpent() < totalPoints && loop < totalPoints / 30) {
            for (int i = 0; i < preferences.size(); i++) {
                final CharacteristicAbbreviation abbreviation = preferences.get(i);
                final int availablePoints = totalPoints - characterPlayer.getCharacteristicsTemporalPointsSpent();
                final int temporalValue = characterPlayer.getCharacteristicTemporalValue(abbreviation);
                // Max probability 90%, preferred characteristics with points.
                final boolean probability = (int) (RandomValues.random() * 100 + 1) < reversedPreferences.indexOf(abbreviation) * 4
                        + loop;
                // Temporal values have a max limit.
                final int temporalLimit = Math.min(Math.max(90 + (totalPoints - Characteristics.TOTAL_CHARACTERISTICS_POINTS) / 20,
                        90 + (specializationLevel - 1) * 6), totalPoints <= Characteristics.TOTAL_CHARACTERISTICS_POINTS ? 101
                        : 90 + totalPoints / 60);
                // Cost affordable.
                final int nextRankCost = Characteristic.getTemporalCost(temporalValue + 1) - Characteristic.getTemporalCost(temporalValue);
                if (probability && temporalValue < temporalLimit && nextRankCost <= availablePoints) {
                    // Increase more than one point depending on the value of the characteristic.
                    int valueToAdd = 1;
                    if (temporalValue < 50) {
                        valueToAdd = Math.min(20 + (specializationLevel + 3) * 5, availablePoints);
                    } else if (temporalValue < 70) {
                        valueToAdd = Math.min(7 + (specializationLevel + 3) * 4, availablePoints);
                    } else if (temporalValue < 83) {
                        valueToAdd = Math.min(2 + (specializationLevel + 3), availablePoints);
                    } else if (temporalValue < 90 - specializationLevel) {
                        valueToAdd = Math.max(1, specializationLevel);
                    }
                    characterPlayer.setCharacteristicInitialTemporalValue(abbreviation, temporalValue + valueToAdd);
                    // Add new points to the same characteristic.
                    if (specializationLevel > 0) {
                        i--;
                    }
                }
            }
            loop++;
        }
        characterPlayer.setCharacteristicsAsConfirmed();
    }

    /**
     * Rolls the currently selected culture's own creation ranks, mirroring the legacy {@code
     * setCulture}: the adolescence category grants first (through the same grant machinery a
     * training uses), then the free hobby ranks, then every still-unfilled optional language slot.
     * Cultures without a hobby/adolescence/language section (or characters without a culture
     * selected) are left untouched.
     */
    private void setRandomCulture() throws InvalidXmlElementException {
        final Culture culture = characterPlayer.getCulture();
        if (culture == null) {
            return;
        }
        setRandomCultureAdolescenceRanks(culture);
        setRandomCultureHobbyRanks();
        setRandomCultureLanguages();
    }

    /**
     * The culture adolescence grants, applied through the very same grant machinery a training uses
     * (see {@code applyCultureAdolescenceRanks}). Their ranks are development-point exempt (see
     * {@code CharacterPlayer#markGrantedSkillRanks}/{@code markGrantedSpellListRanks}), so no budget
     * check is needed.
     */
    private void setRandomCultureAdolescenceRanks(Culture culture) throws InvalidXmlElementException {
        // The rules side expands the "weapon"/"armor" markers of the migrated data into the
        // culture's typical weapons/armors (see {@code CharacterPlayer#getResolvedAdolescenceRanks}),
        // so buildGrantPicks and applyCultureAdolescenceRanks both see the same concrete options.
        final List<TrainingCategoryGrant> grants = characterPlayer.getResolvedAdolescenceRanks(culture);
        if (grants.isEmpty()) {
            return;
        }
        final GrantPicks picks = buildGrantPicks(characterPlayer, grants);
        characterPlayer.applyCultureAdolescenceRanks(culture, picks.categorySelections, picks.skillSelections,
                picks.additionalSkillRanks);
    }

    /**
     * A skill is "hobby-eligible" for the current culture (see
     * {@link Culture#isHobbySkillAllowed(String)}, which expands the migrated weapon/armor markers
     * through the culture's typical weapons/armors) when its first-rank development cost — through
     * the profession's weapon tier for weapon categories — is defined and no greater than
     * {@link #MAX_HOBBY_COST}; matches the legacy
     * {@code CharacterPlayer#getCultureStimatedCategoryCost} {@code <= MAX_HOBBY_COST} gate.
     */
    private boolean isHobbyEligibleSkill(String skillId) {
        try {
            if (!characterPlayer.getCulture().isHobbySkillAllowed(skillId)) {
                return false;
            }
            final Integer firstCost = characterPlayer.getCategoryDevelopmentCost(
                    RulesCatalog.getInstance().getSkill(skillId).getCategoryId(), 0);
            return firstCost != null && firstCost <= MAX_HOBBY_COST;
        } catch (final InvalidXmlElementException exception) {
            return false;
        }
    }

    /**
     * The hobby-eligible skills, shuffled and ordered like the legacy {@code sortSkillsBySpecialization}
     * (ascending by total ranks when specializing, descending otherwise), so the loop below keeps
     * preferring the same skills the legacy generator would.
     */
    private List<String> orderedHobbySkills(int specializationLevel) throws InvalidXmlElementException {
        final List<String> eligible = new ArrayList<>();
        for (final Skill skill : RulesCatalog.getInstance().getSkills()) {
            if (isHobbyEligibleSkill(skill.getId())
                    && characterPlayer.getHobbySkillRank(skill.getId()) < characterPlayer
                            .getMaximumCategoryRanksThisLevel(skill.getCategoryId())) {
                // The legacy getMaxRanksPerCulture(Category) gate: a skill whose category has no
                // rank capacity left cannot receive another free hobby rank.
                eligible.add(skill.getId());
            }
        }
        RandomValues.shuffle(eligible);
        eligible.sort(Comparator.comparingInt(this::hobbySkillTotalRanks));
        if (specializationLevel < 0) {
            Collections.reverse(eligible);
        }
        return eligible;
    }

    private int hobbySkillTotalRanks(String skillId) {
        final Integer ranks = characterPlayer.getSkillTotalRanks(skillId);
        return ranks == null ? 0 : ranks;
    }

    /**
     * The legacy {@code setRandomCultureHobbyRanks}: repeatedly pick the currently most probable
     * hobby skill and add at most one rank — a hobby costs nothing, so the budget gate is the
     * culture's {@code hobbyRanks} cap and the selected category's per-level rank cap (the legacy
     * {@code getMaxRanksPerCulture(Category)} check). The weapon "penalization" counter of the legacy
     * formula ({@code weaponsRanks * 5}) is dropped: it is reset on every iteration there, so it
     * never actually grew (a faithful port keeps the plain 1d100 roll).
     */
    private void setRandomCultureHobbyRanks() throws InvalidXmlElementException {
        final Culture culture = characterPlayer.getCulture();
        final Integer hobbyRanks = culture.getHobbyRanks();
        if (hobbyRanks == null) {
            return;
        }
        int loop = 0;
        while (hobbyRanks - characterPlayer.getTotalHobbySkillRanks() > 0) {
            loop++;
            final List<String> hobbies = orderedHobbySkills(specializationLevel);
            if (hobbies.isEmpty()) {
                return;
            }
            final String skillId = hobbies.get(0);
            final Skill skill = RulesCatalog.getInstance().getSkill(skillId);
            if ((int) (RandomValues.random() * 100) < hobbyProbability(skill, loop)) {
                characterPlayer.setHobbySkillRank(skillId, characterPlayer.getHobbySkillRank(skillId) + 1);
            }
        }
    }

    /**
     * The legacy {@code getProbablilityOfSetHobby}, translated to the NG rank/cost API: rare skills
     * are never hobbies, an unused category (or one already rich in skills, given the
     * specialization) stays at the minimal weight, everything else scales with the ranks already
     * bought in the skill and its category.
     */
    private int hobbyProbability(Skill skill, int loop) throws InvalidXmlElementException {
        if (skill.isRare()) {
            return loop;
        }
        final String categoryId = skill.getCategoryId();
        final Integer categoryRanks = characterPlayer.getCategoryTotalRanks(categoryId);
        final int skillsWithRanks = characterPlayer.getCategorySkillsWithRanks(
                RulesCatalog.getInstance().getCategory(categoryId)).size();
        if (categoryRanks == null || categoryRanks == 0 || skillsWithRanks > -specializationLevel + 1) {
            return 5 * loop;
        }
        final Integer skillRanks = characterPlayer.getSkillTotalRanks(skill.getId());
        final Integer firstCost = characterPlayer.getCategoryDevelopmentCost(categoryId, 0);
        return (skillRanks == null ? 0 : skillRanks) * (2 + specializationLevel + loop)
                + categoryRanks * 5 + Math.min(firstCost == null ? 0 : firstCost, 15)
                - skillsWithRanks * 5 + 5 + loop;
    }

    /**
     * Spends the leftover background points on perks, mirroring the legacy {@code setRandomPerks}:
     * every perk (suggested ones first, then all others in random order) gets a probability score,
     * a {@code 0..99} roll below it selects the perk, pairs it with a random eligible weakness,
     * marks it as randomly chosen and resolves its "choose N of..." grants; a take that pushes the
     * background budget negative is rolled back.
     */
    private void setRandomPerks() throws InvalidXmlElementException {
        final List<String> perks = PerkProbability.shufflePerks(characterPlayer, suggestedPerks);
        if (characterPlayer.getRemainingBackgroundPoints() > 0) {
            for (final String perkId : perks) {
                final PerkProbability perkProbability = new PerkProbability(characterPlayer,
                        RulesCatalog.getInstance().getPerk(perkId), specializationLevel, suggestedPerks);
                final int probability = perkProbability.getProbability();
                final int value = (int) (RandomValues.random() * 100);
                if (value < probability) {
                    String weaknessId = null;
                    final List<String> weaknessesAvailable = characterPlayer.getAvailableWeaknessIds(perkId);
                    if (!weaknessesAvailable.isEmpty()) {
                        weaknessId = weaknessesAvailable.get((int) (RandomValues.random() * weaknessesAvailable.size()));
                    }
                    characterPlayer.addPerk(perkId);
                    if (weaknessId != null) {
                        characterPlayer.addWeakness(perkId, weaknessId);
                    }
                    characterPlayer.setPerkAsRandom(perkId, true);
                    if (characterPlayer.getRemainingBackgroundPoints() < 0) {
                        characterPlayer.removePerk(perkId);
                    } else {
                        perkProbability.selectOptions();
                    }
                }
            }
        }
    }

    /**
     * Spends the leftover background points on history languages, category and skill points,
     * mirroring the legacy {@code setBackgroundPoints}: while some background points remain, a
     * random share of them goes to extra history language ranks (each 20 ranks costs 1 background
     * point), then every category gets a chance at a category point (only when the character
     * already has ranks there) and every interesting skill a chance at a skill point.
     */
    private void setRandomBackgroundPoints() throws InvalidXmlElementException {
        int loops = 0;
        while (characterPlayer.getRemainingBackgroundPoints() > 0) {
            // 30%-ish share for extra languages, decreasing with specialization and past language
            // spending, matching the legacy probability formula.
            if ((int) (RandomValues.random() * 100) < 30 - specializationLevel * 10
                    - characterPlayer.getBackground().getLanguagesTotalRanksAdded() * 10) {
                spendBackgroundLanguagePoints();
            }
            final List<Category> shuffledCategoryList = new ArrayList<>(RulesCatalog.getInstance().getCategories());
            shuffledCategoryList.sort(Comparator.comparingInt(
                    (Category category) -> backgroundCategorySortKey(category)));
            for (final Category category : shuffledCategoryList) {
                if ("communication".equals(category.getId())) {
                    continue;
                }
                if (!characterPlayer.getBackground().isCategoryPointSelected(category.getId())
                        && characterPlayer.getRemainingBackgroundPoints() > 0
                        && characterPlayer.getCategoryTotalRanks(category.getId()) > 0
                        && characterPlayer.isCategoryEnabledByOptions(category)
                        && category.getSkills().size() > 1
                        && (int) (RandomValues.random() * 100) < backgroundCategoryProbability(category, loops)) {
                    characterPlayer.getBackground().setCategoryPoint(category.getId(), true);
                }
                final List<Skill> shuffledSkillList = orderedSkillsBySpecialization(category);
                for (final Skill skill : shuffledSkillList) {
                    if (!characterPlayer.getBackground().isSkillPointSelected(skill.getId())
                            && characterPlayer.getRemainingBackgroundPoints() > 0
                            && characterPlayer.isSkillInteresting(skill)
                            && (int) (RandomValues.random() * 100) < backgroundSkillProbability(skill, loops)) {
                        characterPlayer.getBackground().setSkillPoint(skill.getId(), true);
                    }
                }
            }
            loops++;
        }
    }

    private int backgroundCategorySortKey(Category category) {
        try {
            final Integer cost = characterPlayer.getCategoryDevelopmentCost(category.getId(), 0);
            return cost == null ? Integer.MAX_VALUE : cost;
        } catch (final InvalidXmlElementException e) {
            return Integer.MAX_VALUE;
        }
    }

    private int backgroundCategoryProbability(Category category, int loops) throws InvalidXmlElementException {
        return (characterPlayer.getCategoryTotalRanks(category.getId())
                + characterPlayer.getCategoryDevelopmentBonus(category)
                + characterPlayer.getCategoryCharacteristicBonus(category) - 15 + loops) * 3;
    }

    private int backgroundSkillProbability(Skill skill, int loops) throws InvalidXmlElementException {
        return (characterPlayer.getSkillTotalRanks(skill.getId())
                + characterPlayer.getSkillTotalBonus(skill) - 25 + loops) * 3;
    }

    /**
     * The skills of {@code category} ordered like the legacy {@code sortSkillsBySpecialization}:
     * shuffled, then in ascending total-rank order, reversed for a positive specialization level.
     */
    private List<Skill> orderedSkillsBySpecialization(Category category) throws InvalidXmlElementException {
        final List<Skill> skills = new ArrayList<>();
        for (final String skillId : category.getSkills()) {
            try {
                skills.add(RulesCatalog.getInstance().getSkill(skillId));
            } catch (final InvalidXmlElementException e) {
                // Dynamic weapon categories reference skills that may not exist as such.
            }
        }
        RandomValues.shuffle(skills);
        skills.sort(Comparator.comparingInt((Skill skill) -> characterPlayer.getSkillTotalRanks(skill.getId())));
        if (specializationLevel >= 0) {
            Collections.reverse(skills);
        }
        return skills;
    }

    /**
     * Spends 20 history language ranks (1 background point) across every language with a rank cap,
     * mirroring the legacy {@code setBackgroundPoints}' language step: each language of a shuffled
     * list receives a small random amount, bounded by its remaining cap.
     */
    private void spendBackgroundLanguagePoints() throws InvalidXmlElementException {
        int communicationLanguagesPoints = 20;
        final List<String> languages = new ArrayList<>();
        for (final String languageId : knownLanguageIds()) {
            if (characterPlayer.getLanguageMaxSpeakingRanks(languageId) > 0 && !languages.contains(languageId)) {
                languages.add(languageId);
            }
        }
        int tries = 0;
        do {
            RandomValues.shuffle(languages);
            for (final String language : languages) {
                if (characterPlayer.getRemainingBackgroundPoints() <= 0) {
                    return;
                }
                final int maxRanks = characterPlayer.getLanguageMaxSpeakingRanks(language);
                final int currentRanks = characterPlayer.getBackground().getHistoryLanguageRank(language);
                final int cap = maxRanks - currentRanks;
                final int ranksToAdd = Math.min(communicationLanguagesPoints,
                        Math.min((int) Math.max(1, RandomValues.random() * ((specializationLevel + 2) * 5f)), cap));
                if (ranksToAdd > 0) {
                    characterPlayer.setBackgroundLanguageRank(language, currentRanks + ranksToAdd);
                    communicationLanguagesPoints -= ranksToAdd;
                    if (communicationLanguagesPoints < 1) {
                        return;
                    }
                }
            }
            tries++;
        } while (communicationLanguagesPoints > 0 && MAX_TRIES > tries);
    }

    /**
     * The language ids known to the migrated rule data (every race/culture language grant).
     */
    private List<String> knownLanguageIds() throws InvalidXmlElementException {
        final Set<String> known = new LinkedHashSet<>();
        for (final Race race : RulesCatalog.getInstance().getRaces()) {
            for (final RaceLanguage language : race.getRaceLanguages()) {
                known.add(language.getLanguageId());
            }
            for (final RaceLanguage language : race.getBackgroundLanguages()) {
                known.add(language.getLanguageId());
            }
        }
        for (final Culture aCulture : RulesCatalog.getInstance().getCultures()) {
            for (final CultureLanguageRank rank : aCulture.getLanguageMaxRanks()) {
                if (!"all".equals(rank.getLanguageId())) {
                    known.add(rank.getLanguageId());
                }
            }
        }
        return new ArrayList<>(known);
    }

    /**
     * The language ids known to the migrated rule data (every race/culture language grant), in
     * NG's equivalent of the legacy {@code getUnusedLanguages}: those that already grant starting
     * ranks (through the race/culture static sections or an already-assigned optional slot) are
     * considered "used" and left out.
     */
    private List<String> unusedKnownLanguageIds() throws InvalidXmlElementException {
        final List<String> unused = new ArrayList<>();
        for (final String languageId : knownLanguageIds()) {
            if (characterPlayer.getRaceLanguageStartingSpeakingRanks(languageId) == 0
                    && characterPlayer.getCultureLanguageMaxSpeakingRanks(languageId) == 0) {
                unused.add(languageId);
            }
        }
        return unused;
    }

    /**
     * Fills every still-unassigned optional language slot — the race's ({@code Race#getOptionalRaceLanguages()})
     * and the culture's ({@code Culture#getOptionalLanguages()}) — with a random unused language,
     * mirroring the legacy {@code selectOptionalLanguages}. The per-language rank levels are fixed
     * by the slot's own starting/max ranks; the legacy point-by-point distribution was replaced by
     * the culture's parsed-down {@code idiomas} adolescence grant feeding the language step through
     * these slots. Afterwards the race's free {@code languagePoints} are spent on language ranks,
     * mirroring the legacy {@code setRandomCultureAndRaceLanguages}.
     */
    private void setRandomCultureLanguages() throws InvalidXmlElementException {
        final List<String> available = unusedKnownLanguageIds();
        RandomValues.shuffle(available);
        final Race race = characterPlayer.getRace();
        if (race != null) {
            for (int i = 0; i < race.getOptionalRaceLanguages().size(); i++) {
                if (characterPlayer.getOptionalRaceLanguageAssignment(i) == null && !available.isEmpty()) {
                    characterPlayer.assignOptionalRaceLanguage(i, available.remove(0));
                }
            }
        }
        final Culture culture = characterPlayer.getCulture();
        if (culture != null) {
            for (int i = 0; i < culture.getOptionalLanguages().size(); i++) {
                if (characterPlayer.getOptionalCultureLanguageAssignment(i) == null && !available.isEmpty()) {
                    characterPlayer.assignOptionalCultureLanguage(i, available.remove(0));
                }
            }
        }
        spendRaceLanguagePoints();
    }

    /**
     * Spends the language points a race pays for at creation (the legacy {@code
     * Race#getLanguagePoints()}, consumed by {@code setRandomCultureAndRaceLanguages}). NG records
     * those free culture language ranks in {@link com.softwaremagico.librodeesher.background.Background}'s
     * language-ranks map, which is also where the importer restores a legacy character's {@code
     * cultureDecisions.languageRanks}. Each point is offered to a random language whose speaking cap
     * is not full, with the legacy probability ({@code currentRanks * specializationLevel + 15}).
     */
    private void spendRaceLanguagePoints() throws InvalidXmlElementException {
        final Race race = characterPlayer.getRace();
        if (race == null || race.getLanguagePoints() == null) {
            return;
        }
        int remaining = race.getLanguagePoints()
                - characterPlayer.getBackground().getLanguagesTotalRanksAdded();
        if (remaining <= 0) {
            return;
        }
        final List<String> languages = new ArrayList<>(knownLanguageIds());
        int tries = 0;
        while (remaining > 0 && !languages.isEmpty() && tries < MAX_TRIES * 10) {
            tries++;
            final String languageId = languages.get((int) (RandomValues.random() * languages.size()));
            final int currentRanks = characterPlayer.getBackground().getHistoryLanguageRank(languageId);
            final int maxRanks = characterPlayer.getLanguageMaxSpeakingRanks(languageId);
            if (currentRanks >= maxRanks) {
                languages.remove(languageId);
                continue;
            }
            final int probability = currentRanks * specializationLevel + 15;
            if ((int) (RandomValues.random() * 100) < probability) {
                characterPlayer.setBackgroundLanguageRank(languageId, currentRanks + 1);
                remaining--;
            }
        }
    }

    /**
     * Spends the character's current available development points, repeating the "pick trainings,
     * then pick category/skill ranks" loop up to {@link #MAX_TRIES} times until the budget runs
     * out. Probabilities are cached between tries so previously rolled categories/skills are not
     * re-rolled unless something changed their state.
     */
    public void setDevelopmentPoints() throws InvalidXmlElementException {
        final Map<String, Integer> categoryProbabilityStored = new HashMap<>();
        final Map<String, Integer> skillProbabilityStored = new HashMap<>();
        int tries = 0;
        while (characterPlayer.getRemainingDevelopmentPoints() > 0 && tries <= MAX_TRIES) {
            getRandomTrainings(characterPlayer, specializationLevel, suggestedTrainings, finalLevel);
            setRandomRanks(characterPlayer, specializationLevel, suggestedSkillsRanks, tries, finalLevel,
                    categoryProbabilityStored, skillProbabilityStored);
            tries++;
        }
    }

    private void setLevels() throws InvalidXmlElementException {
        while (characterPlayer.getLevels().size() < finalLevel) {
            characterPlayer.increaseLevel();
            setDevelopmentPoints();
        }
    }

    /**
     * Randomly grabs every currently affordable training whose {@link
     * TrainingProbability#trainingRandomness} roll succeeds, applying each through {@link
     * #setRandomTraining}.
     */
    public static void getRandomTrainings(CharacterPlayer characterPlayer, int specializationLevel,
            List<String> suggestedTrainings, int finalLevel) throws InvalidXmlElementException {
        final List<String> trainings = TrainingProbability.shuffleTrainings(characterPlayer, suggestedTrainings);
        for (final String trainingId : trainings) {
            try {
                final int probability = TrainingProbability.trainingRandomness(characterPlayer, trainingId,
                        specializationLevel, suggestedTrainings, finalLevel);
                if (RandomValues.random() * 100 < probability) {
                    setRandomTraining(characterPlayer, trainingId, specializationLevel);
                }
            } catch (InvalidXmlElementException e) {
                // An unknown or currently-unavailable training is skipped.
            }
        }
    }

    /**
     * Selects {@code trainingId} (when currently available) and randomly resolves every decision it
     * needs: its category grants (category alternative, named skill alternatives and freely
     * distributed skill ranks), its life/common/professional/restricted skill choices, its special
     * background items (rolled against the item's own probability, the same "accepted" discount the
     * legacy applied), and its characteristic upgrades (see {@link
     * #addRandomTrainingCharacteristicUpgrades}).
     */
    public static void setRandomTraining(CharacterPlayer characterPlayer, String trainingId, int specializationLevel)
            throws InvalidXmlElementException {
        if (!characterPlayer.addTraining(trainingId)) {
            return;
        }
        final Training training = RulesCatalog.getInstance().getTraining(trainingId);
        if (training == null) {
            return;
        }
        characterPlayer.setRandomRollSupplier(RandomCharacterPlayer::randomRoll);
        final List<TrainingCategoryGrant> grants = training.getCategories();
        if (grants != null && !grants.isEmpty()) {
            final GrantPicks picks = buildGrantPicks(characterPlayer, grants);
            characterPlayer.applyTrainingCategories(training, picks.categorySelections, picks.skillSelections,
                    picks.additionalSkillRanks, picks.spellListSelections, picks.additionalSpellListRanks);
        }
        addRandomTrainingSkillChoices(characterPlayer, training);
        addRandomTrainingSpecialItems(characterPlayer, training);
        addRandomTrainingCharacteristicUpgrades(characterPlayer, training, trainingId);
    }

    /**
     * Applies every characteristic-upgrade group of {@code training} by picking the preference the
     * legacy {@code TrainingProbability#setRandomCharacteristicsUpgrades} would: iterate the
     * profession's characteristic preferences, and upgrade the first available one that is "far
     * enough" from its potential (the legacy {@code distance > 20 / > 10 at 70+ / > 5 at 85+}
     * thresholds); when none qualifies the upgrade is still mandatory and falls back to the last
     * available preference. The 2d10 result comes from the seedable {@link RandomValues} (installed
     * on the character in {@link #setRandomTraining}), so a replayed seed reproduces it too.
     */
    private static void addRandomTrainingCharacteristicUpgrades(CharacterPlayer characterPlayer, Training training,
            String trainingId) throws InvalidXmlElementException {
        final List<ChoiceGroup> upgrades = training.getCharacteristicUpgrades();
        if (upgrades == null || upgrades.isEmpty()) {
            return;
        }
        final Profession profession = characterPlayer.getProfession();
        for (int i = 0; i < upgrades.size(); i++) {
            final ChoiceGroup group = upgrades.get(i);
            CharacteristicAbbreviation lastChecked = null;
            CharacteristicAbbreviation selected = null;
            if (profession != null) {
                for (final CharacteristicAbbreviation preference : profession.getCharacteristicPreferences()) {
                    final String option = preference == null ? null : preference.name();
                    if (option != null && group.getOptions().contains(option)) {
                        lastChecked = preference;
                        final int temporalValue = characterPlayer.getCharacteristicTemporalValue(preference);
                        final int distance = temporalValue - characterPlayer.getCharacteristicPotentialValue(preference);
                        if (distance > 20 || (distance > 10 && temporalValue > 70)
                                || (distance > 5 && temporalValue > 85)) {
                            selected = preference;
                            break;
                        }
                    }
                }
            }
            // Updates are mandatory: increase the least-preferred available characteristic when no
            // preference is far enough from its potential yet.
            if (selected == null) {
                selected = lastChecked;
            }
            if (selected != null) {
                characterPlayer.applyCharacteristicUpgrade(
                        DecisionKey.atLevel(DecisionKind.TRAINING_CHARACTERISTIC, trainingId, i,
                                characterPlayer.getLevel()),
                        group, selected);
            }
        }
    }

    /** A two-d10 {@link Roll} drawn from the seedable {@link RandomValues} stream. */
    private static Roll randomRoll() {
        return Roll.of(RandomValues.nextInt(10) + 1, RandomValues.nextInt(10) + 1);
    }

    private static final class GrantPicks {
        private final Map<Integer, String> categorySelections = new HashMap<>();
        private final Map<Integer, List<String>> skillSelections = new HashMap<>();
        private final Map<Integer, Map<String, Integer>> additionalSkillRanks = new HashMap<>();
        private final Map<Integer, List<String>> spellListSelections = new HashMap<>();
        private final Map<Integer, Map<String, Integer>> additionalSpellListRanks = new HashMap<>();
    }

    // Selects the grants; their ranks are supplied by the training and do not consume rank-buying
    // points separately from the training's own cost.
    private static GrantPicks buildGrantPicks(CharacterPlayer characterPlayer, List<TrainingCategoryGrant> grants)
            throws InvalidXmlElementException {
        final GrantPicks picks = new GrantPicks();
        for (int i = 0; i < grants.size(); i++) {
            final TrainingCategoryGrant grant = grants.get(i);
            final List<String> offeredCategories = characterPlayer.expandCategoryWildcards(grant.getCategoryOptions());
            if (offeredCategories.isEmpty()) {
                continue;
            }
            // Choosing between several options happens whenever the grant expands to more than one
            // real category (a wildcard like "allWeaponCategories" expands into every weapon
            // category), not only when the source XML declared an explicit choice: {@code
            // applyCategoryGrant} decides exactly the same way.
            final String categoryId;
            if (offeredCategories.size() > 1) {
                categoryId = offeredCategories.get(RandomValues.nextInt(offeredCategories.size()));
                picks.categorySelections.put(i, categoryId);
            } else {
                categoryId = offeredCategories.get(0);
            }

            final Set<String> namedSkillIds = new HashSet<>();
            final List<String> selectedSkills = new ArrayList<>();
            final List<TrainingSkillGrant> skillGrants = grant.getSkills();
            if (skillGrants != null) {
                for (final TrainingSkillGrant skillGrant : skillGrants) {
                    // The migrated data occasionally still references a skill id the catalog does
                    // not know (e.g. "instintoUrban" instead of "instintoUrbano"): those options
                    // are dropped, so no grant ever ranks an unresolvable skill.
                    final List<String> options = new ArrayList<>();
                    for (final String option : skillGrant.getSkillOptions()) {
                        if (isResolvableSkill(option)) {
                            options.add(option);
                        }
                    }
                    if (options.isEmpty()) {
                        options.addAll(skillGrant.getSkillOptions());
                    }
                    final String picked = options.get(RandomValues.nextInt(options.size()));
                    selectedSkills.add(picked);
                    namedSkillIds.add(picked);
                }
            }
            if (!selectedSkills.isEmpty()) {
                picks.skillSelections.put(i, selectedSkills);
            }

            final int ranksToDistribute = grant.getRanksToDistribute() == null ? 0 : grant.getRanksToDistribute();
            final int namedRanks = grantRanksOf(skillGrants);
            final int remainingRanks = ranksToDistribute - namedRanks;
            if (remainingRanks > 0) {
                final int minSkills = grant.getMinSkills() == null ? 0 : grant.getMinSkills();
                final int maxSkills = grant.getMaxSkills() == null ? 0 : grant.getMaxSkills();
                final int minAdditional = Math.max(0, minSkills - namedSkillIds.size());
                final int maxAdditional = maxSkills - namedSkillIds.size();
                final List<String> categorySkills = categorySkillIds(characterPlayer, categoryId);
                final List<String> pool = new ArrayList<>();
                for (final String skillId : categorySkills) {
                    if (!namedSkillIds.contains(skillId) && isResolvableSkill(skillId)) {
                        pool.add(skillId);
                    }
                }
                if (minAdditional <= pool.size() && minAdditional <= maxAdditional) {
                    final int limit = Math.min(maxAdditional, pool.size());
                    // At least one skill takes the leftover ranks when none is required.
                    final int low = Math.max(1, minAdditional);
                    if (low <= limit) {
                        final int count = low + RandomValues.nextInt(limit - low + 1);
                        final List<String> picked = RandomValues.shuffle(pool).subList(0, count);
                        picks.additionalSkillRanks.put(i, distributeRanks(picked, remainingRanks));
                    }
                }
            }

            addRandomSpellListPicks(grant, i, picks);
        }
        return picks;
    }

    /**
     * Picks the spell lists of a grant that offers more candidates than it allows (see
     * {@link CharacterPlayer#applyCategoryGrant}): between {@code minSkills} and {@code maxSkills}
     * lists receive the grant's {@code ranksToDistribute} ranks, the same "choose N of the offered
     * lists" semantics the legacy rulebook gives a "Listas Básicas de Hechizos" grant.
     */
    private static void addRandomSpellListPicks(TrainingCategoryGrant grant, int grantIndex, GrantPicks picks)
            throws InvalidXmlElementException {
        final List<TrainingSpellListGrant> spellListGrants = grant.getSpellLists();
        if (spellListGrants == null || spellListGrants.isEmpty()) {
            return;
        }
        final int maxLists = grant.getMaxSkills() == null ? 0 : grant.getMaxSkills();
        if (spellListGrants.size() <= maxLists) {
            // Named/guaranteed grants: {@code applyCategoryGrant} resolves them without random picks.
            return;
        }
        final int budget = grant.getRanksToDistribute() == null ? 0 : grant.getRanksToDistribute();
        if (budget <= 0) {
            return;
        }
        final List<String> pool = new ArrayList<>();
        for (final TrainingSpellListGrant spellListGrant : spellListGrants) {
            for (final String option : spellListGrant.getSpellListOptions()) {
                if (!pool.contains(option) && isResolvableSpellList(option)) {
                    pool.add(option);
                }
            }
        }
        if (pool.isEmpty()) {
            return;
        }
        final int minLists = grant.getMinSkills() == null ? 0 : grant.getMinSkills();
        final int low = Math.max(1, minLists);
        final int limit = Math.min(maxLists, Math.min(pool.size(), budget));
        if (low > limit) {
            return;
        }
        final int count = low + RandomValues.nextInt(limit - low + 1);
        final List<String> picked = RandomValues.shuffle(pool).subList(0, count);
        picks.additionalSpellListRanks.put(grantIndex, distributeRanks(picked, budget));
    }

    /** Whether {@code spellListId} resolves in the current {@link RulesCatalog}. */
    private static boolean isResolvableSpellList(String spellListId) {
        try {
            RulesCatalog.getInstance().getSpellList(spellListId);
            return true;
        } catch (final InvalidXmlElementException e) {
            return false;
        }
    }

    private static int grantRanksOf(List<TrainingSkillGrant> skillGrants) {
        int namedRanks = 0;
        if (skillGrants != null) {
            for (final TrainingSkillGrant skillGrant : skillGrants) {
                namedRanks += skillGrant.getRanksToDistribute() == null ? 0 : skillGrant.getRanksToDistribute();
            }
        }
        return namedRanks;
    }

    private static void addRandomTrainingSkillChoices(CharacterPlayer characterPlayer, Training training) {
        characterPlayer.applyTrainingSkillChoices(training, randomSkillChoiceSelections(training.getLifeSkills()),
                randomSkillChoiceSelections(training.getCommonSkills()),
                randomSkillChoiceSelections(training.getProfessionalSkills()),
                randomSkillChoiceSelections(training.getRestrictedSkills()));
    }

    private static Map<Integer, String> randomSkillChoiceSelections(List<ChoiceGroup> groups) {
        final Map<Integer, String> selections = new HashMap<>();
        if (groups == null) {
            return selections;
        }
        for (int i = 0; i < groups.size(); i++) {
            final List<String> options = groups.get(i).getOptions();
            if (options.isEmpty()) {
                continue;
            }
            selections.put(i, options.get(RandomValues.nextInt(options.size())));
        }
        return selections;
    }

    private static void addRandomTrainingSpecialItems(CharacterPlayer characterPlayer, Training training) {
        final List<TrainingSpecialItem> items = training.getSpecialItems();
        if (items == null) {
            return;
        }
        int accepted = 1;
        for (int i = 0; i < items.size(); i++) {
            final TrainingSpecialItem item = items.get(i);
            final int probability = item.getProbability() == null ? 100 : item.getProbability();
            if (RandomValues.nextInt(100) < Math.max(0, probability / Math.max(1, accepted))) {
                characterPlayer.applyTrainingSpecialItem(training, i);
                accepted++;
            }
        }
    }

    /** Whether {@code skillId} resolves in the current {@link RulesCatalog}. */
    private static boolean isResolvableSkill(String skillId) {
        try {
            RulesCatalog.getInstance().getSkill(skillId);
            return true;
        } catch (final InvalidXmlElementException e) {
            return false;
        }
    }

    /** The {@code Skill} ids belonging to {@code categoryId} (dynamically-derived for weapon categories). */
    private static List<String> categorySkillIds(CharacterPlayer characterPlayer, String categoryId)
            throws InvalidXmlElementException {
        final Category category = RulesCatalog.getInstance().getCategory(categoryId);
        if (category.hasDynamicSkills()) {
            final List<String> ids = new ArrayList<>();
            for (final Weapon weapon : RulesCatalog.getInstance().getWeapons()) {
                if (categoryId.equals(weapon.getCategoryId())) {
                    ids.add(weapon.getId());
                }
            }
            return ids;
        }
        return category.getSkills();
    }

    /** Spreads {@code totalRanks} over {@code skills} (at least one rank each), randomly but evenly. */
    private static Map<String, Integer> distributeRanks(List<String> skills, int totalRanks) {
        final Map<String, Integer> ranks = new HashMap<>();
        int remaining = totalRanks;
        for (final String skillId : skills) {
            ranks.put(skillId, 1);
            remaining--;
        }
        while (remaining > 0) {
            final String skillId = skills.get(RandomValues.nextInt(skills.size()));
            ranks.put(skillId, ranks.get(skillId) + 1);
            remaining--;
        }
        return ranks;
    }

    /**
     * Randomly spends development points into category and skill ranks, matching the legacy {@code
     * RandomCharacterPlayer#setRandomRanks} exactly: categories are visited cheapest-first, a
     * category rank is added when {@link CategoryProbability#rankProbability()} rolls high enough
     * (plus a "tries" concession), then each of the category's skills is visited in specialization
     * order with the same rule ({@link SkillProbability#getRankProbability()}). With
     * {@code specializationLevel} {@code > 2} a just-ranked skill may additionally get one of its
     * specialities; with {@code specializationLevel} {@code < -2} it may just as well be
     * generalized.
     *
     * <p>
     * The legacy automatically unlocked a prerequisite skill whenever a rank was tried on a
     * disabled skill; the same happens here through {@link CharacterPlayer#enableSkillOption(String,
     * String)} (choosing the disabled skill itself among its enabling skill's options, mirroring the
     * legacy's random pick) before the rank is attempted again.
     * </p>
     *
     * @param suggestedSkillsRanks desired total ranks per skill id, or {@code null}.
     * @param tries the current spend attempt (0-based), shared across levels.
     * @param finalLevel the level the character is being generated up to.
     */
    public static void setRandomRanks(CharacterPlayer characterPlayer, int specializationLevel,
            Map<String, Integer> suggestedSkillsRanks, Integer tries, int finalLevel,
            Map<String, Integer> categoryProbabilityStored, Map<String, Integer> skillProbabilityStored)
            throws InvalidXmlElementException {
        final List<Category> sortedCategoriesByCost = new ArrayList<>(RulesCatalog.getInstance().getCategories());
        sortCategoriesByCost(characterPlayer, sortedCategoriesByCost);
        int developmentPoints = characterPlayer.getRemainingDevelopmentPoints();
        for (final Category category : sortedCategoriesByCost) {
            if (developmentPoints < 1) {
                break;
            }
            final Integer newRankCost = characterPlayer.getCategoryDevelopmentCost(category.getId(),
                    characterPlayer.getCurrentLevelRanks(category));
            if (newRankCost == null || newRankCost > developmentPoints || newRankCost > MAX_RANDOM_COST
                    || !characterPlayer.isCategoryInteresting(category)) {
                continue;
            }

            if (categoryProbabilityStored.get(category.getId()) == null) {
                categoryProbabilityStored.put(category.getId(), new CategoryProbability(characterPlayer, category,
                        suggestedSkillsRanks, specializationLevel, finalLevel).rankProbability());
            }
            final int roll = (int) (RandomValues.random() * 100 + 1);
            final int probability = categoryProbabilityStored.get(category.getId());
            if (probability > 0 && roll < probability + tries * 3) {
                final int currentRanks = characterPlayer.getCurrentLevel().getCategoryRanks(category.getId());
                if (characterPlayer.setCurrentLevelCategoryRanks(category.getId(), currentRanks + 1)) {
                    developmentPoints = characterPlayer.getRemainingDevelopmentPoints();
                    categoryProbabilityStored.remove(category.getId());
                    for (final String skillId : category.getSkills()) {
                        skillProbabilityStored.remove(skillId);
                    }
                }
            }

            final List<Skill> shuffledSkills = new ArrayList<>();
            for (final String skillId : sortSkillsBySpecialization(characterPlayer, category.getSkills(),
                    specializationLevel)) {
                try {
                    shuffledSkills.add(RulesCatalog.getInstance().getSkill(skillId));
                } catch (final InvalidXmlElementException e) {
                    // An id the catalog cannot resolve (legacy data leftovers) is skipped.
                }
            }
            for (int j = 0; j < shuffledSkills.size(); j++) {
                if (developmentPoints < 1) {
                    break;
                }
                final Skill skill = shuffledSkills.get(j);
                final Integer rankCost = characterPlayer.getSkillDevelopmentCost(skill.getId(),
                        characterPlayer.getCurrentLevel().getSkillRanks(skill.getId()));
                if (rankCost == null || rankCost > developmentPoints) {
                    break;
                }
                if (!characterPlayer.isSkillEnabled(skill) && !enableSkill(characterPlayer, skill)) {
                    continue;
                }
                if (characterPlayer.isSkillDisabledByOptions(skill)) {
                    continue;
                }

                if (skillProbabilityStored.get(skill.getId()) == null) {
                    skillProbabilityStored.put(skill.getId(), new SkillProbability(characterPlayer, skill,
                            suggestedSkillsRanks, specializationLevel, finalLevel).getRankProbability());
                }
                final int roll2 = (int) (RandomValues.random() * 100 + 1);
                final int skillProbability = skillProbabilityStored.get(skill.getId());
                if (skillProbability > 0 && roll2 < skillProbability + tries * 3 || tries == MAX_TRIES) {
                    final int currentSkillRanks = characterPlayer.getCurrentLevel().getSkillRanks(skill.getId());
                    if (characterPlayer.setCurrentLevelSkillRanks(skill.getId(), currentSkillRanks + 1)) {
                        for (final String skillToRemove : category.getSkills()) {
                            skillProbabilityStored.remove(skillToRemove);
                        }
                        developmentPoints = characterPlayer.getRemainingDevelopmentPoints();

                        if (specializationLevel > 0) {
                            j--;
                        }

                        if (specializationLevel > 2) {
                            if (!characterPlayer.isSkillRestricted(skill)
                                    && !characterPlayer.isSkillGeneralized(skill.getId())) {
                                for (final String speciality : skill.getSpecialities()) {
                                    if (RandomValues.random() * 100 < (specializationLevel - 2) * 3) {
                                        final Integer specialityCost = characterPlayer
                                                .getSkillDevelopmentCost(skill.getId(),
                                                        characterPlayer.getCurrentLevel().getSkillRanks(skill.getId()));
                                        if (specialityCost != null && specialityCost < developmentPoints) {
                                            characterPlayer.addSkillSpecialization(skill.getId(), speciality);
                                            developmentPoints = characterPlayer.getRemainingDevelopmentPoints();
                                            break;
                                        }
                                    }
                                }
                            }
                        } else if (specializationLevel < -2) {
                            if (!characterPlayer.isSkillRestricted(skill)
                                    && characterPlayer.getSkillSpecializations(skill.getId()).isEmpty()) {
                                if (RandomValues.random() * 100 < (-specializationLevel - 2) * 5) {
                                    characterPlayer.generalizeSkill(skill.getId());
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /** Attempts to unlock {@code skill} through a currently-ranked enabling skill; see {@link #setRandomRanks}. */
    private static boolean enableSkill(CharacterPlayer characterPlayer, Skill skill) throws InvalidXmlElementException {
        for (final Skill candidate : RulesCatalog.getInstance().getSkills()) {
            if (!candidate.getEnableSkills().contains(skill.getId())) {
                continue;
            }
            final Integer candidateRanks = characterPlayer.getSkillTotalRanks(candidate.getId());
            if (candidateRanks == null || candidateRanks <= 0) {
                continue;
            }
            if (candidate.isAllEnabled()) {
                return true;
            }
            characterPlayer.enableSkillOption(candidate.getId(), skill.getId());
            return true;
        }
        return false;
    }

    /**
     * Sorts {@code categories} the way the legacy {@code CategoryComparatorByCost} did: by the next
     * rank cost (spell-list categories discounted, further discounted for casters profiting from a
     * single or a hybrid realm), so cheap categories are visited first.
     */
    private static void sortCategoriesByCost(CharacterPlayer characterPlayer, List<Category> categories)
            throws InvalidXmlElementException {
        Collections.sort(categories, (category1, category2) -> {
            try {
                return Integer.compare(costOfNextRank(characterPlayer, category1),
                        costOfNextRank(characterPlayer, category2));
            } catch (final InvalidXmlElementException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private static int costOfNextRank(CharacterPlayer characterPlayer, Category category)
            throws InvalidXmlElementException {
        final Integer cost = characterPlayer.getCategoryDevelopmentCost(category.getId(),
                characterPlayer.getCurrentLevelRanks(category));
        if (cost == null) {
            return Integer.MAX_VALUE;
        }
        if (isSpellCategory(category.getId())) {
            int value = cost - 3;
            final int realms = characterPlayer.getRealmsOfMagic().size();
            if (realms == 1) {
                value -= 2;
            } else if (realms > 1) {
                value -= 4;
            }
            return value;
        }
        return cost;
    }

    private static boolean isSpellCategory(String categoryId) {
        try {
            return RulesCatalog.getInstance().getSpellList(categoryId) != null;
        } catch (InvalidXmlElementException e) {
            return false;
        }
    }

    private static List<String> sortSkillsBySpecialization(CharacterPlayer characterPlayer, List<String> skills,
            int specializationLevel) throws InvalidXmlElementException {
        final List<String> sorted = new ArrayList<>(skills);
        if (specializationLevel == -1) {
            return RandomValues.shuffle(sorted);
        }
        final List<String> shuffled = RandomValues.shuffle(sorted);
        shuffled.sort((skillId1, skillId2) -> {
            final Integer ranks1 = characterPlayer.getSkillTotalRanks(skillId1);
            final Integer ranks2 = characterPlayer.getSkillTotalRanks(skillId2);
            return Integer.compare(ranks1 == null ? 0 : ranks1, ranks2 == null ? 0 : ranks2);
        });
        if (specializationLevel < 0) {
            Collections.reverse(shuffled);
        }
        return shuffled;
    }

    /**
     * Assigns the profession's weapon-cost tiers (cheapest first, see {@link
     * CharacterPlayer#assignWeaponCategoryCostTier(int, String)}) to a shuffled list of weapon
     * categories holding the legacy ordering: first one hand-to-hand category, then one distance (or
     * firearm, when the character allows them) category, then everything else shuffled. The legacy's
     * unintentional fall-through that also collected projectile/throwing categories into the
     * firearm bucket is not reproduced. Only the profession's own tiers are handed out, never the two
     * extra ones a character allowing firearms gets (see
     * {@link CharacterPlayer#getWeaponCategoryCostTierCount()}): the legacy random character was built
     * without ever calling {@code Profession#extendCategoryCost}, so it never saw them.
     */
    public static void setWeaponCosts(CharacterPlayer characterPlayer) throws InvalidXmlElementException {
        final int tierCount = characterPlayer.getProfession().getWeaponCategoryCostTiers().size();
        if (tierCount == 0) {
            return;
        }
        final List<String> shuffled = shuffleWeaponCategories(characterPlayer);
        for (int i = 0; i < shuffled.size() && i < tierCount; i++) {
            characterPlayer.assignWeaponCategoryCostTier(i, shuffled.get(i));
        }
    }

    private static List<String> shuffleWeaponCategories(CharacterPlayer characterPlayer) {
        final List<String> handToHand = new ArrayList<>(
                List.of("weaponsBlunt", "weaponsEdged", "weaponsPolearm", "weaponsTwoHanded"));
        final List<String> distance = new ArrayList<>(List.of("weaponsMissile", "weaponsThrown"));
        final List<String> fireArms = new ArrayList<>(
                List.of("weaponsFirearmOneHanded", "weaponsFirearmTwoHanded"));
        final List<String> others = new ArrayList<>(List.of("weaponsSiege"));

        final List<String> shuffledWeapons = new ArrayList<>();
        shuffledWeapons.add(RandomValues.shuffle(handToHand).get(0));
        if (!characterPlayer.isFirearmsAllowed()) {
            shuffledWeapons.add(RandomValues.shuffle(distance).get(0));
        } else {
            shuffledWeapons.add(RandomValues.shuffle(fireArms).get(0));
        }
        handToHand.remove(shuffledWeapons.get(0));
        if (!characterPlayer.isFirearmsAllowed()) {
            distance.remove(shuffledWeapons.get(1));
        } else {
            fireArms.remove(shuffledWeapons.get(1));
        }
        others.addAll(handToHand);
        others.addAll(distance);
        if (characterPlayer.isFirearmsAllowed()) {
            others.addAll(fireArms);
        }
        shuffledWeapons.addAll(RandomValues.shuffle(others));
        return shuffledWeapons;
    }
}