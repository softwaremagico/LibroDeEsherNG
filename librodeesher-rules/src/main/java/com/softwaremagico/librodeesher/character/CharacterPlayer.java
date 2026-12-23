package com.softwaremagico.librodeesher.character;

import com.softwaremagico.librodeesher.age.AgeModification;
import com.softwaremagico.librodeesher.age.AgeRules;
import com.softwaremagico.librodeesher.background.Background;
import com.softwaremagico.librodeesher.category.Category;
import com.softwaremagico.librodeesher.category.CategoryType;
import com.softwaremagico.librodeesher.characteristic.Appearance;
import com.softwaremagico.librodeesher.characteristic.Characteristic;
import com.softwaremagico.librodeesher.characteristic.CharacteristicAbbreviation;
import com.softwaremagico.librodeesher.characteristic.CharacteristicRoll;
import com.softwaremagico.librodeesher.characteristic.Characteristics;
import com.softwaremagico.librodeesher.culture.Culture;
import com.softwaremagico.librodeesher.culture.CultureLanguageRank;
import com.softwaremagico.librodeesher.decision.Decision;
import com.softwaremagico.librodeesher.decision.DecisionKey;
import com.softwaremagico.librodeesher.decision.DecisionKind;
import com.softwaremagico.librodeesher.decision.InvalidDecisionException;
import com.softwaremagico.librodeesher.decision.Decisions;
import com.softwaremagico.librodeesher.dice.Roll;
import com.softwaremagico.librodeesher.equipment.BonusType;
import com.softwaremagico.librodeesher.equipment.Equipment;
import com.softwaremagico.librodeesher.equipment.MagicObject;
import com.softwaremagico.librodeesher.exceptions.InvalidXmlElementException;
import com.softwaremagico.librodeesher.language.LanguageSlot;
import com.softwaremagico.librodeesher.level.LevelUp;
import com.softwaremagico.librodeesher.magic.ElementalTriad;
import com.softwaremagico.librodeesher.magic.MagicListType;
import com.softwaremagico.librodeesher.magic.MagicSpellList;
import com.softwaremagico.librodeesher.magic.MagicSpellListFactory;
import com.softwaremagico.librodeesher.magic.RealmOfMagic;
import com.softwaremagico.librodeesher.perk.Perk;
import com.softwaremagico.librodeesher.perk.PerkBonus;
import com.softwaremagico.librodeesher.perk.PerkBonusKind;
import com.softwaremagico.librodeesher.perk.PerkChoiceGrant;
import com.softwaremagico.librodeesher.perk.PerkChoiceScope;
import com.softwaremagico.librodeesher.perk.PerkGrade;
import com.softwaremagico.librodeesher.perk.SelectedPerk;
import com.softwaremagico.librodeesher.profession.Profession;
import com.softwaremagico.librodeesher.profession.ProfessionCategoryCost;
import com.softwaremagico.librodeesher.profession.ProfessionMagicCost;
import com.softwaremagico.librodeesher.profession.ProfessionSkillGrant;
import com.softwaremagico.librodeesher.profession.ProfessionTrainingCost;
import com.softwaremagico.librodeesher.profession.ProfessionWeaponCostTier;
import com.softwaremagico.librodeesher.profession.RealmOfMagicGrant;
import com.softwaremagico.librodeesher.race.Race;
import com.softwaremagico.librodeesher.race.RaceLanguage;
import com.softwaremagico.librodeesher.race.RacePerkPointsCalculator;
import com.softwaremagico.librodeesher.resistance.ResistanceType;
import com.softwaremagico.librodeesher.rules.RulesCatalog;
import com.softwaremagico.librodeesher.skill.Skill;
import com.softwaremagico.librodeesher.skill.SkillGroup;
import com.softwaremagico.librodeesher.skill.SkillType;
import com.softwaremagico.librodeesher.training.ChoiceGroup;
import com.softwaremagico.librodeesher.training.Training;
import com.softwaremagico.librodeesher.training.TrainingCategoryGrant;
import com.softwaremagico.librodeesher.training.TrainingProfessionCost;
import com.softwaremagico.librodeesher.training.TrainingSkillGrant;
import com.softwaremagico.librodeesher.training.TrainingSpellListGrant;
import com.softwaremagico.librodeesher.training.TrainingSpecialItem;
import com.softwaremagico.librodeesher.training.TrainingItemType;
import com.softwaremagico.librodeesher.training.TrainingType;
import com.softwaremagico.librodeesher.weapon.Weapon;
import com.softwaremagico.librodeesher.weapon.WeaponType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * A player character in progress.
 *
 * <p>
 * This model keeps character identity and development state by rule ids, resolving the
 * corresponding data on demand through {@link RulesCatalog}. It covers characteristics,
 * background, age, level development, skills, training decisions, magic, perks and equipment
 * without depending on a desktop UI or persistence framework.
 * </p>
 */
public class CharacterPlayer {

	private String name;
	private SexType sex = SexType.MALE;

	private String raceId;
	private String cultureId;
	private String professionId;
	private String historyText;

	private final Map<CharacteristicAbbreviation, Integer> characteristicTemporalValues = new EnumMap<>(
			CharacteristicAbbreviation.class);
	private final Map<CharacteristicAbbreviation, Integer> characteristicPotentialValues = new EnumMap<>(
			CharacteristicAbbreviation.class);
	private boolean characteristicsConfirmed;
	private Integer characteristicsTemporalTotalPoints = null;
	private Appearance appearance = new Appearance();

	private int currentAge = AgeModification.INITIAL_AGE;
	private int finalAge = AgeModification.INITIAL_AGE;

	private final List<LevelUp> levels = new ArrayList<>();
	private final Background background = new Background();
	private final Decisions decisions = new Decisions();
	private final List<SelectedPerk> selectedPerks = new ArrayList<>();
	private final Map<String, Integer> hobbySkillRanks = new LinkedHashMap<>();
	private final Map<String, Integer> hobbySpellListRanks = new LinkedHashMap<>();

	/**
	 * Magic items the character owns (see {@link #getAllMagicItems()}), matching the legacy {@code
	 * CharacterPlayer#magicItems} - minus the legacy version's separate, per-{@code TrainingDecision}
	 * bucket of magic items granted specifically by a training's own {@link TrainingSpecialItem}: both
	 * buckets are folded into this single flat list here instead (a training's chosen special item is
	 * simply added here too, see {@link #applyTrainingSpecialItem}), which loses only the ability to
	 * automatically forget a training-granted item if that training selection is later undone (a
	 * corner case with no NG equivalent of "undo a training" in the first place).
	 */
	private final List<MagicObject> magicItems = new ArrayList<>();
	/** Non-magic equipment the character owns (see {@link #getAllNotMagicEquipment()}), matching the
	 * legacy {@code CharacterPlayer#standardEquipment} (same simplification as {@link #magicItems}). */
	private final Set<Equipment> standardEquipment = new HashSet<>();

	/**
	 * Per-character option toggles (matching the legacy {@code CharacterConfiguration}, a per-character
	 * snapshot of the legacy global {@code Config} defaults, which a character could then override):
	 * {@link #isFirearmsAllowed()}/{@link #isChiPowersAllowed()} gate the matching {@link
	 * com.softwaremagico.librodeesher.skill.SkillGroup} (see {@link #isSkillDisabledByOptions(Skill)});
	 * {@link #isOtherRealmTrainingSpellsAllowed()} gates {@link
	 * com.softwaremagico.librodeesher.magic.MagicListType#OTHER_REALM_TRAINING} (see {@link
	 * #classifySpellList(String)}); {@link #isMagicAllowed()} gates every spell list (see {@link
	 * #getRealmsOfMagic()}); {@link #isPerksCostBackgroundPoints()} controls whether perk costs
	 * reduce the separate history-point pool. Every default here matches the legacy global {@code Config}'s own
	 * hardcoded default (firearms/chi powers/other-realm-training-spells off, magic on); there is no
	 * NG equivalent of the legacy global, persisted default (no single-user desktop app), so every new
	 * character simply starts with these same hardcoded defaults instead of a snapshot of one.
	 */
	private boolean firearmsAllowed = false;
	private boolean chiPowersAllowed = false;
	private boolean otherRealmTrainingSpellsAllowed = false;
	private boolean magicAllowed = true;
	private boolean darkSpellsAsBasicListsAllowed = false;

	/** The "Comunicación" category, whose skills are never recommended favourites (see {@link #getFavouriteSkillIds()}). */
	private static final String COMMUNICATION_CATEGORY = "communication";

	/**
	 * Whether every bought-and-worthwhile skill is offered as a favourite (see {@link
	 * #getFavouriteSkillIds()}), matching the legacy {@code CharacterPlayer#recommendedFavouriteSkillsIncluded}
	 * (also {@code false} by default, and persisted per character there, so a migrated character keeps
	 * whatever the player had chosen).
	 */
	private boolean recommendedFavouriteSkillsIncluded = false;

	/**
	 * Whether the generated PDF writes the player's values in the handwritten
	 * {@code ArchitectsDaughter} font instead of Helvetica, matching the legacy
	 * {@code CharacterConfiguration#handWrittingFont} (which defaults to {@code true}).
	 */
	private boolean handWritingFont = true;

	/**
	 * Whether selected perks spend background points, matching the legacy per-character option
	 * {@code CharacterConfiguration#perksCostHistoryPoints} (enabled by default).
	 */
	private boolean perksCostBackgroundPoints = true;

	/**
	 * Whether the generated PDF lists the skills globally sorted by name instead of grouped by
	 * category, matching the legacy {@code CharacterConfiguration#sortPdfSkills}.
	 */
	private boolean sortPdfSkills = false;

	/**
	 * A category or skill rank whose next-rank development cost is under this amount is "cheap enough
	 * to be worth investing in" for the random character generator, matching the legacy {@code
	 * CharacterPlayer#MAX_REASONABLE_COST} (consulted by {@code CategoryProbability}/{@code
	 * SkillProbability}).
	 */
	public static final int MAX_REASONABLE_COST = 40;

	/**
	 * The legacy {@code Config#getCategoryMaxCost()}'s default: a category whose next rank would cost
	 * more than this is not worth developing, so it is hidden (see {@link #isCategoryEnabledByOptions}).
	 */
	public static final int CATEGORY_MAX_COST = 50;

	private int categoryMaxCost = CATEGORY_MAX_COST;

	/**
	 * The legacy {@code CharacterPlayer#INVALID_COST} sentinel (200): what the legacy
	 * {@code getNewRankCost} returned when the profession had no cost row for a category, so its first
	 * rank always exceeded {@link #CATEGORY_MAX_COST} and the category was hidden.
	 */
	public static final int INVALID_COST = 200;

	public CharacterPlayer() {
		for (final CharacteristicAbbreviation abbreviation : allRealCharacteristics()) {
			this.characteristicTemporalValues.put(abbreviation, Characteristics.INITIAL_CHARACTERISTIC_VALUE);
		}
		// Every character starts at level 1.
		this.levels.add(new LevelUp());
		// Level 1 is developed at the character's initial age.
		this.levels.get(0).setAge(this.currentAge);
	}

	private static List<CharacteristicAbbreviation> allRealCharacteristics() {
		final List<CharacteristicAbbreviation> abbreviations = new ArrayList<>();
		for (final CharacteristicAbbreviation abbreviation : CharacteristicAbbreviation.values()) {
			if (abbreviation != CharacteristicAbbreviation.NONE
					&& abbreviation != CharacteristicAbbreviation.REALM_OF_MAGIC) {
				abbreviations.add(abbreviation);
			}
		}
		return abbreviations;
	}

	public String getName() {
		return this.name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public SexType getSex() {
		return this.sex;
	}

	public void setSex(SexType sex) {
		this.sex = sex;
	}

	public String getRaceId() {
		return this.raceId;
	}

	public void setRaceId(String raceId) {
		this.raceId = raceId;
	}

	/** Resolves the selected race, or {@code null} if none is selected yet. */
	public Race getRace() throws InvalidXmlElementException {
		return this.raceId == null ? null : RulesCatalog.getInstance().getRace(this.raceId);
	}

	public String getCultureId() {
		return this.cultureId;
	}

	public void setCultureId(String cultureId) {
		this.cultureId = cultureId;
	}

	/** Resolves the selected culture, or {@code null} if none is selected yet. */
	public Culture getCulture() throws InvalidXmlElementException {
		return this.cultureId == null ? null : RulesCatalog.getInstance().getCulture(this.cultureId);
	}

	public String getProfessionId() {
		return this.professionId;
	}

	public void setProfessionId(String professionId) {
		this.professionId = professionId;
	}

	/** Free-form character history, kept separately from the rules-derived character data. */
	public String getHistoryText() {
		return historyText;
	}

	public void setHistoryText(String historyText) {
		this.historyText = historyText;
	}

	/**
	 * Resolves the selected profession, or {@code null} if none is selected yet.
	 */
	public Profession getProfession() throws InvalidXmlElementException {
		return this.professionId == null ? null : RulesCatalog.getInstance().getProfession(this.professionId);
	}

	public Integer getCharacteristicTemporalValue(CharacteristicAbbreviation abbreviation) {
		return this.characteristicTemporalValues.getOrDefault(abbreviation, 0);
	}

	public void setCharacteristicTemporalValue(CharacteristicAbbreviation abbreviation, Integer value) {
		this.characteristicTemporalValues.put(abbreviation, value);
	}

	/**
	 * Sets {@code abbreviation}'s initial temporal value at character creation to {@code value},
	 * unless it is one of the selected profession's two preferred characteristics (see {@link
	 * Profession#isPreferredCharacteristic}) and {@code value} is below 90, in which case it is
	 * bumped up to 90 instead (a prime requisite is guaranteed to start reasonably high), matching the
	 * legacy {@code CharacterPlayer#getCharacteristicInitialTemporalValue} exactly.
	 */
	public void setCharacteristicInitialTemporalValue(CharacteristicAbbreviation abbreviation, int value)
			throws InvalidXmlElementException {
		final Profession profession = this.getProfession();
		if (profession != null && profession.isPreferredCharacteristic(abbreviation) && value < 90) {
			this.setCharacteristicTemporalValue(abbreviation, 90);
			return;
		}
		this.setCharacteristicTemporalValue(abbreviation, value);
	}

	public Integer getCharacteristicPotentialValue(CharacteristicAbbreviation abbreviation) {
		return this.characteristicPotentialValues.getOrDefault(abbreviation, 0);
	}

	public void setCharacteristicPotentialValue(CharacteristicAbbreviation abbreviation, Integer value) {
		this.characteristicPotentialValues.put(abbreviation, value);
	}

	/**
	 * The creation-time temporal-point budget (defaults to {@link
	 * Characteristics#TOTAL_CHARACTERISTICS_POINTS}, i.e. no crutch), matching the legacy {@code
	 * CharacterPlayer#getCharacteristicsTemporalTotalPoints()}.
	 */
	public int getCharacteristicsTemporalTotalPoints() {
		return this.characteristicsTemporalTotalPoints == null ? Characteristics.TOTAL_CHARACTERISTICS_POINTS
				: this.characteristicsTemporalTotalPoints;
	}

	public void setCharacteristicsTemporalTotalPoints(int characteristicsTemporalTotalPoints) {
		this.characteristicsTemporalTotalPoints = Math.max(0, characteristicsTemporalTotalPoints);
	}

	/**
	 * How many temporal points the current initial temporal values cost together (the sum of {@link
	 * Characteristic#getTemporalCost} over every real characteristic), matching the legacy {@code
	 * CharacterPlayer#getCharacteristicsTemporalPointsSpent()}.
	 */
	public int getCharacteristicsTemporalPointsSpent() {
		int total = 0;
		for (final CharacteristicAbbreviation abbreviation : allRealCharacteristics()) {
			total += Characteristic.getTemporalCost(this.getCharacteristicTemporalValue(abbreviation));
		}
		return total;
	}

	/**
	 * Whether the initial temporal values were already confirmed at the end of the characteristic
	 * creation step (see {@link #setCharacteristicsAsConfirmed}); one-way and not consulted by the
	 * rest of this class, but kept for a faithful mirror of the legacy creation flow.
	 */
	public boolean isCharacteristicsConfirmed() {
		return this.characteristicsConfirmed;
	}

	/**
	 * Freezes the initial temporal values picked during the characteristic creation step, matching
	 * the legacy {@code CharacterPlayer#setCharacteristicsAsConfirmed()}.
	 */
	public void setCharacteristicsAsConfirmed() {
		this.characteristicsConfirmed = true;
	}

	/**
	 * Rolls (or re-rolls) the potential value for a characteristic from its current
	 * temporal value.
	 */
	public Integer rollCharacteristicPotentialValue(CharacteristicAbbreviation abbreviation) {
		final Integer potential = Characteristics.getPotential(this.getCharacteristicTemporalValue(abbreviation));
		this.characteristicPotentialValues.put(abbreviation, potential);
		return potential;
	}

	public Integer getCharacteristicTemporalBonus(CharacteristicAbbreviation abbreviation) {
		return Characteristics.getTemporalBonus(this.getCharacteristicTemporalValue(abbreviation));
	}

	/**
	 * The race's fixed bonus for a characteristic, or 0 if no race is selected or
	 * it grants none.
	 */
	public Integer getCharacteristicRaceBonus(CharacteristicAbbreviation abbreviation)
			throws InvalidXmlElementException {
		final Race race = this.getRace();
		if (race == null) {
			return 0;
		}
		return race.getCharacteristicBonuses().getOrDefault(abbreviation.name(), 0);
	}

	/**
	 * Whether the selected race restricts {@code skillId}, or {@code false} if no
	 * race is selected.
	 */
	public boolean isSkillRestrictedByRace(String skillId) throws InvalidXmlElementException {
		final Race race = this.getRace();
		return race != null && race.getRestrictedSkillIds().contains(skillId);
	}

	/**
	 * Whether the selected race treats {@code skillId} as common, or {@code false}
	 * if no race is selected.
	 */
	public boolean isSkillCommonByRace(String skillId) throws InvalidXmlElementException {
		final Race race = this.getRace();
		return race != null && race.getCommonSkillIds().contains(skillId);
	}

	/**
	 * Whether the selected race restricts {@code categoryId}, or {@code false} if
	 * no race is selected.
	 */
	public boolean isCategoryRestrictedByRace(String categoryId) throws InvalidXmlElementException {
		final Race race = this.getRace();
		return race != null && race.getRestrictedCategoryIds().contains(categoryId);
	}

	/**
	 * Whether the selected race treats {@code categoryId} as common, or
	 * {@code false} if no race is selected.
	 */
	public boolean isCategoryCommonByRace(String categoryId) throws InvalidXmlElementException {
		final Race race = this.getRace();
		return race != null && race.getCommonCategoryIds().contains(categoryId);
	}

	/**
	 * The characteristic's total bonus: its temporal bonus plus the race's fixed
	 * bonus plus every selected perk's flat bonus to it (see
	 * {@link #getPerkCharacteristicBonus(CharacteristicAbbreviation)}), matching the legacy
	 * {@code getCharacteristicTotalBonus} exactly. The legacy's third term,
	 * {@code getCharacteristicSpecialBonus}, is just a delegate to that same perk bonus, and neither
	 * implementation adds a background bonus here. {@link CharacteristicAbbreviation#REALM_OF_MAGIC}
	 * is answered by {@link #getBonusCharacteristicOfRealmOfMagic()} instead.
	 */
	public Integer getCharacteristicTotalBonus(CharacteristicAbbreviation abbreviation)
			throws InvalidXmlElementException {
		if (abbreviation == CharacteristicAbbreviation.NONE) {
			return 0;
		}
		if (abbreviation == CharacteristicAbbreviation.REALM_OF_MAGIC) {
			return this.getBonusCharacteristicOfRealmOfMagic();
		}
		return this.getCharacteristicTemporalBonus(abbreviation) + this.getCharacteristicRaceBonus(abbreviation)
				+ this.getPerkCharacteristicBonus(abbreviation);
	}

	/**
	 * The average, across every one of the character's own {@link #getRealmsOfMagic()}, of {@link
	 * #getCharacteristicTotalBonus(CharacteristicAbbreviation)} for that realm's own "prime"
	 * characteristic (see {@link RealmOfMagic#getCharacteristic()}), matching the legacy {@code
	 * CharacterPlayer#getBonusCharacteristicOfRealmOfMagic()} exactly; 0 if the character has none
	 * (legacy divides by zero instead).
	 */
	public Integer getBonusCharacteristicOfRealmOfMagic() throws InvalidXmlElementException {
		final List<RealmOfMagic> realms = this.resolvedRealmsOfMagic();
		if (realms.isEmpty()) {
			return 0;
		}
		int total = 0;
		for (final RealmOfMagic realm : realms) {
			total += this.getCharacteristicTotalBonus(realm.getCharacteristic());
		}
		return total / realms.size();
	}

	public Appearance getAppearance() {
		return this.appearance;
	}

	/**
	 * Applies and records a background characteristic roll. Background rolls cost a background
	 * point and use the same upgrade formula as training rolls.
	 */
	public CharacteristicRoll applyBackgroundCharacteristicUpdate(CharacteristicAbbreviation abbreviation, Roll roll) {
		final Integer temporalValue = this.getCharacteristicTemporalValue(abbreviation);
		final Integer potentialValue = this.getCharacteristicPotentialValue(abbreviation);
		final Integer upgrade = Characteristic.getCharacteristicUpgrade(temporalValue, potentialValue, roll);
		this.setCharacteristicTemporalValue(abbreviation, temporalValue + upgrade);
		return this.background.addCharacteristicUpdate(abbreviation, temporalValue, potentialValue, roll);
	}

	public void setAppearance(Appearance appearance) {
		this.appearance = appearance;
	}

	/**
	 * The Appearance characteristic's final value, combining the {@link Appearance}
	 * roll with Presence, the selected race's flat bonus (see
	 * {@link #getAppearanceRaceBonus()}) and every selected perk's flat bonus to
	 * appearance (see {@link #getPerkAppearanceBonus()}).
	 */
	public int getAppearanceTotal() throws InvalidXmlElementException {
		return this.appearance.getTotal(this.getCharacteristicPotentialValue(CharacteristicAbbreviation.PRESENCE))
				+ this.getAppearanceRaceBonus() + this.getPerkAppearanceBonus();
	}

	/** The selected race's flat appearance bonus, or 0 if no race is selected or it grants none. */
	public int getAppearanceRaceBonus() throws InvalidXmlElementException {
		final Race race = this.getRace();
		return race == null || race.getAppearanceBonus() == null ? 0 : race.getAppearanceBonus();
	}

	public int getCurrentAge() {
		return this.currentAge;
	}

	public void setCurrentAge(int currentAge) {
		this.currentAge = currentAge;
		// The age always describes the character as it is now, i.e. during its current level; keep
		// the level in sync so the age at every level can be reconstructed later (getAgeAtLevel).
		if (!this.levels.isEmpty()) {
			this.getCurrentLevel().setAge(currentAge);
		}
	}

	public int getFinalAge() {
		return this.finalAge;
	}

	public void setFinalAge(int finalAge) {
		this.finalAge = finalAge;
	}

	/**
	 * Advances the character from its current age to {@link #getFinalAge()} one year at a time,
	 * rolling {@link AgeRules#hasCharacteristicDecrease} every year and, whenever it triggers,
	 * recording the resulting {@link AgeModification} on {@link #getCurrentLevel()} and applying it
	 * immediately: the rolled characteristic's temporal value decreases by the full roll, its
	 * potential value by a third of it (rounded down), and the temporal value is then clamped to
	 * never exceed the (now lower) potential value - matching the legacy
	 * {@code AgeRules.increaseAge(CharacterPlayer)}/{@code getCharacteristicTemporalValue}'s "Age
	 * modifications" clamp exactly, except applied once here instead of recomputed on every read.
	 *
	 * <p>Requires a race to be selected, for {@link Race#getExpectedLifeYears()}/{@link
	 * Race#getRaceType()}.</p>
	 */
	public void increaseAge() throws InvalidXmlElementException {
		final Race race = this.getRace();
		while (this.currentAge < this.finalAge) {
			if (AgeRules.hasCharacteristicDecrease(this.currentAge, race.getExpectedLifeYears(),
					this.getCharacteristicTotalBonus(CharacteristicAbbreviation.CONSTITUTION),
					this.getCharacteristicTotalBonus(CharacteristicAbbreviation.SELF_DISCIPLINE),
					this.randomRollSupplier)) {
				final AgeModification ageModification = new AgeModification(this.currentAge, race.getRaceType(),
						this.randomRollSupplier);
				this.getCurrentLevel().addAgeModification(ageModification);

				final CharacteristicAbbreviation abbreviation = ageModification.getCharacteristicAbbreviation();
				final int modification = ageModification.getCharacteristicModification();
				final int newPotentialValue = this.getCharacteristicPotentialValue(abbreviation) - modification / 3;
				this.setCharacteristicPotentialValue(abbreviation, newPotentialValue);
				final int newTemporalValue = this.getCharacteristicTemporalValue(abbreviation) - modification;
				this.setCharacteristicTemporalValue(abbreviation, Math.min(newTemporalValue, newPotentialValue));
			}
			this.currentAge++;
		}
	}

	public List<LevelUp> getLevels() {
		return this.levels;
	}

	/**
	 * The character's current level (1-based), i.e. how many levels have been added
	 * so far.
	 */
	public int getLevel() {
		return this.levels.size();
	}

	public LevelUp getCurrentLevel() {
		return this.levels.get(this.levels.size() - 1);
	}

	/**
	 * Adds a new, empty level and returns it, making it the current level. Mirrors the legacy
	 * {@code CharacterPlayer#increaseLevel()} orchestration that the rule model supports: age is
	 * advanced from {@link #getCurrentAge()} to {@link #getFinalAge()} (a no-op for a character
	 * still at its initial age, see {@link AgeModification#INITIAL_AGE}; its age modifications are
	 * recorded on the previous level, exactly as the legacy method did), and the previous level's
	 * favourite skills are copied over. The per-level characteristic development rolls themselves
	 * are recorded by {@link #applyCharacteristicUpgrade} when such an upgrade is chosen, replacing
	 * the legacy stored-roll snapshots.
	 */
	public LevelUp increaseLevel() {
		final LevelUp levelUp = new LevelUp();
		if (this.raceId != null) {
			try {
				this.increaseAge();
			} catch (final InvalidXmlElementException e) {
				// An unresolvable race id cannot advance age; the level-up still happens.
			}
		}
		if (!this.levels.isEmpty()) {
			levelUp.setFavouriteSkills(new HashSet<>(this.getCurrentLevel().getFavouriteSkills()));
			levelUp.setFavouriteSpellLists(new HashSet<>(this.getCurrentLevel().getFavouriteSpellLists()));
		}
		// The new level is developed at the age reached after aging (see getAgeAtLevel).
		levelUp.setAge(this.currentAge);
		this.levels.add(levelUp);
		return levelUp;
	}

	/**
	 * Total ranks bought directly in a category (as opposed to in one of its
	 * skills), across every level so far.
	 *
	 * <p>
	 * This sums {@link LevelUp#getCategoryRanks(String)} across the levels: ranks
	 * bought via {@link #setCurrentLevelCategoryRanks(String, int)} and ranks
	 * recorded by a training/culture category grant when it is applied (see
	 * {@link #applyCategoryGrant}, which develops the granted category through
	 * that same per-level track, or the spell-list track when the category is a
	 * spell list). Ranks developed in the category's individual skills are
	 * therefore not part of this total.
	 * </p>
	 */
	public Integer getCategoryTotalRanks(String categoryId) {
		int total = 0;
		for (final LevelUp levelUp : this.levels) {
			total += levelUp.getCategoryRanks(categoryId);
		}
		return total + this.getTrainingCategoryRanks(categoryId, this.levels.size());
	}

	/**
	 * The category's total ranks bought in the first {@code level} levels (1-based, inclusive), i.e.
	 * the historic total a character had at that level: counts every rank bought via
	 * {@link #setCurrentLevelCategoryRanks(String, int)} and recorded by a training/culture category
	 * grant up to and including {@code level}. Same bookkeeping as {@link #getCategoryTotalRanks},
	 * clipped to the first {@code level} levels.
	 *
	 * @throws IllegalArgumentException if {@code level} is not a real level.
	 */
	public Integer getCategoryTotalRanksAtLevel(String categoryId, int level) {
		final int lastLevel = this.levelIndex(level);
		int total = 0;
		for (int i = 0; i < lastLevel; i++) {
			total += this.levels.get(i).getCategoryRanks(categoryId);
		}
		return total + this.getTrainingCategoryRanks(categoryId, lastLevel);
	}

	/**
	 * Ranks a category receives from the trainings taken across the first {@code levelCount} levels.
	 *
	 * <p>The legacy application counted a training's category grants as ranks the character already
	 * had, alongside the ranks bought directly in the category (see the legacy
	 * {@code CharacterPlayer#getTrainingRanks(Category)}), so the rebuilt totals and sheets match.
	 * A grant naming a single category always applies; one offering a choice applies only when the
	 * matching {@link DecisionKind#TRAINING_CATEGORY} decision selected this category.</p>
	 *
	 * <p>A level developed here already carries the granted ranks in its own training-category track
	 * (see {@link LevelUp#getTrainingCategoryRanks(String)}), so those take precedence; the
	 * on-the-fly reconstruction only fills in for imported levels, which keep the legacy ranks
	 * separate until queried.</p>
	 */
	private int getTrainingCategoryRanks(String categoryId, int levelCount) {
		int total = 0;
		for (int i = 0; i < levelCount; i++) {
			// A level developed in this application records the granted ranks in its own track when
			// the grant is applied (see applyCategoryGrant), so use it directly. An imported level
			// carries no such track: its granted ranks are rebuilt on the fly from the recorded
			// trainings and the rebuilt TRAINING_CATEGORY decisions.
			final int booked = this.levels.get(i).getTrainingCategoryRanks(categoryId);
			if (booked > 0) {
				total += booked;
				continue;
			}
			for (final String trainingId : this.levels.get(i).getTrainings()) {
				final Training training;
				try {
					training = RulesCatalog.getInstance().getTraining(trainingId);
				} catch (final InvalidXmlElementException e) {
					continue;
				}
				if (training == null) {
					continue;
				}
				final List<TrainingCategoryGrant> grants = training.getCategories();
				for (int grantIndex = 0; grantIndex < grants.size(); grantIndex++) {
					final TrainingCategoryGrant grant = grants.get(grantIndex);
					final int ranks = grant.getRanksGranted() == null ? 0 : grant.getRanksGranted();
					if (ranks == 0) {
						continue;
					}
					final List<String> options = grant.getCategoryOptions();
					if (options.size() == 1 && options.get(0).equals(categoryId)) {
						total += ranks;
					} else if (options.contains(categoryId) && categoryId.equals(this.decisions
							.getSelectedOptionFor(DecisionKind.TRAINING_CATEGORY, trainingId, grantIndex))) {
						total += ranks;
					}
				}
			}
		}
		return total;
	}

	/**
	 * Total ranks bought in a skill, across every level so far.
	 *
	 * <p>
	 * Sums {@link LevelUp#getSkillRanks(String)} across the levels (which include
	 * the ranks a training/culture skill grant records when it is applied, see
	 * {@link #applyCategoryGrant}), plus the skill's hobby ranks, net of the
	 * rank cost of any {@link #addSkillSpecialization(String, String)}
	 * specialization consumed from its pool. Ranks a perk grants outright (see
	 * {@link #getPerkGrantedSkillRanks(String)}) are counted as ranks the character
	 * already has, exactly like the legacy {@code getPreviousRanks(Skill)}.
	 * </p>
	 */
	public Integer getSkillTotalRanks(String skillId) {
		int total = 0;
		for (final LevelUp levelUp : this.levels) {
			total += levelUp.getSkillRanks(skillId);
		}
		return total + this.getHobbySkillRank(skillId) - this.getSkillSpecializationsRankCost(skillId)
				+ this.getLanguageTotalRanks(skillId) + this.getPerkGrantedSkillRanks(skillId);
	}

	/**
	 * The skill's total ranks a character had at the end of the first {@code level} levels (1-based,
	 * inclusive): the ranks bought in levels 1..{@code level} plus its hobby ranks, net of the
	 * specialization rank cost. Same bookkeeping as {@link #getSkillTotalRanks}, clipped to the
	 * first {@code level} levels. Perk-granted ranks are character-wide and count at every level.
	 *
	 * @throws IllegalArgumentException if {@code level} is not a real level.
	 */
	public Integer getSkillTotalRanksAtLevel(String skillId, int level) {
		final int lastLevel = this.levelIndex(level);
		int total = 0;
		for (int i = 0; i < lastLevel; i++) {
			total += this.levels.get(i).getSkillRanks(skillId);
		}
		return total + this.getHobbySkillRank(skillId) - this.getSkillSpecializationsRankCost(skillId)
				+ this.getLanguageTotalRanks(skillId) + this.getPerkGrantedSkillRanks(skillId);
	}

	/**
	 * The speaking or writing ranks the character's race grants at creation for a "Hablar" or
	 * "Escribir" skill of one of its languages: the legacy sheet counts them as ranks the
	 * character already had (see the legacy
	 * {@code CharacterPlayer#getLanguageRaceInitialRanks(String)}), so the totals above include
	 * them. Returns 0 for any other skill, for a language the race does not speak and without a
	 * race selected.
	 */
	private int getLanguageRaceInitialRanks(String skillId) {
		if (skillId == null) {
			return 0;
		}
		try {
			final Race race = this.getRace();
			if (race == null) {
				return 0;
			}
			final List<String> languageIds = new ArrayList<>();
			for (final RaceLanguage language : race.getRaceLanguages()) {
				languageIds.add(language.getLanguageId());
			}
			for (int slot = 0; slot < race.getOptionalRaceLanguages().size(); slot++) {
				final String assigned = this.getOptionalRaceLanguageAssignment(slot);
				if (assigned != null) {
					languageIds.add(assigned);
				}
			}
			for (final String languageId : languageIds) {
				final String skillSuffix = Character.toUpperCase(languageId.charAt(0)) + languageId.substring(1);
				final boolean speaking = skillId.equals("hablar" + skillSuffix);
				if (!speaking && !skillId.equals("escribir" + skillSuffix)) {
					continue;
				}
				return speaking ? this.getRaceLanguageStartingSpeakingRanks(languageId)
						: this.getRaceLanguageStartingWritingRanks(languageId);
			}
		} catch (final InvalidXmlElementException e) {
			return 0;
		}
		return 0;
	}

	/**
	 * The total creation ranks a "Hablar"/"Escribir" language skill gets from the character's race
	 * and culture. The legacy sheet counted the culture's own grant for the language (the legacy
	 * {@code Culture#getCultureRanks(Skill)}) plus the larger of the culture's chosen language ranks
	 * and the race's initial ranks (the legacy {@code CharacterPlayer#getLanguageRanks(String)}),
	 * so the totals above include both. Returns 0 for any other skill.
	 */
	private int getLanguageTotalRanks(String skillId) {
		if (REGIONAL_LANGUAGE_SPEAKING_ID.equals(skillId)) {
			return this.getUnassignedRegionalLanguageRanks(true);
		}
		if (REGIONAL_LANGUAGE_WRITING_ID.equals(skillId)) {
			return this.getUnassignedRegionalLanguageRanks(false);
		}
		final int raceRanks = this.getLanguageRaceInitialRanks(skillId);
		final int cultureRanks = this.getLanguageCultureRanks(skillId);
		return cultureRanks + Math.max(raceRanks, cultureRanks)
				+ (this.background.hasLegacyMixedLanguageRanks() ? 0 : this.getBackgroundLanguageSkillRank(skillId));
	}

	/**
	 * Synthetic skill ids for the race/culture optional language slots ("Idioma Regional") while they
	 * are still unassigned. The legacy application created a "Hablar/Escribir Idioma regional" skill
	 * for each language line of the race (see the legacy {@code Race#setLanguages}), so an unassigned
	 * slot still printed a speaking and a writing row with the slot's starting ranks; NG models those
	 * slots as {@link LanguageSlot}s instead, and these ids let the sheet keep printing the rows.
	 */
	public static final String REGIONAL_LANGUAGE_SPEAKING_ID = "hablarIdiomaRegional";
	public static final String REGIONAL_LANGUAGE_WRITING_ID = "escribirIdiomaRegional";

	/**
	 * The largest starting ranks among the still-unassigned optional language slots of the race and
	 * the culture, for the synthetic "Idioma regional" speaking/writing skills. Returns 0 when every
	 * optional slot has been assigned to a real language (in which case its ranks are counted for
	 * that language instead) or when there is no such slot.
	 */
	private int getUnassignedRegionalLanguageRanks(boolean speaking) {
		int best = 0;
		try {
			final Race race = this.getRace();
			if (race != null) {
				for (int slot = 0; slot < race.getOptionalRaceLanguages().size(); slot++) {
					if (this.getOptionalRaceLanguageAssignment(slot) != null) {
						continue;
					}
					best = Math.max(best, this.regionLanguageSlotRanks(race.getOptionalRaceLanguages().get(slot), speaking));
				}
			}
			final Culture culture = this.getCulture();
			if (culture != null) {
				for (int slot = 0; slot < culture.getOptionalLanguages().size(); slot++) {
					if (this.getOptionalCultureLanguageAssignment(slot) != null) {
						continue;
					}
					best = Math.max(best, this.regionLanguageSlotRanks(culture.getOptionalLanguages().get(slot), speaking));
				}
			}
		} catch (final InvalidXmlElementException e) {
			return best;
		}
		return best;
	}

	private int regionLanguageSlotRanks(LanguageSlot slot, boolean speaking) {
		final Integer ranks = speaking ? slot.getStartingSpeakingRanks() : slot.getStartingWritingRanks();
		return ranks == null ? 0 : ranks;
	}

	/**
	 * The "Comunicación" category of the Core rulebook, where the legacy application added every race
	 * language (see the legacy {@code Race#setLanguages}).
	 */
	private static final String COMMUNICATION_CATEGORY_ID = "communication";

	/**
	 * Builds the synthetic {@link Skill} behind {@link #REGIONAL_LANGUAGE_SPEAKING_ID} or {@link
	 * #REGIONAL_LANGUAGE_WRITING_ID}, or {@code null} for any other id. These have no catalog entry
	 * (the legacy app created them on the fly from the race's language lines), so
	 * {@link #resolveSkillOrNull(String)} falls back to this factory and the values that key on a real
	 * {@code Skill} object (real ranks, rank value, bonuses) work for them too.
	 */
	public static Skill regionalLanguageSkill(String skillId) {
		if (REGIONAL_LANGUAGE_SPEAKING_ID.equals(skillId)) {
			final Skill skill = new Skill(REGIONAL_LANGUAGE_SPEAKING_ID);
			skill.setName("Hablar Idioma regional", "Speak Regional Language");
			skill.setCategoryId(COMMUNICATION_CATEGORY_ID);
			return skill;
		}
		if (REGIONAL_LANGUAGE_WRITING_ID.equals(skillId)) {
			final Skill skill = new Skill(REGIONAL_LANGUAGE_WRITING_ID);
			skill.setName("Escribir Idioma regional", "Write Regional Language");
			skill.setCategoryId(COMMUNICATION_CATEGORY_ID);
			return skill;
		}
		return null;
	}

	/**
	 * The ranks the character's culture grants for a "Hablar"/"Escribir" skill, keyed by the skill's
	 * Spanish name as the culture decisions store them (the legacy
	 * {@code CultureDecisions#getLanguageRanks(String)}). Returns 0 for any other skill, for a
	 * language the culture granted no ranks on, or without a culture.
	 */
	private int getLanguageCultureRanks(String skillId) {
		if (skillId == null || this.getBackground() == null) {
			return 0;
		}
		final Map<String, Integer> cultureRanks = this.getBackground().hasLegacyMixedLanguageRanks()
				? this.getBackground().getLanguageRanks() : this.getBackground().getCultureLanguageRanks();
		if (cultureRanks == null || cultureRanks.isEmpty()) {
			return 0;
		}
		final Skill skill;
		try {
			skill = RulesCatalog.getInstance().getSkill(skillId);
		} catch (final InvalidXmlElementException e) {
			return 0;
		}
		if (skill == null || skill.getName() == null) {
			return 0;
		}
		final Integer ranks = cultureRanks.get(skill.getName().getSpanish());
		// Legacy saves key these ranks by the skill's Spanish name, while the language-point APIs
		// introduced in NG key them by language id. Accept either so both creation paths reach the
		// Hablar/Escribir totals (taking the larger value, never summing the same grant twice).
		final Integer languageRanks = cultureRanks.get(languageIdFromSkillId(skillId));
		return Math.max(ranks == null ? 0 : ranks, languageRanks == null ? 0 : languageRanks);
	}

	/** The language id behind a "hablar"/"escribir" skill id, or {@code null} for any other skill. */
	private static String languageIdFromSkillId(String skillId) {
		if (skillId == null) {
			return null;
		}
		for (final String prefix : List.of("hablar", "escribir")) {
			if (skillId.startsWith(prefix) && skillId.length() > prefix.length()) {
				return Character.toLowerCase(skillId.charAt(prefix.length())) + skillId.substring(prefix.length() + 1);
			}
		}
		return null;
	}

	/** Total ranks bought in a spell list across every character level. */
	public Integer getSpellListTotalRanks(String spellListId) {
		int total = 0;
		for (final LevelUp levelUp : this.levels) {
			total += levelUp.getSpellListRanks(spellListId);
		}
		return total + this.getHobbySpellListRank(spellListId);
	}

	/**
	 * The spell list's total ranks a character had at the end of the first {@code level} levels
	 * (1-based, inclusive): the ranks bought in levels 1..{@code level} plus its hobby ranks. Same
	 * bookkeeping as {@link #getSpellListTotalRanks}, clipped to the first {@code level} levels.
	 *
	 * @throws IllegalArgumentException if {@code level} is not a real level.
	 */
	public Integer getSpellListTotalRanksAtLevel(String spellListId, int level) {
		final int lastLevel = this.levelIndex(level);
		int total = 0;
		for (int i = 0; i < lastLevel; i++) {
			total += this.levels.get(i).getSpellListRanks(spellListId);
		}
		return total + this.getHobbySpellListRank(spellListId);
	}

	/** The index (0-based) of the first {@code level} levels, validating it is a real level. */
	private int levelIndex(int level) {
		if (level < 1 || level > this.levels.size()) {
			throw new IllegalArgumentException(
					"There is no level " + level + " on a " + this.levels.size() + "-level character.");
		}
		return level;
	}

	/**
	 * The age the character had while developing {@code level} (1-based): the initial age for level
	 * 1, and, for every later level, the age reached after the aging that preceded the level-up
	 * (see {@link #increaseLevel()}).
	 *
	 * @throws IllegalArgumentException if {@code level} is not a real level.
	 */
	public int getAgeAtLevel(int level) {
		this.levelIndex(level);
		return this.levels.get(level - 1).getAge();
	}

	/**
	 * The {@code abbreviation}'s temporal value at the end of {@code level} (1-based, inclusive),
	 * i.e. before the aging that precedes the level-up into {@code level + 1}. Reconstructed by
	 * walking the recorded characteristic updates and age modifications back from the current value,
	 * so it is exact for a fully recorded development history. See
	 * {@link #getCharacteristicPotentialValueAtLevel} for the potential value.
	 *
	 * @throws IllegalArgumentException if {@code level} is not a real level.
	 */
	public Integer getCharacteristicTemporalValueAtLevel(CharacteristicAbbreviation abbreviation, int level) {
		this.levelIndex(level);
		return temporalValuesAtLevel(level).getOrDefault(abbreviation, 0);
	}

	/**
	 * The {@code abbreviation}'s potential value at the end of {@code level} (1-based, inclusive),
	 * i.e. before the aging that precedes the level-up into {@code level + 1}. Only the age
	 * modifications move the potential value (a third of the temporal change each, see
	 * {@link #increaseAge()}); characteristic upgrades do not.
	 *
	 * @throws IllegalArgumentException if {@code level} is not a real level.
	 */
	public Integer getCharacteristicPotentialValueAtLevel(CharacteristicAbbreviation abbreviation, int level) {
		this.levelIndex(level);
		return potentialValuesAtLevel(level).getOrDefault(abbreviation, 0);
	}

	/**
	 * Reconstructs the temporal values at the end of {@code level} from the current ones: for every
	 * level above it, reverses that level's characteristic updates (each roll records the value
	 * right before it, so undoing them in reverse restores the value at the level's start) and then
	 * the aging suffered while advancing into it (recorded on the previous level, see
	 * {@link #increaseAge()}). The clamp in {@link #increaseAge()} never triggers while the temporal
	 * value stays at or below the potential value, so the reversal is exact.
	 */
	private Map<CharacteristicAbbreviation, Integer> temporalValuesAtLevel(int level) {
		final Map<CharacteristicAbbreviation, Integer> values = new EnumMap<>(this.characteristicTemporalValues);
		for (int lvl = this.levels.size(); lvl > level; lvl--) {
			final List<CharacteristicRoll> updates = this.levels.get(lvl - 1).getCharacteristicUpdates();
			for (int i = updates.size() - 1; i >= 0; i--) {
				final CharacteristicRoll roll = updates.get(i);
				values.put(roll.getCharacteristicAbbreviation(), roll.getCharacteristicTemporalValue());
			}
			undoAgeModifications(values, lvl - 2, true);
		}
		return values;
	}

	/** The potential-value counterpart of {@link #temporalValuesAtLevel}. */
	private Map<CharacteristicAbbreviation, Integer> potentialValuesAtLevel(int level) {
		final Map<CharacteristicAbbreviation, Integer> values = new EnumMap<>(this.characteristicPotentialValues);
		for (int lvl = this.levels.size(); lvl > level; lvl--) {
			undoAgeModifications(values, lvl - 2, false);
		}
		return values;
	}

	/**
	 * Reverses the age modifications recorded on {@code levelIndex} (0-based), the aging suffered
	 * while advancing from that level into the next one: the temporal value grows back by the full
	 * modification, and the potential value by a third of it when {@code temporalOnly} is false.
	 */
	private void undoAgeModifications(Map<CharacteristicAbbreviation, Integer> values, int levelIndex,
			boolean temporalOnly) {
		if (levelIndex < 0) {
			return;
		}
		for (final AgeModification ageModification : this.levels.get(levelIndex).getAgeModifications()) {
			final CharacteristicAbbreviation abbreviation = ageModification.getCharacteristicAbbreviation();
			final int modification = ageModification.getCharacteristicModification();
			values.put(abbreviation, values.getOrDefault(abbreviation, 0)
					+ (temporalOnly ? modification : modification / 3));
		}
	}

	/**
	 * Selects {@code specializationId} as one of the "hidden" ranks {@code skillId} unlocks (e.g. one
	 * of a soft/hardened leather armor skill's {@code "TA9"}/{@code "TA10"}/{@code "TA11"} armor
	 * training table numbers, see {@link Skill#getSpecialities()}), recorded on {@link
	 * #getCurrentLevel()}; matches the legacy {@code addSkillSpecialization(Skill, String)}.
	 * Mutually exclusive with {@link #generalizeSkill(String)}: also removes {@code skillId}'s
	 * "generalized" mark, if any.
	 *
	 * @throws IllegalArgumentException if {@code specializationId} is not one of {@code skillId}'s
	 *                                   specialities.
	 */
	public void addSkillSpecialization(String skillId, String specializationId) throws InvalidXmlElementException {
		final Skill skill = RulesCatalog.getInstance().getSkill(skillId);
		if (!skill.getSpecialities().contains(specializationId)) {
			throw new IllegalArgumentException(
					"'" + specializationId + "' is not one of '" + skillId + "''s specialities " + skill.getSpecialities() + ".");
		}
		this.removeSkillGeneralization(skillId);
		this.getCurrentLevel().addSkillSpecialization(specializationId);
	}

	/** Every one of {@code skillId}'s specialities (see {@link Skill#getSpecialities()}) selected so far, across every level. */
	public List<String> getSkillSpecializations(String skillId) throws InvalidXmlElementException {
		if (REGIONAL_LANGUAGE_SPEAKING_ID.equals(skillId) || REGIONAL_LANGUAGE_WRITING_ID.equals(skillId)) {
			return List.of();
		}
		final List<String> specialityIds = RulesCatalog.getInstance().getSkill(skillId).getSpecialities();
		if (specialityIds.isEmpty()) {
			return List.of();
		}
		final List<String> selected = new ArrayList<>();
		for (final LevelUp levelUp : this.levels) {
			selected.addAll(levelUp.getSkillSpecializations(specialityIds));
		}
		return selected;
	}

	/**
	 * How many of {@code skillId}'s "hidden" specialization ranks have been selected so far: these
	 * count as ranks bought (they cost the same as a normal rank, see {@code Training}/{@code
	 * Category}'s rank-cost tables) but are not counted towards {@link #getSkillTotalRanks(String)}
	 * itself, matching the legacy {@code getTotalRanks(Skill)} exactly (ranks minus specialities
	 * selected).
	 *
	 * <p>Public because the legacy character sheet painted that subtraction separately: it showed
	 * the ranks bought in earlier levels (the legacy {@code getPreviousRanks(Skill)}, which is
	 * {@link #getSkillTotalRanks(String)} minus this level's ranks plus this cost) in its own
	 * column, next to the ranks bought in the current level.</p>
	 */
	public int getSkillSpecializationsRankCost(String skillId) {
		final List<String> specialityIds;
		try {
			specialityIds = RulesCatalog.getInstance().getSkill(skillId).getSpecialities();
		} catch (final InvalidXmlElementException e) {
			return 0;
		}
		if (specialityIds.isEmpty()) {
			return 0;
		}
		int total = 0;
		for (final LevelUp levelUp : this.levels) {
			total += levelUp.getRanksSpentInSpecializations(specialityIds);
		}
		return total;
	}

	/**
	 * The bonus a category grants from ranks bought directly in it (only non-zero
	 * for {@link com.softwaremagico.librodeesher.category.CategoryType#STANDARD}
	 * categories) plus its flat bonus (only non-zero for
	 * {@link com.softwaremagico.librodeesher.category.CategoryType#PD}) plus the
	 * flat bonus the selected profession grants this category, if any, plus the
	 * background points spent on it (see {@link Background#getCategoryBonus(String)}),
	 * plus every selected perk's flat and {@link PerkBonusKind#CONDITIONAL} bonus to
	 * it (see {@link #getPerkCategoryBonus(String)}/{@link
	 * #getPerkCategoryConditionalBonus(String)} - matching the legacy {@code
	 * getSimpleBonus(Category)} exactly, a conditional bonus is included in the
	 * total unconditionally: consuming code/the player is expected to know when
	 * the condition described in the perk's free-text description applies)
	 * plus its per-rank perk bonus (see {@link #getPerkCategoryRankBonus(String)})
	 * times the ranks bought in it, plus the flat bonus the selected race grants
	 * this category (see {@link Race#getCategoryBonus(String)}).
	 */
	public Integer getCategoryDevelopmentBonus(Category category) throws InvalidXmlElementException {
		final int ranks = this.getCategoryTotalRanks(category.getId());
		return category.getCategoryRankBonus(ranks) + category.getFixedBonus()
				+ this.getProfessionBonus(category.getId()) + this.background.getCategoryBonus(category.getId())
				+ this.getPerkCategoryBonus(category.getId()) + this.getPerkCategoryConditionalBonus(category.getId())
				+ this.getPerkCategoryRankBonus(category.getId()) * ranks
				+ this.getRaceCategoryBonus(category.getId());
	}

	/**
	 * The flat bonus the selected race grants {@code categoryId}, or 0 if no race is selected or it
	 * grants it none, matching the legacy {@code Race#getBonus(Category)} term of
	 * {@link #getCategoryDevelopmentBonus(Category)}.
	 */
	public Integer getRaceCategoryBonus(String categoryId) throws InvalidXmlElementException {
		final Race race = this.getRace();
		return race == null ? 0 : race.getCategoryBonus(categoryId);
	}

	/**
	 * The flat bonus the selected race grants {@code skillId}, or 0 if no race is selected or it
	 * grants it none, matching the legacy {@code Race#getBonus(Skill)} term of
	 * {@link #getSkillDevelopmentBonus(Category, String)}.
	 */
	public Integer getRaceSkillBonus(String skillId) throws InvalidXmlElementException {
		final Race race = this.getRace();
		return race == null ? 0 : race.getBonus(skillId);
	}

	/** Sum of the character bonuses for every characteristic associated with {@code category}. */
	public Integer getCategoryCharacteristicBonus(Category category) throws InvalidXmlElementException {
		int total = 0;
		for (final CharacteristicAbbreviation abbreviation : category.getCharacteristics()) {
			total += this.getCharacteristicTotalBonus(abbreviation);
		}
		return total;
	}

	/**
	 * Ranks bought directly in {@code category}'s own development track at the
	 * current level (see {@link LevelUp#getCategoryRanks(String)}), matching the legacy {@code
	 * CharacterPlayer#getCurrentLevelRanks(Category)}.
	 */
	public Integer getCurrentLevelRanks(Category category) {
		return this.getCurrentLevel().getCategoryRanks(category.getId());
	}

	/**
	 * Every skill of {@code category} with at least one rank bought so far, matching the legacy
	 * {@code CharacterPlayer#getSkillsWithRanks(Category)}. Used by the random character generator to
	 * favour categories the character is already investing in.
	 */
	public List<String> getCategorySkillsWithRanks(Category category) {
		final List<String> skillsWithRanks = new ArrayList<>();
		for (final String skillId : category.getSkills()) {
			if (this.getSkillTotalRanks(skillId) > 0) {
				skillsWithRanks.add(skillId);
			}
		}
		return skillsWithRanks;
	}

	/**
	 * Whether any skill of {@code category} is common or professional to this character without also
	 * being restricted to it, matching the legacy {@code CharacterPlayer#hasCommonOrProfessionalSkills(Category)}.
	 * Used by the random character generator to favour categories the character is expected to master.
	 */
	public boolean hasCommonOrProfessionalSkills(Category category) throws InvalidXmlElementException {
		for (final String skillId : category.getSkills()) {
			final Skill skill;
			try {
				skill = RulesCatalog.getInstance().getSkill(skillId);
			} catch (final InvalidXmlElementException e) {
				// Dynamically-derived categories can reference skills no loaded module
				// actually provides (see Category#hasDynamicSkills); skip the dangling id.
				continue;
			}
			if ((this.isSkillCommon(skill) || this.isSkillProfessional(skill)) && !this.isSkillRestricted(skill)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Whether {@code skillId} is a spell: a skill whose category is a spell list (see {@link
	 * MagicSpellList}), the NG equivalent of the legacy "spell list category" detection used by the
	 * random character generator.
	 *
	 * <p>No migrated module declares such a skill: the legacy "hechizos" data only ever defined the
	 * <em>lists</em> (name + owner), which NG models as {@link MagicSpellList} categories developed
	 * through their own track (see {@link #isSpellListCategory(String)}), so this is currently always
	 * {@code false} for every skill, exactly as in the legacy. It is kept so the spell handling of the
	 * random generator keeps working unchanged should a module ever add real spell skills.</p>
	 */
	public boolean isSpellSkill(String skillId) {
		final Skill skill;
		try {
			skill = RulesCatalog.getInstance().getSkill(skillId);
		} catch (final InvalidXmlElementException e) {
			return false;
		}
		try {
			return RulesCatalog.getInstance().getSpellList(skill.getCategoryId()) != null;
		} catch (final InvalidXmlElementException e) {
			return false;
		}
	}

	/** Ranks bought at the current level in {@code skillId} (see {@link LevelUp#getSkillRanks(String)}). */
	public Integer getSkillCurrentLevelRanks(String skillId) {
		return this.getCurrentLevel().getSkillRanks(skillId);
	}

	/**
	 * Every spell skill id of {@code spellListId}, in the order {@code skills.xml} declares them.
	 * Spells are regular skills whose category id is the spell list they belong to.
	 */
	public List<String> getSpellListSkillIds(String spellListId) throws InvalidXmlElementException {
		final List<String> ids = new ArrayList<>();
		for (final Skill skill : RulesCatalog.getInstance().getSkills()) {
			if (spellListId.equals(skill.getCategoryId())) {
				ids.add(skill.getId());
			}
		}
		return ids;
	}

	/** Ranks bought directly in {@code categoryId}'s own development track at the current level. */
	public Integer getCurrentLevelCategoryRanks(String categoryId) {
		return this.getCurrentLevel().getCategoryRanks(categoryId);
	}

	/**
	 * The development point cost of the next rank of {@code skillId} at the current level, matching
	 * the legacy {@code CharacterPlayer#getNewRankCost(Skill)}: a skill ranks up through its own
	 * category's cost table, a spell through its spell list's cost bracket (including the
	 * multiple-lists-per-level multiplier). {@code null} when the character has no profession or the
	 * skill is not currently developable.
	 */
	public Integer getSkillDevelopmentCost(String skillId, int currentLevelRanks) throws InvalidXmlElementException {
		if (this.isSpellSkill(skillId)) {
			final String spellListId = RulesCatalog.getInstance().getSkill(skillId).getCategoryId();
			return this.getSpellListDevelopmentCost(spellListId, this.getSpellListTotalRanks(spellListId),
					this.getCurrentLevel().getSpellListRanks(spellListId));
		}
		return this.getCategoryDevelopmentCost(RulesCatalog.getInstance().getSkill(skillId).getCategoryId(),
				currentLevelRanks);
	}

	/**
	 * Every skill of {@code category} with at least one rank bought at the current level, matching the
	 * legacy {@code CharacterPlayer#getSkillsWithNewRanks(Category)}.
	 */
	public List<String> getCategorySkillsWithNewRanks(Category category) {
		final List<String> skillsWithRanks = new ArrayList<>();
		for (final String skillId : category.getSkills()) {
			if (this.getSkillCurrentLevelRanks(skillId) > 0) {
				skillsWithRanks.add(skillId);
			}
		}
		return skillsWithRanks;
	}

	/**
	 * How many weapon skills received a rank at the current level, matching the legacy {@code
	 * CharacterPlayer#getWeaponsLearnedInCurrentLevel()} (which sums, across every weapon category,
	 * the number of that category's skills with new ranks).
	 */
	public int getWeaponsLearnedInCurrentLevel() throws InvalidXmlElementException {
		int weapons = 0;
		for (final WeaponType type : WeaponType.values()) {
			final Category category = RulesCatalog.getInstance().getCategory(type.getCategoryId());
			weapons += this.getCategorySkillsWithNewRanks(category).size();
		}
		return weapons;
	}

	/** Whether {@code categoryId} is one of the weapon-category ids (see {@link WeaponType}). */
	public static boolean isWeaponCategoryId(String categoryId) {
		for (final WeaponType type : WeaponType.values()) {
			if (type.getCategoryId().equals(categoryId)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Total bonus of {@code skill}, matching the legacy {@code CharacterPlayer#getTotalValue(Skill)}.
	 */
	public Integer getSkillTotalBonus(Skill skill) throws InvalidXmlElementException {
		final Category category = RulesCatalog.getInstance().getCategory(skill.getCategoryId());
		return this.getSkillTotalBonus(category, skill.getId());
	}

	/**
	 * The legacy {@code CharacterPlayer#getTotalValue(Skill)}: the skill's own bonus including its
	 * magic item bonus ({@link #getSkillTotalBonus(Category, String)}) plus the whole category total
	 * ({@link #getCategoryTotalBonus(Category)}: its ranks value, flat bonuses, item bonus and
	 * characteristic bonuses). Magic item bonuses do count here, exactly as in the legacy total value,
	 * so the numbers a character sheet prints are the ones the rulebook totals.
	 */
	public Integer getSkillTotalValue(Skill skill) throws InvalidXmlElementException {
		final Category category = RulesCatalog.getInstance().getCategory(skill.getCategoryId());
		return this.getSkillTotalBonus(category, skill.getId()) + this.getCategoryTotalBonus(category);
	}

	/**
	 * Maximum ranks per level the selected profession allows for a whole {@code listType} magic
	 * bracket (the size of the bracket's cost table at the current level), matching the legacy {@code
	 * getMaxRanksPerLevel(Category, 0)} for open/closed/basic lists.
	 */
	public int getMaximumMagicListRanksPerLevel(MagicListType listType) throws InvalidXmlElementException {
		final Profession profession = this.getProfession();
		if (profession == null) {
			return 0;
		}
		final ProfessionMagicCost bracket = profession.getMagicCost(listType, 0);
		return bracket == null ? 0 : bracket.getRankCosts().size();
	}

	/**
	 * A skill's bonus from its own ranks, using its category's progression table,
	 * plus the flat bonus the selected profession grants this skill, if any, plus
	 * the background points spent on it (see {@link Background#getSkillBonus(String)}),
	 * plus every selected perk's flat and {@link PerkBonusKind#CONDITIONAL} bonus to
	 * it (see {@link #getPerkSkillBonus(String)}/{@link
	 * #getPerkSkillConditionalBonus(String)}, included unconditionally, same as
	 * {@link #getCategoryDevelopmentBonus}) plus its per-rank perk bonus (see
	 * {@link #getPerkSkillRankBonus(String)}) times its "real ranks" (see
	 * {@link #getSkillRealRanks(Skill)}), plus the flat bonus the selected race
	 * grants this skill (see {@link Race#getBonus(String)}).
	 *
	 * <p>
	 * The rank value is applied to the "real ranks" rather than to the raw bought ranks, so a skill
	 * the character treats as common is worth twice, a professional one three times, a restricted one
	 * half, and a generalized one half unless it is common or professional (see {@link
	 * #getSkillRankMultiplier(Skill)}). This method is therefore the sum of the legacy {@code
	 * getRanksValue(Skill)} (which fed {@code Skill#getRankValue} the real ranks) and {@code
	 * getSimpleBonus(Skill)}, the legacy keeping both apart only to paint them in separate sheet
	 * columns.
	 * </p>
	 *
	 * <p>
	 * {@code category}'s progression table is the skill's rank value, except for the two development
	 * types that ignore it and use the selected race's own progression instead (see {@link
	 * #getSkillRankValue(Category, int)}), matching the legacy {@code Skill#getRankValue}.
	 * </p>
	 */
	public Integer getSkillDevelopmentBonus(Category category, String skillId) throws InvalidXmlElementException {
		final Skill skill = this.resolveSkillOrNull(skillId);
		final int realRanks = skill == null ? 0 : this.getSkillRealRanks(skill);
		final Integer perkSkillRankBonus = this.getPerkSkillRankBonus(skillId);
		final int perkRankTerm = perkSkillRankBonus == 0 ? 0 : perkSkillRankBonus * realRanks;
		return this.getSkillRankValue(category, realRanks) + this.getProfessionSkillBonus(skillId)
				+ this.background.getSkillBonus(skillId) + this.getPerkSkillBonus(skillId)
				+ this.getPerkSkillConditionalBonus(skillId) + this.getRaceSkillBonus(skillId) + perkRankTerm;
	}

	/**
	 * {@link #getCategoryDevelopmentBonus(Category)} plus {@link #getItemBonus(BonusType, String)}
	 * for {@link BonusType#CATEGORY}, matching the legacy {@code CharacterPlayer#getBonus(Category)}
	 * exactly.
	 */
	public Integer getCategoryTotalBonus(Category category) throws InvalidXmlElementException {
		return this.getCategoryDevelopmentBonus(category) + this.getCategoryCharacteristicBonus(category)
				+ this.getItemBonus(BonusType.CATEGORY, category.getId());
	}

	/**
	 * {@link #getSkillDevelopmentBonus(Category, String)} plus {@link #getItemBonus(BonusType,
	 * String)} for {@link BonusType#SKILL}, matching the legacy {@code CharacterPlayer#getBonus(Skill)}
	 * exactly.
	 */
	public Integer getSkillTotalBonus(Category category, String skillId) throws InvalidXmlElementException {
		return this.getSkillDevelopmentBonus(category, skillId) + this.getItemBonus(BonusType.SKILL, skillId);
	}

	/**
	 * The flat bonus the selected profession grants a category or skill named
	 * {@code id}, or 0 if no profession is selected, or it grants that id none.
	 */
	public Integer getProfessionBonus(String id) throws InvalidXmlElementException {
		final Profession profession = this.getProfession();
		return profession == null ? 0 : profession.getBonus(id);
	}

	/**
	 * The flat profession bonus applied to a {@code skillId} at the skill level. Legacy profession
	 * bonus entries ("BONIFICACIÓN POR PROFESIÓN") target categories; a name that refers to both a
	 * category and a skill (e.g. physicalDevelopment, powerPointDevelopment) is resolved as the
	 * category one, so the skill must not receive it a second time through the skill term. Skill ids
	 * that are not category ids remain free to receive profession bonuses.
	 */
	private Integer getProfessionSkillBonus(String skillId) throws InvalidXmlElementException {
		try {
			if (RulesCatalog.getInstance().getCategory(skillId) != null) {
				return 0;
			}
		} catch (final InvalidXmlElementException e) {
			// Not a category id, so the profession bonus targets this skill alone.
		}
		return this.getProfessionBonus(skillId);
	}

	/**
	 * Whether {@code abbreviation} is the selected profession's primary or
	 * secondary preferred characteristic, or {@code false} if no profession is
	 * selected.
	 */
	public boolean isPreferredCharacteristic(CharacteristicAbbreviation abbreviation)
			throws InvalidXmlElementException {
		final Profession profession = this.getProfession();
		return profession != null && profession.isPreferredCharacteristic(abbreviation);
	}

	public Background getBackground() {
		return this.background;
	}

	/**
	 * Every choice the player has made so far for a category/skill/characteristic
	 * grant; see {@link Decisions}.
	 */
	public Decisions getDecisions() {
		return this.decisions;
	}

	/**
	 * Every decision the player had taken by {@code level} (1-based, inclusive), in the order they
	 * were recorded, so the options chosen while building that level can be listed back.
	 *
	 * @throws IllegalArgumentException if {@code level} is not a real level.
	 */
	public List<Map.Entry<DecisionKey, Decision>> getDecisionsAtLevel(int level) {
		this.levelIndex(level);
		return this.decisions.getDecisionsAtLevel(level);
	}

	/**
	 * Applies one of a training's (or culture's adolescence) category grants to the
	 * current level: resolves which category it applies to (reusing an already-made
	 * decision if {@code categoryKey} was decided before, otherwise validating
	 * {@code selectedCategoryId} and recording it), adds the grant's ranks to that
	 * category, then does the same for each of its nested skill grants (keyed as
	 * {@code categoryKey.nested(<index>)}).
	 *
	 * <p>
	 * {@link #ALL_WEAPON_CATEGORIES}/{@link #ALL_ATTACK_CATEGORIES} wildcard
	 * markers in {@code
	 * grant}'s category options (see
	 * {@code TrainingMigrationTool.resolveCategoryIds}) are expanded into every
	 * real matching category id before resolving the decision, so {@code
	 * selectedCategoryId} must be one of the real ids, not the wildcard marker
	 * itself.
	 * </p>
	 *
	 * <p>
	 * Ranks are added to the <em>current</em> level; call this once per level the
	 * grant actually applies at (typically once, when the training/culture is first
	 * taken).
	 * </p>
	 *
	 * @param categoryKey
	 *            the structured id of this specific grant for this character and
	 *            the current level (e.g.
	 *            {@code DecisionKey.atLevel(TRAINING_CATEGORY, "soldier", 1, 3)});
	 *            a later call at a different level produces a different, independent
	 *            key instead of reusing this decision.
	 * @param grant
	 *            the category grant to apply.
	 * @param selectedCategoryId
	 *            the category to use if {@code grant} offers a choice and
	 *            {@code categoryKey} has not been decided yet; ignored otherwise
	 *            (including when {@code
	 *                           grant} is not a choice).
	 * @param selectedSkillIds
	 *            the skill to use for each of {@code grant}'s nested skill grants
	 *            that offers a choice and has not been decided yet, in the same
	 *            order as {@link TrainingCategoryGrant#getSkills()}; ignored for
	 *            grants that are not a choice or are already decided.
	 * @param additionalSkillRanks
	 *            how many ranks to grant each freely-chosen skill of the resolved
	 *            category, on top of {@code grant}'s named skill grants (if any);
	 *            only meaningful when {@code grant}'s named skill grants do not
	 *            already add up to {@link TrainingCategoryGrant#getRanksToDistribute()}
	 *            (the common case, e.g. "choose 1-3 skills of the Outdoor/Animal
	 *            category and freely distribute 4 ranks among them" leaves no named
	 *            skill grants at all). Ignored otherwise.
	 * @throws IllegalArgumentException if a skill in {@code additionalSkillRanks} is
	 *             not one of the resolved category's skills (or is already one of
	 *             {@code grant}'s named skills), if its size is not between
	 *             {@link TrainingCategoryGrant#getMinSkills()} and
	 *             {@link TrainingCategoryGrant#getMaxSkills()} (discounting the named
	 *             skills), or if its values do not add up to exactly the ranks left
	 *             to distribute.
	 */
	public void applyCategoryGrant(DecisionKey categoryKey, TrainingCategoryGrant grant, String selectedCategoryId,
			List<String> selectedSkillIds, Map<String, Integer> additionalSkillRanks) throws InvalidXmlElementException {
		this.applyCategoryGrant(categoryKey, grant, selectedCategoryId, selectedSkillIds, additionalSkillRanks,
				null, Map.of());
	}

	/**
	 * {@link #applyCategoryGrant} extended to grants that develop {@link
	 * com.softwaremagico.librodeesher.magic.MagicSpellList}s rather than skills (the "Listas Básicas de
	 * Hechizos" grants), whose ranks are recorded as spell list ranks so they count towards
	 * {@link #getSpellListTotalRanks} and the per-level list multiplier.
	 *
	 * @param selectedSpellListIds
	 *            the spell list to use for each of {@code grant}'s nested spell list grants that offers
	 *            a choice and has not been decided yet, in the same order as
	 *            {@link TrainingCategoryGrant#getSpellLists()}; ignored otherwise.
	 * @param additionalSpellListRanks
	 *            how many ranks to grant each freely-chosen spell list of the grant, on top of the
	 *            grant's named spell list grants. A spell list must be one of the grant's
	 *            {@link TrainingCategoryGrant#getSpellLists()} options (mirrors how a skill must be one of
	 *            the resolved category's skills), and the values must add up to exactly the ranks left to
	 *            distribute, choosing between {@link TrainingCategoryGrant#getMinSkills()} and
	 *            {@link TrainingCategoryGrant#getMaxSkills()} lists in total.
	 * @throws InvalidXmlElementException
	 *             never thrown for a spell list id the catalog does not define.
	 * @throws IllegalArgumentException
	 *             if a spell list in {@code additionalSpellListRanks} is not one of the grant's options
	 *             (or is already one of its named ones), if its size is out of range, or if its values do
	 *             not add up to the ranks left to distribute.
	 */
	public void applyCategoryGrant(DecisionKey categoryKey, TrainingCategoryGrant grant, String selectedCategoryId,
			List<String> selectedSkillIds, Map<String, Integer> additionalSkillRanks,
			List<String> selectedSpellListIds, Map<String, Integer> additionalSpellListRanks)
			throws InvalidXmlElementException {
		final boolean trainingGrant = categoryKey.getKind() == DecisionKind.TRAINING_CATEGORY;
		final boolean cultureGrant = categoryKey.getKind() == DecisionKind.CULTURE_ADOLESCENCE_CATEGORY;
		final List<String> offeredCategories = this.expandCategoryWildcards(grant.getCategoryOptions());
		final Decision categoryDecision = this.decideOrReuse(categoryKey,
				() -> offeredCategories.size() > 1
						? Decision.select(offeredCategories, selectedCategoryId)
						: Decision.fixed(offeredCategories));
		final String categoryId = categoryDecision.getSelectedOption();
		if (trainingGrant) {
			// Booked in the level's own training track (not categoryRanks) so the granted ranks are
			// counted once and never charged as bought ranks; see getCategoryTotalRanks.
			this.getCurrentLevel().addTrainingCategoryRanks(categoryId, grant.getRanksGranted());
		} else {
			this.getCurrentLevel().addCategoryRanks(categoryId, grant.getRanksGranted());
			if (cultureGrant) {
				this.getCurrentLevel().addDevelopmentPointExemptCategoryRanks(categoryId, grant.getRanksGranted());
			}
		}
		// A grant that develops a spell list counts as list ranks for the
		// many-lists-per-level multiplier and the list rank totals (the legacy
		// CategoryGroup.SPELL auto-detection); see LevelUp#setSpellListRanks.
		try {
			if (RulesCatalog.getInstance().getSpellList(categoryId) != null) {
				this.getCurrentLevel().addSpellListRanks(categoryId, grant.getRanksGranted());
				this.markGrantedSpellListRanks(categoryKey.getKind(), categoryId, grant.getRanksGranted());
			}
		} catch (final InvalidXmlElementException e) {
			// Not a spell list category; nothing else to track.
		}

		final List<TrainingSkillGrant> skills = grant.getSkills();
		final Set<String> namedSkillIds = new HashSet<>();
		int namedRanks = 0;
		for (int i = 0; i < skills.size(); i++) {
			final TrainingSkillGrant skillGrant = skills.get(i);
			final DecisionKey skillKey = categoryKey.nested(i);
			final String selectedSkillId = selectedSkillIds != null && i < selectedSkillIds.size()
					? selectedSkillIds.get(i)
					: null;
			final Decision skillDecision = this.decideOrReuse(skillKey, () -> skillGrant.resolve(selectedSkillId));
			namedSkillIds.add(skillDecision.getSelectedOption());
			namedRanks += skillGrant.getRanksToDistribute();
			this.getCurrentLevel().addSkillRanks(skillDecision.getSelectedOption(), skillGrant.getRanksToDistribute(),
					this.isSpellSkill(skillDecision.getSelectedOption()));
			this.markGrantedSkillRanks(categoryKey.getKind(), skillDecision.getSelectedOption(),
					skillGrant.getRanksToDistribute());
		}

		final List<TrainingSpellListGrant> spellLists = grant.getSpellLists();
		final Set<String> namedSpellListIds = new HashSet<>();
		int namedSpellListRanks = 0;
		// The migrated data sometimes lists more fixed spell-list entries than the grant allows
		// (e.g. a FireAndIce "Listas Básicas de Hechizos" grant with six single-option entries,
		// min 1 and max 3): those entries are a pool of candidates, not six mandatory grants, so
		// the player picks between minSkills and maxSkills of them. Named/guaranteed grants (at
		// most maxSkills of them) keep the original behaviour.
		final int maxSpellLists = grant.getMaxSkills() == null ? 0 : grant.getMaxSkills();
		final boolean spellListsAreAPool = spellLists.size() > maxSpellLists;
		if (!spellListsAreAPool) {
			for (int i = 0; i < spellLists.size(); i++) {
				final TrainingSpellListGrant spellListGrant = spellLists.get(i);
				// Key the spell list decisions apart from the skill ones (see DecisionKey#nested), so a
				// grant naming both keeps the two decision chains independent.
				final DecisionKey spellListKey = categoryKey.nestedSpellList(i);
				final String selectedSpellListId = selectedSpellListIds != null && i < selectedSpellListIds.size()
						? selectedSpellListIds.get(i)
						: null;
				final Decision spellListDecision = this.decideOrReuse(spellListKey,
						() -> spellListGrant.resolve(selectedSpellListId));
				namedSpellListIds.add(spellListDecision.getSelectedOption());
				namedSpellListRanks += spellListGrant.getRanksToDistribute();
				this.getCurrentLevel().addSpellListRanks(spellListDecision.getSelectedOption(),
						spellListGrant.getRanksToDistribute());
				this.markGrantedSpellListRanks(categoryKey.getKind(), spellListDecision.getSelectedOption(),
						spellListGrant.getRanksToDistribute());
			}
		}

		// A grant develops either skills or spell lists, never both, so only one of the two remaining-rank
		// paths can have ranks left to hand out.
		final int budget = grant.getRanksToDistribute() == null ? 0 : grant.getRanksToDistribute();
		if (!spellLists.isEmpty()) {
			final int remainingSpellListRanks = budget - namedSpellListRanks;
			if (remainingSpellListRanks > 0) {
				this.applyAdditionalCategorySpellListRanks(grant, namedSpellListIds, remainingSpellListRanks,
						additionalSpellListRanks == null ? Map.of() : additionalSpellListRanks, categoryKey.getKind());
			}
		} else {
			final int remainingSkillRanks = budget - namedRanks;
			if (remainingSkillRanks > 0) {
				this.applyAdditionalCategorySkillRanks(grant, categoryId, namedSkillIds, remainingSkillRanks,
						additionalSkillRanks == null ? Map.of() : additionalSkillRanks, categoryKey.getKind());
			}
		}
	}

	private void markGrantedSkillRanks(DecisionKind kind, String skillId, Integer ranks) {
		if (kind == DecisionKind.TRAINING_CATEGORY) {
			this.getCurrentLevel().addTrainingSkillRanks(skillId, ranks);
		} else if (kind == DecisionKind.CULTURE_ADOLESCENCE_CATEGORY) {
			this.getCurrentLevel().addDevelopmentPointExemptSkillRanks(skillId, ranks);
		}
	}

	private void markGrantedSpellListRanks(DecisionKind kind, String spellListId, Integer ranks) {
		if (kind == DecisionKind.TRAINING_CATEGORY) {
			this.getCurrentLevel().addTrainingSpellListRanks(spellListId, ranks);
		} else if (kind == DecisionKind.CULTURE_ADOLESCENCE_CATEGORY) {
			this.getCurrentLevel().addDevelopmentPointExemptSpellListRanks(spellListId, ranks);
		}
	}

	/**
	 * Validates and applies the "freely chosen" part of a spell list grant (see
	 * {@link #applyCategoryGrant}'s {@code additionalSpellListRanks} parameter).
	 */
	private void applyAdditionalCategorySpellListRanks(TrainingCategoryGrant grant, Set<String> namedSpellListIds,
			int remainingRanks, Map<String, Integer> additionalSpellListRanks, DecisionKind kind)
			throws InvalidXmlElementException {
		// The grant's own options are the pool: a "Listas Básicas de Hechizos" category is a wrapper with
		// no skills of its own, so unlike the skill path there is no catalog list to validate against.
		final List<String> optionIds = new ArrayList<>();
		for (final TrainingSpellListGrant spellListGrant : grant.getSpellLists()) {
			optionIds.addAll(spellListGrant.getSpellListOptions());
		}
		// Fallback for grants that distribute free ranks over a spell-list category without nested
		// spellListGrant options (e.g. noviceWizard "Listas Básicas de Hechizos"): the grant names the
		// category but not the concrete lists, so accept any catalog spell list that belongs to the
		// category's classification (or any known spell list as a last resort).
		if (optionIds.isEmpty() && grant.getCategoryOptions() != null) {
			for (final String categoryId : grant.getCategoryOptions()) {
				optionIds.addAll(getSpellListIdsForCategoryId(categoryId));
			}
		}
		final int minAdditional = Math.max(0, (grant.getMinSkills() == null ? 0 : grant.getMinSkills()) - namedSpellListIds.size());
		final int maxAdditional = (grant.getMaxSkills() == null ? Integer.MAX_VALUE : grant.getMaxSkills()) - namedSpellListIds.size();
		if (additionalSpellListRanks.size() < minAdditional || additionalSpellListRanks.size() > maxAdditional) {
			throw new IllegalArgumentException("Expected between " + minAdditional + " and " + maxAdditional
					+ " additional spell list(s), got " + additionalSpellListRanks.size() + ".");
		}
		int sum = 0;
		for (final Map.Entry<String, Integer> entry : additionalSpellListRanks.entrySet()) {
			final boolean allowed = optionIds.isEmpty()
					? RulesCatalog.getInstance().getSpellList(entry.getKey()) != null
					: optionIds.contains(entry.getKey());
			if (namedSpellListIds.contains(entry.getKey()) || !allowed) {
				throw new IllegalArgumentException(
						"'" + entry.getKey() + "' is not one of the grant's remaining spell lists.");
			}
			// Fail loudly on a list no module defines, rather than tracking ranks against nothing.
			RulesCatalog.getInstance().getSpellList(entry.getKey());
			sum += entry.getValue();
		}
		if (sum != remainingRanks) {
			throw new IllegalArgumentException("Expected the additional spell list ranks to add up to " + remainingRanks
					+ ", got " + sum + ".");
		}
		for (final Map.Entry<String, Integer> entry : additionalSpellListRanks.entrySet()) {
			this.getCurrentLevel().addSpellListRanks(entry.getKey(), entry.getValue());
			this.markGrantedSpellListRanks(kind, entry.getKey(), entry.getValue());
		}
	}

	/**
	 * Validates and applies the "freely chosen" part of a category grant's skill
	 * distribution (see {@link #applyCategoryGrant}'s {@code additionalSkillRanks}
	 * parameter).
	 */
	private void applyAdditionalCategorySkillRanks(TrainingCategoryGrant grant, String categoryId,
			Set<String> namedSkillIds, int remainingRanks, Map<String, Integer> additionalSkillRanks, DecisionKind kind)
			throws InvalidXmlElementException {
		final int minAdditionalSkills = Math.max(0, grant.getMinSkills() - namedSkillIds.size());
		final int maxAdditionalSkills = grant.getMaxSkills() - namedSkillIds.size();
		if (additionalSkillRanks.size() < minAdditionalSkills || additionalSkillRanks.size() > maxAdditionalSkills) {
			throw new IllegalArgumentException("Expected between " + minAdditionalSkills + " and " + maxAdditionalSkills
					+ " additional skill(s) for category '" + categoryId + "', got " + additionalSkillRanks.size() + ".");
		}
		final Category category = RulesCatalog.getInstance().getCategory(categoryId);
		final List<String> categorySkillIds = category.hasDynamicSkills() ? this.getWeaponSkillIds(categoryId)
				: category.getSkills();
		int sum = 0;
		for (final Map.Entry<String, Integer> entry : additionalSkillRanks.entrySet()) {
			if (namedSkillIds.contains(entry.getKey()) || !categorySkillIds.contains(entry.getKey())) {
				throw new IllegalArgumentException(
						"'" + entry.getKey() + "' is not one of category '" + categoryId + "''s remaining skills.");
			}
			sum += entry.getValue();
		}
		if (sum != remainingRanks) {
			throw new IllegalArgumentException(
					"Expected the additional skill ranks to add up to " + remainingRanks + ", got " + sum + ".");
		}
		for (final Map.Entry<String, Integer> entry : additionalSkillRanks.entrySet()) {
			this.getCurrentLevel().addSkillRanks(entry.getKey(), entry.getValue(), this.isSpellSkill(entry.getKey()));
			this.markGrantedSkillRanks(kind, entry.getKey(), entry.getValue());
		}
	}

	/**
	 * Applies every category grant of {@code training} to the current level, keying
	 * each one's decision as
	 * {@code "training:" + training.getId() + ":category:" + <index>} (and its
	 * nested skill grants as {@code ":skill:" + <index>} under that), reusing
	 * {@link #applyCategoryGrant}.
	 *
	 * @param categorySelections
	 *            the category to use for each grant (by its index in
	 *            {@link Training#getCategories()}) that offers a choice and has not
	 *            been decided yet; entries for grants that are fixed or already
	 *            decided are ignored. May be {@code null} if no grant needs a fresh
	 *            selection.
	 * @param skillSelections
	 *            same, but for each grant's nested skill choices, keyed the same
	 *            way.
	 * @param additionalSkillRanksSelections
	 *            same, but for each grant's {@code additionalSkillRanks} (see
	 *            {@link #applyCategoryGrant}), keyed the same way.
	 */
	public void applyTrainingCategories(Training training, Map<Integer, String> categorySelections,
			Map<Integer, List<String>> skillSelections, Map<Integer, Map<String, Integer>> additionalSkillRanksSelections)
			throws InvalidXmlElementException {
		this.applyTrainingCategories(training, categorySelections, skillSelections, additionalSkillRanksSelections, null,
				Map.of());
	}

	/**
	 * {@link #applyTrainingCategories} extended to the training's "Listas Básicas de Hechizos" category
	 * grants, whose nested grants name spell lists rather than skills.
	 *
	 * @param spellListSelections
	 *            the spell list to use for each grant's nested spell list choices, keyed the same way
	 *            as {@code categorySelections} (see {@link #applyCategoryGrant}'s
	 *            {@code selectedSpellListIds}). May be {@code null} if no nested spell list grant is an
	 *            undecided choice.
	 * @param additionalSpellListRanksSelections
	 *            same, but for each grant's freely-chosen spell list ranks (see
	 *            {@link #applyCategoryGrant}).
	 */
	public void applyTrainingCategories(Training training, Map<Integer, String> categorySelections,
			Map<Integer, List<String>> skillSelections, Map<Integer, Map<String, Integer>> additionalSkillRanksSelections,
			Map<Integer, List<String>> spellListSelections,
			Map<Integer, Map<String, Integer>> additionalSpellListRanksSelections) throws InvalidXmlElementException {
		this.applyCategoryGrants(DecisionKind.TRAINING_CATEGORY, training.getId(), training.getCategories(),
				categorySelections, skillSelections, additionalSkillRanksSelections, spellListSelections,
				additionalSpellListRanksSelections);
	}

	/**
	 * Applies every adolescence-rank category grant of {@code culture} to the
	 * current level, keying each one's decision as
	 * {@code "culture:" + culture.getId() + ":adolescence:" + <index>}; see
	 * {@link #applyTrainingCategories} for the selection map semantics.
	 */
	public void applyCultureAdolescenceRanks(Culture culture, Map<Integer, String> categorySelections,
			Map<Integer, List<String>> skillSelections, Map<Integer, Map<String, Integer>> additionalSkillRanksSelections)
			throws InvalidXmlElementException {
		this.applyCultureAdolescenceRanks(culture, categorySelections, skillSelections,
				additionalSkillRanksSelections, null, Map.of());
	}

	/**
	 * {@link #applyCultureAdolescenceRanks(Culture, Map, Map, Map)} extended with the spell-list path
	 * used by {@link #applyTrainingCategories} for grants that develop magic spell lists instead of
	 * ordinary skills. The Android culture screen keeps the selections of the grants' nested
	 * {@code spellListGrant}s in {@code spellListSelections} and their freely distributed ranks in
	 * {@code additionalSpellListRanksSelections}, so an adolescence grant that offers spell lists is
	 * applied with the same semantics as a training grant.
	 */
	public void applyCultureAdolescenceRanks(Culture culture, Map<Integer, String> categorySelections,
			Map<Integer, List<String>> skillSelections, Map<Integer, Map<String, Integer>> additionalSkillRanksSelections,
			Map<Integer, List<String>> spellListSelections,
			Map<Integer, Map<String, Integer>> additionalSpellListRanksSelections) throws InvalidXmlElementException {
		this.applyCategoryGrants(DecisionKind.CULTURE_ADOLESCENCE_CATEGORY, culture.getId(),
				this.getResolvedAdolescenceRanks(culture), categorySelections, skillSelections,
				additionalSkillRanksSelections, spellListSelections, additionalSpellListRanksSelections);
	}

	/**
	 * The adolescence grants (see {@link Culture#getAdolescenceRanks()}) normalized for the character's
	 * culture: the {@code "weapon"} / {@code "armor"} skill-option markers of the migrated data are
	 * expanded into the culture's typical weapons/armors (see {@link Culture#getTypicalWeaponIds()} /
	 * {@link Culture#getTypicalArmorIds()}, resolved like {@link Culture#isHobbySkillAllowed(String)})
	 * when the weapon/armor belongs to the grant's category, the {@code "idiomas"} marker is dropped
	 * (the legacy application routed that grant into its language step, which this model represents
	 * through the culture/race language slots instead), and any other option that is unknown to the
	 * catalog is dropped too. A skill grant left without an option — or a marker without a matching
	 * candidate — disappears entirely (the legacy application also granted no rank for that category).
	 * Returns a filtered copy so the culture's data is never mutated.
	 */
	public List<TrainingCategoryGrant> getResolvedAdolescenceRanks(Culture culture) throws InvalidXmlElementException {
		final List<TrainingCategoryGrant> grants = culture.getAdolescenceRanks();
		final List<TrainingCategoryGrant> resolved = new ArrayList<>(grants.size());
		for (final TrainingCategoryGrant grant : grants) {
			resolved.add(this.resolveAdolescenceGrantSkills(culture, grant));
		}
		return resolved;
	}

	private TrainingCategoryGrant resolveAdolescenceGrantSkills(Culture culture, TrainingCategoryGrant grant)
			throws InvalidXmlElementException {
		final TrainingCategoryGrant resolved = new TrainingCategoryGrant();
		resolved.setCategoryOptions(new ArrayList<>(grant.getCategoryOptions()));
		resolved.setRanksGranted(grant.getRanksGranted());
		resolved.setMinSkills(grant.getMinSkills());
		resolved.setMaxSkills(grant.getMaxSkills());
		resolved.setRanksToDistribute(grant.getRanksToDistribute());
		final List<String> offeredCategories = this.expandCategoryWildcards(grant.getCategoryOptions());
		final String categoryId = offeredCategories.isEmpty() ? null : offeredCategories.get(0);
		for (final TrainingSkillGrant skillGrant : grant.getSkills()) {
			final List<String> options = new ArrayList<>();
			for (final String option : skillGrant.getSkillOptions()) {
				if (MARKER_WEAPON.equals(option) || MARKER_ARMOR.equals(option)
						|| MARKER_LANGUAGE.equals(option)) {
					options.addAll(this.getAdolescenceMarkerCandidates(culture, option, categoryId));
				} else if (this.isResolvableSkill(option)) {
					options.add(option);
				}
			}
			if (!options.isEmpty()) {
				final TrainingSkillGrant resolvedSkill = new TrainingSkillGrant(
						List.copyOf(new LinkedHashSet<>(options)), skillGrant.getRanksToDistribute());
				resolvedSkill.setChoice(skillGrant.getChoice());
				resolved.getSkills().add(resolvedSkill);
			}
		}
		// Spell-list grants need the same normalization as skill grants: a culture may offer a
		// choice of magic lists in its adolescence ranks, and dropping them here would silently
		// lose both the choice and its ranks (the legacy CompleteSpellPanel handled them).
		for (final TrainingSpellListGrant spellListGrant : grant.getSpellLists()) {
			final TrainingSpellListGrant resolvedSpellList = new TrainingSpellListGrant(
					new ArrayList<>(spellListGrant.getSpellListOptions()), spellListGrant.getRanksToDistribute());
			resolvedSpellList.setChoice(spellListGrant.getChoice());
			resolved.getSpellLists().add(resolvedSpellList);
		}
		return resolved;
	}

	private List<String> getAdolescenceMarkerCandidates(Culture culture, String marker, String categoryId)
			throws InvalidXmlElementException {
		if (categoryId == null || MARKER_LANGUAGE.equals(marker)) {
			return Collections.emptyList();
		}
		final List<String> cultureIds = MARKER_WEAPON.equals(marker) ? culture.getTypicalWeaponIds()
				: culture.getTypicalArmorIds();
		final List<String> categorySkillIds = this.getCategorySkillIds(categoryId);
		final List<String> candidates = new ArrayList<>();
		for (final String candidate : cultureIds) {
			if (categorySkillIds.contains(candidate) && this.isResolvableSkill(candidate)) {
				candidates.add(candidate);
			}
		}
		return candidates;
	}

	private List<String> getCategorySkillIds(String categoryId) throws InvalidXmlElementException {
		final Category category = RulesCatalog.getInstance().getCategory(categoryId);
		return category.hasDynamicSkills() ? this.getWeaponSkillIds(categoryId) : category.getSkills();
	}

	private boolean isResolvableSkill(String skillId) {
		try {
			RulesCatalog.getInstance().getSkill(skillId);
			return true;
		} catch (final InvalidXmlElementException exception) {
			return false;
		}
	}

	private void applyCategoryGrants(DecisionKind kind, String ownerId, List<TrainingCategoryGrant> grants,
			Map<Integer, String> categorySelections, Map<Integer, List<String>> skillSelections,
			Map<Integer, Map<String, Integer>> additionalSkillRanksSelections,
			Map<Integer, List<String>> spellListSelections,
			Map<Integer, Map<String, Integer>> additionalSpellListRanksSelections) throws InvalidXmlElementException {
		for (int i = 0; i < grants.size(); i++) {
			final String selectedCategoryId = categorySelections == null ? null : categorySelections.get(i);
			final List<String> selectedSkillIds = skillSelections == null ? null : skillSelections.get(i);
			final Map<String, Integer> additionalSkillRanks = additionalSkillRanksSelections == null ? null
					: additionalSkillRanksSelections.get(i);
			final List<String> selectedSpellListIds = spellListSelections == null ? null : spellListSelections.get(i);
			final Map<String, Integer> additionalSpellListRanks = additionalSpellListRanksSelections == null ? null
					: additionalSpellListRanksSelections.get(i);
			this.applyCategoryGrant(DecisionKey.atLevel(kind, ownerId, i, this.getLevel()), grants.get(i),
					selectedCategoryId, selectedSkillIds, additionalSkillRanks, selectedSpellListIds,
					additionalSpellListRanks);
		}
	}

	/**
	 * Resolves every choice in a training's "HABILIDADES DE ESTILO DE
	 * VIDA"/"COMUNES"/ "PROFESIONALES"/"RESTRINGIDAS" sections, recording which
	 * skill each one grants (as opposed to how many ranks: these sections make a
	 * skill available at a favourable cost tier rather than granting ranks
	 * directly, so there is nothing to add to {@link LevelUp} here).
	 *
	 * @param lifeSkillSelections
	 *            the skill id to use for each of {@link Training#getLifeSkills()}
	 *            that offers a choice and has not been decided yet, by index.
	 * @param commonSkillSelections
	 *            same, for {@link Training#getCommonSkills()}.
	 * @param professionalSkillSelections
	 *            same, for {@link Training#getProfessionalSkills()}.
	 * @param restrictedSkillSelections
	 *            same, for {@link Training#getRestrictedSkills()}.
	 */
	public void applyTrainingSkillChoices(Training training, Map<Integer, String> lifeSkillSelections,
			Map<Integer, String> commonSkillSelections, Map<Integer, String> professionalSkillSelections,
			Map<Integer, String> restrictedSkillSelections) {
		this.applyChoiceGroups(DecisionKind.TRAINING_LIFE_SKILL, training.getId(), training.getLifeSkills(),
				lifeSkillSelections);
		this.applyChoiceGroups(DecisionKind.TRAINING_COMMON_SKILL, training.getId(), training.getCommonSkills(),
				commonSkillSelections);
		this.applyChoiceGroups(DecisionKind.TRAINING_PROFESSIONAL_SKILL, training.getId(),
				training.getProfessionalSkills(), professionalSkillSelections);
		this.applyChoiceGroups(DecisionKind.TRAINING_RESTRICTED_SKILL, training.getId(), training.getRestrictedSkills(),
				restrictedSkillSelections);
	}

	/**
	 * The {@code Skill} id granted by each decided choice in
	 * {@link Training#getLifeSkills()}.
	 */
	public List<String> getTrainingLifeSkills(Training training) {
		return this.getDecidedOptions(DecisionKind.TRAINING_LIFE_SKILL, training.getId(),
				training.getLifeSkills().size());
	}

	/**
	 * Same as {@link #getTrainingLifeSkills}, for
	 * {@link Training#getCommonSkills()}.
	 */
	public List<String> getTrainingCommonSkills(Training training) {
		return this.getDecidedOptions(DecisionKind.TRAINING_COMMON_SKILL, training.getId(),
				training.getCommonSkills().size());
	}

	/**
	 * Same as {@link #getTrainingLifeSkills}, for
	 * {@link Training#getProfessionalSkills()}.
	 */
	public List<String> getTrainingProfessionalSkills(Training training) {
		return this.getDecidedOptions(DecisionKind.TRAINING_PROFESSIONAL_SKILL, training.getId(),
				training.getProfessionalSkills().size());
	}

	/**
	 * Same as {@link #getTrainingLifeSkills}, for
	 * {@link Training#getRestrictedSkills()}.
	 */
	public List<String> getTrainingRestrictedSkills(Training training) {
		return this.getDecidedOptions(DecisionKind.TRAINING_RESTRICTED_SKILL, training.getId(),
				training.getRestrictedSkills().size());
	}

	private void applyChoiceGroups(DecisionKind kind, String ownerId, List<ChoiceGroup> groups,
			Map<Integer, String> selections) {
		for (int i = 0; i < groups.size(); i++) {
			final ChoiceGroup group = groups.get(i);
			final String selectedOption = selections == null ? null : selections.get(i);
			this.decideOrReuse(DecisionKey.atLevel(kind, ownerId, i, this.getLevel()),
					() -> group.resolve(selectedOption));
		}
	}

	/**
	 * The selected option of every decision {@code DecisionKey.atLevel(kind, ownerId, i, level)}
	 * taken so far, from the oldest level to the newest: a choice only made (or reused) at one level
	 * yields that one option.
	 */
	private List<String> getDecidedOptions(DecisionKind kind, String ownerId, int count) {
		final List<String> selected = new ArrayList<>();
		for (int level = 1; level <= this.getLevel(); level++) {
			for (int i = 0; i < count; i++) {
				final String option = this.decisions.getSelectedOption(DecisionKey.atLevel(kind, ownerId, i, level));
				if (option != null) {
					selected.add(option);
				}
			}
		}
		return selected;
	}

	/**
	 * Applies one of a training's "AUMENTOS CARACTERÍSTICAS" choices: resolves
	 * which characteristic it applies to (reusing an already-made decision if
	 * {@code characteristicKey} was decided before), rolls 2d10 and increases that
	 * characteristic's temporal value by
	 * {@link Characteristic#getCharacteristicUpgrade}, recording the roll in the
	 * current level.
	 *
	 * @param characteristicKey
	 *            the structured id of this specific choice for this character and
	 *            the current level (e.g.
	 *            {@code DecisionKey.atLevel(TRAINING_CHARACTERISTIC, "scout", 0, 3)}).
	 * @param group
	 *            the characteristic choice to apply.
	 * @param selectedCharacteristic
	 *            the characteristic to use if {@code group} offers a choice and
	 *            {@code characteristicKey} has not been decided yet; ignored otherwise.
	 * @return the recorded roll.
	 */
	public CharacteristicRoll applyCharacteristicUpgrade(DecisionKey characteristicKey, ChoiceGroup group,
			CharacteristicAbbreviation selectedCharacteristic) {
		final String selectedOption = selectedCharacteristic == null ? null : selectedCharacteristic.name();
		final Decision decision = this.decideOrReuse(characteristicKey, () -> group.resolve(selectedOption));
		final CharacteristicAbbreviation abbreviation = CharacteristicAbbreviation
				.valueOf(decision.getSelectedOption());

		final Integer temporalValue = this.getCharacteristicTemporalValue(abbreviation);
		final Integer potentialValue = this.getCharacteristicPotentialValue(abbreviation);
		final Roll roll = this.randomRollSupplier.get();
		final Integer upgrade = Characteristic.getCharacteristicUpgrade(temporalValue, potentialValue, roll);
		this.setCharacteristicTemporalValue(abbreviation, temporalValue + upgrade);

		return this.getCurrentLevel().addCharacteristicUpdate(abbreviation, temporalValue, potentialValue, roll);
	}

	/**
	 * Overrides where characteristic upgrades and age effects take their random rolls from
	 * (defaulting to fresh unseeded {@link Roll}s), so a seeded random generator can replay those
	 * decisions as well.
	 */
	public void setRandomRollSupplier(Supplier<Roll> randomRollSupplier) {
		this.randomRollSupplier = randomRollSupplier == null ? Roll::new : randomRollSupplier;
	}

	private Supplier<Roll> randomRollSupplier = Roll::new;

	/**
	 * Returns the existing decision for {@code key}, or resolves it via
	 * {@code resolver} and records it at the current level.
	 */
	private Decision decideOrReuse(DecisionKey key, Supplier<Decision> resolver) {
		if (this.decisions.isDecided(key)) {
			return this.decisions.get(key);
		}
		final Decision decision = resolver.get().recordedAtLevel(this.getLevel());
		this.decisions.set(key, decision);
		return decision;
	}

	/**
	 * Pseudo-category marker (see {@code TrainingMigrationTool.resolveCategoryIds})
	 * standing for "any weapon category", expanded by
	 * {@link #expandCategoryWildcards(List)} into every category id starting with
	 * "weapons" (matching {@code CategoryMigrationTool}'s id convention for every
	 * "Armas·&lt;Tipo&gt;" category).
	 */
	public static final String ALL_WEAPON_CATEGORIES = "allWeaponCategories";

	/**
	 * Pseudo-category marker standing for "any non-weapon attack category" (martial
	 * arts strikes/ sweeps/combat maneuvers, special attacks), matching the exact
	 * set the legacy application hardcoded in
	 * {@code CategoryFactory.getOthersAttack()}.
	 */
	public static final String ALL_ATTACK_CATEGORIES = "allAttackCategories";

	private static final List<String> ATTACK_CATEGORY_IDS = List.of("martialArtsStrikes", "martialArtsSweeps",
			"martialArtsCombatManeuvers", "specialAttacks");

	/** The "Tareas a distancia" category, the legacy {@code Spanish.AIMED_SPELLS_CATEGORY}, treated as an attack. */
	private static final String AIMED_SPELLS_CATEGORY = "directedSpells";

	/** The id prefix of the race-specific attack skills (the legacy {@code Spanish.WEAPONS_RACE}). */
	private static final String RACIAL_ATTACK_SKILL_PREFIX = "attackRacial";

	/** The legacy {@code PdfStandardSheet#MOST_USED_SKILLS_LINES}: lines per "most used skills" column. */
	public static final int MOST_USED_SKILLS_LINES = 16;

	/** The legacy {@code PdfStandardSheet#MOST_USED_ATTACKS_LINES}: lines in the "most used attacks" table. */
	public static final int MOST_USED_ATTACKS_LINES = 6;

	private static DecisionKey optionalRaceLanguageKey(int slotIndex) {
		return DecisionKey.characterWide(DecisionKind.OPTIONAL_RACE_LANGUAGE, "", slotIndex);
	}

	private static DecisionKey optionalBackgroundLanguageKey(int slotIndex) {
		return DecisionKey.characterWide(DecisionKind.OPTIONAL_BACKGROUND_LANGUAGE, "", slotIndex);
	}

	private static DecisionKey optionalCultureLanguageKey(int slotIndex) {
		return DecisionKey.characterWide(DecisionKind.OPTIONAL_CULTURE_LANGUAGE, "", slotIndex);
	}

	/**
	 * Skill-option markers in the migrated culture adolescence data standing for "any of the
	 * culture's typical weapons/armors" (see {@link #getResolvedAdolescenceRanks()}, resolved like
	 * {@link Culture#isHobbySkillAllowed(String)}).
	 */
	private static final String MARKER_WEAPON = "weapon";
	private static final String MARKER_ARMOR = "armor";
	/** Legacy "language" marker in adolescence skill grants, routed to the language step instead. */
	private static final String MARKER_LANGUAGE = "idiomas";

	/**
	 * Expands any {@link #ALL_WEAPON_CATEGORIES}/{@link #ALL_ATTACK_CATEGORIES}
	 * marker in {@code
	 * categoryIds} into the real category ids it stands for (every other id is kept
	 * as-is). The actual set depends on which modules are currently enabled
	 * (through {@link RulesCatalog}), so this cannot be resolved once and for all
	 * at migration time.
	 */
	public List<String> expandCategoryWildcards(List<String> categoryIds) throws InvalidXmlElementException {
		final List<String> expanded = new ArrayList<>();
		for (final String categoryId : categoryIds) {
			if (ALL_WEAPON_CATEGORIES.equals(categoryId)) {
				expanded.addAll(this.getWeaponCategoryIds());
			} else if (ALL_ATTACK_CATEGORIES.equals(categoryId)) {
				expanded.addAll(ATTACK_CATEGORY_IDS);
			} else {
				expanded.add(categoryId);
			}
		}
		return expanded;
	}

	private List<String> getWeaponCategoryIds() throws InvalidXmlElementException {
		final List<String> ids = new ArrayList<>();
		for (final Category category : RulesCatalog.getInstance().getCategories()) {
			if (isWeaponCategoryId(category.getId())) {
				ids.add(category.getId());
			}
		}
		return ids;
	}

	/** The weapon (id, doubling as its skill id) of every {@link Weapon} belonging to {@code categoryId}. */
	private List<String> getWeaponSkillIds(String categoryId) throws InvalidXmlElementException {
		final List<String> ids = new ArrayList<>();
		for (final Weapon weapon : RulesCatalog.getInstance().getWeapons()) {
			if (categoryId.equals(weapon.getCategoryId())) {
				ids.add(weapon.getId());
			}
		}
		return ids;
	}

	/**
	 * Whether {@code skillId} was granted as a "generalized" skill (marked directly
	 * on a level, not derived from anything else) in any level so far.
	 */
	public boolean isSkillGeneralized(String skillId) {
		for (final LevelUp levelUp : this.levels) {
			if (levelUp.getGeneralizedSkills().contains(skillId)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Marks {@code skillId} as "generalized" on {@link #getCurrentLevel()}: a generalized skill
	 * counts fully for its rank multiplier only when it is also common or professional (half
	 * otherwise, see {@link #getSkillRankMultiplier(Skill)}), but no longer distinguishes between its
	 * specialities. Mutually exclusive with {@link #addSkillSpecialization(String, String)}: matches
	 * the legacy {@code addGeneralized(Skill)}, which always calls {@code removeSpecialized(skill)}
	 * first.
	 */
	public void generalizeSkill(String skillId) throws InvalidXmlElementException {
		this.removeSkillSpecializations(skillId);
		this.getCurrentLevel().addGeneralizedSkill(skillId);
	}

	/** Removes every selected specialization of {@code skillId}, across every level. */
	public void removeSkillSpecializations(String skillId) throws InvalidXmlElementException {
		final List<String> specialityIds = RulesCatalog.getInstance().getSkill(skillId).getSpecialities();
		for (final LevelUp levelUp : this.levels) {
			for (final String specialityId : specialityIds) {
				levelUp.removeSkillSpecialization(specialityId);
			}
		}
	}

	/** Removes {@code skillId}'s "generalized" mark, across every level. */
	public void removeSkillGeneralization(String skillId) {
		for (final LevelUp levelUp : this.levels) {
			levelUp.removeGeneralizedSkill(skillId);
		}
	}

	/**
	 * Whether any training taken so far (see {@link LevelUp#getTrainings()})
	 * granted {@code
	 * skillId} through its {@code trainingSkillsGetter} section
	 * (common/professional/restricted).
	 */
	private boolean isSkillGrantedByAnyTraining(String skillId, Function<Training, List<String>> trainingSkillsGetter)
			throws InvalidXmlElementException {
		for (final LevelUp levelUp : this.levels) {
			for (final String trainingId : levelUp.getTrainings()) {
				final Training training = RulesCatalog.getInstance().getTraining(trainingId);
				if (trainingSkillsGetter.apply(training).contains(skillId)) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * Whether {@code skill} is restricted: either by its own
	 * {@link SkillType#RESTRICTED} tag, because a training taken so far grants it
	 * as one of its restricted skills, because the selected race restricts it
	 * (matched by {@code skill.getId()} against
	 * {@link Race#getRestrictedSkillIds()}), because the selected profession
	 * does ({@link Profession#isRestrictedSkill(String)}), or because a selected
	 * perk does (see {@link #isSkillRestrictedByPerk(String)}).
	 */
	public boolean isSkillRestricted(Skill skill) throws InvalidXmlElementException {
		final Profession profession = getProfession();
		return skill.getSkillType() == SkillType.RESTRICTED
				|| this.isSkillGrantedByAnyTraining(skill.getId(), this::getTrainingRestrictedSkills)
				|| this.isSkillRestrictedByRace(skill.getId())
				|| (profession != null && profession.isRestrictedSkill(skill.getId()))
				|| (profession != null && this.isSkillGrantedByProfessionChoice(skill.getId(),
						DecisionKind.PROFESSION_RESTRICTED_SKILL, profession.getRestrictedSkillChoices()))
				|| this.isSkillRestrictedByPerk(skill.getId());
	}

	/**
	 * Same limitation as {@link #isSkillRestricted(Skill)}, for
	 * {@link SkillType#COMMON}.
	 */
	public boolean isSkillCommon(Skill skill) throws InvalidXmlElementException {
		final Profession profession = getProfession();
		return skill.getSkillType() == SkillType.COMMON
				|| this.isSkillGrantedByAnyTraining(skill.getId(), this::getTrainingCommonSkills)
				|| this.isSkillCommonByRace(skill.getId())
				|| (profession != null && profession.isCommonSkill(skill.getId()))
				|| (profession != null && this.isSkillGrantedByProfessionChoice(skill.getId(),
						DecisionKind.PROFESSION_COMMON_SKILL, profession.getCommonSkillChoices()))
				|| this.isSkillCommonByPerk(skill.getId());
	}

	/**
	 * Same limitation as {@link #isSkillRestricted(Skill)}, for
	 * {@link SkillType#PROFESSIONAL}.
	 */
	public boolean isSkillProfessional(Skill skill) throws InvalidXmlElementException {
		final Profession profession = getProfession();
		return skill.getSkillType() == SkillType.PROFESSIONAL
				|| this.isSkillGrantedByAnyTraining(skill.getId(), this::getTrainingProfessionalSkills)
				|| (profession != null && profession.isProfessionalSkill(skill.getId()))
				|| (profession != null && this.isSkillGrantedByProfessionChoice(skill.getId(),
						DecisionKind.PROFESSION_PROFESSIONAL_SKILL, profession.getProfessionalSkillChoices()));
	}

	public boolean isFirearmsAllowed() {
		return this.firearmsAllowed;
	}

	/**
	 * Whether the character may use firearms, and (once toggled off and back on) which weapon categories
	 * get a cost tier. Turning the option off also wipes what firearms had bought, and turning it back on
	 * hands the free cost tiers to the weapon categories that have none yet, both only once the character
	 * has decided at least one weapon cost tier, matching the legacy {@code
	 * CharacterPlayer#setFirearmsAllowed(boolean)} (which guards both on {@code
	 * ProfessionDecisions#isWeaponCostDecided()}, i.e. on any tier being assigned).
	 */
	public void setFirearmsAllowed(boolean firearmsAllowed) throws InvalidXmlElementException {
		this.firearmsAllowed = firearmsAllowed;
		if (!this.isAnyWeaponCategoryCostTierAssigned()) {
			return;
		}
		final LevelUp level = this.getCurrentLevel();
		if (firearmsAllowed) {
			for (final String weaponCategoryId : this.getWeaponCategoryIds()) {
				if (this.getAssignedWeaponCategoryCostTier(weaponCategoryId) == null) {
					this.assignAvailableWeaponCategoryCostTier(this.firstUnassignedWeaponCostTierIndex(),
							weaponCategoryId);
				}
			}
			return;
		}
		for (final String weaponCategoryId : this.getWeaponCategoryIds()) {
			if (!this.isFirearmCategoryId(weaponCategoryId)) {
				continue;
			}
			this.resetWeaponCategoryCostTier(weaponCategoryId);
			level.setCategoryRanks(weaponCategoryId, 0);
			// The legacy's "noimporta" categories carry no skills of their own (the weapon models are
			// loaded from the weapons file), so this loop is a no-op there too, just as it was there.
			for (final String skillId : RulesCatalog.getInstance().getCategory(weaponCategoryId).getSkills()) {
				level.setSkillRanks(skillId, 0, this.isSpellSkill(skillId));
			}
		}
		// extendCategoryCost(false) removed the two most expensive tiers whichever category held them.
		final Profession profession = this.getProfession();
		final int dataTierCount = profession == null ? 0 : profession.getWeaponCategoryCostTiers().size();
		for (int index = this.getWeaponCategoryCostTierCount(); index < dataTierCount + FIREARMS_EXTRA_COST_TIERS; index++) {
			this.decisions.remove(weaponCostTierKey(index));
		}
	}

	/** Whether the selected profession has at least one of its weapon cost tiers assigned (see {@link #assignWeaponCategoryCostTier}). */
	private boolean isAnyWeaponCategoryCostTierAssigned() throws InvalidXmlElementException {
		for (int i = 0; i < this.getWeaponCategoryCostTierCount(); i++) {
			if (this.isWeaponCategoryCostTierAssigned(i)) {
				return true;
			}
		}
		return false;
	}

	/** The cheapest tier index still free for another weapon category, or -1 when they are all assigned. */
	private int firstUnassignedWeaponCostTierIndex() throws InvalidXmlElementException {
		for (int i = 0; i < this.getWeaponCategoryCostTierCount(); i++) {
			if (!this.isWeaponCategoryCostTierAssigned(i)) {
				return i;
			}
		}
		return -1;
	}

	/** Frees the cost tier assigned to {@code weaponCategoryId} (see {@link #assignWeaponCategoryCostTier}). */
	private void resetWeaponCategoryCostTier(String weaponCategoryId) throws InvalidXmlElementException {
		for (int i = 0; i < this.getWeaponCategoryCostTierCount(); i++) {
			if (weaponCategoryId.equals(this.decisions.getSelectedOption(weaponCostTierKey(i)))) {
				this.decisions.remove(weaponCostTierKey(i));
			}
		}
	}

	/**
	 * The weapon cost tiers this character actually has: its profession's own tiers (cheapest first, see
	 * {@link #assignWeaponCategoryCostTier}) plus {@link #FIREARMS_EXTRA_COST_TIERS} more while firearms are
	 * allowed, so that a character with 9 weapon categories can have a tier for each of them.
	 */
	public int getWeaponCategoryCostTierCount() throws InvalidXmlElementException {
		final Profession profession = this.getProfession();
		return profession == null ? 0
				: profession.getWeaponCategoryCostTiers().size() + (this.isFirearmsAllowed() ? FIREARMS_EXTRA_COST_TIERS : 0);
	}

	/**
	 * The {@code tierIndex}-th weapon cost tier of this character (see {@link #getWeaponCategoryCostTierCount}),
	 * the extra ones being copies of the profession's most expensive tier, or {@code null} when there is no such
	 * tier (no profession selected, or an index out of range).
	 */
	private ProfessionWeaponCostTier getWeaponCategoryCostTier(int tierIndex) throws InvalidXmlElementException {
		final Profession profession = this.getProfession();
		if (profession == null || tierIndex < 0 || tierIndex >= this.getWeaponCategoryCostTierCount()) {
			return null;
		}
		final List<ProfessionWeaponCostTier> tiers = profession.getWeaponCategoryCostTiers();
		if (tierIndex < tiers.size()) {
			return tiers.get(tierIndex);
		}
		return new ProfessionWeaponCostTier(tiers.get(tiers.size() - 1).getRankCosts());
	}

	public boolean isChiPowersAllowed() {
		return this.chiPowersAllowed;
	}

	public void setChiPowersAllowed(boolean chiPowersAllowed) {
		this.chiPowersAllowed = chiPowersAllowed;
	}

	public boolean isOtherRealmTrainingSpellsAllowed() {
		return this.otherRealmTrainingSpellsAllowed;
	}

	public void setOtherRealmTrainingSpellsAllowed(boolean otherRealmTrainingSpellsAllowed) {
		this.otherRealmTrainingSpellsAllowed = otherRealmTrainingSpellsAllowed;
	}

	public boolean isMagicAllowed() {
		return this.magicAllowed;
	}

	public void setMagicAllowed(boolean magicAllowed) {
		this.magicAllowed = magicAllowed;
	}

	/** Whether bought-and-worthwhile skills are offered as favourites (see {@link #getFavouriteSkillIds()}). */
	public boolean isRecommendedFavouriteSkillsIncluded() {
		return this.recommendedFavouriteSkillsIncluded;
	}

	public void setRecommendedFavouriteSkillsIncluded(boolean recommendedFavouriteSkillsIncluded) {
		this.recommendedFavouriteSkillsIncluded = recommendedFavouriteSkillsIncluded;
	}

	/**
	 * Whether the PDF sheet writes values in the handwritten font (see {@link #handWritingFont}).
	 */
	public boolean isHandWritingFont() {
		return handWritingFont;
	}

	public void setHandWritingFont(boolean handWritingFont) {
		this.handWritingFont = handWritingFont;
	}

	/**
	 * Whether the PDF sheet lists the skills globally sorted by name (see {@link #sortPdfSkills}).
	 */
	public boolean isSortPdfSkills() {
		return sortPdfSkills;
	}

	public void setSortPdfSkills(boolean sortPdfSkills) {
		this.sortPdfSkills = sortPdfSkills;
	}

	public boolean isPerksCostBackgroundPoints() {
		return this.perksCostBackgroundPoints;
	}

	public void setPerksCostBackgroundPoints(boolean perksCostBackgroundPoints) {
		this.perksCostBackgroundPoints = perksCostBackgroundPoints;
	}

	public int getCategoryMaxCost() {
		return this.categoryMaxCost;
	}

	/**
	 * Sets the maximum category development cost that remains visible/eligible, matching the legacy
	 * options range.
	 *
	 * @throws IllegalArgumentException when outside the legacy range of 5 through 999
	 */
	public void setCategoryMaxCost(int categoryMaxCost) {
		if (categoryMaxCost < 5 || categoryMaxCost > 999) {
			throw new IllegalArgumentException("Category max cost must be between 5 and 999: " + categoryMaxCost);
		}
		this.categoryMaxCost = categoryMaxCost;
	}

	/**
	 * Whether {@code skill} is hidden by one of the character's own option toggles (see this class'
	 * fields' own javadoc), matching the legacy {@code CharacterPlayer#isSkillDisabled} (the "some
	 * skills enable other skills that are disabled by default" half of that method is {@link
	 * #isSkillEnabled(Skill)} instead, already wired separately).
	 */
	public boolean isSkillDisabledByOptions(Skill skill) {
		if (skill.getSkillGroup() == SkillGroup.CHI && !this.isChiPowersAllowed()) {
			return true;
		}
		return skill.getSkillGroup() == SkillGroup.FIREARM && !this.isFirearmsAllowed();
	}

	/**
	 * The multiplier applied to a skill's bought ranks to get its "real ranks"
	 * (used for skill bonus purposes, as opposed to category-bonus purposes):
	 * restricted skills count for half, professional skills for triple, common
	 * skills for double, and a generalized skill counts fully only if it is also
	 * common or professional (half otherwise); standard skills count for their full
	 * value.
	 */
	public double getSkillRankMultiplier(Skill skill) throws InvalidXmlElementException {
		if (this.isSkillRestricted(skill)) {
			return 0.5;
		}
		final boolean common = this.isSkillCommon(skill);
		final boolean professional = this.isSkillProfessional(skill);
		if (this.isSkillGeneralized(skill.getId())) {
			return common || professional ? 1 : 0.5;
		}
		if (professional) {
			return 3;
		}
		if (common) {
			return 2;
		}
		return 1;
	}

	/**
	 * A skill's "real ranks": its bought ranks (see
	 * {@link #getSkillTotalRanks(String)}) times {@link #getSkillRankMultiplier}.
	 */
	public int getSkillRealRanks(Skill skill) throws InvalidXmlElementException {
		return (int) (this.getSkillTotalRanks(skill.getId()) * this.getSkillRankMultiplier(skill));
	}

	/** Specialized ranks are doubled with category ranks, otherwise multiplied by 1.5. */
	public int getSpecializedSkillRanks(Skill skill) {
		final int ranks = this.getSkillTotalRanks(skill.getId());
		return this.getCategoryTotalRanks(skill.getCategoryId()) > 0 ? ranks * 2 : (int) (ranks * 1.5);
	}

	/**
	 * Total bonus for a specialization, replacing normal rank progression with specialized ranks.
	 *
	 * <p>
	 * The normal rank value is removed with the very same ranks {@link
	 * #getSkillDevelopmentBonus(Category, String)} added it with, so only the flat bonuses, the item
	 * bonuses and the specialized rank value survive.
	 * </p>
	 */
	public Integer getSpecializedSkillTotalBonus(Category category, String skillId) throws InvalidXmlElementException {
		final Skill skill = this.resolveSkillOrNull(skillId);
		if (skill == null) {
			return this.getSkillTotalBonus(category, skillId);
		}
		final int normalRankBonus = this.getSkillRankValue(category, this.getSkillRealRanks(skill));
		final Integer specializedRankBonus = this.getSkillRankValue(category, this.getSpecializedSkillRanks(skill));
		return this.getSkillTotalBonus(category, skillId) - normalRankBonus + specializedRankBonus;
	}

	public List<SelectedPerk> getSelectedPerks() {
		return this.selectedPerks;
	}

	public boolean isPerkSelected(String perkId) {
		return this.findSelectedPerk(perkId) != null;
	}

	/**
	 * Whether {@code perkId} is available to the selected race/profession (its "Permitido" column),
	 * matching the legacy {@code Perk#isPerkAllowed(String, String)} exactly: available to everyone
	 * if it names no race/profession at all, otherwise available if either the selected race or the
	 * selected profession is one of the ones it names (not enforced by {@link #addPerk(String)},
	 * same as every other "is this selection allowed" query in this class - consuming code decides
	 * whether to act on it).
	 */
	public boolean isPerkAllowedForCharacter(String perkId) throws InvalidXmlElementException {
		final Perk perk = RulesCatalog.getInstance().getPerk(perkId);
		if (perk.isAvailableToEveryone()) {
			return true;
		}
		final Race race = this.tryGetSelectedRace();
		if (race != null && perk.getAvailableToRaceIds().contains(race.getId())) {
			return true;
		}
		final Profession profession = this.tryGetSelectedProfession();
		return profession != null && perk.getAvailableToProfessionIds().contains(profession.getId());
	}

	/** {@link #getRace()} without the checked exception, {@code null} on failure; see {@link #tryGetSelectedProfession()}. */
	private Race tryGetSelectedRace() {
		try {
			return this.getRace();
		} catch (final InvalidXmlElementException e) {
			return null;
		}
	}

	/** Selects {@code perkId}, if it was not already selected. */
	public void addPerk(String perkId) {
		if (!this.isPerkSelected(perkId)) {
			this.selectedPerks.add(new SelectedPerk(perkId));
		}
	}

	/**
	 * Selects a perk only when its race/profession restrictions allow it. This leaves {@link
	 * #addPerk(String)} available for restoring persisted legacy characters, whose selections may
	 * predate the currently enabled rule modules.
	 */
	public boolean addAllowedPerk(String perkId) throws InvalidXmlElementException {
		if (this.isPerkSelected(perkId) || !this.isPerkAllowedForCharacter(perkId)) {
			return false;
		}
		this.selectedPerks.add(new SelectedPerk(perkId));
		return true;
	}

	/**
	 * Every perk the character may currently select, ordered by id. The list excludes already selected
	 * perks, race/profession-restricted perks, and perks that would exceed either remaining point
	 * budget. Weaknesses remain selectable because they cost no points directly.
	 */
	public List<String> getAvailablePerkIds() throws InvalidXmlElementException {
		final List<String> available = new ArrayList<>();
		for (final Perk perk : RulesCatalog.getInstance().getPerks()) {
			if (!this.isPerkSelected(perk.getId()) && this.isPerkAllowedForCharacter(perk.getId())
					&& this.canAffordPerk(perk)) {
				available.add(perk.getId());
			}
		}
		available.sort(String::compareTo);
		return available;
	}

	/**
	 * Selects a perk only when it is currently present in {@link #getAvailablePerkIds()}, including
	 * the remaining race perk-point and (when enabled) background-point budgets. The lower-level
	 * {@link #addAllowedPerk(String)} remains useful when a caller deliberately manages those budgets
	 * independently.
	 */
	public boolean addAvailablePerk(String perkId) throws InvalidXmlElementException {
		if (!this.getAvailablePerkIds().contains(perkId)) {
			return false;
		}
		this.selectedPerks.add(new SelectedPerk(perkId));
		return true;
	}

	private boolean canAffordPerk(Perk perk) throws InvalidXmlElementException {
		if (perk.isWeakness()) {
			return true;
		}
		final Integer remainingPerksPoints = this.getRemainingPerksPoints();
		if (remainingPerksPoints == null || (perk.getCost() != null && perk.getCost() > remainingPerksPoints)) {
			return false;
		}
		return !this.perksCostBackgroundPoints
				|| perk.getGrade().getBackgroundCost(null, false) <= this.getRemainingBackgroundPoints();
	}

	/**
	 * Unselects a player-selected perk and its paired weakness. Randomly selected perks are retained,
	 * matching the legacy rule that random character generation choices cannot be removed by players.
	 */
	public void removePerk(String perkId) {
		this.selectedPerks.removeIf(selectedPerk -> selectedPerk.getPerkId().equals(perkId) && !selectedPerk.isRandom());
	}

	/**
	 * Total race-derived perk points ({@code null} without a race), matching the legacy
	 * {@code Race#getPerksPoints()} calculation.
	 */
	public Integer getRacePerksPoints() throws InvalidXmlElementException {
		final Race race = this.getRace();
		return race == null ? null : new RacePerkPointsCalculator(race).getPerkPoints();
	}

	/** Perk points left after subtracting the raw costs of all selected perks and weaknesses. */
	public Integer getRemainingPerksPoints() throws InvalidXmlElementException {
		final Integer racePerksPoints = this.getRacePerksPoints();
		return racePerksPoints == null ? null : racePerksPoints - this.getSpentPerksPoints();
	}

	/**
	 * Background points the already-selected perks cost, summed from their raw {@link Perk#getCost()}
	 * values (negative for weaknesses), matching the legacy {@code CharacterPlayer#getSpentPerksPoints()}.
	 * A selected perk whose id no enabled module resolves is skipped.
	 */
	public int getSpentPerksPoints() throws InvalidXmlElementException {
		int spent = 0;
		for (final SelectedPerk selectedPerk : this.selectedPerks) {
			final Perk perk;
			try {
				perk = RulesCatalog.getInstance().getPerk(selectedPerk.getPerkId());
			} catch (final InvalidXmlElementException e) {
				continue;
			}
			spent += perk.getCost() == null ? 0 : perk.getCost();
		}
		return spent;
	}

	/**
	 * Whether one of the character's selected perks is a "stacking sibling" of {@code perk} (shares
	 * its basic name), matching the legacy {@code Perk#getNameBasic()}/{@code
	 * PerkProbability#hasAlreadySimilarPerk()}: taking a perk excludes any other version of the same
	 * family (e.g. "Bonificación a Agilidad (Máximo)" vs "…(Menor)").
	 */
	public boolean hasSimilarPerk(Perk perk) throws InvalidXmlElementException {
		final String nameBasic = getPerkNameBasic(perk);
		if (nameBasic == null) {
			return false;
		}
		for (final SelectedPerk selectedPerk : this.selectedPerks) {
			final Perk selected;
			try {
				selected = RulesCatalog.getInstance().getPerk(selectedPerk.getPerkId());
			} catch (final InvalidXmlElementException e) {
				continue;
			}
			if (nameBasic.equals(getPerkNameBasic(selected))) {
				return true;
			}
		}
		return false;
	}

	/** The legacy {@code Perk#getNameBasic()}: the Spanish display name up to the first "{@code (}", trimmed. */
	public String getPerkNameBasic(Perk perk) {
		if (perk.getName() == null || perk.getName().getSpanish() == null) {
			return null;
		}
		final String spanishName = perk.getName().getSpanish();
		final int parenthesis = spanishName.indexOf('(');
		return parenthesis < 0 ? spanishName : spanishName.substring(0, parenthesis).trim();
	}

	/**
	 * Whether {@code category} is a good target for a perk's fixed bonus, matching the legacy {@code
	 * CharacterPlayer#isCategoryInteresting(Category)}: its option is enabled, and (for non-wizards)
	 * it is not a spell-list category, and the character already has ranks or bonus in it, and its
	 * first-rank development cost stays under {@link #MAX_REASONABLE_COST}.
	 */
	public boolean isCategoryInteresting(Category category) throws InvalidXmlElementException {
		if (!this.isCategoryEnabledByOptions(category)) {
			return false;
		}
		if (!this.isWizard() && isSpellListCategory(category.getId())) {
			return false;
		}
		final int ranks = this.getCategoryTotalRanks(category.getId());
		final int bonus = this.getCategoryTotalBonus(category);
		// The legacy code required strictly positive values, so negative profession bonuses (the
		// weight penalties of some professions) do not make a category interesting.
		if (ranks <= 0 && bonus <= 0) {
			return false;
		}
		final Integer cost = this.getCategoryDevelopmentCost(category.getId(), 0);
		return cost != null && cost < MAX_REASONABLE_COST;
	}

	/** Whether {@code skill} already gives the character bonuses, enough for a perk's fixed bonus to matter (the legacy {@code isSkillInteresting}). */
	public boolean isSkillInteresting(Skill skill) throws InvalidXmlElementException {
		return this.getSkillTotalRanks(skill.getId()) > 0 || this.getSkillTotalBonus(skill) > 0;
	}

	/**
	 * Whether a category's option is currently enabled, a faithful port of the legacy {@code
	 * CharacterPlayer#isCategoryOptionEnabled(Category)}, rule for rule: a weapon category only needs
	 * {@link #isFirearmsAllowed()} (weapons are allowed even when their cost is not set, so the
	 * remaining rules are not applied to them), a category of other-realm training lists needs {@link
	 * #isOtherRealmTrainingSpellsAllowed()}, a category whose first rank would cost more than {@link
	 * #getCategoryMaxCost()} is useless, and a spell list needs {@link #isMagicAllowed()}. The legacy
	 * read that cost limit from its global {@code Config}; NG stores it with the character for an
	 * Android front-end to configure and persists it with the character.
	 */
	public boolean isCategoryEnabledByOptions(Category category) throws InvalidXmlElementException {
		return isCategoryEnabledByOptions(category, this.isMagicAllowed());
	}

	/**
	 * The legacy {@code CharacterPlayer#isCategoryUseful}, the check the combined sheet used when
	 * the magic option did not gate every spell list yet: identical to
	 * {@link #isCategoryEnabledByOptions(Category)} but with magic always allowed, so a character
	 * who never switched magic on still lists every spell-list row its profession can develop,
	 * exactly as the era's sheet did (the legacy read a global configuration that was enabled for
	 * the exported sheets).
	 */
	public boolean isCategoryUseful(Category category) throws InvalidXmlElementException {
		return isCategoryEnabledByOptions(category, true);
	}

	private boolean isCategoryEnabledByOptions(Category category, boolean magicAllowed) throws InvalidXmlElementException {
		if (this.isWeaponCategoryId(category.getId())) {
			return !(this.isFirearmCategoryId(category.getId()) && !this.isFirearmsAllowed());
		}
		// The twelve "Listas ... de Hechizos" rows of a profession's "DESARROLLO DE HECHIZOS" section
		// are synthetic categories in the legacy model (one per MagicListType, see
		// MagicListType#getCategoryId), where the same per-rank rules applied: an other-realm training
		// list needs that option, a list type without a cost row for the profession (e.g. the Triad
		// for a Lord del Caos) or with a first rank costing more than this.categoryMaxCost (the 80-point
		// "Listas Básicas de Otros Reinos") is not bought, and a magic-user option gates them all.
		final MagicListType listType = MagicListType.fromCategoryId(category.getId());
		if (listType != null) {
			if (listType == MagicListType.OTHER_REALM_TRAINING && !this.isOtherRealmTrainingSpellsAllowed()) {
				return false;
			}
			if (this.firstRankListCost(listType) > this.categoryMaxCost) {
				return false;
			}
			return magicAllowed;
		}
		if (isSpellListCategory(category.getId()) && !this.isOtherRealmTrainingSpellsAllowed()
				&& this.classifySpellList(category.getId()) == MagicListType.OTHER_REALM_TRAINING) {
			return false;
		}
		final Integer cost = this.getCategoryDevelopmentCost(category.getId(), 0);
		if (cost != null && cost > this.categoryMaxCost) {
			return false;
		}
		return !isSpellListCategory(category.getId()) || magicAllowed;
	}

	/**
	 * The cost of the first rank of a list of {@code listType} for this character's profession: the
	 * legacy {@code getNewRankCost(category, 0, 0)} of the synthetic "Listas ... de Hechizos"
	 * category, i.e. the unbounded {@code INVALID_COST} (200) sentinel of the legacy application when
	 * no profession is selected or it has no cost row for the type.
	 */
	private int firstRankListCost(MagicListType listType) throws InvalidXmlElementException {
		final Profession profession = this.getProfession();
		if (profession == null) {
			return INVALID_COST;
		}
		final ProfessionMagicCost cost = profession.getMagicCost(listType, 0);
		if (cost == null || cost.getRankCosts().isEmpty()) {
			return INVALID_COST;
		}
		return cost.getRankCosts().get(0);
	}

	private boolean isFirearmCategoryId(String categoryId) {
		return categoryId.startsWith("weaponsFirearm");
	}

	/** Whether {@code categoryId} names a spell list (see {@link RulesCatalog#getSpellList(String)}). */
	public boolean isSpellListCategory(String categoryId) throws InvalidXmlElementException {
		try {
			return RulesCatalog.getInstance().getSpellList(categoryId) != null;
		} catch (final InvalidXmlElementException e) {
			return false;
		}
	}

	/**
	 * Pairs an already-selected perk with a weakness, discounting the perk's
	 * background points cost.
	 */
	public void setWeakness(String perkId, String weaknessPerkId) {
		final SelectedPerk selectedPerk = this.findSelectedPerk(perkId);
		if (selectedPerk != null) {
			selectedPerk.setWeaknessId(weaknessPerkId);
		}
	}

	public boolean hasWeakness(String perkId) {
		final SelectedPerk selectedPerk = this.findSelectedPerk(perkId);
		return selectedPerk != null && selectedPerk.getWeaknessId() != null;
	}

	/**
	 * Weaknesses eligible to offset {@code perkId}, ordered by id. The legacy selector offered only a
	 * weakness with the same grade or one grade lower, and excluded weaknesses already selected either
	 * directly or as another perk's paired weakness.
	 */
	public List<String> getAvailableWeaknessIds(String perkId) throws InvalidXmlElementException {
		final SelectedPerk selectedPerk = this.findSelectedPerk(perkId);
		if (selectedPerk == null || selectedPerk.getWeaknessId() != null) {
			return List.of();
		}
		final Perk perk = RulesCatalog.getInstance().getPerk(perkId);
		final List<String> available = new ArrayList<>();
		for (final Perk weakness : RulesCatalog.getInstance().getPerks()) {
			if (weakness.isWeakness() && this.isEligibleWeakness(perk, weakness)) {
				available.add(weakness.getId());
			}
		}
		available.sort(String::compareTo);
		return available;
	}

	private boolean isEligibleWeakness(Perk perk, Perk weakness) {
		final int gradeDifference = perk.getGrade().getLevel() - weakness.getGrade().getLevel();
		return gradeDifference >= 0 && gradeDifference <= 1 && !this.isPerkSelected(weakness.getId())
				&& this.selectedPerks.stream().noneMatch(selected -> weakness.getId().equals(selected.getWeaknessId()));
	}

	/** Pairs an eligible weakness with a selected perk, returning whether the pairing was applied. */
	public boolean addWeakness(String perkId, String weaknessPerkId) throws InvalidXmlElementException {
		if (!this.getAvailableWeaknessIds(perkId).contains(weaknessPerkId)) {
			return false;
		}
		this.findSelectedPerk(perkId).setWeaknessId(weaknessPerkId);
		return true;
	}

	/** Removes {@code weaknessPerkId} from whichever selected perk it is paired with. */
	public boolean removeWeakness(String weaknessPerkId) {
		for (final SelectedPerk selectedPerk : this.selectedPerks) {
			if (weaknessPerkId.equals(selectedPerk.getWeaknessId())) {
				selectedPerk.setWeaknessId(null);
				return true;
			}
		}
		return false;
	}

	/**
	 * Marks an already-selected perk as chosen by random character generation (not
	 * player-removable).
	 */
	public void setPerkAsRandom(String perkId, boolean random) {
		final SelectedPerk selectedPerk = this.findSelectedPerk(perkId);
		if (selectedPerk != null) {
			selectedPerk.setRandom(random);
		}
	}

	public boolean isPerkRandom(String perkId) {
		final SelectedPerk selectedPerk = this.findSelectedPerk(perkId);
		return selectedPerk != null && selectedPerk.isRandom();
	}

	private SelectedPerk findSelectedPerk(String perkId) {
		for (final SelectedPerk selectedPerk : this.selectedPerks) {
			if (selectedPerk.getPerkId().equals(perkId)) {
				return selectedPerk;
			}
		}
		return null;
	}

	/**
	 * Total background points spent on every selected perk so far, discounted by
	 * any weakness paired with each one and by whether it was chosen at random (see
	 * {@link PerkGrade#getBackgroundCost}). A perk that is itself a weakness
	 * ({@link Perk#isWeakness()}) costs nothing here, matching the legacy rule (its
	 * raw negative cost is accounted for in the separate race-derived perk-point budget).
	 */
	public int getPerksBackgroundPointsCost() throws InvalidXmlElementException {
		if (!this.perksCostBackgroundPoints) {
			return 0;
		}
		int cost = 0;
		for (final SelectedPerk selectedPerk : this.selectedPerks) {
			final Perk perk = RulesCatalog.getInstance().getPerk(selectedPerk.getPerkId());
			if (perk.isWeakness()) {
				continue;
			}
			final Perk weakness = selectedPerk.getWeaknessId() == null
					? null
					: RulesCatalog.getInstance().getPerk(selectedPerk.getWeaknessId());
			cost += perk.getGrade().getBackgroundCost(weakness == null ? null : weakness.getGrade(),
					selectedPerk.isRandom());
		}
		return cost;
	}

	/**
	 * The character's own development point budget per level (the average of the temporal value of
	 * 5 characteristics: Agility, Constitution, Memory, Reasoning and Self Discipline), matching the
	 * legacy {@code CharacterPlayer#getTotalDevelopmentPoints()} exactly. Not to be confused with
	 * {@link #getRemainingBackgroundPoints()}, a completely separate, one-off pool spent on perks/
	 * extra starting skills instead of skill/category ranks.
	 */
	public Integer getTotalDevelopmentPoints() {
		int total = 0;
		total += this.getCharacteristicTemporalValue(CharacteristicAbbreviation.AGILITY);
		total += this.getCharacteristicTemporalValue(CharacteristicAbbreviation.CONSTITUTION);
		total += this.getCharacteristicTemporalValue(CharacteristicAbbreviation.MEMORY);
		total += this.getCharacteristicTemporalValue(CharacteristicAbbreviation.REASONING);
		total += this.getCharacteristicTemporalValue(CharacteristicAbbreviation.SELF_DISCIPLINE);
		return total / 5;
	}

	/**
	 * {@link #getTotalDevelopmentPoints()} minus every development point spent so far at the current
	 * level (see {@link #getSpentDevelopmentPoints()}), matching the legacy {@code
	 * CharacterPlayer#getRemainingDevelopmentPoints()} exactly (a fresh {@link #getTotalDevelopmentPoints()}
	 * budget every level, not accumulated across levels).
	 */
	public Integer getRemainingDevelopmentPoints() throws InvalidXmlElementException {
		return this.getTotalDevelopmentPoints() - this.getSpentDevelopmentPoints();
	}

	/**
	 * Every development point spent so far at the current level (see {@link #getCurrentLevel()}):
	 * every category rank, every skill rank, and every training taken this level, each at its own
	 * per-rank cost (see {@link #getCategoryDevelopmentCost}/{@link #getTrainingDevelopmentCost}),
	 * matching the legacy {@code CharacterPlayer#getSpentDevelopmentPoints()} exactly.
	 *
	 */
	public Integer getSpentDevelopmentPoints() throws InvalidXmlElementException {
		return this.getSpentDevelopmentPointsAtLevelIndex(this.levels.size());
	}

	/**
	 * Every development point spent in the first {@code level} levels (1-based, inclusive), i.e. the
	 * cumulative spend accumulated by that level: every level's category ranks, skill ranks, and
	 * trainings, each at its per-rank cost at the time (a spell list's ranks are priced at the ranks
	 * the list had by the end of the previous level, exactly like {@link #getSpentDevelopmentPoints}
	 * prices its current level). Unlike {@link #getSpentDevelopmentPoints}, this folds in every level
	 * up to {@code level} instead of only the current one.
	 *
	 * @throws IllegalArgumentException if {@code level} is not a real level.
	 */
	public Integer getSpentDevelopmentPointsAtLevel(int level) throws InvalidXmlElementException {
		if (level < 1 || level > this.levels.size()) {
			throw new IllegalArgumentException(
					"There is no level " + level + " on a " + this.levels.size() + "-level character.");
		}
		int total = 0;
		for (int i = 1; i <= level; i++) {
			total += this.getSpentDevelopmentPointsAtLevelIndex(i);
		}
		return total;
	}

	private Integer getSpentDevelopmentPointsAtLevelIndex(int level) throws InvalidXmlElementException {
		if (level < 1 || level > this.levels.size()) {
			throw new IllegalArgumentException(
					"There is no level " + level + " on a " + this.levels.size() + "-level character.");
		}
		final LevelUp levelUp = this.levels.get(level - 1);
		int total = 0;
		for (final String categoryId : levelUp.getCategoriesWithRanks()) {
			final int ranksThisLevel = Math.max(0, levelUp.getCategoryRanks(categoryId)
					- levelUp.getDevelopmentPointExemptCategoryRanks(categoryId));
			for (int i = 0; i < ranksThisLevel; i++) {
				final Integer cost = this.getCategoryDevelopmentCost(categoryId, i);
				if (cost != null) {
					total += cost;
				}
			}
		}
		for (final String skillId : levelUp.getSkillsWithRanks()) {
			final Skill skill = resolveSkillOrNull(skillId);
			if (skill == null) {
				// Ranks granted in a skill id the catalog does not know (migrated data leftovers,
				// e.g. "instintoUrban" instead of "instintoUrbano") cannot be priced: matching the
				// legacy {@code getSpentDevelopmentPointsInSkillsRanks}, they cost nothing and are
				// skipped.
				continue;
			}
			final String categoryId = skill.getCategoryId();
			final int ranksThisLevel = Math.max(0, levelUp.getSkillRanks(skillId)
					- levelUp.getTrainingSkillRanks(skillId)
					- levelUp.getDevelopmentPointExemptSkillRanks(skillId));
			for (int i = 0; i < ranksThisLevel; i++) {
				final Integer cost = this.getCategoryDevelopmentCost(categoryId, i);
				if (cost != null) {
					total += cost;
				}
			}
		}
		for (final String spellListId : levelUp.getSpellListsWithRanks()) {
			final int ranksThisLevel = Math.max(0, levelUp.getSpellListRanks(spellListId)
					- levelUp.getTrainingSpellListRanks(spellListId)
					- levelUp.getDevelopmentPointExemptSpellListRanks(spellListId));
			// The list's ranks bought before this level (level 1 has only hobby ranks
			// to count), matching how {@link getSpentDevelopmentPoints} priced its
			// current level via the total minus what this level itself bought.
			final int ranksBeforeThisLevel = level == 1
					? this.getHobbySpellListRank(spellListId)
					: this.getSpellListTotalRanksAtLevel(spellListId, level - 1);
			for (int i = 0; i < ranksThisLevel; i++) {
				final Integer cost = this.getSpellListDevelopmentCost(spellListId, ranksBeforeThisLevel + i, i);
				if (cost != null) {
					total += cost;
				}
			}
		}
		for (final String trainingId : levelUp.getTrainings()) {
			final Integer cost = this.getTrainingDevelopmentCost(trainingId);
			if (cost != null) {
				total += cost;
			}
		}
		return total;
	}

	/** The {@code Skill} for {@code skillId}, or {@code null} when the catalog does not know it. */
	private Skill resolveSkillOrNull(String skillId) {
		try {
			final Skill resolved = RulesCatalog.getInstance().getSkill(skillId);
			if (resolved != null) {
				return resolved;
			}
		} catch (final InvalidXmlElementException e) {
			// Not in the catalog: it may be one of the synthetic sheet skills below.
		}
		return regionalLanguageSkill(skillId);
	}

	/**
	 * Background points left to spend: the race's total
	 * ({@link Race#getBackgroundPoints()}, 0 without a race selected) minus what
	 * {@link Background} and the selected perks have spent so far.
	 */
	public int getRemainingBackgroundPoints() throws InvalidXmlElementException {
		final Race race = this.getRace();
		final int totalBackgroundPoints = race == null || race.getBackgroundPoints() == null
				? 0
				: race.getBackgroundPoints();
		return totalBackgroundPoints - this.background.getSpentBackgroundPoints() - this.getPerksBackgroundPointsCost();
	}

	/**
	 * Resolves one of the selected profession's realm-of-magic grants: for a fixed
	 * grant, {@code
	 * selectedRealm} is ignored and its single realm is used; for a hybrid choice
	 * (e.g. "Esencia/Canalización"), {@code selectedRealm} must be one of
	 * {@link RealmOfMagicGrant#getOptions()}.
	 *
	 * @param realmKey
	 *            the structured id of this specific grant for this character
	 *            (e.g.
	 *            {@code DecisionKey.characterWide(PROFESSION_REALM, "sorcerer", 0)})
	 *            — a profession's realms are decided once, at creation.
	 * @param grant
	 *            the realm grant to resolve.
	 * @param selectedRealm
	 *            the realm to use if {@code grant} offers a choice and {@code realmKey}
	 *            has not been decided yet; ignored otherwise.
	 */
	public RealmOfMagic applyMagicRealmChoice(DecisionKey realmKey, RealmOfMagicGrant grant, RealmOfMagic selectedRealm) {
		final List<String> offeredRealms = new ArrayList<>();
		for (final RealmOfMagic realm : grant.getOptions()) {
			offeredRealms.add(realm.name());
		}
		final String selectedOption = selectedRealm == null ? null : selectedRealm.name();
		final Decision decision = this.decideOrReuse(realmKey,
				() -> grant.isChoice()
						? Decision.select(offeredRealms, selectedOption)
						: Decision.fixed(offeredRealms));
		return RealmOfMagic.valueOf(decision.getSelectedOption());
	}

	/**
	 * Resolves every one of the selected profession's realm-of-magic grants (see
	 * {@link #applyMagicRealmChoice}), keying each one's decision as
	 * {@code DecisionKey.characterWide(PROFESSION_REALM, professionId, <index>)},
	 * and returns every resolved realm: the character is a caster of all of them
	 * at once (as opposed to the alternatives within a single hybrid grant, which
	 * are mutually exclusive). Returns an empty list if no profession is selected.
	 *
	 * @param realmSelections
	 *            the realm to use for each grant (by its index in
	 *            {@link Profession#getMagicRealms()}) that offers a choice and has
	 *            not been decided yet. May be {@code null} if no grant needs a
	 *            fresh selection.
	 */
	public List<RealmOfMagic> applyProfessionMagicRealms(Map<Integer, RealmOfMagic> realmSelections)
			throws InvalidXmlElementException {
		final Profession profession = this.getProfession();
		if (profession == null) {
			return List.of();
		}
		final List<RealmOfMagic> realms = new ArrayList<>();
		final List<RealmOfMagicGrant> grants = profession.getMagicRealms();
		for (int i = 0; i < grants.size(); i++) {
			final RealmOfMagic selectedRealm = realmSelections == null ? null : realmSelections.get(i);
			realms.add(this.applyMagicRealmChoice(
					DecisionKey.characterWide(DecisionKind.PROFESSION_REALM, profession.getId(), i), grants.get(i),
					selectedRealm));
		}
		return realms;
	}

	/** Whether the selected profession can cast spells at all (see {@link Profession#isSpellCaster()}); {@code false} if none is selected. */
	public boolean isSpellCaster() throws InvalidXmlElementException {
		final Profession profession = this.getProfession();
		return profession != null && profession.isSpellCaster();
	}

	/**
	 * The selected profession's {@link MagicListType#BASIC} cost for its very first rank (0-based
	 * index 0), or {@code null} if no profession is selected or it has none defined; the building
	 * block {@link #isPureWizard()}/{@link #isHybridWizard()}/{@link #isSemiWizard()} classify a
	 * profession's casting style from, matching the legacy {@code CharacterPlayer#isPureWizard}'s own
	 * {@code getNewRankCost(getCategory(BASIC_LIST_TAG), 0, 0)} exactly.
	 */
	private Integer getBasicListFirstRankCost() throws InvalidXmlElementException {
		final Profession profession = this.getProfession();
		if (profession == null) {
			return null;
		}
		final ProfessionMagicCost bracket = profession.getMagicCost(MagicListType.BASIC, 0);
		return bracket == null ? null : bracket.getRankCost(0);
	}

	/**
	 * Whether the selected profession is a "pure" spell caster (a single realm, at the cheapest
	 * {@link MagicListType#BASIC} cost tier), matching the legacy {@code
	 * CharacterPlayer#isPureWizard()} exactly.
	 */
	public boolean isPureWizard() throws InvalidXmlElementException {
		return Integer.valueOf(3).equals(this.getBasicListFirstRankCost());
	}

	/**
	 * Whether the selected profession is a "hybrid" spell caster (two realms at once, at the same
	 * cheapest {@link MagicListType#BASIC} cost tier as {@link #isPureWizard()}), matching the legacy
	 * {@code CharacterPlayer#isHybridWizard()} exactly.
	 */
	public boolean isHybridWizard() throws InvalidXmlElementException {
		return Integer.valueOf(3).equals(this.getBasicListFirstRankCost()) && this.getRealmsOfMagic().size() == 2;
	}

	/**
	 * Whether the selected profession is a "semi" spell caster (e.g. a Ranger/Bard-style hybrid class
	 * that pays double for its spells), matching the legacy {@code CharacterPlayer#isSemiWizard()}
	 * exactly.
	 */
	public boolean isSemiWizard() throws InvalidXmlElementException {
		return Integer.valueOf(6).equals(this.getBasicListFirstRankCost());
	}

	/** Whether the selected profession can cast spells at all, matching the legacy {@code CharacterPlayer#isWizard()} exactly. */
	public boolean isWizard() throws InvalidXmlElementException {
		return this.isPureWizard() || this.isHybridWizard() || this.isSemiWizard();
	}

	/**
	 * Whether the selected profession is a non-caster (matching the legacy {@code
	 * CharacterPlayer#isFighter()} exactly: every profession, even a pure fighter, is given a
	 * {@link com.softwaremagico.librodeesher.profession.RealmOfMagicGrant} of every realm - see
	 * {@link Profession#isSpellCaster()}'s javadoc - so a real caster only ever has 1 or 2 realms,
	 * while a non-caster has every one of them (3 or more)).
	 */
	public boolean isFighter() throws InvalidXmlElementException {
		return this.getRealmsOfMagic().size() >= 3;
	}

	/**
	 * Every realm of magic the selected profession grants, already resolved (see {@link
	 * #applyProfessionMagicRealms}); empty if no profession is selected, it is not a spell caster, a
	 * hybrid realm grant has not been resolved yet, or {@link #isMagicAllowed()} is {@code false}
	 * (matching the legacy {@code isCategoryOptionEnabled}'s "Magic can be disabled" check).
	 */
	public List<RealmOfMagic> getRealmsOfMagic() throws InvalidXmlElementException {
		if (!this.isMagicAllowed()) {
			return List.of();
		}
		return resolvedRealmsOfMagic();
	}

	/**
	 * The profession's granted realms with the character's own choices applied, ignoring
	 * {@link #isMagicAllowed()}: the realm-of-magic characteristic bonus is computed from these (the
	 * legacy read its realm set regardless of whether magic was switched on, so a non-caster still
	 * shows the realm's characteristic bonus on the sheet).
	 */
	private List<RealmOfMagic> resolvedRealmsOfMagic() throws InvalidXmlElementException {
		final Profession profession = this.getProfession();
		if (profession == null) {
			return List.of();
		}
		final List<RealmOfMagic> realms = new ArrayList<>();
		final List<RealmOfMagicGrant> grants = profession.getMagicRealms();
		for (int i = 0; i < grants.size(); i++) {
			final String tag = this.decisions.getSelectedOptionFor(DecisionKind.PROFESSION_REALM, profession.getId(), i);
			if (tag != null) {
				realms.add(RealmOfMagic.valueOf(tag));
			}
		}
		return realms;
	}

	/**
	 * Every spell list marked as an "open list" (see {@link MagicSpellList#isOpenList()}) of one of
	 * the character's {@link #getRealmsOfMagic()}: any spell-casting profession of that realm may
	 * freely pick ranks in it (matching the legacy {@code MagicFactory#getOpenLists}).
	 */
	public List<MagicSpellList> getOpenSpellLists() throws InvalidXmlElementException {
		return this.getSpellListsMatching(MagicSpellList::isOpenList);
	}

	/**
	 * Every spell list marked as a "closed list" (see {@link MagicSpellList#isClosedList()}) of one of
	 * the character's {@link #getRealmsOfMagic()}: restricted, must be specifically granted (matching
	 * the legacy {@code MagicFactory#getClosedLists}, which likewise only filtered the lists and
	 * never granted one). The general "spend development points on a spell list" mechanic is
	 * likewise unimplemented in both, see {@link LevelUp#getSpellRankMultiplier}.
	 */
	public List<MagicSpellList> getClosedSpellLists() throws InvalidXmlElementException {
		return this.getSpellListsMatching(MagicSpellList::isClosedList);
	}

	/**
	 * Every spell list of one of the character's {@link #getRealmsOfMagic()} directly owned by the
	 * selected profession, or by the character's own elementalist training if any (its "basic lists";
	 * matching the legacy {@code MagicFactory#getListOfProfession}/{@code
	 * MagicSpellLists#orderSpellListsByCategory}'s own {@code elementalistList} addition to {@code
	 * basicSpells}); when {@link #setDarkSpellsAsBasicListsAllowed(boolean)} is set, the realm's dark
	 * lists ({@link MagicSpellList#isDarkList()}) are classified as basic too. Empty if no profession
	 * is selected and the character has no elementalist training either.
	 */
	public List<MagicSpellList> getBasicSpellLists() throws InvalidXmlElementException {
		final Profession profession = this.getProfession();
		final String ownProfessionId = profession == null ? null : profession.getId();
		final String ownElementalistTrainingId = this.getElementalistTrainingId();
		if (ownProfessionId == null && ownElementalistTrainingId == null) {
			return List.of();
		}
		return this.getSpellListsMatching(list -> list.getOwners().contains(ownProfessionId)
				|| list.getOwners().contains(ownElementalistTrainingId)
				|| (this.darkSpellsAsBasicListsAllowed && list.isDarkList()));
	}

	/**
	 * Every spell list of one of the character's {@link #getRealmsOfMagic()} directly owned by one of
	 * the character's selected trainings, other than an elementalist one (see {@link
	 * ElementalTriad#isElementalistTraining(String)}: those are classified as {@link
	 * MagicListType#TRIAD}/{@link MagicListType#COMPLEMENTARY_TRIAD} instead, see {@link
	 * #getTriadSpellLists()}/{@link #getComplementaryTriadSpellLists()}), matching the legacy {@code
	 * MagicFactory#getListOfTraining} exactly.
	 */
	public List<MagicSpellList> getTrainingSpellLists() throws InvalidXmlElementException {
		final List<String> trainingIds = this.getNonElementalistTrainingIds();
		return this.getSpellListsMatching(list -> containsAny(list.getOwners(), trainingIds));
	}

	/**
	 * Every spell list of one of the character's {@link #getRealmsOfMagic()} directly owned by an
	 * elementalist training of the same "elemental triad" (see {@link ElementalTriad}) as one of the
	 * character's selected trainings (excluding the character's own training itself, matching the
	 * legacy {@code MagicFactory#getListOfOwnTriad}); empty if the character has no elementalist
	 * training selected.
	 */
	public List<MagicSpellList> getTriadSpellLists() throws InvalidXmlElementException {
		final List<String> sameTriadTrainingIds = this.getSameTriadTrainingIds();
		return this.getSpellListsMatching(list -> containsAny(list.getOwners(), sameTriadTrainingIds));
	}

	/**
	 * Every spell list of one of the character's {@link #getRealmsOfMagic()} directly owned by an
	 * elementalist training of the "elemental triad" (see {@link ElementalTriad}) other than the one
	 * of the character's own selected training (matching the legacy {@code
	 * MagicFactory#getListOfOtherTriad}); empty if the character has no elementalist training
	 * selected.
	 */
	public List<MagicSpellList> getComplementaryTriadSpellLists() throws InvalidXmlElementException {
		final List<String> otherTriadTrainingIds = this.getOtherTriadTrainingIds();
		return this.getSpellListsMatching(list -> containsAny(list.getOwners(), otherTriadTrainingIds));
	}

	/**
	 * Every spell list of one of the character's {@link #getRealmsOfMagic()} directly owned by some
	 * other real profession (neither the character's own, nor a training, nor the open/closed pseudo-
	 * owner tags), matching the legacy {@code MagicFactory#getListOfOtherProfessions}.
	 */
	public List<MagicSpellList> getOtherProfessionSpellLists() throws InvalidXmlElementException {
		final Profession profession = this.getProfession();
		final String ownProfessionId = profession == null ? null : profession.getId();
		return this.getSpellListsMatching(
				list -> list.getOwners().stream().anyMatch(owner -> !owner.equals(ownProfessionId) && this.isRealProfessionId(owner)));
	}

	/**
	 * Every spell list marked open, of a realm other than any of the character's {@link
	 * #getRealmsOfMagic()} (matching the legacy {@code MagicFactory#getOtherRealmOpenLists}).
	 */
	public List<MagicSpellList> getOtherRealmOpenSpellLists() throws InvalidXmlElementException {
		return this.getOtherRealmSpellListsMatching(MagicSpellList::isOpenList);
	}

	/**
	 * Every spell list marked closed, of a realm other than any of the character's {@link
	 * #getRealmsOfMagic()} (matching the legacy {@code MagicFactory#getOtherRealmClosedLists}).
	 */
	public List<MagicSpellList> getOtherRealmClosedSpellLists() throws InvalidXmlElementException {
		return this.getOtherRealmSpellListsMatching(MagicSpellList::isClosedList);
	}

	/**
	 * Every spell list of a realm other than any of the character's {@link #getRealmsOfMagic()},
	 * directly owned by one of the character's selected trainings, other than an elementalist one
	 * (matching the legacy {@code MagicFactory#getListOfTrainingOtherRealms}; same simplification as
	 * {@link #getTrainingSpellLists()}); empty if {@link #isOtherRealmTrainingSpellsAllowed()} is
	 * {@code false} (matching the legacy {@code isCategoryOptionEnabled}'s own check).
	 */
	public List<MagicSpellList> getOtherRealmTrainingSpellLists() throws InvalidXmlElementException {
		if (!this.isOtherRealmTrainingSpellsAllowed()) {
			return List.of();
		}
		final List<String> trainingIds = this.getNonElementalistTrainingIds();
		return this.getOtherRealmSpellListsMatching(list -> containsAny(list.getOwners(), trainingIds));
	}

	/**
	 * Every spell list of a realm other than any of the character's {@link #getRealmsOfMagic()},
	 * directly owned by some other real profession (matching the legacy {@code
	 * MagicFactory#getListOfOtherProfessionsOtherRealm}).
	 */
	public List<MagicSpellList> getOtherRealmOtherProfessionSpellLists() throws InvalidXmlElementException {
		final Profession profession = this.getProfession();
		final String ownProfessionId = profession == null ? null : profession.getId();
		return this.getOtherRealmSpellListsMatching(
				list -> list.getOwners().stream().anyMatch(owner -> !owner.equals(ownProfessionId) && this.isRealProfessionId(owner)));
	}

	/**
	 * Every spell list marked open of {@link RealmOfMagic#ARCHANUM}: available to any spell caster
	 * regardless of their own {@link #getRealmsOfMagic()} (matching the legacy {@code
	 * MagicFactory#getArchanumOpenLists}, which is not filtered by the character's own realm(s)
	 * either); empty if the character is not a spell caster at all.
	 */
	public List<MagicSpellList> getArchanumSpellLists() throws InvalidXmlElementException {
		if (!this.isSpellCaster()) {
			return List.of();
		}
		final List<MagicSpellList> lists = new ArrayList<>();
		for (final MagicSpellList list : MagicSpellListFactory.getInstance().getSpellLists(RealmOfMagic.ARCHANUM)) {
			if (list.isOpenList()) {
				lists.add(list);
			}
		}
		return lists;
	}

	/**
	 * Every spell list of {@link RealmOfMagic#RACE} owned by the selected race (matching the legacy
	 * {@code MagicFactory#getRaceLists}); empty if no race is selected.
	 */
	public List<MagicSpellList> getRaceSpellLists() throws InvalidXmlElementException {
		final Race race = this.getRace();
		if (race == null) {
			return List.of();
		}
		final List<MagicSpellList> lists = new ArrayList<>();
		for (final MagicSpellList list : MagicSpellListFactory.getInstance().getSpellLists(RealmOfMagic.RACE)) {
			if (list.getOwners().contains(race.getId())) {
				lists.add(list);
			}
		}
		return lists;
	}

	/** Every spell list of one of the character's {@link #getRealmsOfMagic()} matching {@code filter}. */
	private List<MagicSpellList> getSpellListsMatching(Predicate<MagicSpellList> filter)
			throws InvalidXmlElementException {
		final List<MagicSpellList> lists = new ArrayList<>();
		for (final RealmOfMagic realm : this.getRealmsOfMagic()) {
			for (final MagicSpellList list : MagicSpellListFactory.getInstance().getSpellLists(realm)) {
				if (filter.test(list)) {
					lists.add(list);
				}
			}
		}
		return lists;
	}

	/** Every spell list of a realm other than any of the character's {@link #getRealmsOfMagic()} matching {@code filter}. */
	private List<MagicSpellList> getOtherRealmSpellListsMatching(Predicate<MagicSpellList> filter)
			throws InvalidXmlElementException {
		final List<RealmOfMagic> ownRealms = this.getRealmsOfMagic();
		final List<MagicSpellList> lists = new ArrayList<>();
		for (final RealmOfMagic realm : RealmOfMagic.values()) {
			if (ownRealms.contains(realm)) {
				continue;
			}
			for (final MagicSpellList list : MagicSpellListFactory.getInstance().getSpellLists(realm)) {
				if (filter.test(list)) {
					lists.add(list);
				}
			}
		}
		return lists;
	}

	/** Every training id selected so far (see {@link LevelUp#getTrainings()}), across every level. */
	public List<String> getSelectedTrainingIds() {
		final List<String> ids = new ArrayList<>();
		for (final LevelUp levelUp : this.levels) {
			ids.addAll(levelUp.getTrainings());
		}
		return ids;
	}

	/**
	 * Every favourite skill of the character: the ones selected by hand (see {@link
	 * #addFavouriteSkill(String)}), preceded by the recommended ones (every skill bought and worth
	 * something) when {@link #isRecommendedFavouriteSkillsIncluded()} is set, matching the legacy
	 * {@code CharacterPlayer#getFavouriteSkills()}.
	 */
	public List<String> getFavouriteSkillIds() throws InvalidXmlElementException {
		final List<String> ids = new ArrayList<>();
		if (this.recommendedFavouriteSkillsIncluded) {
			for (final Skill skill : RulesCatalog.getInstance().getSkills()) {
				if (this.getSkillTotalRanks(skill.getId()) > 0 && !this.isUselessFavouriteSkill(skill)
						&& !ids.contains(skill.getId())) {
					ids.add(skill.getId());
				}
			}
		}
		for (final LevelUp levelUp : this.levels) {
			for (final String skillId : levelUp.getFavouriteSkills()) {
				if (!ids.contains(skillId)) {
					ids.add(skillId);
				}
			}
		}
		return ids;
	}

	/** The most-used non-offensive favourite skills, matching the legacy {@code getFavouriteNoOffensiveSkills()}. */
	public List<Skill> getFavouriteNoOffensiveSkills() throws InvalidXmlElementException {
		final List<Skill> skills = new ArrayList<>();
		for (final String skillId : this.getFavouriteSkillIds()) {
			final Skill skill = RulesCatalog.getInstance().getSkill(skillId);
			if (!isOffensiveSkill(skill)) {
				skills.add(skill);
			}
		}
		// The legacy comparator (SkillComparatorByFavourite) was meant to put the player's own picks
		// first, but both of its branches test the same skill, so neither can ever fire and it
		// degenerates into "by value without items", which is the only order left here.
		final Map<String, Integer> values = skillValuesWithoutItemBonus(skills);
		skills.sort(Comparator.comparingInt(skill -> values.get(skill.getId())));
		final List<Skill> capped = skills.size() > MOST_USED_SKILLS_LINES * 2
				? new ArrayList<>(skills.subList(0, MOST_USED_SKILLS_LINES * 2))
				: skills;
		// The legacy then re-sorted by name (SkillComparatorByName), so only the capped selection
		// survives in name order. Its Skill#getName() is the raw name read from the rulebook files,
		// which are the Spanish ones, hence the Spanish side of the TranslatedText here.
		capped.sort(Comparator.comparing(skill -> skill.getName().getSpanish()));
		return capped;
	}

	/** The most-used offensive favourite skills, matching the legacy {@code getFavouriteOffensiveSkills()}. */
	public List<Skill> getFavouriteOffensiveSkills() throws InvalidXmlElementException {
		final List<Skill> skills = new ArrayList<>();
		for (final String skillId : this.getFavouriteSkillIds()) {
			final Skill skill = RulesCatalog.getInstance().getSkill(skillId);
			if (isOffensiveSkill(skill)) {
				skills.add(skill);
			}
		}
		// The legacy sorted by value without items (SkillComparatorByValue, common skills first on a
		// tie) and then reversed the whole list, so what reaches the sheet is highest value first
		// with the tie-break flipped too, i.e. rare skills first among equally valued attacks.
		skills.sort(offensiveFavouriteComparator(skillValuesWithoutItemBonus(skills)));
		return skills.size() > MOST_USED_ATTACKS_LINES
				? new ArrayList<>(skills.subList(0, MOST_USED_ATTACKS_LINES))
				: skills;
	}

	/** Every spell list the player marked as a favourite, across all levels, in no particular order
	 *  (the legacy {@code getFavouriteSkills} accepted the list names too, and the sheet mixes them
	 *  into the most-used block). */
	public List<String> getFavouriteSpellListIds() throws InvalidXmlElementException {
		final List<String> ids = new ArrayList<>();
		for (final LevelUp levelUp : this.levels) {
			for (final String spellListId : levelUp.getFavouriteSpellLists()) {
				if (!ids.contains(spellListId)) {
					ids.add(spellListId);
				}
			}
		}
		return ids;
	}

	/** The favourite spell lists themselves, resolved from {@link #getFavouriteSpellListIds()}. */
	public List<MagicSpellList> getFavouriteSpellLists() throws InvalidXmlElementException {
		final List<MagicSpellList> lists = new ArrayList<>();
		for (final String spellListId : this.getFavouriteSpellListIds()) {
			lists.add(RulesCatalog.getInstance().getSpellList(spellListId));
		}
		return lists;
	}

	/** Every spell list the character has ranks in (across any level or hobby ranks), in no
	 *  particular order: the "interesting" spell lists the skills page must print as rows, matching
	 *  how the legacy sheet listed them among the skills. */
	public List<MagicSpellList> getLearnedSpellLists() throws InvalidXmlElementException {
		final List<String> ids = new ArrayList<>();
		for (final LevelUp levelUp : this.levels) {
			for (final String spellListId : levelUp.getSpellListsWithRanks()) {
				if (!ids.contains(spellListId)) {
					ids.add(spellListId);
				}
			}
		}
		for (final String spellListId : this.getHobbySpellListRanks().keySet()) {
			if (!ids.contains(spellListId) && this.getSpellListTotalRanks(spellListId) > 0) {
				ids.add(spellListId);
			}
		}
		final List<MagicSpellList> lists = new ArrayList<>();
		for (final String spellListId : ids) {
			if (this.getSpellListTotalRanks(spellListId) > 0) {
				lists.add(RulesCatalog.getInstance().getSpellList(spellListId));
			}
		}
		return lists;
	}

	/**
	 * The order the "most used attacks" table uses, over values already resolved by
	 * {@link #getSkillValueWithoutItemBonus(Skill)}: highest value first, and among equally valued
	 * attacks the rare one first. Extracted so the tie-break can be exercised directly, which the
	 * shipped data never triggers on its own.
	 */
	static Comparator<Skill> offensiveFavouriteComparator(Map<String, Integer> valuesWithoutItemBonus) {
		return Comparator.comparingInt((Skill skill) -> valuesWithoutItemBonus.get(skill.getId())).reversed()
				.thenComparing(Comparator.comparing(Skill::isRare).reversed());
	}

	/**
	 * Whether {@code skill} counts as an attack for the two "most used" tables, matching the legacy
	 * condition: a weapon category, one of the four martial arts/special attack categories, the
	 * directed spells category, or a racial attack skill.
	 */
	public boolean isOffensiveSkill(Skill skill) throws InvalidXmlElementException {
		final String categoryId = skill.getCategoryId();
		if (ATTACK_CATEGORY_IDS.contains(categoryId) || AIMED_SPELLS_CATEGORY.equals(categoryId)) {
			return true;
		}
		return isWeaponCategoryId(categoryId) || isRacialAttackSkill(skill);
	}

	/** A "Ataque Racial:" skill, i.e. one of the race-specific attacks a race grants for free. */
	public boolean isRacialAttackSkill(Skill skill) {
		return skill.getId().startsWith(RACIAL_ATTACK_SKILL_PREFIX);
	}

	/**
	 * {@link #getSkillTotalValue(Skill)} minus its magic item bonus, the legacy
	 * {@code getTotalValue(skill) - getItemBonus(skill)} that both "most used" comparators used.
	 */
	public int getSkillValueWithoutItemBonus(Skill skill) throws InvalidXmlElementException {
		return this.getSkillTotalValue(skill) - this.getItemBonus(BonusType.SKILL, skill.getId());
	}

	/**
	 * {@link #getSkillValueWithoutItemBonus(Skill)} for every skill at once, keyed by id: a sorting
	 * helper (the value lookup can throw, which a {@link Comparator} cannot).
	 */
	private Map<String, Integer> skillValuesWithoutItemBonus(List<Skill> skills) throws InvalidXmlElementException {
		final Map<String, Integer> values = new LinkedHashMap<>();
		for (final Skill skill : skills) {
			values.put(skill.getId(), this.getSkillValueWithoutItemBonus(skill));
		}
		return values;
	}

	/**
	 * Whether a recommended favourite skill is too uninteresting to offer (the legacy {@code
	 * CharacterPlayer#isUselessFavouriteSkill}): a communication skill, or one whose total bonus is not
	 * above zero.
	 */
	private boolean isUselessFavouriteSkill(Skill skill) throws InvalidXmlElementException {
		if (COMMUNICATION_CATEGORY.equals(skill.getCategoryId())) {
			return true;
		}
		return this.getSkillTotalBonus(skill) <= 0;
	}

	public void addFavouriteSkill(String skillId) {
		this.getCurrentLevel().addFavouriteSkill(skillId);
	}

	public void removeFavouriteSkill(String skillId) {
		for (final LevelUp levelUp : this.levels) {
			levelUp.removeFavouriteSkill(skillId);
		}
	}

	/** Every selected training id (see {@link #getSelectedTrainingIds()}) that is not an elementalist training. */
	private List<String> getNonElementalistTrainingIds() {
		final List<String> ids = new ArrayList<>();
		for (final String trainingId : this.getSelectedTrainingIds()) {
			if (!ElementalTriad.isElementalistTraining(trainingId)) {
				ids.add(trainingId);
			}
		}
		return ids;
	}

	/** The character's own elementalist training (see {@link ElementalTriad}), or {@code null} if none is selected. */
	private String getElementalistTrainingId() {
		for (final String trainingId : this.getSelectedTrainingIds()) {
			if (ElementalTriad.isElementalistTraining(trainingId)) {
				return trainingId;
			}
		}
		return null;
	}

	/** {@link ElementalTriad#getSameTriadTrainings}, applied to {@link #getElementalistTrainingId()}. */
	private List<String> getSameTriadTrainingIds() {
		final String own = this.getElementalistTrainingId();
		return own == null ? List.of() : ElementalTriad.getSameTriadTrainings(own);
	}

	/** {@link ElementalTriad#getOtherTriadTrainings}, applied to {@link #getElementalistTrainingId()}. */
	private List<String> getOtherTriadTrainingIds() {
		final String own = this.getElementalistTrainingId();
		return own == null ? List.of() : ElementalTriad.getOtherTriadTrainings(own);
	}

	private static boolean containsAny(List<String> haystack, List<String> needles) {
		return haystack.stream().anyMatch(needles::contains);
	}

	private boolean isRealProfessionId(String id) {
		try {
			RulesCatalog.getInstance().getProfession(id);
			return true;
		} catch (final InvalidXmlElementException e) {
			return false;
		}
	}

	/**
	 * Classifies {@code spellListId} for this character (see {@link
	 * com.softwaremagico.librodeesher.magic.MagicListType}'s javadoc for which classifications are
	 * currently resolved - every one except {@link MagicListType#TRIAD}/{@link
	 * MagicListType#COMPLEMENTARY_TRIAD}), or {@code null} if none applies (including {@link
	 * RealmOfMagic#RACE}'s own lists, which this does not classify: see {@link #getRaceSpellLists()}
	 * instead).
	 *
	 * <p>Priority order (own realm first, then own profession/training before another real
	 * profession's): {@link MagicListType#ARCHANUM} (realm-independent, see {@link
	 * #getArchanumSpellLists()}) &gt; {@link MagicListType#BASIC} &gt; {@link MagicListType#OPEN}
	 * &gt; {@link MagicListType#CLOSED} &gt; {@link MagicListType#TRAINING} &gt; {@link
	 * MagicListType#OTHER_PROFESSION} for one of the character's own realms; {@link
	 * MagicListType#OTHER_REALM_TRAINING} &gt; {@link MagicListType#OTHER_REALM_OTHER_PROFESSION}
	 * &gt; {@link MagicListType#OTHER_REALM_OPEN} &gt; {@link MagicListType#OTHER_REALM_CLOSED} for
	 * every other realm.</p>
	 */
	public MagicListType classifySpellList(String spellListId) throws InvalidXmlElementException {
		final MagicSpellList spellList = MagicSpellListFactory.getInstance().getElement(spellListId);
		if (spellList.getRealm() == RealmOfMagic.ARCHANUM && spellList.isOpenList() && this.isSpellCaster()) {
			return MagicListType.ARCHANUM;
		}
		final Profession profession = this.getProfession();
		final String ownProfessionId = profession == null ? null : profession.getId();
		final List<String> sameTriadTrainingIds = this.getSameTriadTrainingIds();
		final List<String> otherTriadTrainingIds = this.getOtherTriadTrainingIds();
		final List<String> trainingIds = this.getNonElementalistTrainingIds();
		final String ownElementalistTrainingId = this.getElementalistTrainingId();
		if (this.getRealmsOfMagic().contains(spellList.getRealm())) {
			if ((ownProfessionId != null && spellList.getOwners().contains(ownProfessionId))
					|| (ownElementalistTrainingId != null && spellList.getOwners().contains(ownElementalistTrainingId))
					|| (this.darkSpellsAsBasicListsAllowed && spellList.isDarkList())) {
				return MagicListType.BASIC;
			}
			if (spellList.isOpenList()) {
				return MagicListType.OPEN;
			}
			if (spellList.isClosedList()) {
				return MagicListType.CLOSED;
			}
			if (containsAny(spellList.getOwners(), sameTriadTrainingIds)) {
				return MagicListType.TRIAD;
			}
			if (containsAny(spellList.getOwners(), otherTriadTrainingIds)) {
				return MagicListType.COMPLEMENTARY_TRIAD;
			}
			if (containsAny(spellList.getOwners(), trainingIds)) {
				return MagicListType.TRAINING;
			}
			if (spellList.getOwners().stream().anyMatch(owner -> !owner.equals(ownProfessionId) && this.isRealProfessionId(owner))) {
				return MagicListType.OTHER_PROFESSION;
			}
			return null;
		}
		if (containsAny(spellList.getOwners(), trainingIds) && this.isOtherRealmTrainingSpellsAllowed()) {
			return MagicListType.OTHER_REALM_TRAINING;
		}
		if (spellList.getOwners().stream().anyMatch(owner -> !owner.equals(ownProfessionId) && this.isRealProfessionId(owner))) {
			return MagicListType.OTHER_REALM_OTHER_PROFESSION;
		}
		if (spellList.isOpenList()) {
			return MagicListType.OTHER_REALM_OPEN;
		}
		if (spellList.isClosedList()) {
			return MagicListType.OTHER_REALM_CLOSED;
		}
		return null;
	}

	/** Whether dark lists from the character's own realms count as basic lists. */
	public boolean isDarkSpellsAsBasicListsAllowed() {
		return darkSpellsAsBasicListsAllowed;
	}

	/** Configures the legacy "dark spells as basic lists" character option. */
	public void setDarkSpellsAsBasicListsAllowed(boolean darkSpellsAsBasicListsAllowed) {
		this.darkSpellsAsBasicListsAllowed = darkSpellsAsBasicListsAllowed;
	}

	/**
	 * The background point cost of a rank bought in {@code spellListId} (see {@link
	 * Profession#getMagicCost(MagicListType, int)}), given it already has {@code currentListRanks}
	 * ranks bought across every level, and {@code ranksBoughtThisLevel} of them were bought at the
	 * current level (0-based, so {@code ranksBoughtThisLevel=0} is the first rank bought this level in
	 * this list). The returned cost includes the per-level spell-list multiplier. {@code null} if no profession is selected, {@link #classifySpellList(String)} cannot
	 * classify it for this character yet, or the profession has no cost defined for that bracket/rank
	 * index.
	 */
	public Integer getSpellListDevelopmentCost(String spellListId, int currentListRanks, int ranksBoughtThisLevel)
			throws InvalidXmlElementException {
		final Profession profession = this.getProfession();
		if (profession == null) {
			return null;
		}
		final MagicListType listType = this.classifySpellList(spellListId);
		if (listType == null) {
			return null;
		}
		final ProfessionMagicCost bracket = profession.getMagicCost(listType, currentListRanks);
		final Integer rankCost = bracket == null ? null : bracket.getRankCost(ranksBoughtThisLevel);
		return rankCost == null ? null : rankCost * this.getCurrentLevel().getSpellRankMultiplier(spellListId);
	}

	/**
	 * Maximum ranks that may be bought this level in {@code spellListId} under the active profession
	 * cost bracket. Returns 0 when the list is not developable by this character.
	 */
	public int getMaximumSpellListRanksThisLevel(String spellListId) throws InvalidXmlElementException {
		final Profession profession = this.getProfession();
		final MagicListType listType = this.classifySpellList(spellListId);
		if (profession == null || listType == null) {
			return 0;
		}
		final ProfessionMagicCost bracket = profession.getMagicCost(listType, this.getSpellListTotalRanks(spellListId));
		return bracket == null ? 0 : bracket.getRankCosts().size();
	}

	/**
	 * Every spell list that may still receive a rank at the current level, ordered by id. The active
	 * profession's magic cost table decides whether a classified list is developable and how many
	 * ranks its current bracket permits.
	 */
	public List<String> getAvailableSpellListIds() throws InvalidXmlElementException {
		final List<String> available = new ArrayList<>();
		for (final MagicSpellList spellList : RulesCatalog.getInstance().getSpellLists()) {
			final int currentLevelRanks = this.getCurrentLevel().getSpellListRanks(spellList.getId());
			if (currentLevelRanks < this.getMaximumSpellListRanksThisLevel(spellList.getId())
					&& this.canAffordSpellListRank(spellList.getId(), currentLevelRanks)) {
				available.add(spellList.getId());
			}
		}
		available.sort(String::compareTo);
		return available;
	}

	private boolean canAffordSpellListRank(String spellListId, int ranksBoughtThisLevel)
			throws InvalidXmlElementException {
		final int currentListRanks = this.getSpellListTotalRanks(spellListId);
		final Integer cost = this.getSpellListDevelopmentCost(spellListId, currentListRanks, ranksBoughtThisLevel);
		return cost != null && cost <= this.getRemainingDevelopmentPoints();
	}

	/**
	 * Sets ranks bought in a spell list at the current level when the active magic bracket permits
	 * that many and the resulting development-point total remains affordable. Returns {@code false}
	 * without changing the character for an invalid amount, unavailable list, or insufficient budget.
	 */
	public boolean setCurrentLevelSpellListRanks(String spellListId, int ranks) throws InvalidXmlElementException {
		final LevelUp level = this.getCurrentLevel();
		final int previousRanks = level.getSpellListRanks(spellListId);
		if (ranks < 0 || (ranks > previousRanks && ranks > this.getMaximumSpellListRanksThisLevel(spellListId))) {
			return false;
		}
		level.setSpellListRanks(spellListId, ranks);
		if (this.getRemainingDevelopmentPoints() < 0) {
			level.setSpellListRanks(spellListId, previousRanks);
			return false;
		}
		return true;
	}

	/**
	 * The flat bonus every selected perk grants to every spell list classified as {@code listType}
	 * (see {@link #classifySpellList(String)}), through the legacy synthetic per-{@link
	 * MagicListType} {@code Category} (see {@link MagicListType#getCategoryId()}'s javadoc); matches
	 * {@link #getPerkCategoryBonus(String)} exactly, just resolved by magic list classification
	 * instead of a real category id.
	 */
	public Integer getPerkSpellListTypeBonus(MagicListType listType) throws InvalidXmlElementException {
		return this.getPerkCategoryBonus(listType.getCategoryId());
	}

	/**
	 * The fixed speaking ranks a race grants at creation for a language (0 if no
	 * race is selected or it does not grant that language at creation), including a
	 * language assigned to one of the race's optional "Idioma Racial"/"Idioma
	 * Regional" slots (see {@link #assignOptionalRaceLanguage}).
	 */
	public int getRaceLanguageStartingSpeakingRanks(String languageId) throws InvalidXmlElementException {
		final RaceLanguage language = this.findRaceLanguage(languageId, false);
		final int named = language == null || language.getStartingSpeakingRanks() == null
				? 0
				: language.getStartingSpeakingRanks();
		return Math.max(named,
				this.getOptionalRaceLanguageRanks(languageId, LanguageSlot::getStartingSpeakingRanks, false));
	}

	/**
	 * Same as {@link #getRaceLanguageStartingSpeakingRanks(String)}, for writing
	 * ranks.
	 */
	public int getRaceLanguageStartingWritingRanks(String languageId) throws InvalidXmlElementException {
		final RaceLanguage language = this.findRaceLanguage(languageId, false);
		final int named = language == null || language.getStartingWritingRanks() == null
				? 0
				: language.getStartingWritingRanks();
		return Math.max(named,
				this.getOptionalRaceLanguageRanks(languageId, LanguageSlot::getStartingWritingRanks, false));
	}

	/**
	 * The maximum speaking ranks a language can reach for the selected race,
	 * checking both the languages granted at creation and those only available
	 * through background points, plus a language assigned to any optional slot; the
	 * legacy default of 10 applies only if the race mentions the language nowhere
	 * at all (0 without a race selected, since there is no race to ask).
	 */
	public int getRaceLanguageMaxSpeakingRanks(String languageId) throws InvalidXmlElementException {
		if (this.getRace() == null) {
			return 0;
		}
		final RaceLanguage language = this.findRaceLanguage(languageId, true);
		if (language != null && language.getMaxSpeakingRanks() != null) {
			return language.getMaxSpeakingRanks();
		}
		final int fromSlot = this.getOptionalRaceLanguageRanks(languageId, LanguageSlot::getMaxSpeakingRanks, true);
		return fromSlot > 0 ? fromSlot : 10;
	}

	/**
	 * Same as {@link #getRaceLanguageMaxSpeakingRanks(String)}, for writing ranks.
	 */
	public int getRaceLanguageMaxWritingRanks(String languageId) throws InvalidXmlElementException {
		if (this.getRace() == null) {
			return 0;
		}
		final RaceLanguage language = this.findRaceLanguage(languageId, true);
		if (language != null && language.getMaxWritingRanks() != null) {
			return language.getMaxWritingRanks();
		}
		final int fromSlot = this.getOptionalRaceLanguageRanks(languageId, LanguageSlot::getMaxWritingRanks, true);
		return fromSlot > 0 ? fromSlot : 10;
	}

	private RaceLanguage findRaceLanguage(String languageId, boolean includeBackgroundLanguages)
			throws InvalidXmlElementException {
		final Race race = this.getRace();
		if (race == null) {
			return null;
		}
		for (final RaceLanguage language : race.getRaceLanguages()) {
			if (language.getLanguageId().equals(languageId)) {
				return language;
			}
		}
		if (includeBackgroundLanguages) {
			for (final RaceLanguage language : race.getBackgroundLanguages()) {
				if (language.getLanguageId().equals(languageId)) {
					return language;
				}
			}
		}
		return null;
	}

	/**
	 * Assigns {@code languageId} to one of the race's optional "IDIOMAS" slots (by
	 * its index in {@link Race#getOptionalRaceLanguages()}), recording the choice
	 * so
	 * {@link #getRaceLanguageStartingSpeakingRanks}/{@link #getRaceLanguageMaxSpeakingRanks}
	 * (and their writing-rank counterparts) pick up that slot's ranks for
	 * {@code languageId}.
	 */
	public void assignOptionalRaceLanguage(int slotIndex, String languageId) {
		this.decisions.set(optionalRaceLanguageKey(slotIndex),
				Decision.fixed(List.of(languageId)).recordedAtLevel(this.getLevel()));
	}

	public String getOptionalRaceLanguageAssignment(int slotIndex) {
		return this.decisions.getSelectedOption(optionalRaceLanguageKey(slotIndex));
	}

	/**
	 * Same as {@link #assignOptionalRaceLanguage}, but for
	 * {@link Race#getOptionalBackgroundLanguages()}.
	 */
	public void assignOptionalBackgroundLanguage(int slotIndex, String languageId) {
		this.decisions.set(optionalBackgroundLanguageKey(slotIndex),
				Decision.fixed(List.of(languageId)).recordedAtLevel(this.getLevel()));
	}

	public String getOptionalBackgroundLanguageAssignment(int slotIndex) {
		return this.decisions.getSelectedOption(optionalBackgroundLanguageKey(slotIndex));
	}

	private int getOptionalRaceLanguageRanks(String languageId, Function<LanguageSlot, Integer> rankGetter,
			boolean includeBackgroundLanguages) throws InvalidXmlElementException {
		final Race race = this.getRace();
		if (race == null) {
			return 0;
		}
		int best = this.matchingSlotRank(race.getOptionalRaceLanguages(), i -> optionalRaceLanguageKey(i), languageId,
				rankGetter);
		if (includeBackgroundLanguages) {
			best = Math.max(best, this.matchingSlotRank(race.getOptionalBackgroundLanguages(),
					i -> optionalBackgroundLanguageKey(i), languageId, rankGetter));
		}
		return best;
	}

	private int matchingSlotRank(List<LanguageSlot> slots, Function<Integer, DecisionKey> keyFactory, String languageId,
			Function<LanguageSlot, Integer> rankGetter) {
		int best = 0;
		for (int i = 0; i < slots.size(); i++) {
			if (languageId.equals(this.decisions.getSelectedOption(keyFactory.apply(i)))) {
				final Integer rank = rankGetter.apply(slots.get(i));
				best = Math.max(best, rank == null ? 0 : rank);
			}
		}
		return best;
	}

	/**
	 * The maximum speaking ranks a language can reach for the selected culture,
	 * resolving the {@code
	 * "all"} marker (a culture that caps every language the same way) as a fallback
	 * when the language is not mentioned by name, plus a language assigned to one
	 * of the culture's optional "Idioma Regional" slots (see
	 * {@link #assignOptionalCultureLanguage}); 0 if no culture is selected or it
	 * does not mention that language anywhere.
	 */
	public int getCultureLanguageMaxSpeakingRanks(String languageId) throws InvalidXmlElementException {
		final CultureLanguageRank rank = this.findCultureLanguageRank(languageId);
		if (rank != null && rank.getMaxSpeakingRanks() != null) {
			return rank.getMaxSpeakingRanks();
		}
		return this.getOptionalCultureLanguageMaxRanks(languageId, LanguageSlot::getMaxSpeakingRanks);
	}

	/**
	 * Same as {@link #getCultureLanguageMaxSpeakingRanks(String)}, for writing
	 * ranks.
	 */
	public int getCultureLanguageMaxWritingRanks(String languageId) throws InvalidXmlElementException {
		final CultureLanguageRank rank = this.findCultureLanguageRank(languageId);
		if (rank != null && rank.getMaxWritingRanks() != null) {
			return rank.getMaxWritingRanks();
		}
		return this.getOptionalCultureLanguageMaxRanks(languageId, LanguageSlot::getMaxWritingRanks);
	}

	private CultureLanguageRank findCultureLanguageRank(String languageId) throws InvalidXmlElementException {
		final Culture culture = this.getCulture();
		if (culture == null) {
			return null;
		}
		CultureLanguageRank allLanguagesRank = null;
		for (final CultureLanguageRank rank : culture.getLanguageMaxRanks()) {
			if (rank.getLanguageId().equals(languageId)) {
				return rank;
			}
			if ("all".equals(rank.getLanguageId())) {
				allLanguagesRank = rank;
			}
		}
		return allLanguagesRank;
	}

	/**
	 * Assigns {@code languageId} to one of the culture's optional "IDIOMAS" slots;
	 * see {@link #assignOptionalRaceLanguage}.
	 */
	public void assignOptionalCultureLanguage(int slotIndex, String languageId) {
		this.decisions.set(optionalCultureLanguageKey(slotIndex),
				Decision.fixed(List.of(languageId)).recordedAtLevel(this.getLevel()));
	}

	public String getOptionalCultureLanguageAssignment(int slotIndex) {
		return this.decisions.getSelectedOption(optionalCultureLanguageKey(slotIndex));
	}

	private int getOptionalCultureLanguageMaxRanks(String languageId, Function<LanguageSlot, Integer> rankGetter)
			throws InvalidXmlElementException {
		final Culture culture = this.getCulture();
		if (culture == null) {
			return 0;
		}
		return this.matchingSlotRank(culture.getOptionalLanguages(), i -> optionalCultureLanguageKey(i), languageId,
				rankGetter);
	}

	/**
	 * The highest speaking-ranks cap a language can reach, taking the best of what
	 * the selected race and culture allow (the legacy rule takes the highest value
	 * offered by any source that mentions a language, including any assigned
	 * optional-language slot). 0 if neither mentions it.
	 *
	 * <p>
	 * See {@link #setBackgroundLanguageRank(String, int)} for validating background
	 * points spent on a language against this cap.
	 * </p>
	 */
	public int getLanguageMaxSpeakingRanks(String languageId) throws InvalidXmlElementException {
		return Math.max(this.getRaceLanguageMaxSpeakingRanks(languageId),
				this.getCultureLanguageMaxSpeakingRanks(languageId));
	}

	/** Same as {@link #getLanguageMaxSpeakingRanks(String)}, for writing ranks. */
	public int getLanguageMaxWritingRanks(String languageId) throws InvalidXmlElementException {
		return Math.max(this.getRaceLanguageMaxWritingRanks(languageId),
				this.getCultureLanguageMaxWritingRanks(languageId));
	}

	/**
	 * Sets how many background points' worth of ranks were spent on
	 * {@code languageId} (see {@link Background#setHistoryLanguageRank}), rejecting
	 * the change (leaving it at 0) if {@code ranks} alone would exceed
	 * {@link #getLanguageMaxSpeakingRanks(String)}, matching the legacy rule.
	 */
	public void setBackgroundLanguageRank(String languageId, int ranks) throws InvalidXmlElementException {
		this.background.setHistoryLanguageRank(languageId, ranks);
		if (this.background.getHistoryLanguageRank(languageId) > this.getLanguageMaxSpeakingRanks(languageId)) {
			this.background.setHistoryLanguageRank(languageId, 0);
		}
	}

	/**
	 * Background ranks spent on one language skill ("Hablar X" or "Escribir X", by skill id), keyed
	 * the way the legacy application and its saved games key them: by the skill's Spanish name. This
	 * lets the creation screen spend language points on speaking and writing independently, like the
	 * legacy {@code BackgroundLanguageLine}, while {@link #setBackgroundLanguageRank(String, int)}
	 * stays compatible with callers that only know the language id.
	 *
	 * @throws IllegalArgumentException if {@code skillId} is not a language skill of the catalog.
	 */
	public void setBackgroundLanguageSkillRank(String skillId, int ranks) throws InvalidXmlElementException {
		final Skill skill = RulesCatalog.getInstance().getSkill(skillId);
		final String languageId = languageIdFromSkillId(skillId);
		if (skill == null || languageId == null || skill.getName() == null) {
			throw new IllegalArgumentException("'" + skillId + "' is not a language skill.");
		}
		final boolean speaking = skillId.startsWith("hablar");
		final int max = speaking ? this.getLanguageMaxSpeakingRanks(languageId)
				: this.getLanguageMaxWritingRanks(languageId);
		this.background.setHistoryLanguageRank(skill.getName().getSpanish(), ranks > max ? 0 : Math.max(0, ranks));
	}

	/** Background ranks stored for a language skill, either by its Spanish name or by language id. */
	public int getBackgroundLanguageSkillRank(String skillId) {
		if (skillId == null || this.background == null) {
			return 0;
		}
		final String languageId = languageIdFromSkillId(skillId);
		if (languageId == null) {
			return 0;
		}
		try {
			final Skill skill = RulesCatalog.getInstance().getSkill(skillId);
			final int byName = skill == null || skill.getName() == null
					? 0 : this.background.getHistoryLanguageRank(skill.getName().getSpanish());
			return Math.max(byName, languageId == null ? 0 : this.background.getHistoryLanguageRank(languageId));
		} catch (final InvalidXmlElementException exception) {
			return languageId == null ? 0 : this.background.getHistoryLanguageRank(languageId);
		}
	}

	/**
	 * Sets how many of the selected culture's hobby points were spent on
	 * {@code skillId} (the legacy "AFICIONES" section's free ranks), matching
	 * {@code CultureDecisions#setHobbyRanks} exactly: unlike
	 * {@link #setBackgroundLanguageRank}, the legacy application never validated
	 * this against {@link Culture#getHobbyRanks()} or
	 * {@link Culture#isHobbySkillAllowed(String)} at the model level (only in its
	 * UI), so this does not either; use those two query methods to validate a
	 * choice before calling this, if desired.
	 */
	public void setHobbySkillRank(String skillId, int ranks) {
		if (ranks <= 0) {
			this.hobbySkillRanks.remove(skillId);
		} else {
			this.hobbySkillRanks.put(skillId, ranks);
		}
	}

	public int getHobbySkillRank(String skillId) {
		return this.hobbySkillRanks.getOrDefault(skillId, 0);
	}

	/**
	 * Every hobby rank taken so far, keyed by skill id, so callers (e.g. a persistence
	 * layer) can enumerate the free culture ranks instead of probing individual skills.
	 */
	public Map<String, Integer> getHobbySkillRanks() {
		return this.hobbySkillRanks;
	}

	/**
	 * Sets free hobby ranks in a spell list. The caller can use {@link #isHobbySpellListAllowed(String)}
	 * to validate the culture's list-of-spells option before applying the selection.
	 */
	public void setHobbySpellListRank(String spellListId, int ranks) {
		if (ranks <= 0) {
			this.hobbySpellListRanks.remove(spellListId);
		} else {
			this.hobbySpellListRanks.put(spellListId, ranks);
		}
	}

	public int getHobbySpellListRank(String spellListId) {
		return this.hobbySpellListRanks.getOrDefault(spellListId, 0);
	}

	/**
	 * Every hobby rank taken in a spell list, keyed by spell list id (see {@link
	 * #getHobbySkillRanks()}).
	 */
	public Map<String, Integer> getHobbySpellListRanks() {
		return this.hobbySpellListRanks;
	}

	/**
	 * Whether a culture's {@code listOfSpells} hobby marker allows ranks in a spell list: every open
	 * list plus every list granted by the selected race, matching the legacy expansion.
	 */
	public boolean isHobbySpellListAllowed(String spellListId) throws InvalidXmlElementException {
		final Culture culture = this.getCulture();
		if (culture == null || !culture.getHobbyIds().contains("listOfSpells")) {
			return false;
		}
		final MagicSpellList spellList = RulesCatalog.getInstance().getSpellList(spellListId);
		final Race race = this.getRace();
		return spellList.isOpenList() || (race != null && spellList.getRealm() == RealmOfMagic.RACE
				&& spellList.getOwners().contains(race.getId()));
	}

	/**
	 * The sum of every hobby rank spent so far, to compare against the selected
	 * culture's {@link Culture#getHobbyRanks()}.
	 */
	public int getTotalHobbySkillRanks() {
		int total = 0;
		for (final int ranks : this.hobbySkillRanks.values()) {
			total += ranks;
		}
		for (final int ranks : this.hobbySpellListRanks.values()) {
			total += ranks;
		}
		return total;
	}

	/**
	 * The selected culture's discount/markup on {@code trainingId}'s background
	 * points cost (see {@link Culture#getTrainingPricePercentage(String)}), or
	 * {@code 1.0} (no change) if no culture is selected.
	 */
	public double getCultureTrainingPricePercentage(String trainingId) throws InvalidXmlElementException {
		final Culture culture = this.getCulture();
		return culture == null ? 1.0 : culture.getTrainingPricePercentage(trainingId);
	}

	/**
	 * The selected profession's explicit background point cost/preference for {@code trainingId}
	 * (see {@link Profession#getTrainingCost(String)}), or {@code null} if no profession is selected
	 * or it does not mention that training.
	 */
	public ProfessionTrainingCost getProfessionTrainingCost(String trainingId) throws InvalidXmlElementException {
		final Profession profession = this.getProfession();
		return profession == null ? null : profession.getTrainingCost(trainingId);
	}

	/**
	 * The background point cost of taking {@code trainingId}, matching the legacy {@code
	 * CharacterPlayer#getTrainingCost(String)} exactly: the selected profession's own cost (see
	 * {@link #getProfessionTrainingCost(String)}, {@link ProfessionTrainingCost#getCostNotMagic()}
	 * instead if {@link #isMagicAllowed()} is {@code false}) if it mentions {@code trainingId} at
	 * all, else {@code trainingId}'s own cost for the selected profession (see {@link
	 * Training#getProfessionCost(String)}); either way, rounded up after multiplying by the selected
	 * culture's own price percentage (see {@link #getCultureTrainingPricePercentage(String)}). The
	 * legacy version's own skill/characteristic requirement cost reductions are not reproduced here:
	 * every shipped training's "REQUISITOS PROFESIONALES" section is empty (see {@link
	 * TrainingRequirement}'s own javadoc), so they are always 0 in practice anyway. {@code null} if
	 * no profession is selected, or neither side has a cost for {@code trainingId}.
	 */
	public Integer getTrainingDevelopmentCost(String trainingId) throws InvalidXmlElementException {
		final Profession profession = this.getProfession();
		if (profession == null) {
			return null;
		}
		final ProfessionTrainingCost professionSide = this.getProfessionTrainingCost(trainingId);
		Integer baseCost = professionSide == null ? null
				: this.isMagicAllowed() ? professionSide.getCost() : professionSide.getCostNotMagic();
		if (baseCost == null) {
			final TrainingProfessionCost trainingSide = RulesCatalog.getInstance().getTraining(trainingId)
					.getProfessionCost(profession.getId());
			baseCost = trainingSide == null ? null : trainingSide.getCost();
		}
		if (baseCost == null) {
			return null;
		}
		return (int) Math.ceil(this.getCultureTrainingPricePercentage(trainingId) * baseCost);
	}

	/**
	 * The selected profession's background point cost table for developing {@code categoryId} (see
	 * {@link Profession#getCategoryCost(String)}), or {@code null} if no profession is selected, or it
	 * does not mention that category at all (a weapon category - see {@link
	 * #assignWeaponCategoryCostTier} instead - or simply not developable by this profession).
	 */
	public ProfessionCategoryCost getProfessionCategoryCost(String categoryId) throws InvalidXmlElementException {
		final Profession profession = this.getProfession();
		return profession == null ? null : profession.getCategoryCost(categoryId);
	}

	/**
	 * The background point cost of the {@code rankIndexThisLevel}-th rank bought this level in {@code
	 * categoryId} (0-based, so {@code rankIndexThisLevel=0} is the first rank bought this level in
	 * this category), matching the legacy {@code CharacterPlayer#getNewRankCost(Category, Integer,
	 * Integer)} exactly (unlike a spell list's development cost, a plain category's cost table has no
	 * per-character-level bracket: the same {@link #getProfessionCategoryCost(String)} table applies
	 * throughout); {@code null} if no profession is selected, {@link #getProfessionCategoryCost(String)}
	 * is {@code null}, or it has no cost defined for that many ranks in a single level.
	 */
	public Integer getCategoryDevelopmentCost(String categoryId, int rankIndexThisLevel) throws InvalidXmlElementException {
		final ProfessionCategoryCost cost = this.getProfessionCategoryCost(categoryId);
		if (cost != null) {
			return cost.getRankCost(rankIndexThisLevel);
		}
		final ProfessionWeaponCostTier weaponTier = this.getAssignedWeaponCategoryCostTier(categoryId);
		if (weaponTier == null || rankIndexThisLevel < 0 || rankIndexThisLevel >= weaponTier.getRankCosts().size()) {
			return null;
		}
		return weaponTier.getRankCosts().get(rankIndexThisLevel);
	}

	/**
	 * Maximum ranks that may be bought this level in {@code categoryId}, as defined by the selected
	 * profession's rank-cost table. Returns 0 when the category is unavailable to the profession.
	 */
	public int getMaximumCategoryRanksThisLevel(String categoryId) throws InvalidXmlElementException {
		final ProfessionCategoryCost cost = this.getProfessionCategoryCost(categoryId);
		if (cost != null) {
			return cost.getRankCosts().size();
		}
		final ProfessionWeaponCostTier weaponTier = this.getAssignedWeaponCategoryCostTier(categoryId);
		return weaponTier == null ? 0 : weaponTier.getRankCosts().size();
	}

	/**
	 * Every category that may still receive a direct rank at the current level, ordered by id. The
	 * selected profession's rank-cost table supplies both the per-level limit and the next-rank cost.
	 */
	public List<String> getAvailableCategoryIds() throws InvalidXmlElementException {
		final List<String> available = new ArrayList<>();
		for (final Category category : RulesCatalog.getInstance().getCategories()) {
			final int currentRanks = this.getCurrentLevel().getCategoryRanks(category.getId());
			final Integer cost = this.getCategoryDevelopmentCost(category.getId(), currentRanks);
			if (this.isCategoryEnabledByOptions(category) && currentRanks < this.getMaximumCategoryRanksThisLevel(category.getId())
					&& cost != null
					&& cost <= this.getRemainingDevelopmentPoints()) {
				available.add(category.getId());
			}
		}
		available.sort(String::compareTo);
		return available;
	}

	/**
	 * Sets ranks bought in a category at the current level when the profession permits that many and
	 * the resulting development-point total remains affordable. Returns {@code false} without changing
	 * the character for an invalid amount, unavailable category, or insufficient budget.
	 */
	public boolean setCurrentLevelCategoryRanks(String categoryId, int ranks) throws InvalidXmlElementException {
		final LevelUp level = this.getCurrentLevel();
		final int previousRanks = level.getCategoryRanks(categoryId);
		if (ranks < 0
				|| (ranks > previousRanks && (!this.isCategoryEnabledByOptions(RulesCatalog.getInstance().getCategory(categoryId))
						|| ranks > this.getMaximumCategoryRanksThisLevel(categoryId)))) {
			return false;
		}
		level.setCategoryRanks(categoryId, ranks);
		if (this.getRemainingDevelopmentPoints() < 0) {
			level.setCategoryRanks(categoryId, previousRanks);
			return false;
		}
		return true;
	}

	/**
	 * Sets ranks bought in a skill at the current level when its category permits that many, the skill
	 * is currently enabled, and the resulting development-point total remains affordable. Returns
	 * {@code false} without changing the character for an invalid amount, unavailable skill, disabled
	 * skill, or insufficient budget.
	 */
	public boolean setCurrentLevelSkillRanks(String skillId, int ranks) throws InvalidXmlElementException {
		final Skill skill = RulesCatalog.getInstance().getSkill(skillId);
		final LevelUp level = this.getCurrentLevel();
		final boolean isSpellSkill = this.isSpellSkill(skillId);
		final int previousRanks = level.getSkillRanks(skillId);
		if (ranks < 0 || (ranks > previousRanks && (!this.isSkillEnabled(skill) || this.isSkillDisabledByOptions(skill)
					|| !this.isCategoryEnabledByOptions(RulesCatalog.getInstance().getCategory(skill.getCategoryId()))
					|| ranks > this.getMaximumCategoryRanksThisLevel(skill.getCategoryId())))) {
			return false;
		}
		level.setSkillRanks(skillId, ranks, isSpellSkill);
		if (this.getRemainingDevelopmentPoints() < 0) {
			level.setSkillRanks(skillId, previousRanks, isSpellSkill);
			return false;
		}
		return true;
	}

	/** The structured key of the weapon-category cost tier decision (character-wide, chosen at creation). */
	private static DecisionKey weaponCostTierKey(int tierIndex) {
		return DecisionKey.characterWide(DecisionKind.WEAPON_COST_TIER, "", tierIndex);
	}

	/**
	 * A character that allows firearms gets this many weapon cost tiers more than its profession defines,
	 * each one a copy of the most expensive tier: the legacy built them in {@code
	 * Profession#createExtraWeaponsCosts()} and appended them in {@code extendCategoryCost(true)} so that
	 * every one of the 9 weapon categories could have a tier, and dropped the two most expensive ones again
	 * in {@code extendCategoryCost(false)}.
	 */
	private static final int FIREARMS_EXTRA_COST_TIERS = 2;

	/**
	 * Assigns the selected profession's {@code tierIndex}-th weapon-category cost tier (see {@link
	 * #getWeaponCategoryCostTierCount()}, cheapest first) to {@code weaponCategoryId}: the
	 * player freely picks which of their available weapon categories gets the cheapest tier, the
	 * second-cheapest, and so on, matching the legacy {@code ProfessionDecisions#setWeaponCost}
	 * exactly (a plain assignment, freely overwritable; {@link #isWeaponCategoryCostTierAssigned}
	 * mirrors the legacy {@code isWeaponCostUsed} query the caller is expected to check first, to
	 * avoid assigning the same tier to two different categories at once).
	 *
	 * @throws IllegalStateException if no profession is selected.
	 * @throws IllegalArgumentException if {@code tierIndex} is out of range, or {@code
	 *             weaponCategoryId} is not a real weapon category.
	 */
	public void assignWeaponCategoryCostTier(int tierIndex, String weaponCategoryId) throws InvalidXmlElementException {
		final Profession profession = this.getProfession();
		if (profession == null) {
			throw new IllegalStateException("No profession selected.");
		}
		if (tierIndex < 0 || tierIndex >= this.getWeaponCategoryCostTierCount()) {
			throw new IllegalArgumentException(
					"'" + tierIndex + "' is not one of '" + profession.getId() + "''s weapon cost tiers.");
		}
		if (!this.getWeaponCategoryIds().contains(weaponCategoryId)) {
			throw new IllegalArgumentException("'" + weaponCategoryId + "' is not a real weapon category.");
		}
		this.decisions.set(weaponCostTierKey(tierIndex), Decision.fixed(List.of(weaponCategoryId)).recordedAtLevel(this.getLevel()));
	}

	/** Whether {@code tierIndex} has already been assigned to some weapon category (see {@link #assignWeaponCategoryCostTier}). */
	public boolean isWeaponCategoryCostTierAssigned(int tierIndex) throws InvalidXmlElementException {
		return this.decisions.isDecided(weaponCostTierKey(tierIndex));
	}

	/**
	 * Weapon categories that may receive {@code tierIndex}. A category assigned to another tier is
	 * excluded, as is one whose option is disabled (a weapon-firearm category while firearms are off,
	 * see {@link #isCategoryEnabledByOptions(Category)}), while the current tier's existing selection
	 * remains available for reassignment.
	 */
	public List<String> getAvailableWeaponCategoriesForCostTier(int tierIndex) throws InvalidXmlElementException {
		if (this.getProfession() == null || tierIndex < 0 || tierIndex >= this.getWeaponCategoryCostTierCount()) {
			return List.of();
		}
		final List<String> available = new ArrayList<>();
		for (final String categoryId : this.getWeaponCategoryIds()) {
			if (this.isCategoryEnabledByOptions(RulesCatalog.getInstance().getCategory(categoryId))) {
				available.add(categoryId);
			}
		}
		for (int index = 0; index < this.getWeaponCategoryCostTierCount(); index++) {
			if (index != tierIndex) {
				available.remove(this.decisions.getSelectedOption(weaponCostTierKey(index)));
			}
		}
		available.sort(String::compareTo);
		return available;
	}

	/**
	 * Assigns a weapon cost tier only when the category is not already assigned to another tier.
	 * Returns {@code false} without changing the character for an invalid tier or unavailable category.
	 */
	public boolean assignAvailableWeaponCategoryCostTier(int tierIndex, String weaponCategoryId)
			throws InvalidXmlElementException {
		if (!this.getAvailableWeaponCategoriesForCostTier(tierIndex).contains(weaponCategoryId)) {
			return false;
		}
		this.assignWeaponCategoryCostTier(tierIndex, weaponCategoryId);
		return true;
	}

	/**
	 * The weapon-category cost tier assigned so far to {@code weaponCategoryId} (see {@link
	 * #assignWeaponCategoryCostTier}), or {@code null} if no profession is selected, or none of its
	 * tiers have been assigned to it yet.
	 */
	public ProfessionWeaponCostTier getAssignedWeaponCategoryCostTier(String weaponCategoryId) throws InvalidXmlElementException {
		if (this.getProfession() == null) {
			return null;
		}
		for (int i = 0; i < this.getWeaponCategoryCostTierCount(); i++) {
			if (weaponCategoryId.equals(this.decisions.getSelectedOption(weaponCostTierKey(i)))) {
				return this.getWeaponCategoryCostTier(i);
			}
		}
		return null;
	}

	/**
	 * Whether the selected profession forbids {@code trainingId}: either the profession's own
	 * {@link #getProfessionTrainingCost} says so, or {@code trainingId}'s own {@link
	 * Training#getProfessionCost(String)} override does (either side can forbid it, matching legacy's
	 * {@code CharacterPlayer#getAvailableTrainings()}); {@code false} if no profession is selected or
	 * neither side mentions it.
	 */
	public boolean isTrainingForbiddenByProfession(String trainingId) throws InvalidXmlElementException {
		return this.trainingProfessionPreference(trainingId) == TrainingType.FORBIDDEN;
	}

	/** Same as {@link #isTrainingForbiddenByProfession(String)}, for {@link TrainingType#FAVOURITE}. */
	public boolean isTrainingFavouredByProfession(String trainingId) throws InvalidXmlElementException {
		return this.trainingProfessionPreference(trainingId) == TrainingType.FAVOURITE;
	}

	/**
	 * The selected profession's preference for {@code trainingId} (see {@link
	 * #isTrainingForbiddenByProfession}/{@link #isTrainingFavouredByProfession}): the profession's own
	 * side takes priority, falling back to {@code trainingId}'s own override; {@code null} if no
	 * profession is selected or neither side mentions it.
	 */
	private TrainingType trainingProfessionPreference(String trainingId) throws InvalidXmlElementException {
		final ProfessionTrainingCost professionSide = this.getProfessionTrainingCost(trainingId);
		if (professionSide != null) {
			return professionSide.getType();
		}
		final Profession profession = this.getProfession();
		if (profession == null) {
			return null;
		}
		final TrainingProfessionCost trainingSide = RulesCatalog.getInstance().getTraining(trainingId)
				.getProfessionCost(profession.getId());
		return trainingSide == null ? null : trainingSide.getType();
	}

	/**
	 * Whether {@code training} is available to the selected race: either it has no "EXCLUSIVO RAZA"
	 * restriction at all ({@link Training#isAvailableToEveryRace()}), or the selected race's id is
	 * one of {@link Training#getLimitedRaces()}. {@code false} if it is race-restricted and no race
	 * is selected.
	 */
	public boolean isTrainingAvailableForRace(Training training) throws InvalidXmlElementException {
		if (training.isAvailableToEveryRace()) {
			return true;
		}
		final Race race = this.getRace();
		return race != null && training.getLimitedRaces().contains(race.getId());
	}

	/**
	 * Every training currently available to this character, ordered by id. A training is unavailable
	 * when it was already selected, the selected race cannot take it, the selected profession forbids
	 * it, or its development-point cost exceeds the remaining budget; this is the library equivalent
	 * of the legacy training-selection list.
	 */
	public List<String> getAvailableTrainingIds() throws InvalidXmlElementException {
		final List<String> available = new ArrayList<>();
		final List<String> selected = this.getSelectedTrainingIds();
		for (final Training training : RulesCatalog.getInstance().getTrainings()) {
			if (!selected.contains(training.getId()) && this.isTrainingAvailableForRace(training)
					&& !this.isTrainingForbiddenByProfession(training.getId())
					&& this.canAffordTraining(training.getId())) {
				available.add(training.getId());
			}
		}
		available.sort(String::compareTo);
		return available;
	}

	/**
	 * Selects a training for the current level when it is currently available. Returns {@code false}
	 * without changing the character for an unknown, forbidden, race-restricted, already selected, or
	 * unaffordable training.
	 */
	public boolean addTraining(String trainingId) throws InvalidXmlElementException {
		if (!this.getAvailableTrainingIds().contains(trainingId)) {
			return false;
		}
		this.getCurrentLevel().addTraining(trainingId);
		return true;
	}

	/**
	 * Removes a training selected at the current level. Earlier-level selections are immutable from
	 * this operation, matching the legacy editor's current-level scope.
	 */
	public boolean removeCurrentLevelTraining(String trainingId) {
		if (!this.getCurrentLevel().getTrainings().contains(trainingId)) {
			return false;
		}
		this.getCurrentLevel().removeTraining(trainingId);
		return true;
	}

	private boolean canAffordTraining(String trainingId) throws InvalidXmlElementException {
		final Integer cost = this.getTrainingDevelopmentCost(trainingId);
		return cost == null || cost <= this.getRemainingDevelopmentPoints();
	}

	/**
	 * Resolves one target of a selected perk's "choose N" grants ({@link PerkChoiceGrant},
	 * the {@code "{...}"} entries of its "bonuses" column): a grant that already
	 * names a specific category ({@link PerkChoiceGrant#getCategoryId()}) or skill
	 * ({@link PerkChoiceGrant#getSkillId()}) auto-resolves to it (there is nothing
	 * to choose); otherwise {@code selectedTargetId} must be one of {@link
	 * PerkChoiceGrant#getScope()}'s pool (every category/skill, every weapon
	 * category, or every weapon skill, per {@link PerkChoiceScope}).
	 *
	 * <p>{@link PerkChoiceGrant#getOptionsToChoose()} (how many distinct targets a
	 * grant lets the player pick) is validated here. A grant with
	 * {@code optionsToChoose == -1} accepts any non-empty number of distinct
	 * options from its scope.
	 *
	 * <p>A perk's choices are character-wide and decided once, at the level the perk
	 * is taken.</p>
	 *
	 * @param perkId    the selected perk this grant belongs to.
	 * @param grantIndex the grant's index within {@link Perk#getChoiceGrants()}.
	 * @param grant the selected perk grant.
	 * @param selectedTargetId the single target selected from the grant's scope.
	 */
	public String applyPerkChoiceGrant(String perkId, int grantIndex, PerkChoiceGrant grant, String selectedTargetId)
			throws InvalidXmlElementException {
		final List<String> selectedTargetIds = selectedTargetId == null ? null : List.of(selectedTargetId);
		return applyPerkChoiceGrant(perkId, grantIndex, grant, selectedTargetIds).get(0);
	}

	/**
	 * Resolves a perk grant that may choose more than one target.
	 *
	 * @param perkId the selected perk this grant belongs to.
	 * @param grantIndex the grant's index within {@link Perk#getChoiceGrants()}.
	 * @param grant the selected perk grant.
	 * @param selectedTargetIds the distinct targets selected from the grant's scope.
	 * @return the selected targets in the order they were chosen.
	 */
	public List<String> applyPerkChoiceGrant(String perkId, int grantIndex, PerkChoiceGrant grant,
			List<String> selectedTargetIds) throws InvalidXmlElementException {
		final DecisionKey key = DecisionKey.characterWide(DecisionKind.PERK_CHOICE, perkId, grantIndex);
		final Decision decision = this.decideOrReuse(key, () -> {
			// A rank grant targets the individual skills/spell lists of the category, so it is a
			// real choice even though migrated data stores a fixed category id (Poder (Mínimo)).
			if (grant.getCategoryId() != null && grant.getKind() != PerkBonusKind.EXTRA_RANKS) {
				return Decision.fixed(List.of(grant.getCategoryId()));
			}
			if (grant.getSkillId() != null && grant.getKind() != PerkBonusKind.EXTRA_RANKS) {
				return Decision.fixed(List.of(grant.getSkillId()));
			}
			try {
				final int choices = grant.getOptionsToChoose() == null ? 1 : grant.getOptionsToChoose();
				if (choices == -1 && (selectedTargetIds == null || selectedTargetIds.isEmpty())) {
					throw new InvalidDecisionException("At least one target must be selected from " + grant.getScope() + ".");
				}
				final int selectedCount = choices == -1
						? selectedTargetIds.size()
						: choices;
				return Decision.selectMultiple(this.getPerkChoiceGrantOptions(grant),
						selectedTargetIds, selectedCount);
			} catch (final InvalidXmlElementException e) {
				throw new IllegalStateException(e);
			}
		});
		return decision.getSelectedOptions();
	}

	/**
	 * The ids a player may select for {@code grant}. For an ordinary grant that is its fixed
	 * category/skill or the entries of its scope; for a rank grant on a spell-list category it is
	 * the character's spell lists of that classification, mirroring the legacy
	 * {@code PerkLine.createSelectOptionsWindow()} expanding a spell category into its lists.
	 */
	public List<String> getPerkChoiceGrantOptions(PerkChoiceGrant grant) throws InvalidXmlElementException {
		if (grant.getKind() == PerkBonusKind.EXTRA_RANKS && grant.getCategoryId() != null) {
			return this.getSpellListIdsForCategoryId(grant.getCategoryId());
		}
		if (grant.getCategoryId() != null) {
			return List.of(grant.getCategoryId());
		}
		if (grant.getSkillId() != null) {
			return List.of(grant.getSkillId());
		}
		return this.getPerkChoiceScopeOptions(grant.getScope());
	}

	/** Spell-list ids the character can develop in one of the twelve legacy magic categories. */
	private List<String> getSpellListIdsForCategoryId(String categoryId) throws InvalidXmlElementException {
		final MagicListType listType = MagicListType.fromCategoryId(categoryId);
		if (listType == null) {
			return List.of();
		}
		final List<String> ids = new ArrayList<>();
		for (final MagicSpellList list : MagicSpellListFactory.getInstance().getElements()) {
			if (this.classifySpellList(list.getId()) == listType) {
				ids.add(list.getId());
			}
		}
		return ids;
	}

	/** Every category/skill id {@link PerkChoiceScope#getScope()} lets the player pick from. */
	private List<String> getPerkChoiceScopeOptions(PerkChoiceScope scope) throws InvalidXmlElementException {
		final List<String> ids = new ArrayList<>();
		switch (scope) {
			case ANY_CATEGORY -> {
				for (final Category category : RulesCatalog.getInstance().getCategories()) {
					ids.add(category.getId());
				}
			}
			case ANY_WEAPON_CATEGORY -> ids.addAll(this.getWeaponCategoryIds());
			case ANY_SKILL -> {
				for (final Skill skill : RulesCatalog.getInstance().getSkills()) {
					ids.add(skill.getId());
				}
			}
			case ANY_WEAPON_SKILL -> {
				for (final Skill skill : RulesCatalog.getInstance().getSkills()) {
					if (skill.getCategoryId() != null && skill.getCategoryId().startsWith("weapons")) {
						ids.add(skill.getId());
					}
				}
			}
		}
		return ids;
	}

	/** Whether {@code grant}'s resolved target (see {@link #applyPerkChoiceGrant}) is a skill id. */
	private static boolean isPerkChoiceGrantSkillTarget(PerkChoiceGrant grant) {
		return grant.getSkillId() != null || grant.getScope() == PerkChoiceScope.ANY_SKILL
				|| grant.getScope() == PerkChoiceScope.ANY_WEAPON_SKILL;
	}

	/** Whether {@code grant}'s resolved target (see {@link #applyPerkChoiceGrant}) is a category id. */
	private static boolean isPerkChoiceGrantCategoryTarget(PerkChoiceGrant grant) {
		return grant.getCategoryId() != null || grant.getScope() == PerkChoiceScope.ANY_CATEGORY
				|| grant.getScope() == PerkChoiceScope.ANY_WEAPON_CATEGORY;
	}

	/** Every {@link PerkBonus} of every currently selected perk, in selection order. */
	private List<PerkBonus> getSelectedPerkBonuses() throws InvalidXmlElementException {
		final List<PerkBonus> bonuses = new ArrayList<>();
		for (final SelectedPerk selectedPerk : this.selectedPerks) {
			bonuses.addAll(RulesCatalog.getInstance().getPerk(selectedPerk.getPerkId()).getBonuses());
		}
		return bonuses;
	}

	/**
	 * Every already-resolved {@link PerkChoiceGrant} of every currently selected perk (paired with
	 * its resolved target id via {@link #applyPerkChoiceGrant}); a grant nobody has resolved yet
	 * (see {@link #applyPerkChoiceGrant}) contributes nothing until it is.
	 */
	private List<Map.Entry<PerkChoiceGrant, String>> getResolvedPerkChoiceGrants() throws InvalidXmlElementException {
		final List<Map.Entry<PerkChoiceGrant, String>> resolved = new ArrayList<>();
		for (final SelectedPerk selectedPerk : this.selectedPerks) {
			final Perk perk = RulesCatalog.getInstance().getPerk(selectedPerk.getPerkId());
			final List<PerkChoiceGrant> grants = perk.getChoiceGrants();
			for (int i = 0; i < grants.size(); i++) {
				final PerkChoiceGrant grant = grants.get(i);
				final DecisionKey key = DecisionKey.characterWide(DecisionKind.PERK_CHOICE, perk.getId(), i);
				if (this.decisions.isDecided(key)) {
					for (final String selectedOption : this.decisions.get(key).getSelectedOptions()) {
						resolved.add(Map.entry(grant, selectedOption));
					}
				} else if (grant.getCategoryId() != null && grant.getKind() != PerkBonusKind.EXTRA_RANKS) {
					resolved.add(Map.entry(grant, grant.getCategoryId()));
				} else if (grant.getSkillId() != null && grant.getKind() != PerkBonusKind.EXTRA_RANKS) {
					resolved.add(Map.entry(grant, grant.getSkillId()));
				}
			}
		}
		return resolved;
	}

	/**
	 * The flat bonus every selected perk grants characteristic {@code abbreviation}, or 0. Only
	 * {@link PerkBonusKind#FLAT} bonuses count: {@link PerkBonusKind#CONDITIONAL} ones only apply
	 * under some condition described in the perk's free-text description, which is not modeled.
	 */
	public Integer getPerkCharacteristicBonus(CharacteristicAbbreviation abbreviation) throws InvalidXmlElementException {
		int total = 0;
		for (final PerkBonus bonus : this.getSelectedPerkBonuses()) {
			if (bonus.getCharacteristic() == abbreviation && bonus.getKind() == PerkBonusKind.FLAT) {
				total += bonus.getValue();
			}
		}
		return total;
	}

	/** Same as {@link #getPerkCharacteristicBonus}, for {@link PerkBonus#isAppearance()}. */
	public int getPerkAppearanceBonus() throws InvalidXmlElementException {
		int total = 0;
		for (final PerkBonus bonus : this.getSelectedPerkBonuses()) {
			if (bonus.isAppearance() && bonus.getKind() == PerkBonusKind.FLAT) {
				total += bonus.getValue();
			}
		}
		return total;
	}

	/**
	 * Same as {@link #getPerkCharacteristicBonus}, for {@link PerkBonus#isArmor()}: unlike every
	 * other per-perk-bonus total, this is <strong>not</strong> the sum of every one (matching the
	 * legacy {@code Perk#getArmourClass()}/{@code CharacterPlayer#getArmourClass()}): a perk's own
	 * armor type bonus fully replaces the character's base armor type (1) instead of adding to it,
	 * and only the single highest one among every selected perk applies. See {@link
	 * #getArmourClass()} for the actual, ready-to-use total.
	 */
	private int getPerkArmorBonus() throws InvalidXmlElementException {
		int highest = 0;
		for (final PerkBonus bonus : this.getSelectedPerkBonuses()) {
			if (bonus.isArmor() && bonus.getKind() == PerkBonusKind.FLAT && bonus.getValue() > highest) {
				highest = bonus.getValue();
			}
		}
		return highest;
	}

	/**
	 * The character's own armor type/class (1 by default; a suit of natural armor, or a perk like a
	 * tough hide, can replace it with a higher one, but never lower), matching the legacy {@code
	 * CharacterPlayer#getArmourClass()} exactly (which only looks at perks; a race's own natural
	 * armor - see {@link Race#getNaturalArmorType()} - is not folded in here, matching legacy, where
	 * it is a completely separate, unrelated field).
	 */
	public int getArmourClass() throws InvalidXmlElementException {
		return Math.max(1, this.getPerkArmorBonus());
	}

	/** Same as {@link #getPerkCharacteristicBonus}, for {@link PerkBonus#isMovement()}. */
	public int getPerkMovementBonus() throws InvalidXmlElementException {
		int total = 0;
		for (final PerkBonus bonus : this.getSelectedPerkBonuses()) {
			if (bonus.isMovement() && bonus.getKind() == PerkBonusKind.FLAT) {
				total += bonus.getValue();
			}
		}
		return total;
	}

	/**
	 * The character's own movement rate in feet per round (15 base, plus 1 per point of {@link
	 * CharacteristicAbbreviation#QUICKNESS} bonus, plus every selected perk's flat movement bonus),
	 * matching the legacy {@code CharacterPlayer#getMovementCapacity()} exactly.
	 */
	public int getMovementCapacity() throws InvalidXmlElementException {
		return 15 + this.getCharacteristicTotalBonus(CharacteristicAbbreviation.QUICKNESS) + this.getPerkMovementBonus();
	}

	/**
	 * The character's own defensive bonus (3 times {@link CharacteristicAbbreviation#QUICKNESS}'s
	 * total bonus, plus {@link #getItemBonus(BonusType, String)} for {@link BonusType#DEFENSIVE_BONUS}),
	 * matching the legacy {@code CharacterPlayer#getDefensiveBonus()} exactly.
	 */
	public int getDefensiveBonus() throws InvalidXmlElementException {
		return this.getCharacteristicTotalBonus(CharacteristicAbbreviation.QUICKNESS) * 3
				+ this.getItemBonus(BonusType.DEFENSIVE_BONUS, null);
	}

	/**
	 * Picks {@code training.getSpecialItems().get(itemIndex)} (one of the training's own "ESPECIAL"
	 * background items, see {@link TrainingSpecialItem}), matching the legacy {@code
	 * CharacterPlayer#addTrainingEquipment(Training, int)}: adds it as a {@link MagicObject} (see
	 * {@link #addMagicItem(MagicObject)}) if it is magic (see {@link TrainingSpecialItem#isMagic()}
	 * and {@link MagicObject#forTrainingSpecialItem}), or as plain {@link Equipment} (see {@link
	 * #addStandardEquipment(Equipment)}) otherwise.
	 *
	 * <p><strong>Deliberate fix of a legacy bug:</strong> the legacy version only ever created a
	 * {@code MagicObject} for a {@link TrainingItemType#SKILL} item, silently dropping any {@link
	 * TrainingItemType#CATEGORY} item that had a real bonus/target (its {@code isMagic()} was {@code
	 * true}, yet it was added to neither of the character's two equipment buckets at all). Here, both
	 * {@link TrainingItemType#SKILL} and {@link TrainingItemType#CATEGORY} magic items are added as a
	 * {@link MagicObject}, consistent with {@link TrainingSpecialItem#isMagic()} itself covering both.
	 * A magic item of any other type (e.g. {@link TrainingItemType#WEAPON_CLOSE_COMBAT}, a "any
	 * close-combat weapon" marker) still grants no actual bonus, matching legacy: there is no
	 * per-weapon-category/per-armor item bonus mechanic at all.</p>
	 */
	public void applyTrainingSpecialItem(Training training, int itemIndex) {
		final TrainingSpecialItem item = training.getSpecialItems().get(itemIndex);
		this.decisions.set(DecisionKey.atLevel(DecisionKind.TRAINING_SPECIAL_ITEM, training.getId(), itemIndex,
				this.getLevel()), Decision.fixed(List.of(String.valueOf(itemIndex))).recordedAtLevel(this.getLevel()));
		if (item.isMagic()) {
			this.addMagicItem(MagicObject.forTrainingSpecialItem(item));
		} else {
			this.addStandardEquipment(new Equipment(item.getName(), item.getDescription()));
		}
	}

	/** Every magic item the character owns, matching the legacy {@code getAllMagicItems()}. */
	public List<MagicObject> getAllMagicItems() {
		return Collections.unmodifiableList(this.magicItems);
	}

	/** Adds {@code magicObject} to {@link #getAllMagicItems()}, matching the legacy {@code addMagicItem(MagicObject)}. */
	public void addMagicItem(MagicObject magicObject) {
		if (magicObject != null) {
			this.magicItems.add(magicObject);
		}
	}

	/** Removes {@code magicObject} from {@link #getAllMagicItems()}, matching the legacy {@code removeMagicItem}. */
	public void removeMagicItem(MagicObject magicObject) {
		this.magicItems.remove(magicObject);
	}

	/** Every non-magic equipment the character owns, matching the legacy {@code getAllNotMagicEquipment()}. */
	public Set<Equipment> getAllNotMagicEquipment() {
		return Collections.unmodifiableSet(this.standardEquipment);
	}

	/** Same as {@link #getAllNotMagicEquipment()}, matching the legacy {@code getStandardEquipment()}. */
	public Set<Equipment> getStandardEquipment() {
		return this.getAllNotMagicEquipment();
	}

	/** Adds {@code equipment}, matching the legacy {@code addStandardEquipment(Equipment)}. */
	public void addStandardEquipment(Equipment equipment) {
		if (equipment != null) {
			this.standardEquipment.add(equipment);
		}
	}

	/** Removes {@code equipment}, matching the legacy {@code removeStandardEquipment(Equipment)}. */
	public void removeStandardEquipment(Equipment equipment) {
		this.standardEquipment.remove(equipment);
	}

	/**
	 * The best (highest) bonus any of {@link #getAllMagicItems()} grants of {@code type} to {@code
	 * targetId} (a skill/category id for {@link BonusType#SKILL}/{@link BonusType#CATEGORY}, {@code
	 * null} for {@link BonusType#DEFENSIVE_BONUS}, which has no target), matching the legacy {@code
	 * getItemBonus(Category)}/{@code getItemBonus(Skill)}/{@code getItemBonus(BonusType)} exactly:
	 * <strong>the best single item wins, they do not stack</strong> (Rolemaster's rule that same-kind
	 * magic items do not add up).
	 */
	public int getItemBonus(BonusType type, String targetId) {
		int max = 0;
		for (final MagicObject magicObject : this.getAllMagicItems()) {
			final int value = type == BonusType.DEFENSIVE_BONUS ? magicObject.getObjectBonus(type)
					: type == BonusType.CATEGORY ? magicObject.getCategoryBonus(targetId)
					: magicObject.getSkillBonus(targetId);
			if (value > max) {
				max = value;
			}
		}
		return max;
	}

	/**
	 * The character's own current power points: the selected race's own power point progression (see
	 * {@link Race#getProgressionRankValue(String, int)}) for {@link #getSkillTotalRanks(String)}
	 * ranks of {@code "powerPointDevelopment"}, averaged across every one of {@link
	 * #getRealmsOfMagic()} that has one (see {@link RealmOfMagic#getPowerPointProgressionKey()};
	 * {@link RealmOfMagic#RACE} does not), matching the legacy {@code CharacterPlayer#getPowerPoints()}
	 * (by way of {@code Skill#getRankValue}'s {@code PPD} case) exactly. 0 without a race selected or
	 * without any realm of magic.
	 */
	public int getPowerPoints() throws InvalidXmlElementException {
		return this.getPowerPointsRankValue(this.getSkillTotalRanks("powerPointDevelopment"));
	}

	/** Hit points granted by ranks in Physical Development according to the selected race. */
	public int getHitPoints() throws InvalidXmlElementException {
		return this.getPhysicalDevelopmentRankValue(this.getSkillTotalRanks("physicalDevelopment"));
	}

	/**
	 * The value {@code ranks} ranks in a skill of {@code category} are worth, matching the legacy
	 * {@code Skill#getRankValue}: the category's own progression table for the four types that define
	 * one, but the selected race's own progression for the two development types
	 * ({@link CategoryType#PD} and {@link CategoryType#PPD}), whose own tables are all-zero.
	 *
	 * <p>Public because the legacy character sheet painted it separately: it showed this rank value
	 * in its own column, next to the skill's flat bonuses (see {@link #getSkillDevelopmentBonus(Category,
	 * String)}, which is this value plus those bonuses).</p>
	 */
	public Integer getSkillRankValue(Category category, int ranks) throws InvalidXmlElementException {
		if (category == null) {
			return 0;
		}
		if (category.getType() == CategoryType.PD) {
			return this.getPhysicalDevelopmentRankValue(ranks);
		}
		if (category.getType() == CategoryType.PPD) {
			return this.getPowerPointsRankValue(ranks);
		}
		return category.getSkillRankBonus(ranks);
	}

	/**
	 * {@code ranks} ranks in Physical Development according to the selected race's own progression
	 * (the same value as {@link #getHitPoints()}, but for an arbitrary rank count), matching the
	 * legacy {@code Skill#getRankValue}'s {@code PD} case, which reads the race's
	 * {@code physicalDevelopment} table instead of the category's. 0 without a race selected.
	 */
	private int getPhysicalDevelopmentRankValue(int ranks) throws InvalidXmlElementException {
		final Race race = this.getRace();
		if (race == null) {
			return 0;
		}
		final Integer value = race.getProgressionRankValue("physicalDevelopment", ranks);
		return value == null ? 0 : value;
	}

	/**
	 * {@code ranks} ranks in Power Point Development according to the selected race's own progression,
	 * averaged across every one of {@link #getRealmsOfMagic()} exactly as {@link #getPowerPoints()}
	 * does for the character's own current power points (the legacy {@code Skill#getRankValue}'s
	 * {@code PPD} case sums each realm's own table over the character's realms and divides by how many
	 * there are, not just by how many have a table). 0 without a race selected or without any realm of
	 * magic.
	 */
	private int getPowerPointsRankValue(int ranks) throws InvalidXmlElementException {
		final Race race = this.getRace();
		final List<RealmOfMagic> realms = this.getRealmsOfMagic();
		if (race == null || realms.isEmpty()) {
			return 0;
		}
		int total = 0;
		for (final RealmOfMagic realm : realms) {
			final String key = realm.getPowerPointProgressionKey();
			if (key != null) {
				final Integer value = race.getProgressionRankValue(key, ranks);
				if (value != null) {
					total += value;
				}
			}
		}
		return total / realms.size();
	}

	/**
	 * The averaged power point progression table itself (the 5 raw numbers of the progression cost
	 * string, e.g. {@code [0, 6, 5, 4, 3]} for {@code "0/6/5/4/3"}: the flat value for 0 ranks, then
	 * the per-rank value for each of the 1-10/11-20/21-30/31+ brackets), averaged the same way as
	 * {@link #getPowerPoints()} (across every one of {@link #getRealmsOfMagic()} that has a
	 * progression key, see {@link RealmOfMagic#getPowerPointProgressionKey()}), matching the legacy
	 * {@code CharacterPlayer#getPowerPointsDevelopmentCost()} exactly. An empty list without a race
	 * selected or without any realm of magic.
	 */
	public List<Float> getPowerPointsDevelopmentCost() throws InvalidXmlElementException {
		final Race race = this.getRace();
		final List<RealmOfMagic> realms = this.getRealmsOfMagic();
		final List<Float> result = new ArrayList<>();
		if (race == null || realms.isEmpty()) {
			return result;
		}
		for (int i = 0; i < 5; i++) {
			float total = 0;
			for (final RealmOfMagic realm : realms) {
				final String key = realm.getPowerPointProgressionKey();
				if (key != null) {
					final List<Float> raw = race.getProgressionRankValueTable(key);
					if (raw != null) {
						total += raw.get(i);
					}
				}
			}
			result.add(total / realms.size());
		}
		return result;
	}


	/** Same as {@link #getPerkCharacteristicBonus}, for {@link PerkBonus#getResistanceType()}. */
	public Integer getPerkResistanceBonus(ResistanceType resistanceType) throws InvalidXmlElementException {
		int total = 0;
		for (final PerkBonus bonus : this.getSelectedPerkBonuses()) {
			if (bonus.getResistanceType() == resistanceType && bonus.getKind() == PerkBonusKind.FLAT) {
				total += bonus.getValue();
			}
		}
		return total;
	}

	/**
	 * The flat bonus every selected perk grants skill {@code skillId}, or 0: either directly
	 * ({@link PerkBonus#getSkillId()}) or through an already-resolved choice grant that targets it
	 * (see {@link #applyPerkChoiceGrant}). {@link PerkBonusKind#PER_RANK} bonuses are not included
	 * here; see {@link #getPerkSkillRankBonus(String)}.
	 */
	public Integer getPerkSkillBonus(String skillId) throws InvalidXmlElementException {
		int total = 0;
		for (final PerkBonus bonus : this.getSelectedPerkBonuses()) {
			if (skillId.equals(bonus.getSkillId()) && bonus.getKind() == PerkBonusKind.FLAT) {
				total += bonus.getValue();
			}
		}
		for (final Map.Entry<PerkChoiceGrant, String> resolved : this.getResolvedPerkChoiceGrants()) {
			final PerkChoiceGrant grant = resolved.getKey();
			if (isPerkChoiceGrantSkillTarget(grant) && skillId.equals(resolved.getValue())
					&& grant.getKind() == PerkBonusKind.FLAT) {
				total += grant.getValue();
			}
		}
		return total;
	}

	/** Same as {@link #getPerkSkillBonus(String)}, for {@link PerkBonus#getCategoryId()}. */
	public Integer getPerkCategoryBonus(String categoryId) throws InvalidXmlElementException {
		int total = 0;
		for (final PerkBonus bonus : this.getSelectedPerkBonuses()) {
			if (categoryId.equals(bonus.getCategoryId()) && bonus.getKind() == PerkBonusKind.FLAT) {
				total += bonus.getValue();
			}
		}
		for (final Map.Entry<PerkChoiceGrant, String> resolved : this.getResolvedPerkChoiceGrants()) {
			final PerkChoiceGrant grant = resolved.getKey();
			if (isPerkChoiceGrantCategoryTarget(grant) && categoryId.equals(resolved.getValue())
					&& grant.getKind() == PerkBonusKind.FLAT) {
				total += grant.getValue();
			}
		}
		return total;
	}

	/**
	 * The sum of every {@link PerkBonusKind#PER_RANK} bonus a selected perk grants skill
	 * {@code skillId} (a bonus applied to every rank bought, e.g. "+4 to every rank of X"). It is
	 * already multiplied into {@link #getSkillDevelopmentBonus(Category, String)} by the skill's
	 * "real ranks", exactly like the legacy {@code getPerkSkillRanksBonus}; the raw sum is kept
	 * available for callers that need it on its own.
	 */
	public Integer getPerkSkillRankBonus(String skillId) throws InvalidXmlElementException {
		int total = 0;
		for (final PerkBonus bonus : this.getSelectedPerkBonuses()) {
			if (skillId.equals(bonus.getSkillId()) && bonus.getKind() == PerkBonusKind.PER_RANK) {
				total += bonus.getValue();
			}
		}
		for (final Map.Entry<PerkChoiceGrant, String> resolved : this.getResolvedPerkChoiceGrants()) {
			final PerkChoiceGrant grant = resolved.getKey();
			if (isPerkChoiceGrantSkillTarget(grant) && skillId.equals(resolved.getValue())
					&& grant.getKind() == PerkBonusKind.PER_RANK) {
				total += grant.getValue();
			}
		}
		return total;
	}

	/** Same as {@link #getPerkSkillRankBonus(String)}, for {@link PerkBonus#getCategoryId()}. */
	public Integer getPerkCategoryRankBonus(String categoryId) throws InvalidXmlElementException {
		int total = 0;
		for (final PerkBonus bonus : this.getSelectedPerkBonuses()) {
			if (categoryId.equals(bonus.getCategoryId()) && bonus.getKind() == PerkBonusKind.PER_RANK) {
				total += bonus.getValue();
			}
		}
		for (final Map.Entry<PerkChoiceGrant, String> resolved : this.getResolvedPerkChoiceGrants()) {
			final PerkChoiceGrant grant = resolved.getKey();
			if (isPerkChoiceGrantCategoryTarget(grant) && categoryId.equals(resolved.getValue())
					&& grant.getKind() == PerkBonusKind.PER_RANK) {
				total += grant.getValue();
			}
		}
		return total;
	}

	/**
	 * Ranks a selected perk grants outright to a skill/spell list, rather than a bonus applied to
	 * each bought rank. The legacy {@code "Poder (Mínimo)"} entry ({@code "{Listas Básicas de
	 * Hechizos} (3r)[3]"}) let the player pick three spell lists and added one rank to each (the
	 * legacy {@code getPreviousRanks(Skill)} counted one per {@code skillsRanksChosen} entry);
	 * modeling it as {@link PerkBonusKind#PER_RANK} instead multiplied every bought rank and never
	 * created those ranks. Both fixed bonuses and resolved choice grants are counted here and by
	 * {@link #getSkillTotalRanks(String)}.
	 */
	public Integer getPerkGrantedSkillRanks(String skillId) {
		int total = 0;
		try {
			for (final PerkBonus bonus : this.getSelectedPerkBonuses()) {
				if (skillId.equals(bonus.getSkillId()) && bonus.getKind() == PerkBonusKind.EXTRA_RANKS) {
					total += bonus.getValue();
				}
			}
			for (final Map.Entry<PerkChoiceGrant, String> resolved : this.getResolvedPerkChoiceGrants()) {
				final PerkChoiceGrant grant = resolved.getKey();
				if (grant.getKind() == PerkBonusKind.EXTRA_RANKS && skillId.equals(resolved.getValue())) {
					// Every selected target gets its own rank (legacy getPreviousRanks adds +1 per
					// chosen skill/spell list), instead of +N to a single generic skill.
					total += grant.getValue() == null ? 1 : grant.getValue();
				}
			}
		} catch (final InvalidXmlElementException e) {
			// A corrupt catalog must not break the rank total; every other rank source degrades the
			// same way through its own lookup, so this simply contributes no perk-granted ranks.
			return 0;
		}
		return total;
	}

	/**
	 * The sum of every {@link PerkBonusKind#CONDITIONAL} bonus a selected perk grants skill
	 * {@code skillId}: not included in {@link #getSkillDevelopmentBonus}, matching the legacy
	 * {@code getConditionalPerkBonus(Skill)} being a separate query from {@code getPerkBonus(Skill)}
	 * (it only applies under some condition described in the perk's free-text description, which
	 * consuming code must check itself).
	 */
	public Integer getPerkSkillConditionalBonus(String skillId) throws InvalidXmlElementException {
		int total = 0;
		for (final PerkBonus bonus : this.getSelectedPerkBonuses()) {
			if (skillId.equals(bonus.getSkillId()) && bonus.getKind() == PerkBonusKind.CONDITIONAL) {
				total += bonus.getValue();
			}
		}
		return total;
	}

	/** Same as {@link #getPerkSkillConditionalBonus(String)}, for {@link PerkBonus#getCategoryId()}. */
	public Integer getPerkCategoryConditionalBonus(String categoryId) throws InvalidXmlElementException {
		int total = 0;
		for (final PerkBonus bonus : this.getSelectedPerkBonuses()) {
			if (categoryId.equals(bonus.getCategoryId()) && bonus.getKind() == PerkBonusKind.CONDITIONAL) {
				total += bonus.getValue();
			}
		}
		return total;
	}

	/** Whether a selected perk (or an already-resolved choice grant) makes {@code skillId} restricted. */
	public boolean isSkillRestrictedByPerk(String skillId) throws InvalidXmlElementException {
		for (final PerkBonus bonus : this.getSelectedPerkBonuses()) {
			if (skillId.equals(bonus.getSkillId()) && bonus.getKind() == PerkBonusKind.MAKES_RESTRICTED) {
				return true;
			}
		}
		for (final Map.Entry<PerkChoiceGrant, String> resolved : this.getResolvedPerkChoiceGrants()) {
			final PerkChoiceGrant grant = resolved.getKey();
			if (isPerkChoiceGrantSkillTarget(grant) && skillId.equals(resolved.getValue())
					&& grant.getKind() == PerkBonusKind.MAKES_RESTRICTED) {
				return true;
			}
		}
		return false;
	}

	/** Same as {@link #isSkillRestrictedByPerk(String)}, for {@link PerkBonusKind#MAKES_COMMON}. */
	public boolean isSkillCommonByPerk(String skillId) throws InvalidXmlElementException {
		for (final PerkBonus bonus : this.getSelectedPerkBonuses()) {
			if (skillId.equals(bonus.getSkillId()) && bonus.getKind() == PerkBonusKind.MAKES_COMMON) {
				return true;
			}
		}
		for (final Map.Entry<PerkChoiceGrant, String> resolved : this.getResolvedPerkChoiceGrants()) {
			final PerkChoiceGrant grant = resolved.getKey();
			if (isPerkChoiceGrantSkillTarget(grant) && skillId.equals(resolved.getValue())
					&& grant.getKind() == PerkBonusKind.MAKES_COMMON) {
				return true;
			}
		}
		return false;
	}

	/** Same as {@link #isSkillRestrictedByPerk(String)}, for {@link PerkBonus#getCategoryId()}. */
	public boolean isCategoryRestrictedByPerk(String categoryId) throws InvalidXmlElementException {
		for (final PerkBonus bonus : this.getSelectedPerkBonuses()) {
			if (categoryId.equals(bonus.getCategoryId()) && bonus.getKind() == PerkBonusKind.MAKES_RESTRICTED) {
				return true;
			}
		}
		for (final Map.Entry<PerkChoiceGrant, String> resolved : this.getResolvedPerkChoiceGrants()) {
			final PerkChoiceGrant grant = resolved.getKey();
			if (isPerkChoiceGrantCategoryTarget(grant) && categoryId.equals(resolved.getValue())
					&& grant.getKind() == PerkBonusKind.MAKES_RESTRICTED) {
				return true;
			}
		}
		return false;
	}

	/** Same as {@link #isCategoryRestrictedByPerk(String)}, for {@link PerkBonusKind#MAKES_COMMON}. */
	public boolean isCategoryCommonByPerk(String categoryId) throws InvalidXmlElementException {
		for (final PerkBonus bonus : this.getSelectedPerkBonuses()) {
			if (categoryId.equals(bonus.getCategoryId()) && bonus.getKind() == PerkBonusKind.MAKES_COMMON) {
				return true;
			}
		}
		for (final Map.Entry<PerkChoiceGrant, String> resolved : this.getResolvedPerkChoiceGrants()) {
			final PerkChoiceGrant grant = resolved.getKey();
			if (isPerkChoiceGrantCategoryTarget(grant) && categoryId.equals(resolved.getValue())
					&& grant.getKind() == PerkBonusKind.MAKES_COMMON) {
				return true;
			}
		}
		return false;
	}

	/**
	 * The selected race's fixed bonus/penalty to {@code resistanceType}'s resistance roll, or 0 if no
	 * race is selected or it grants none.
	 */
	public Integer getResistanceRaceBonus(ResistanceType resistanceType) throws InvalidXmlElementException {
		final Race race = this.getRace();
		return race == null ? 0 : race.getResistanceBonuses().getOrDefault(resistanceType.name(), 0);
	}

	/**
	 * {@code resistanceType}'s total resistance bonus, matching the legacy {@code
	 * CharacterPlayer#getResistanceBonus(ResistanceType)} exactly: 3 times {@link
	 * #getCharacteristicTotalBonus(CharacteristicAbbreviation)} of that resistance's own governing
	 * characteristic (e.g. {@link CharacteristicAbbreviation#EMPATHY} for {@link
	 * ResistanceType#ESSENCE}; {@link ResistanceType#PSIONIC}/{@link ResistanceType#COLD}/{@link
	 * ResistanceType#HEAT} have none), plus the selected race's fixed bonus, plus every selected
	 * perk's flat bonus to it (see {@link #getPerkResistanceBonus(ResistanceType)}), plus every
	 * selected perk's flat "TR Reino" ("resistance to your own realm of magic") bonus (see {@link
	 * PerkBonus#getUnresolvedTargetId()}) if {@code resistanceType} matches one of the character's
	 * own {@link #getRealmsOfMagic()} ({@link ResistanceType#CHANNELING}/{@link
	 * ResistanceType#ESSENCE}/{@link ResistanceType#MENTALISM}/{@link ResistanceType#PSIONIC} share
	 * their name with the matching {@link RealmOfMagic}).
	 */
	public Integer getResistanceTotalBonus(ResistanceType resistanceType) throws InvalidXmlElementException {
		return this.getCharacteristicResistanceBonus(resistanceType) + this.getResistanceRaceBonus(resistanceType)
				+ this.getPerkResistanceBonus(resistanceType) + this.getPerkOwnRealmResistanceBonus(resistanceType);
	}

	/** 3 times the resistance's own governing characteristic's total bonus, or 0 if it has none. */
	private Integer getCharacteristicResistanceBonus(ResistanceType resistanceType) throws InvalidXmlElementException {
		final CharacteristicAbbreviation characteristic = switch (resistanceType) {
			case CHANNELING -> CharacteristicAbbreviation.INTUITION;
			case ESSENCE -> CharacteristicAbbreviation.EMPATHY;
			case MENTALISM -> CharacteristicAbbreviation.PRESENCE;
			case POISON, DISEASE -> CharacteristicAbbreviation.CONSTITUTION;
			case FEAR -> CharacteristicAbbreviation.SELF_DISCIPLINE;
			case PSIONIC, COLD, HEAT -> CharacteristicAbbreviation.NONE;
		};
		return this.getCharacteristicTotalBonus(characteristic) * 3;
	}

	private static final String OWN_REALM_RESISTANCE_UNRESOLVED_TARGET_ID = "realm";

	/**
	 * The flat bonus every selected perk grants to {@code resistanceType} through the "TR Reino"
	 * marker (see {@link #getResistanceTotalBonus}'s javadoc), or 0 if {@code resistanceType} does not
	 * match the name of any of the character's own {@link #getRealmsOfMagic()}.
	 */
	private Integer getPerkOwnRealmResistanceBonus(ResistanceType resistanceType) throws InvalidXmlElementException {
		boolean isOwnRealm = false;
		for (final RealmOfMagic realm : this.getRealmsOfMagic()) {
			if (realm.name().equals(resistanceType.name())) {
				isOwnRealm = true;
				break;
			}
		}
		if (!isOwnRealm) {
			return 0;
		}
		int total = 0;
		for (final PerkBonus bonus : this.getSelectedPerkBonuses()) {
			if (OWN_REALM_RESISTANCE_UNRESOLVED_TARGET_ID.equals(bonus.getUnresolvedTargetId())
					&& bonus.getKind() == PerkBonusKind.FLAT) {
				total += bonus.getValue();
			}
		}
		return total;
	}

	/**
	 * Whether the selected race restricts profession {@code professionId} (the "PROFESIONES
	 * PROHIBIDAS" section), or {@code false} if no race is selected.
	 */
	private static final String GROUP_TOKEN_PREFIX = "group:";

	/**
	 * Whether {@code professionId} matches reference {@code token} from a race's "PROFESIONES
	 * PROHIBIDAS" section: a plain token matches by id; a {@code "group:"} token matches every
	 * profession that casts in that magic realm (matching the legacy {@code
	 * MagicFactory#getSpellCasters(RealmOfMagic)}, resolved here through {@link
	 * Profession#getMagicRealms()} instead, since no magic-list catalog exists).
	 */
	/**
	 * Whether {@code professionId} matches reference {@code token} from a race's "PROFESIONES
	 * PROHIBIDAS" section: a plain token matches by id (even if {@code professionId} does not name a
	 * real, migrated profession - a handful of real race files list one that does not, e.g. a
	 * training name by mistake, always inert); a {@code "group:"} token matches every profession
	 * that casts in that magic realm (matching the legacy {@code
	 * MagicFactory#getSpellCasters(RealmOfMagic)}, resolved here through {@link
	 * Profession#getMagicRealms()} instead, since no magic-list catalog exists), which needs
	 * {@code professionId} to actually resolve (never true otherwise).
	 */
	private boolean professionMatchesReference(String professionId, String token) throws InvalidXmlElementException {
		if (!token.startsWith(GROUP_TOKEN_PREFIX)) {
			return professionId.equals(token);
		}
		final RealmOfMagic realm;
		try {
			realm = RealmOfMagic.valueOf(token.substring(GROUP_TOKEN_PREFIX.length()).toUpperCase());
		} catch (final IllegalArgumentException e) {
			return false;
		}
		final Profession profession;
		try {
			profession = RulesCatalog.getInstance().getProfession(professionId);
		} catch (final InvalidXmlElementException e) {
			return false;
		}
		for (final RealmOfMagicGrant grant : profession.getMagicRealms()) {
			if (grant.getOptions().contains(realm)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Whether {@code professionId} is restricted by the selected race's "PROFESIONES PROHIBIDAS"
	 * section, or {@code false} if no race is selected. Once {@link Race#getExcludedProfessionIds()}
	 * is non-empty the section's meaning flips (matching the legacy per-file "exception" flag): the
	 * union of {@link Race#getRestrictedProfessionIds()} and {@link Race#getExcludedProfessionIds()}
	 * becomes the only professions the race is <em>allowed</em> to take, everything else restricted.
	 */
	public boolean isProfessionRestrictedByRace(String professionId) throws InvalidXmlElementException {
		final Race race = this.getRace();
		if (race == null) {
			return false;
		}
		if (!race.getExcludedProfessionIds().isEmpty()) {
			for (final String token : concat(race.getRestrictedProfessionIds(), race.getExcludedProfessionIds())) {
				if (this.professionMatchesReference(professionId, token)) {
					return false;
				}
			}
			return true;
		}
		for (final String token : race.getRestrictedProfessionIds()) {
			if (this.professionMatchesReference(professionId, token)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Every profession id the selected race allows (every profession {@link RulesCatalog} knows about,
	 * minus {@link #isProfessionRestrictedByRace(String)}), or every known profession if no race is
	 * selected, matching the legacy {@code Race#getAvailableProfessions()}.
	 */
	public List<String> getAvailableProfessionIds() throws InvalidXmlElementException {
		final List<String> ids = new ArrayList<>();
		for (final Profession profession : RulesCatalog.getInstance().getProfessions()) {
			if (!this.isProfessionRestrictedByRace(profession.getId())) {
				ids.add(profession.getId());
			}
		}
		return ids;
	}

	/**
	 * Whether {@code cultureId} matches reference {@code token} from a race's "CULTURAS DISPONIBLES"
	 * section: {@code "all"} matches every culture; a plain token matches by id; a {@code "group:"}
	 * token matches every culture whose id contains it (case-insensitively), matching the legacy
	 * {@code CultureFactory#getAvailableCulturesSubString(String)}.
	 */
	private boolean cultureMatchesReference(String cultureId, String token) {
		if (token.startsWith(GROUP_TOKEN_PREFIX)) {
			return cultureId.toLowerCase().contains(token.substring(GROUP_TOKEN_PREFIX.length()).toLowerCase());
		}
		return cultureId.equals(token);
	}

	/**
	 * Whether the selected race allows culture {@code cultureId} (its "CULTURAS DISPONIBLES" section,
	 * {@link Race#getCultureIds()}), or {@code false} if no race is selected. Once {@link
	 * Race#getExcludedCultureIds()} is non-empty the section's meaning flips (matching the legacy
	 * per-file "exception" flag): the union of {@link Race#getCultureIds()} and {@link
	 * Race#getExcludedCultureIds()} becomes the cultures <em>excluded</em> from "every culture is
	 * available", instead of being the only ones available.
	 */
	public boolean isCultureAvailableForRace(String cultureId) throws InvalidXmlElementException {
		final Race race = this.getRace();
		if (race == null) {
			return false;
		}
		if (!race.getExcludedCultureIds().isEmpty()) {
			for (final String token : concat(race.getCultureIds(), race.getExcludedCultureIds())) {
				if (this.cultureMatchesReference(cultureId, token)) {
					return false;
				}
			}
			return true;
		}
		for (final String token : race.getCultureIds()) {
			if ("all".equals(token) || this.cultureMatchesReference(cultureId, token)) {
				return true;
			}
		}
		return false;
	}

	private static List<String> concat(List<String> first, List<String> second) {
		final List<String> combined = new ArrayList<>(first);
		combined.addAll(second);
		return combined;
	}

	/**
	 * Every culture id the selected race allows, restricted to cultures {@link RulesCatalog} actually
	 * knows about (a race may list a culture belonging to a module that is not currently enabled),
	 * matching the legacy {@code Race#getAvailableCultures()}; empty if no race is selected.
	 */
	public List<String> getAvailableCultureIds() throws InvalidXmlElementException {
		final Race race = this.getRace();
		if (race == null) {
			return List.of();
		}
		final List<String> ids = new ArrayList<>();
		for (final Culture culture : RulesCatalog.getInstance().getCultures()) {
			if (this.isCultureAvailableForRace(culture.getId())) {
				ids.add(culture.getId());
			}
		}
		return ids;
	}

	/**
	 * Resolves one of the selected profession's "choose N skills from a category/list" grants
	 * ({@link ProfessionSkillGrant}, one of {@link Profession#getCommonSkillChoices()}/{@link
	 * Profession#getProfessionalSkillChoices()}/{@link Profession#getRestrictedSkillChoices()}):
	 * validates {@code selectedSkillIds} is exactly {@link ProfessionSkillGrant#getRanksToChoose()}
	 * distinct skill ids, all from the grant's pool (every skill of {@link
	 * ProfessionSkillGrant#getCategoryId()} if set, otherwise {@link
	 * ProfessionSkillGrant#getSkillOptions()}), and records the choice; a skill this resolves
	 * classifies the same way as one of {@link Profession#getCommonSkillIds()}/etc. (see {@link
	 * #isSkillCommon}/{@link #isSkillRestricted}/{@link #isSkillProfessional}).
	 *
	 * <p>A profession is decided once at creation, so every choice is character-wide.</p>
	 *
	 * @param professionId the selected profession this grant belongs to.
	 * @param kind         which of the three sections {@code grant} came from: {@link
	 *                     DecisionKind#PROFESSION_COMMON_SKILL}/{@link
	 *                     DecisionKind#PROFESSION_PROFESSIONAL_SKILL}/{@link
	 *                     DecisionKind#PROFESSION_RESTRICTED_SKILL}.
	 * @param grantIndex   the grant's index within that section's list.
	 */
	public List<String> applyProfessionSkillGrant(String professionId, DecisionKind kind, int grantIndex,
												   ProfessionSkillGrant grant, List<String> selectedSkillIds)
			throws InvalidXmlElementException {
		final DecisionKey key = DecisionKey.characterWide(kind, professionId, grantIndex);
		final List<String> pool = this.getProfessionSkillGrantPool(grant);
		final Decision decision = this.decideOrReuse(key,
				() -> Decision.selectMultiple(pool, selectedSkillIds, grant.getRanksToChoose()));
		return decision.getSelectedOptions();
	}

	/** Every skill {@code grant} lets the player pick from: its category's skills, or its explicit list. */
	private List<String> getProfessionSkillGrantPool(ProfessionSkillGrant grant) throws InvalidXmlElementException {
		if (grant.getCategoryId() == null) {
			return grant.getSkillOptions();
		}
		final List<String> ids = new ArrayList<>();
		for (final Skill skill : RulesCatalog.getInstance().getSkills()) {
			if (grant.getCategoryId().equals(skill.getCategoryId())) {
				ids.add(skill.getId());
			}
		}
		return ids;
	}

	/**
	 * Whether an already-resolved {@link #applyProfessionSkillGrant} choice, from {@code section} of
	 * the selected profession, granted {@code skillId}; {@code false} if no profession is selected,
	 * it has no such grants, or none of them have been resolved yet.
	 */
	private boolean isSkillGrantedByProfessionChoice(String skillId, DecisionKind kind, List<ProfessionSkillGrant> grants) {
		final Profession profession = this.tryGetSelectedProfession();
		if (profession == null) {
			return false;
		}
		for (int i = 0; i < grants.size(); i++) {
			final DecisionKey key = DecisionKey.characterWide(kind, profession.getId(), i);
			if (this.decisions.isDecided(key) && this.decisions.get(key).getSelectedOptions().contains(skillId)) {
				return true;
			}
		}
		return false;
	}

	/** {@link #getProfession()} without the checked exception, {@code null} on failure (used where a boolean query cannot fail on a bad selection). */
	private Profession tryGetSelectedProfession() {
		try {
			return this.getProfession();
		} catch (final InvalidXmlElementException e) {
			return null;
		}
	}

	/**
	 * Resolves which of {@code enablingSkillId}'s {@link Skill#getEnableSkills()} gets unlocked once
	 * it has ranks bought in it, when {@link Skill#isAllEnabled()} is {@code false} (an "or" choice,
	 * e.g. a martial arts style unlocking one of several Chi Powers): matches the legacy {@code
	 * enableSkillOption(Skill, Skill)}/{@code SkillForEnablingMustBeSelected} requirement. Not needed
	 * when {@link Skill#isAllEnabled()} is {@code true} (every listed skill unlocks at once, see
	 * {@link #isSkillEnabled(Skill)}).
	 */
	public void enableSkillOption(String enablingSkillId, String selectedEnabledSkillId) throws InvalidXmlElementException {
		final Skill enablingSkill = RulesCatalog.getInstance().getSkill(enablingSkillId);
		final DecisionKey key = DecisionKey.characterWide(DecisionKind.SKILL_ENABLE, enablingSkillId, 0);
		this.decideOrReuse(key, () -> Decision.select(enablingSkill.getEnableSkills(), selectedEnabledSkillId));
	}

	/**
	 * Whether {@code skill} may be developed at all. It starts enabled when no skill in the currently
	 * active catalog enables it; otherwise, an active enabling skill must have ranks and either unlock
	 * all its dependants or select this skill explicitly. This derives availability from enabled modules
	 * at runtime rather than relying on the migration-time {@link Skill#isEnabledByDefault()} snapshot.
	 */
	public boolean isSkillEnabled(Skill skill) throws InvalidXmlElementException {
		boolean hasEnablingSkill = false;
		for (final Skill candidate : RulesCatalog.getInstance().getSkills()) {
			if (!candidate.getEnableSkills().contains(skill.getId())) {
				continue;
			}
			hasEnablingSkill = true;
			if (this.getSkillTotalRanks(candidate.getId()) <= 0) {
				continue;
			}
			if (candidate.isAllEnabled()) {
				return true;
			}
			final DecisionKey key = DecisionKey.characterWide(DecisionKind.SKILL_ENABLE, candidate.getId(), 0);
			if (this.decisions.isDecided(key) && skill.getId().equals(this.decisions.getSelectedOption(key))) {
				return true;
			}
		}
		return !hasEnablingSkill;
	}

	/**
	 * Every skill that may still receive a rank at the current level, ordered by id. A skill must be
	 * enabled, allowed by the character options, and belong to a category with an unused rank slot in
	 * the selected profession's development table.
	 */
	public List<String> getAvailableSkillIds() throws InvalidXmlElementException {
		final List<String> available = new ArrayList<>();
		for (final Skill skill : RulesCatalog.getInstance().getSkills()) {
			final int currentRanks = this.getCurrentLevel().getSkillRanks(skill.getId());
			if (this.isSkillEnabled(skill) && !this.isSkillDisabledByOptions(skill)
					&& this.isCategoryEnabledByOptions(RulesCatalog.getInstance().getCategory(skill.getCategoryId()))
					&& currentRanks < this.getMaximumCategoryRanksThisLevel(skill.getCategoryId())
					&& this.canAffordSkillRank(skill.getCategoryId(), currentRanks)) {
				available.add(skill.getId());
			}
		}
		available.sort(String::compareTo);
		return available;
	}

	private boolean canAffordSkillRank(String categoryId, int rankIndexThisLevel) throws InvalidXmlElementException {
		final Integer cost = this.getCategoryDevelopmentCost(categoryId, rankIndexThisLevel);
		return cost != null && cost <= this.getRemainingDevelopmentPoints();
	}
}
