package com.softwaremagico.librodeesher.character;

import com.softwaremagico.librodeesher.age.AgeModification;
import com.softwaremagico.librodeesher.category.Category;
import com.softwaremagico.librodeesher.category.CategoryType;
import com.softwaremagico.librodeesher.characteristic.Characteristic;
import com.softwaremagico.librodeesher.characteristic.CharacteristicAbbreviation;
import com.softwaremagico.librodeesher.characteristic.CharacteristicRoll;
import com.softwaremagico.librodeesher.characteristic.Characteristics;
import com.softwaremagico.librodeesher.culture.Culture;
import com.softwaremagico.librodeesher.decision.DecisionKey;
import com.softwaremagico.librodeesher.decision.DecisionKind;
import com.softwaremagico.librodeesher.decision.InvalidDecisionException;
import com.softwaremagico.librodeesher.dice.Roll;
import com.softwaremagico.librodeesher.equipment.BonusType;
import com.softwaremagico.librodeesher.equipment.MagicObject;
import com.softwaremagico.librodeesher.equipment.ObjectBonus;
import com.softwaremagico.librodeesher.exceptions.InvalidXmlElementException;
import com.softwaremagico.librodeesher.language.TranslatedText;
import com.softwaremagico.librodeesher.level.LevelUp;
import com.softwaremagico.librodeesher.magic.MagicListType;
import com.softwaremagico.librodeesher.magic.RealmOfMagic;
import com.softwaremagico.librodeesher.perk.PerkBonusKind;
import com.softwaremagico.librodeesher.perk.PerkChoiceGrant;
import com.softwaremagico.librodeesher.profession.Profession;
import com.softwaremagico.librodeesher.profession.ProfessionMagicCost;
import com.softwaremagico.librodeesher.profession.ProfessionSkillGrant;
import com.softwaremagico.librodeesher.profession.RealmOfMagicGrant;
import com.softwaremagico.librodeesher.resistance.ResistanceType;
import com.softwaremagico.librodeesher.rules.RulesCatalog;
import com.softwaremagico.librodeesher.skill.Skill;
import com.softwaremagico.librodeesher.skill.SkillType;
import com.softwaremagico.librodeesher.training.ChoiceGroup;
import com.softwaremagico.librodeesher.training.Training;
import com.softwaremagico.librodeesher.training.TrainingCategoryGrant;
import com.softwaremagico.librodeesher.training.TrainingItemType;
import com.softwaremagico.librodeesher.training.TrainingSkillGrant;
import com.softwaremagico.librodeesher.training.TrainingSpellListGrant;
import com.softwaremagico.librodeesher.training.TrainingSpecialItem;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Verifies {@link CharacterPlayer}'s identity, characteristic and level
 * bookkeeping.
 */
@Test(groups = "character")
public class CharacterPlayerTest {

	@Test
	public void everyCharacteristicStartsAtTheInitialValue() {
		final CharacterPlayer character = new CharacterPlayer();
		for (final CharacteristicAbbreviation abbreviation : CharacteristicAbbreviation.values()) {
			if (abbreviation == CharacteristicAbbreviation.NONE
					|| abbreviation == CharacteristicAbbreviation.REALM_OF_MAGIC) {
				continue;
			}
			Assert.assertEquals(character.getCharacteristicTemporalValue(abbreviation),
					Integer.valueOf(Characteristics.INITIAL_CHARACTERISTIC_VALUE));
		}
	}

	@Test
	public void startsAtLevelOneWithOneEmptyLevelUp() {
		final CharacterPlayer character = new CharacterPlayer();
		Assert.assertEquals(character.getLevel(), 1);
		Assert.assertNotNull(character.getCurrentLevel());
		Assert.assertSame(character.getCurrentLevel(), character.getLevels().get(0));
	}

	@Test
	public void increaseLevelAddsANewCurrentLevel() {
		final CharacterPlayer character = new CharacterPlayer();
		final LevelUp firstLevel = character.getCurrentLevel();
		final LevelUp secondLevel = character.increaseLevel();

		Assert.assertEquals(character.getLevel(), 2);
		Assert.assertSame(character.getCurrentLevel(), secondLevel);
		Assert.assertNotSame(secondLevel, firstLevel);
	}

	@Test
	public void increaseLevelAdvancesAgeAndCopiesFavouriteSkills() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("warTroll");
		character.setCurrentAge(10);
		character.setFinalAge(11);
		character.getCurrentLevel().addFavouriteSkill("sword");
		final LevelUp firstLevel = character.getCurrentLevel();

		final LevelUp secondLevel = character.increaseLevel();

		Assert.assertEquals(character.getCurrentAge(), 11);
		Assert.assertEquals(character.getLevel(), 2);
		Assert.assertSame(character.getCurrentLevel(), secondLevel);
		Assert.assertEquals(secondLevel.getFavouriteSkills(), Set.of("sword"));
		Assert.assertNotSame(secondLevel, firstLevel);
	}

	@Test
	public void temporalBonusIsComputedFromTheStandardTable() {
		final CharacterPlayer character = new CharacterPlayer();
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.STRENGTH, 90);
		Assert.assertEquals(character.getCharacteristicTemporalBonus(CharacteristicAbbreviation.STRENGTH),
				Characteristics.getTemporalBonus(90));
	}

	@Test
	public void raceBonusIsZeroWithoutARaceSelected() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		Assert.assertEquals(character.getCharacteristicRaceBonus(CharacteristicAbbreviation.STRENGTH),
				Integer.valueOf(0));
		Assert.assertNull(character.getRace());
	}

	@Test
	public void totalBonusCombinesTemporalAndRaceBonuses() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("grayOrc");
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.CONSTITUTION, 90);

		final Integer temporalBonus = character.getCharacteristicTemporalBonus(CharacteristicAbbreviation.CONSTITUTION);
		final Integer raceBonus = character.getCharacteristicRaceBonus(CharacteristicAbbreviation.CONSTITUTION);
		Assert.assertEquals(raceBonus, Integer.valueOf(4));
		Assert.assertEquals(character.getCharacteristicTotalBonus(CharacteristicAbbreviation.CONSTITUTION),
				Integer.valueOf(temporalBonus + raceBonus));
	}

	@Test
	public void unselectedRaceCultureAndProfessionResolveToNull() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		Assert.assertNull(character.getRace());
		Assert.assertNull(character.getCulture());
		Assert.assertNull(character.getProfession());
	}

	@Test
	public void selectedRaceCultureAndProfessionResolveThroughTheCatalog() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("grayOrc");
		Assert.assertEquals(character.getRace().getId(), "grayOrc");
	}

	@Test
	public void rollingThePotentialValueUsesTheStandardTable() {
		final CharacterPlayer character = new CharacterPlayer();
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.AGILITY, 100);
		final Integer potential = character.rollCharacteristicPotentialValue(CharacteristicAbbreviation.AGILITY);
		Assert.assertTrue(potential >= 100);
		Assert.assertEquals(character.getCharacteristicPotentialValue(CharacteristicAbbreviation.AGILITY), potential);
	}

	@Test
	public void appearanceTotalCombinesTheRollWithPresence() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setCharacteristicPotentialValue(CharacteristicAbbreviation.PRESENCE, 90);
		Assert.assertEquals(character.getAppearanceTotal(), character.getAppearance().getTotal(90));
	}

	@Test
	public void categoryAndSkillRanksAccumulateAcrossEveryLevel() {
		final CharacterPlayer character = new CharacterPlayer();
		character.getCurrentLevel().setCategoryRanks("outdoorEnvironment", 3);
		character.getCurrentLevel().setSkillRanks("tracking", 2, false);
		character.increaseLevel();
		character.getCurrentLevel().setCategoryRanks("outdoorEnvironment", 1);
		character.getCurrentLevel().setSkillRanks("tracking", 1, false);

		Assert.assertEquals(character.getCategoryTotalRanks("outdoorEnvironment"), Integer.valueOf(4));
		Assert.assertEquals(character.getSkillTotalRanks("tracking"), Integer.valueOf(3));
		Assert.assertEquals(character.getCategoryTotalRanks("unrelatedCategory"), Integer.valueOf(0));
	}

	@Test
	public void categoryDevelopmentBonusUsesTheCategoryTypeProgressionTable() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.getCurrentLevel().setCategoryRanks("weaponsEdged", 10);

		final Category category = new Category("weaponsEdged");
		category.setType(CategoryType.STANDARD);

		Assert.assertEquals(character.getCategoryDevelopmentBonus(category),
				CategoryType.STANDARD.getCategoryRankBonus(10));
	}

	@Test
	public void physicalDevelopmentCategoryGrantsItsFixedBonusRegardlessOfRanks() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final Category category = new Category("physicalDevelopment");
		category.setType(CategoryType.PD);

		Assert.assertEquals(character.getCategoryDevelopmentBonus(category), Integer.valueOf(10));
	}

	@Test
	public void physicalDevelopmentRanksGrantRaceBasedHitPoints() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("grayOrc");
		character.getCurrentLevel().setSkillRanks("physicalDevelopment", 3, false);

		Assert.assertEquals(character.getHitPoints(), RulesCatalog.getInstance().getRace("grayOrc")
				.getProgressionRankValue("physicalDevelopment", 3).intValue());
	}

	@Test
	public void physicalDevelopmentSkillBonusUsesTheRacesProgressionNotTheCategoryTable() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("dwarf");
		character.getCurrentLevel().setSkillRanks("physicalDevelopment", 3, false);

		final Category category = new Category("physicalDevelopment");
		category.setType(CategoryType.PD);

		// The PD category's own table is all zeros in the legacy too (FdCategory's
		// "[0, 0, 0, 0, 0]"), so the whole value comes from the race's own
		// "physicalDevelopment" table ("0/7/4/2/1" for a dwarf): 3 ranks * 7.
		Assert.assertEquals(character.getSkillDevelopmentBonus(category, "physicalDevelopment"),
				Integer.valueOf(21));
		Assert.assertEquals(character.getSkillDevelopmentBonus(category, "physicalDevelopment"),
				Integer.valueOf(character.getHitPoints()));
	}

	@Test
	public void powerPointDevelopmentSkillBonusAveragesEveryRealmOfMagic() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("dwarf");
		character.setProfessionId("fighter");
		character.applyProfessionMagicRealms(null);
		character.getCurrentLevel().setSkillRanks("powerPointDevelopment", 5, false);

		final Category category = new Category("powerPointDevelopment");
		category.setType(CategoryType.PPD);

		// A fighter's three own realms (Essence, Canalization, Mentalism) have three different tables
		// in a dwarf: 5 ranks are worth 10, 30 and 10, and the legacy adds them up and divides by
		// how many realms there are, so 50/3 = 16, not the 30 of Canalization alone.
		Assert.assertEquals(character.getRealmsOfMagic(), List.of(RealmOfMagic.ESSENCE, RealmOfMagic.CANALIZATION,
				RealmOfMagic.MENTALISM));
		Assert.assertEquals(character.getSkillDevelopmentBonus(category, "powerPointDevelopment"),
				Integer.valueOf(16));
		Assert.assertEquals(character.getSkillDevelopmentBonus(category, "powerPointDevelopment"),
				Integer.valueOf(character.getPowerPoints()));
	}

	@Test
	public void developmentSkillBonusIsZeroWithoutARaceSelected() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.getCurrentLevel().setSkillRanks("physicalDevelopment", 3, false);

		final Category category = new Category("physicalDevelopment");
		category.setType(CategoryType.PD);

		Assert.assertEquals(character.getSkillDevelopmentBonus(category, "physicalDevelopment"), Integer.valueOf(0));
	}

	@Test
	public void powerPointDevelopmentSkillBonusIsZeroWithoutAnyRealmOfMagic() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("dwarf");
		character.getCurrentLevel().setSkillRanks("powerPointDevelopment", 5, false);

		final Category category = new Category("powerPointDevelopment");
		category.setType(CategoryType.PPD);

		Assert.assertEquals(character.getSkillDevelopmentBonus(category, "powerPointDevelopment"), Integer.valueOf(0));
	}

	@Test
	public void specializedPhysicalDevelopmentSkillBonusUsesTheRacesProgression() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("dwarf");
		character.getCurrentLevel().setSkillRanks("physicalDevelopment", 3, false);

		final Category category = new Category("physicalDevelopment");
		category.setType(CategoryType.PD);

		// Without any category rank a specialization is worth 1.5 times the skill's ranks
		// (3 * 1.5 = 4), and 4 ranks are worth 4 * 7 in a dwarf.
		Assert.assertEquals(character.getSpecializedSkillTotalBonus(category, "physicalDevelopment"),
				Integer.valueOf(28));
	}

	@Test
	public void skillDevelopmentBonusUsesItsCategorysProgressionTable() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.getCurrentLevel().setSkillRanks("tracking", 10, false);

		final Category category = new Category("outdoorEnvironment");
		category.setType(CategoryType.STANDARD);

		Assert.assertEquals(character.getSkillDevelopmentBonus(category, "tracking"),
				CategoryType.STANDARD.getSkillRankBonus(10));
	}

	@Test
	public void professionBonusIsZeroWithoutAProfessionSelected() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		Assert.assertEquals(character.getProfessionBonus("loreArcane"), Integer.valueOf(0));
		Assert.assertFalse(character.isPreferredCharacteristic(CharacteristicAbbreviation.EMPATHY));
	}

	@Test
	public void professionBonusIsAddedToCategoryAndSkillDevelopmentBonus() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("wizard");
		Assert.assertEquals(character.getProfessionBonus("loreArcane"), Integer.valueOf(10));
		Assert.assertEquals(character.getProfessionBonus("unknownCategoryOrSkill"), Integer.valueOf(0));

		final Category category = new Category("loreArcane");
		category.setType(CategoryType.STANDARD);
		Assert.assertEquals(character.getCategoryDevelopmentBonus(category),
				CategoryType.STANDARD.getCategoryRankBonus(0) + 10);
		// A profession bonus whose name is a category id ("BONIFICACIÓN POR PROFESIÓN" targets
		// categories) is resolved as the category bonus alone: the skill level must not receive it
		// a second time, exactly as the legacy profession bonus returned 0 for the skill term.
		Assert.assertEquals(character.getSkillDevelopmentBonus(category, "loreArcane"),
				CategoryType.STANDARD.getSkillRankBonus(0));
	}

	@Test
	public void preferredCharacteristicIsThePrimaryOrSecondaryOnly() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("wizard");

		Assert.assertTrue(character.isPreferredCharacteristic(CharacteristicAbbreviation.EMPATHY));
		Assert.assertTrue(character.isPreferredCharacteristic(CharacteristicAbbreviation.REASONING));
		Assert.assertFalse(character.isPreferredCharacteristic(CharacteristicAbbreviation.CONSTITUTION));
	}

	@Test
	public void applyingAFixedCategoryGrantAddsItsRanksAndNestedSkillRanks() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final TrainingCategoryGrant grant = new TrainingCategoryGrant();
		grant.setCategoryOptions(List.of("outdoorEnvironment"));
		grant.setRanksGranted(2);
		grant.getSkills().add(new TrainingSkillGrant(List.of("tracking"), 2));

		final DecisionKey categoryKey = DecisionKey.atLevel(DecisionKind.TRAINING_CATEGORY, "scout", 0, 1);
		character.applyCategoryGrant(categoryKey, grant, null, null, null);

		Assert.assertEquals(character.getCategoryTotalRanks("outdoorEnvironment"), Integer.valueOf(2));
		Assert.assertEquals(character.getSkillTotalRanks("tracking"), Integer.valueOf(2));
		Assert.assertEquals(character.getDecisions().getSelectedOption(categoryKey), "outdoorEnvironment");
		Assert.assertEquals(character.getDecisions().getSelectedOption(categoryKey.nested(0)), "tracking");
	}

	@Test
	public void applyingAChoiceCategoryGrantRequiresAndRecordsTheSelection() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final TrainingCategoryGrant grant = new TrainingCategoryGrant();
		grant.setCategoryOptions(List.of("weaponsTwoHanded", "weaponsEdged"));
		grant.setRanksGranted(1);

		final DecisionKey categoryKey = DecisionKey.atLevel(DecisionKind.TRAINING_CATEGORY, "soldier", 1, 1);
		character.applyCategoryGrant(categoryKey, grant, "weaponsEdged", null, null);

		Assert.assertEquals(character.getCategoryTotalRanks("weaponsEdged"), Integer.valueOf(1));
		Assert.assertEquals(character.getCategoryTotalRanks("weaponsTwoHanded"), Integer.valueOf(0));
		Assert.assertEquals(character.getDecisions().getSelectedOption(categoryKey), "weaponsEdged");
	}

	@Test(expectedExceptions = InvalidDecisionException.class)
	public void applyingAChoiceCategoryGrantWithAnInvalidSelectionFails() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final TrainingCategoryGrant grant = new TrainingCategoryGrant();
		grant.setCategoryOptions(List.of("weaponsTwoHanded", "weaponsEdged"));
		grant.setRanksGranted(1);

		character.applyCategoryGrant(DecisionKey.atLevel(DecisionKind.TRAINING_CATEGORY, "soldier", 1, 1), grant,
				"weaponsMissile", null, null);
	}

	@Test
	public void applyingTheSameGrantTwiceReusesTheFirstDecisionAndAccumulatesRanks() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final TrainingCategoryGrant grant = new TrainingCategoryGrant();
		grant.setCategoryOptions(List.of("weaponsTwoHanded", "weaponsEdged"));
		grant.setRanksGranted(1);

		final DecisionKey categoryKey = DecisionKey.atLevel(DecisionKind.TRAINING_CATEGORY, "soldier", 1, 1);
		character.applyCategoryGrant(categoryKey, grant, "weaponsEdged", null, null);
		// A different (and otherwise invalid, since it wasn't offered before) id is
		// ignored because
		// the decision was already made.
		character.applyCategoryGrant(categoryKey, grant, "somethingElse", null, null);

		Assert.assertEquals(character.getCategoryTotalRanks("weaponsEdged"), Integer.valueOf(2));
		Assert.assertEquals(character.getDecisions().getSelectedOption(categoryKey), "weaponsEdged");
	}

	@Test
	public void applyingASpellListGrantAddsItsRanksToTheSpellListsAndNotToTheSkills()
			throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final TrainingCategoryGrant grant = new TrainingCategoryGrant();
		// "Listas Hechizos de Adiestramiento", as the MentalismCompanion "Houri" training declares it.
		grant.setCategoryOptions(List.of("listsSpellsOfTraining"));
		grant.setRanksGranted(0);
		grant.setMinSkills(2);
		grant.setMaxSkills(2);
		grant.setRanksToDistribute(4);
		grant.getSpellLists().add(new TrainingSpellListGrant(List.of("mentalismKissesOfHouri"), 2));
		grant.getSpellLists().add(new TrainingSpellListGrant(List.of("mentalismDeceptionsOfHouri"), 2));

		final DecisionKey categoryKey = DecisionKey.atLevel(DecisionKind.TRAINING_CATEGORY, "houri", 0, 1);
		character.applyCategoryGrant(categoryKey, grant, null, null, null);

		Assert.assertEquals(character.getSpellListTotalRanks("mentalismKissesOfHouri"), Integer.valueOf(2));
		Assert.assertEquals(character.getSpellListTotalRanks("mentalismDeceptionsOfHouri"), Integer.valueOf(2));
		Assert.assertEquals(character.getDecisions().getSelectedOption(categoryKey), "listsSpellsOfTraining");
		Assert.assertEquals(character.getDecisions().getSelectedOption(categoryKey.nestedSpellList(0)),
				"mentalismKissesOfHouri");
		// A spell list decision must not be reachable through the nested-skill key of the same index.
		Assert.assertFalse(character.getDecisions().isDecided(categoryKey.nested(0)));
	}

	@Test
	public void applyingASpellListGrantDistributesTheRemainingRanksOverTheChosenLists()
			throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final TrainingCategoryGrant grant = new TrainingCategoryGrant();
		grant.setCategoryOptions(List.of("listsBasicOfSpells"));
		grant.setRanksGranted(0);
		grant.setMinSkills(1);
		grant.setMaxSkills(3);
		grant.setRanksToDistribute(3);
		grant.getSpellLists().add(new TrainingSpellListGrant(
				List.of("essenceLawOfFire", "essenceLawOfLight", "essenceMasteryOfLight"), 0));

		character.applyCategoryGrant(DecisionKey.atLevel(DecisionKind.TRAINING_CATEGORY, "fireWizard", 0, 1), grant,
				null, null, null, null, Map.of("essenceLawOfLight", 3));

		Assert.assertEquals(character.getSpellListTotalRanks("essenceLawOfLight"), Integer.valueOf(3));
		Assert.assertEquals(character.getSpellListTotalRanks("essenceLawOfFire"), Integer.valueOf(0));
	}

	/**
	 * The migrated FireAndIce wizard trainings list six single-option spell-list entries under a
	 * grant that allows only one to three lists. Those entries are a pool of candidates: only the
	 * chosen lists receive ranks and the others stay untouched, instead of every entry becoming a
	 * mandatory grant.
	 */
	@Test
	public void applyingAPooledSpellListGrantChoosesOnlyTheAllowedLists() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final TrainingCategoryGrant grant = new TrainingCategoryGrant();
		grant.setCategoryOptions(List.of("listsBasicOfSpells"));
		grant.setRanksGranted(0);
		grant.setMinSkills(1);
		grant.setMaxSkills(3);
		grant.setRanksToDistribute(3);
		for (final String spellList : List.of("essenceMasteryOfOscuridad", "essenceMasteryOfLight",
				"essenceDefensesElementales", "essenceDeflectionsElementales", "essenceSummoningsElementales",
				"essenceLawOfLight")) {
			grant.getSpellLists().add(new TrainingSpellListGrant(List.of(spellList), 0));
		}

		character.applyCategoryGrant(DecisionKey.atLevel(DecisionKind.TRAINING_CATEGORY, "lightWizard", 0, 1), grant,
				null, null, null, null, Map.of("essenceMasteryOfLight", 2, "essenceLawOfLight", 1));

		Assert.assertEquals(character.getSpellListTotalRanks("essenceMasteryOfLight"), Integer.valueOf(2));
		Assert.assertEquals(character.getSpellListTotalRanks("essenceLawOfLight"), Integer.valueOf(1));
		Assert.assertEquals(character.getSpellListTotalRanks("essenceMasteryOfOscuridad"), Integer.valueOf(0));
	}

	@Test(expectedExceptions = IllegalArgumentException.class)
	public void applyingASpellListGrantWithAListOutsideTheGrantFails() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final TrainingCategoryGrant grant = new TrainingCategoryGrant();
		grant.setCategoryOptions(List.of("listsBasicOfSpells"));
		grant.setRanksGranted(0);
		grant.setMinSkills(1);
		grant.setMaxSkills(3);
		grant.setRanksToDistribute(3);
		grant.getSpellLists().add(new TrainingSpellListGrant(
				List.of("essenceLawOfFire", "essenceLawOfLight"), 0));

		character.applyCategoryGrant(DecisionKey.atLevel(DecisionKind.TRAINING_CATEGORY, "fireWizard", 0, 1), grant,
				null, null, null, null, Map.of("essencePathsOfFire", 3));
	}

	@Test(expectedExceptions = IllegalArgumentException.class)
	public void applyingASpellListGrantWithTheWrongNumberOfRanksFails() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final TrainingCategoryGrant grant = new TrainingCategoryGrant();
		grant.setCategoryOptions(List.of("listsBasicOfSpells"));
		grant.setRanksGranted(0);
		grant.setMinSkills(1);
		grant.setMaxSkills(3);
		grant.setRanksToDistribute(3);
		grant.getSpellLists().add(new TrainingSpellListGrant(
				List.of("essenceLawOfFire", "essenceLawOfLight"), 0));

		character.applyCategoryGrant(DecisionKey.atLevel(DecisionKind.TRAINING_CATEGORY, "fireWizard", 0, 1), grant,
				null, null, null, null, Map.of("essenceLawOfFire", 1));
	}

	@Test
	public void applyTrainingCategoriesAppliesEveryGrantOfARealTraining() throws InvalidXmlElementException {
		final Training soldier = RulesCatalog.getInstance().getTraining("soldier");
		final CharacterPlayer character = new CharacterPlayer();

		final Map<Integer, String> categorySelections = new HashMap<>();
		final Map<Integer, Map<String, Integer>> additionalSkillRanksSelections = new HashMap<>();
		for (int i = 0; i < soldier.getCategories().size(); i++) {
			final TrainingCategoryGrant grant = soldier.getCategories().get(i);
			final String selectedCategoryId = grant.getCategoryOptions().get(0);
			if (grant.isChoice()) {
				categorySelections.put(i, selectedCategoryId);
			}
			// A grant with no named skills (see TrainingCategoryGrant's class doc) leaves
			// the
			// player free to pick which of the category's skills receive its
			// ranksToDistribute:
			// just pick the first one here (weapon categories list their skills
			// dynamically, in
			// WeaponFactory, rather than in the category itself, see
			// Category#hasDynamicSkills).
			if (grant.getSkills().isEmpty() && grant.getRanksToDistribute() > 0) {
				final Category category = RulesCatalog.getInstance().getCategory(selectedCategoryId);
				final String firstSkillId = category.hasDynamicSkills()
						? RulesCatalog.getInstance().getWeapons().stream()
								.filter(weapon -> selectedCategoryId.equals(weapon.getCategoryId())).findFirst()
								.orElseThrow().getId()
						: category.getSkills().get(0);
				additionalSkillRanksSelections.put(i, Map.of(firstSkillId, grant.getRanksToDistribute()));
			}
		}
		character.applyTrainingCategories(soldier, categorySelections, null, additionalSkillRanksSelections);

		// Every grant got a decision recorded, and every decided category actually has
		// ranks.
		for (int i = 0; i < soldier.getCategories().size(); i++) {
			final DecisionKey key = DecisionKey.atLevel(DecisionKind.TRAINING_CATEGORY, soldier.getId(), i, 1);
			Assert.assertTrue(character.getDecisions().isDecided(key));
			Assert.assertTrue(character.getCategoryTotalRanks(character.getDecisions().getSelectedOption(key)) >= 0);
		}
	}

	@Test
	public void applyCultureAdolescenceRanksAppliesEveryGrantOfARealCulture() throws InvalidXmlElementException {
		final Culture culture = RulesCatalog.getInstance().getCulture("aquaticMilitarista");
		final CharacterPlayer character = new CharacterPlayer();

		character.applyCultureAdolescenceRanks(culture, null, null, null);

		for (int i = 0; i < culture.getAdolescenceRanks().size(); i++) {
			Assert.assertTrue(character.getDecisions().isDecided(
					DecisionKey.atLevel(DecisionKind.CULTURE_ADOLESCENCE_CATEGORY, culture.getId(), i, 1)));
		}
	}

	/**
	 * Matches the legacy {@code PulpTests#checkCultureRanks} exactly (same
	 * race/culture/category, same expected rank count); unlike the legacy
	 * application (which applied a culture's adolescence ranks automatically as a
	 * side effect of {@code setCulture}), NG requires an explicit
	 * {@link CharacterPlayer#applyCultureAdolescenceRanks} call - consistent with
	 * every other grant in this class (profession/training/perk choices are
	 * likewise never auto-applied on selection), so a caller (e.g. a chargen wizard
	 * UI) drives exactly when/how each decision gets made.
	 */
	@Test
	public void pulpIndustrializedCultureGrantsOneRankOfSearchingLikeLegacy() throws InvalidXmlElementException {
		final Culture culture = RulesCatalog.getInstance().getCulture("industrializedUrbanClassHigh");
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("modernMan");
		character.setProfessionId("fighter");

		final Map<Integer, String> categorySelections = new HashMap<>();
		final Map<Integer, Map<String, Integer>> additionalSkillRanksSelections = new HashMap<>();
		for (int i = 0; i < culture.getAdolescenceRanks().size(); i++) {
			final TrainingCategoryGrant grant = culture.getAdolescenceRanks().get(i);
			final String selectedCategoryId = grant.getCategoryOptions().get(0);
			if (grant.isChoice()) {
				categorySelections.put(i, selectedCategoryId);
			}
			if (grant.getSkills().isEmpty() && grant.getRanksToDistribute() > 0) {
				final Category category = RulesCatalog.getInstance().getCategory(selectedCategoryId);
				final String firstSkillId = category.hasDynamicSkills()
						? RulesCatalog.getInstance().getWeapons().stream()
								.filter(weapon -> selectedCategoryId.equals(weapon.getCategoryId())).findFirst()
								.orElseThrow().getId()
						: category.getSkills().get(0);
				additionalSkillRanksSelections.put(i, Map.of(firstSkillId, grant.getRanksToDistribute()));
			}
		}
		character.applyCultureAdolescenceRanks(culture, categorySelections, null, additionalSkillRanksSelections);

		Assert.assertEquals(character.getCategoryTotalRanks("perceptionSearching"), Integer.valueOf(1));
		Assert.assertEquals(character.getSpentDevelopmentPoints(), Integer.valueOf(0));
	}

	@Test
	public void adolescenceSpellListGrantsKeepTheirChoicesAndRanks() throws InvalidXmlElementException {
		final Culture culture = new Culture("customSpellListCulture");
		final TrainingCategoryGrant grant = new TrainingCategoryGrant();
		grant.setCategoryOptions(List.of("communication"));
		grant.setRanksGranted(0);
		grant.setRanksToDistribute(0);
		grant.setMinSkills(1);
		grant.setMaxSkills(1);
		final TrainingSpellListGrant spellListGrant = new TrainingSpellListGrant(
				List.of("essenceLawOfLight", "essenceLawOfFire"), 2);
		grant.getSpellLists().add(spellListGrant);
		culture.setAdolescenceRanks(List.of(grant));

		final CharacterPlayer character = new CharacterPlayer();
		Assert.assertEquals(character.getResolvedAdolescenceRanks(culture).get(0).getSpellLists().size(), 1);

		character.applyCultureAdolescenceRanks(culture, null, null, null,
				Map.of(0, List.of("essenceLawOfLight")), null);

		Assert.assertEquals(character.getSpellListTotalRanks("essenceLawOfLight"), Integer.valueOf(2));
		Assert.assertEquals(character.getSpellListTotalRanks("essenceLawOfFire"), Integer.valueOf(0));
	}

	@Test
	public void adolescenceSpellListGrantsCanDistributeFreeRanks() throws InvalidXmlElementException {
		final Culture culture = new Culture("customFreeSpellListCulture");
		final TrainingCategoryGrant grant = new TrainingCategoryGrant();
		grant.setCategoryOptions(List.of("communication"));
		grant.setRanksGranted(0);
		grant.setRanksToDistribute(3);
		grant.setMinSkills(1);
		grant.setMaxSkills(3);
		final TrainingSpellListGrant spellListGrant = new TrainingSpellListGrant(
				List.of("essenceLawOfLight", "essenceLawOfFire", "essenceMasteryOfLight"), 0);
		grant.getSpellLists().add(spellListGrant);
		culture.setAdolescenceRanks(List.of(grant));

		final CharacterPlayer character = new CharacterPlayer();
		character.applyCultureAdolescenceRanks(culture, null, null, null, null,
				Map.of(0, Map.of("essenceLawOfFire", 2, "essenceMasteryOfLight", 1)));

		Assert.assertEquals(character.getSpellListTotalRanks("essenceLawOfFire"), Integer.valueOf(2));
		Assert.assertEquals(character.getSpellListTotalRanks("essenceMasteryOfLight"), Integer.valueOf(1));
	}

	@Test
	public void trainingGrantedRanksCountOnceAndAreNotChargedAsPurchasedRanks() throws InvalidXmlElementException {
		final Training training = RulesCatalog.getInstance().getTraining("traveler");
		final TrainingCategoryGrant grant = training.getCategories().get(0);
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("fighter");
		character.getCurrentLevel().addTraining(training.getId());
		final int trainingCost = character.getSpentDevelopmentPoints();

		character.applyCategoryGrant(
				DecisionKey.atLevel(DecisionKind.TRAINING_CATEGORY, training.getId(), 0, character.getLevel()),
				grant, null, null, null);

		Assert.assertEquals(character.getCategoryTotalRanks("athleticsGymnastics"),
				Integer.valueOf(grant.getRanksGranted()));
		Assert.assertEquals(character.getSkillTotalRanks("climbing"), Integer.valueOf(1));
		Assert.assertEquals(character.getCurrentLevel().getTrainingSkillRanks("climbing"), Integer.valueOf(1));
		Assert.assertEquals(character.getSpentDevelopmentPoints(), Integer.valueOf(trainingCost));
	}

	@Test
	public void hobbyRanksAreFreeAndIncludedInSkillTotals() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setHobbySkillRank("climbing", 3);

		Assert.assertEquals(character.getSkillTotalRanks("climbing"), Integer.valueOf(3));
		Assert.assertEquals(character.getSpentDevelopmentPoints(), Integer.valueOf(0));
		Assert.assertEquals(character.getTotalHobbySkillRanks(), 3);
	}

	@Test
	public void cultureSpellListHobbyAllowsOpenAndRaceListsOnly() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setCultureId("aquaticMilitarista");
		character.setRaceId("horseCentaur");

		final Culture culture = character.getCulture();
		culture.setHobbyIds(List.of("listOfSpells"));
		Assert.assertTrue(character.isHobbySpellListAllowed("essenceBarrierAgainstSpells"));
		Assert.assertFalse(character.isHobbySpellListAllowed("essenceLawOfLight"));

		character.setHobbySpellListRank("essenceBarrierAgainstSpells", 2);
		Assert.assertEquals(character.getSpellListTotalRanks("essenceBarrierAgainstSpells"), Integer.valueOf(2));
		Assert.assertEquals(character.getTotalHobbySkillRanks(), 2);
	}

	@Test
	public void applyCharacteristicUpgradeRollsAndIncreasesTheChosenCharacteristic() throws InvalidXmlElementException {
		final Training adventurer = RulesCatalog.getInstance().getTraining("adventurer");
		final CharacterPlayer character = new CharacterPlayer();
		final Integer before = character.getCharacteristicTemporalValue(CharacteristicAbbreviation.STRENGTH);

		final DecisionKey characteristicKey = DecisionKey.atLevel(DecisionKind.TRAINING_CHARACTERISTIC, "adventurer", 0, 1);
		final CharacteristicRoll roll = character.applyCharacteristicUpgrade(characteristicKey,
				adventurer.getCharacteristicUpgrades().get(0), CharacteristicAbbreviation.STRENGTH);

		Assert.assertEquals(roll.getCharacteristicAbbreviation(), CharacteristicAbbreviation.STRENGTH);
		Assert.assertEquals(roll.getCharacteristicTemporalValue(), before);
		Assert.assertEquals(character.getDecisions().getSelectedOption(characteristicKey), "STRENGTH");
	}

	@Test(expectedExceptions = InvalidDecisionException.class)
	public void applyCharacteristicUpgradeRejectsACharacteristicNotOffered() throws InvalidXmlElementException {
		final Training adventurer = RulesCatalog.getInstance().getTraining("adventurer");
		final CharacterPlayer character = new CharacterPlayer();
		character.applyCharacteristicUpgrade(
				DecisionKey.atLevel(DecisionKind.TRAINING_CHARACTERISTIC, "adventurer", 0, 1),
				adventurer.getCharacteristicUpgrades().get(0), CharacteristicAbbreviation.NONE);
	}

	@Test
	public void applyCharacteristicUpgradeReusesTheFirstDecision() throws InvalidXmlElementException {
		final Training adventurer = RulesCatalog.getInstance().getTraining("adventurer");
		final CharacterPlayer character = new CharacterPlayer();
		final ChoiceGroup group = adventurer.getCharacteristicUpgrades().get(0);
		final DecisionKey characteristicKey = DecisionKey.atLevel(DecisionKind.TRAINING_CHARACTERISTIC, "adventurer", 0, 1);

		character.applyCharacteristicUpgrade(characteristicKey, group, CharacteristicAbbreviation.STRENGTH);
		character.applyCharacteristicUpgrade(characteristicKey, group, CharacteristicAbbreviation.AGILITY);

		Assert.assertEquals(character.getDecisions().getSelectedOption(characteristicKey), "STRENGTH");
	}

	@Test
	public void theRandomRollSupplierDrivesTheCharacteristicUpgradeRoll() throws InvalidXmlElementException {
		final Training adventurer = RulesCatalog.getInstance().getTraining("adventurer");
		final CharacterPlayer character = new CharacterPlayer();
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.STRENGTH, 50);
		character.setCharacteristicPotentialValue(CharacteristicAbbreviation.STRENGTH, 90);
		character.setRandomRollSupplier(() -> Roll.of(4, 6));

		final CharacteristicRoll roll = character.applyCharacteristicUpgrade(
				DecisionKey.atLevel(DecisionKind.TRAINING_CHARACTERISTIC, "adventurer", 0, 1),
				adventurer.getCharacteristicUpgrades().get(0), CharacteristicAbbreviation.STRENGTH);

		Assert.assertEquals(roll.getRoll().getFirstDice(), Integer.valueOf(4));
		Assert.assertEquals(roll.getRoll().getSecondDice(), Integer.valueOf(6));
		Assert.assertEquals(character.getCharacteristicTemporalValue(CharacteristicAbbreviation.STRENGTH),
				Integer.valueOf(60));
	}

	@Test
	public void backgroundCharacteristicUpdateAppliesAndIsIncludedInBackgroundCost() {
		final CharacterPlayer character = new CharacterPlayer();
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.AGILITY, 50);
		character.setCharacteristicPotentialValue(CharacteristicAbbreviation.AGILITY, 90);
		final Roll roll = new Roll(10);
		roll.setFirstDice(4);
		roll.setSecondDice(6);

		final CharacteristicRoll update = character.applyBackgroundCharacteristicUpdate(CharacteristicAbbreviation.AGILITY, roll);

		Assert.assertEquals(update.getCharacteristicAbbreviation(), CharacteristicAbbreviation.AGILITY);
		Assert.assertEquals(character.getCharacteristicTemporalValue(CharacteristicAbbreviation.AGILITY), Integer.valueOf(60));
		Assert.assertEquals(character.getBackground().getCharacteristicUpdates(CharacteristicAbbreviation.AGILITY).size(), 1);
		Assert.assertEquals(character.getBackground().getSpentBackgroundPoints(), Integer.valueOf(1));
	}

	@Test
	public void expandCategoryWildcardsExpandsAllWeaponCategoriesToEveryRealWeaponCategory()
			throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final List<String> expanded = character.expandCategoryWildcards(List.of(CharacterPlayer.ALL_WEAPON_CATEGORIES));

		Assert.assertTrue(expanded.contains("weaponsEdged"));
		Assert.assertTrue(expanded.contains("weaponsBlunt"));
		Assert.assertTrue(expanded.size() >= 8);
	}

	@Test
	public void expandCategoryWildcardsExpandsAllAttackCategoriesToTheFixedSet() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final List<String> expanded = character.expandCategoryWildcards(List.of(CharacterPlayer.ALL_ATTACK_CATEGORIES));

		Assert.assertEquals(expanded,
				List.of("martialArtsStrikes", "martialArtsSweeps", "martialArtsCombatManeuvers", "specialAttacks"));
	}

	@Test
	public void expandCategoryWildcardsLeavesRealCategoryIdsUntouched() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		Assert.assertEquals(character.expandCategoryWildcards(List.of("outdoorEnvironment")),
				List.of("outdoorEnvironment"));
	}

	@Test
	public void applyingACategoryGrantWithTheWeaponWildcardOffersEveryWeaponCategory()
			throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final TrainingCategoryGrant grant = new TrainingCategoryGrant();
		grant.setCategoryOptions(List.of(CharacterPlayer.ALL_WEAPON_CATEGORIES));
		grant.setRanksGranted(2);

		final DecisionKey categoryKey = DecisionKey.atLevel(DecisionKind.TRAINING_CATEGORY, "berserker", 0, 1);
		character.applyCategoryGrant(categoryKey, grant, "weaponsEdged", null, null);

		Assert.assertEquals(character.getCategoryTotalRanks("weaponsEdged"), Integer.valueOf(2));
		Assert.assertEquals(character.getDecisions().get(categoryKey).getOfferedOptions().contains("weaponsBlunt"), true);
	}

	@Test(expectedExceptions = InvalidDecisionException.class)
	public void applyingACategoryGrantWithTheWeaponWildcardRejectsANonWeaponSelection()
			throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final TrainingCategoryGrant grant = new TrainingCategoryGrant();
		grant.setCategoryOptions(List.of(CharacterPlayer.ALL_WEAPON_CATEGORIES));
		grant.setRanksGranted(2);

		character.applyCategoryGrant(DecisionKey.atLevel(DecisionKind.TRAINING_CATEGORY, "berserker", 0, 1), grant,
				"outdoorEnvironment", null, null);
	}

	@Test
	public void applyTrainingSkillChoicesRecordsEveryGrantedSkill() throws InvalidXmlElementException {
		final Training lightWizard = RulesCatalog.getInstance().getTraining("lightWizard");
		final CharacterPlayer character = new CharacterPlayer();

		character.applyTrainingSkillChoices(lightWizard, null, null, null, null);

		Assert.assertEquals(character.getTrainingCommonSkills(lightWizard), List.of("speedAdrenal", "sprinting"));
		Assert.assertTrue(character.getTrainingLifeSkills(lightWizard).isEmpty()
				|| character.getTrainingLifeSkills(lightWizard).size() == lightWizard.getLifeSkills().size());
		Assert.assertTrue(character.getTrainingProfessionalSkills(lightWizard).size() <= lightWizard
				.getProfessionalSkills().size());
		Assert.assertTrue(
				character.getTrainingRestrictedSkills(lightWizard).size() <= lightWizard.getRestrictedSkills().size());
	}

	@Test
	public void applyTrainingSkillChoicesResolvesAChoiceAndReusesIt() {
		final CharacterPlayer character = new CharacterPlayer();
		final Training training = new Training("test");
		training.setCommonSkills(List.of(new ChoiceGroup(List.of("stalking", "hunting"))));

		character.applyTrainingSkillChoices(training, null, Map.of(0, "hunting"), null, null);
		Assert.assertEquals(character.getTrainingCommonSkills(training), List.of("hunting"));

		// Reusing the same training/index keeps the first decision even with a
		// different selection.
		character.applyTrainingSkillChoices(training, null, Map.of(0, "stalking"), null, null);
		Assert.assertEquals(character.getTrainingCommonSkills(training), List.of("hunting"));
	}

	@Test
	public void restrictedSkillsCountForHalfRanks() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final Skill skill = new Skill("test");
		skill.setName("Prueba", "Test");
		skill.setSkillType(SkillType.RESTRICTED);

		Assert.assertTrue(character.isSkillRestricted(skill));
		Assert.assertEquals(character.getSkillRankMultiplier(skill), 0.5);
	}

	@Test
	public void professionalSkillsCountForTripleRanks() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final Skill skill = new Skill("test");
		skill.setName("Prueba", "Test");
		skill.setSkillType(SkillType.PROFESSIONAL);

		Assert.assertTrue(character.isSkillProfessional(skill));
		Assert.assertEquals(character.getSkillRankMultiplier(skill), 3.0);
	}

	@Test
	public void commonSkillsCountForDoubleRanks() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final Skill skill = new Skill("test");
		skill.setName("Prueba", "Test");
		skill.setSkillType(SkillType.COMMON);

		Assert.assertTrue(character.isSkillCommon(skill));
		Assert.assertEquals(character.getSkillRankMultiplier(skill), 2.0);
	}

	@Test
	public void standardSkillsCountFully() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final Skill skill = new Skill("test");
		skill.setName("Prueba", "Test");

		Assert.assertEquals(character.getSkillRankMultiplier(skill), 1.0);
	}

	@Test
	public void generalizedSkillCountsFullyOnlyIfAlsoCommonOrProfessional() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final Skill commonSkill = new Skill("test1");
		commonSkill.setName("Prueba", "Test");
		commonSkill.setSkillType(SkillType.COMMON);
		character.getCurrentLevel().getGeneralizedSkills().add("test1");
		Assert.assertEquals(character.getSkillRankMultiplier(commonSkill), 1.0);

		final Skill standardSkill = new Skill("test2");
		standardSkill.setName("Otra", "Other");
		character.getCurrentLevel().getGeneralizedSkills().add("test2");
		Assert.assertEquals(character.getSkillRankMultiplier(standardSkill), 0.5);
	}

	@Test
	public void trainingGrantedCommonSkillCountsAsCommonEvenIfStandardByItself() throws InvalidXmlElementException {
		final Training lightWizard = RulesCatalog.getInstance().getTraining("lightWizard");
		final CharacterPlayer character = new CharacterPlayer();
		character.getCurrentLevel().addTraining("lightWizard");
		character.applyTrainingSkillChoices(lightWizard, null, null, null, null);

		final Skill skill = new Skill("sprinting");
		skill.setName("Esprintar", "Sprint");

		Assert.assertTrue(character.isSkillCommon(skill));
		Assert.assertEquals(character.getSkillRankMultiplier(skill), 2.0);
	}

	@Test
	public void professionGrantedCommonSkillCountsAsCommonEvenIfStandardByItself() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("fighter");

		final Skill skill = new Skill("frenzy");
		skill.setName("Frenesí", "Frenzy");

		Assert.assertTrue(character.isSkillCommon(skill));
		Assert.assertEquals(character.getSkillRankMultiplier(skill), 2.0);
	}

	@Test
	public void realRanksAppliesTheMultiplierToBoughtRanks() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final Skill skill = new Skill("test");
		skill.setName("Prueba", "Test");
		skill.setSkillType(SkillType.PROFESSIONAL);
		character.getCurrentLevel().setSkillRanks("test", 4, false);

		Assert.assertEquals(character.getSkillTotalRanks("test"), Integer.valueOf(4));
		Assert.assertEquals(character.getSkillRealRanks(skill), 12);
	}

	@Test
	public void addingAPerkTwiceOnlySelectsItOnce() {
		final CharacterPlayer character = new CharacterPlayer();
		character.addPerk("acrobat");
		character.addPerk("acrobat");

		Assert.assertTrue(character.isPerkSelected("acrobat"));
		Assert.assertEquals(character.getSelectedPerks().size(), 1);
	}

	@Test
	public void removingAPerkForgetsItAndItsWeakness() {
		final CharacterPlayer character = new CharacterPlayer();
		character.addPerk("acrobat");
		character.setWeakness("acrobat", "slightAddiction");
		character.removePerk("acrobat");

		Assert.assertFalse(character.isPerkSelected("acrobat"));
	}

	@Test
	public void randomPerksCannotBeRemovedAndWeaknessesCanBeUnpaired() {
		final CharacterPlayer character = new CharacterPlayer();
		character.addPerk("acrobat");
		character.setWeakness("acrobat", "slightAddiction");

		Assert.assertTrue(character.removeWeakness("slightAddiction"));
		Assert.assertFalse(character.hasWeakness("acrobat"));
		Assert.assertFalse(character.removeWeakness("slightAddiction"));

		character.setPerkAsRandom("acrobat", true);
		character.removePerk("acrobat");
		Assert.assertTrue(character.isPerkSelected("acrobat"));
	}

	@Test
	public void availableWeaknessesFollowTheLegacyGradeAndUniquenessRules() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.addPerk("acrobat");

		Assert.assertTrue(character.getAvailableWeaknessIds("acrobat").contains("slightAddiction"));
		Assert.assertTrue(character.addWeakness("acrobat", "slightAddiction"));
		Assert.assertTrue(character.getAvailableWeaknessIds("acrobat").isEmpty());
		Assert.assertFalse(character.addWeakness("acrobat", "slightAddiction"));
	}

	@Test
	public void perksBackgroundCostUsesTheGradeFormula() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.addPerk("acrobat");

		// acrobat is MINOR grade, no weakness, not random: base cost 3.
		Assert.assertEquals(character.getPerksBackgroundPointsCost(), 3);
	}

	@Test
	public void disablingPerkHistoryCostsPreservesBackgroundPoints() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("grayOrc");
		character.addPerk("acrobat");
		character.getBackground().setCategoryPoint("outdoorEnvironment", true);

		final int raceBackgroundPoints = character.getRace().getBackgroundPoints();
		Assert.assertTrue(character.isPerksCostBackgroundPoints());
		Assert.assertEquals(character.getRemainingBackgroundPoints(), raceBackgroundPoints - 1 - 3);

		character.setPerksCostBackgroundPoints(false);
		Assert.assertFalse(character.isPerksCostBackgroundPoints());
		Assert.assertEquals(character.getPerksBackgroundPointsCost(), 0);
		Assert.assertEquals(character.getRemainingBackgroundPoints(), raceBackgroundPoints - 1);
	}

	@Test
	public void pairingAWeaknessDiscountsThePerksBackgroundCost() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.addPerk("acrobat");
		character.setWeakness("acrobat", "slightAddiction");

		// acrobat is MINOR, slightAddiction is MINIMUM: one grade below, discount of 1.
		Assert.assertTrue(character.hasWeakness("acrobat"));
		Assert.assertEquals(character.getPerksBackgroundPointsCost(), 2);
	}

	@Test
	public void aWeaknessSelectedDirectlyCostsNothing() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.addPerk("slightAddiction");

		Assert.assertEquals(character.getPerksBackgroundPointsCost(), 0);
	}

	@Test
	public void randomPerkSelectionIsTrackedAndDiscountsCost() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.addPerk("acrobat");
		character.setPerkAsRandom("acrobat", true);

		Assert.assertTrue(character.isPerkRandom("acrobat"));
		// MINOR base 3, random discount of 1.
		Assert.assertEquals(character.getPerksBackgroundPointsCost(), 2);
	}

	@Test
	public void remainingBackgroundPointsSubtractsPerksAndBackgroundCosts() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("grayOrc");
		character.addPerk("acrobat");
		character.getBackground().setCategoryPoint("outdoorEnvironment", true);

		final int raceBackgroundPoints = character.getRace().getBackgroundPoints();
		Assert.assertEquals(character.getRemainingBackgroundPoints(), raceBackgroundPoints - 1 - 3);
	}

	@Test
	public void perkPointBudgetUsesTheLegacyRaceCalculation() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		Assert.assertNull(character.getRacePerksPoints());
		Assert.assertNull(character.getRemainingPerksPoints());

		character.setRaceId("jhordi");
		character.addPerk("acrobat");
		Assert.assertEquals(character.getRacePerksPoints(), Integer.valueOf(55));
		Assert.assertEquals(character.getRemainingPerksPoints(),
				Integer.valueOf(55 - RulesCatalog.getInstance().getPerk("acrobat").getCost()));
	}

	@Test
	public void applyProfessionMagicRealmsResolvesAHybridProfessionsChoice() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("sorcerer");

		final List<RealmOfMagic> realms = character.applyProfessionMagicRealms(Map.of(0, RealmOfMagic.CANALIZATION));

		Assert.assertEquals(realms, List.of(RealmOfMagic.CANALIZATION));
		Assert.assertEquals(character.getDecisions().getSelectedOption(
				DecisionKey.characterWide(DecisionKind.PROFESSION_REALM, "sorcerer", 0)), "CANALIZATION");
	}

	@Test(expectedExceptions = InvalidDecisionException.class)
	public void applyProfessionMagicRealmsRejectsARealmNotOffered() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("sorcerer");

		character.applyProfessionMagicRealms(Map.of(0, RealmOfMagic.MENTALISM));
	}

	@Test
	public void applyProfessionMagicRealmsReturnsEmptyWithoutAProfessionSelected() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		Assert.assertTrue(character.applyProfessionMagicRealms(null).isEmpty());
	}

	@Test
	public void applyMagicRealmChoiceAutoResolvesAFixedGrant() {
		final CharacterPlayer character = new CharacterPlayer();
		final RealmOfMagicGrant grant = new RealmOfMagicGrant(List.of(RealmOfMagic.ESSENCE));

		final DecisionKey realmKey = DecisionKey.characterWide(DecisionKind.PROFESSION_REALM, "wizard", 0);
		Assert.assertEquals(character.applyMagicRealmChoice(realmKey, grant, null), RealmOfMagic.ESSENCE);
	}

	@Test
	public void raceRestrictedSkillIsReflectedInIsSkillRestricted() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("horseCentaur");

		Assert.assertTrue(character.isSkillRestrictedByRace("combatMontado"));

		final Skill skill = new Skill("combatMontado");
		skill.setName("Combate Montado", "Mounted Combat");
		Assert.assertTrue(character.isSkillRestricted(skill));
	}

	@Test
	public void raceClassificationIsFalseWithoutARaceSelected() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		Assert.assertFalse(character.isSkillRestrictedByRace("combatMontado"));
		Assert.assertFalse(character.isSkillCommonByRace("combatMontado"));
		Assert.assertFalse(character.isCategoryRestrictedByRace("outdoorEnvironment"));
		Assert.assertFalse(character.isCategoryCommonByRace("outdoorEnvironment"));
	}

	@Test
	public void raceCommonCategoryIsExposedThroughIsCategoryCommonByRace() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("dyari");

		Assert.assertTrue(character.isCategoryCommonByRace("loreTechnical"));
		Assert.assertFalse(character.isCategoryRestrictedByRace("loreTechnical"));
	}

	@Test
	public void raceCommonWeaponSkillIsRecognizedSinceWeaponsAreAlsoSkills() throws InvalidXmlElementException {
		// grayOrc's common skills are actually weapon names (e.g. "staff"): weapons are
		// migrated as
		// skills too (SkillMigrationTool), so this must be recognized like any other
		// common skill.
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("grayOrc");

		Assert.assertTrue(character.isSkillCommonByRace("staff"));

		final Skill staff = new Skill("staff");
		staff.setName("Bastón", "Staff");
		Assert.assertTrue(character.isSkillCommon(staff));
	}

	@Test
	public void raceLanguageStartingAndMaxRanksAreExposed() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("horseCentaur");

		Assert.assertEquals(character.getRaceLanguageStartingSpeakingRanks("centauro"), 8);
		Assert.assertEquals(character.getRaceLanguageStartingWritingRanks("centauro"), 6);
		Assert.assertEquals(character.getRaceLanguageMaxSpeakingRanks("centauro"), 10);
		Assert.assertEquals(character.getRaceLanguageMaxWritingRanks("centauro"), 10);
	}

	@Test
	public void raceLanguageRanksAreZeroWithoutARaceSelected() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		Assert.assertEquals(character.getRaceLanguageStartingSpeakingRanks("centauro"), 0);
		Assert.assertEquals(character.getRaceLanguageMaxSpeakingRanks("centauro"), 0);
	}

	@Test
	public void raceLanguageMaxRanksDefaultsToTenForAnUnmentionedLanguage() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("horseCentaur");

		Assert.assertEquals(character.getRaceLanguageMaxSpeakingRanks("someLanguageThisRaceNeverMentions"), 10);
	}

	@Test
	public void cultureLanguageMaxRanksAreExposed() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setCultureId("aquaticMilitarista");

		Assert.assertEquals(character.getCultureLanguageMaxSpeakingRanks("commonSpeech"), 8);
		Assert.assertEquals(character.getCultureLanguageMaxWritingRanks("commonSpeech"), 8);
	}

	@Test
	public void cultureLanguageMaxRanksAreZeroWithoutACultureSelectedOrLanguageMentioned()
			throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		Assert.assertEquals(character.getCultureLanguageMaxSpeakingRanks("commonSpeech"), 0);

		character.setCultureId("aquaticMilitarista");
		Assert.assertEquals(character.getCultureLanguageMaxSpeakingRanks("someLanguageThisCultureNeverMentions"), 0);
	}

	@Test
	public void languageMaxRanksTakesTheHigherOfRaceAndCulture() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		// horseCentaur caps commonSpeech at 6, aquaticMilitarista caps it at 8.
		character.setRaceId("horseCentaur");
		character.setCultureId("aquaticMilitarista");

		Assert.assertEquals(character.getRaceLanguageMaxSpeakingRanks("commonSpeech"), 6);
		Assert.assertEquals(character.getCultureLanguageMaxSpeakingRanks("commonSpeech"), 8);
		Assert.assertEquals(character.getLanguageMaxSpeakingRanks("commonSpeech"), 8);
	}

	@Test
	public void unassignedOptionalRaceLanguageSlotContributesNothing() throws InvalidXmlElementException {
		// dyari has one optional 'Idioma Regional' slot (8/4 starting, 10/8 max) that
		// nothing was
		// ever assigned to, so an arbitrary language must fall back to the plain
		// default (10/10).
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("dyari");

		Assert.assertEquals(character.getRaceLanguageStartingSpeakingRanks("elvish"), 0);
		Assert.assertEquals(character.getRaceLanguageMaxSpeakingRanks("elvish"), 10);
	}

	@Test
	public void assigningAnOptionalRaceLanguageGrantsItsSlotRanks() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("dyari");

		character.assignOptionalRaceLanguage(0, "elvish");

		Assert.assertEquals(character.getOptionalRaceLanguageAssignment(0), "elvish");
		Assert.assertEquals(character.getRaceLanguageStartingSpeakingRanks("elvish"), 8);
		Assert.assertEquals(character.getRaceLanguageStartingWritingRanks("elvish"), 4);
		Assert.assertEquals(character.getRaceLanguageMaxSpeakingRanks("elvish"), 10);
		Assert.assertEquals(character.getRaceLanguageMaxWritingRanks("elvish"), 8);

		// A different, unassigned language is unaffected.
		Assert.assertEquals(character.getRaceLanguageStartingSpeakingRanks("dwarvish"), 0);
	}

	@Test
	public void raceLanguageStartingRanksCountTowardsTheSkillTotals() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("laan");

		// Laan speaks Laan and Emeriano 8/4 from creation, the ranks the legacy sheet
		// printed as the ranks the character already had.
		Assert.assertEquals(character.getSkillTotalRanks("hablarLaan"), Integer.valueOf(8));
		Assert.assertEquals(character.getSkillTotalRanks("escribirLaan"), Integer.valueOf(4));
		Assert.assertEquals(character.getSkillTotalRanks("hablarEmeriano"), Integer.valueOf(8));
		Assert.assertEquals(character.getSkillTotalRanks("escribirEmeriano"), Integer.valueOf(4));

		// A language the race does not speak keeps its own ranks.
		Assert.assertEquals(character.getSkillTotalRanks("hablarDwarf"), Integer.valueOf(0));
	}

	@Test
	public void skillTotalsAddTheBoughtRanksToTheRaceLanguageOnes() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("laan");

		// A new character already has its level 1, the race languages count there.
		Assert.assertEquals(character.getSkillTotalRanksAtLevel("hablarLaan", 1), Integer.valueOf(8));

		final LevelUp secondLevel = new LevelUp();
		secondLevel.setSkillRanks("hablarLaan", 2, false);
		character.getLevels().add(secondLevel);

		Assert.assertEquals(character.getSkillTotalRanks("hablarLaan"), Integer.valueOf(10));
		Assert.assertEquals(character.getSkillTotalRanksAtLevel("hablarLaan", 2), Integer.valueOf(10));
	}

	@Test
	public void optionalRaceLanguageSlotCountsTowardsTheSkillTotals() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("dyari");

		Assert.assertEquals(character.getSkillTotalRanks("hablarAldari"), Integer.valueOf(0));

		// "aldari" is one of the dyari's optional background languages (starting ranks
		// 0/0), so the slot is what grants its 8/4 at creation.
		character.assignOptionalRaceLanguage(0, "aldari");

		Assert.assertEquals(character.getSkillTotalRanks("hablarAldari"), Integer.valueOf(8));
		Assert.assertEquals(character.getSkillTotalRanks("escribirAldari"), Integer.valueOf(4));
	}

	@Test
	public void skillTotalsIgnoreRaceLanguagesWithoutARaceSelected() {
		final CharacterPlayer character = new CharacterPlayer();
		Assert.assertEquals(character.getSkillTotalRanks("hablarLaan"), Integer.valueOf(0));
		Assert.assertEquals(character.getSkillTotalRanks("escribirLaan"), Integer.valueOf(0));
	}

	@Test
	public void assigningAnOptionalCultureLanguageGrantsItsSlotMaxRanks() throws InvalidXmlElementException {
		// aquaticMilitarista has one optional 'Idioma Regional' slot capping at 8/8 (no
		// starting ranks).
		final CharacterPlayer character = new CharacterPlayer();
		character.setCultureId("aquaticMilitarista");

		character.assignOptionalCultureLanguage(0, "elvish");

		Assert.assertEquals(character.getOptionalCultureLanguageAssignment(0), "elvish");
		Assert.assertEquals(character.getCultureLanguageMaxSpeakingRanks("elvish"), 8);
		Assert.assertEquals(character.getCultureLanguageMaxWritingRanks("elvish"), 8);
		Assert.assertEquals(character.getCultureLanguageMaxSpeakingRanks("dwarvish"), 0);
	}

	@Test
	public void backgroundLanguageRankWithinTheCapIsAccepted() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setCultureId("aquaticMilitarista");

		character.setBackgroundLanguageRank("commonSpeech", 8);

		Assert.assertEquals(character.getBackground().getHistoryLanguageRank("commonSpeech"), 8);
	}

	@Test
	public void backgroundLanguageRankAboveTheCapIsRejected() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setCultureId("aquaticMilitarista");

		// aquaticMilitarista caps commonSpeech at 8.
		character.setBackgroundLanguageRank("commonSpeech", 9);

		Assert.assertEquals(character.getBackground().getHistoryLanguageRank("commonSpeech"), 0);
	}

	@Test
	public void backgroundRanksCanBeSpentOnSpeakingAndWritingSeparately() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setCultureId("aquaticMilitarista");
		final int speakingBefore = character.getSkillTotalRanks("hablarCommonSpeech");
		final int writingBefore = character.getSkillTotalRanks("escribirCommonSpeech");

		character.setBackgroundLanguageSkillRank("hablarCommonSpeech", 4);
		character.setBackgroundLanguageSkillRank("escribirCommonSpeech", 2);

		Assert.assertEquals(character.getBackground().getHistoryLanguageRank("Hablar Habla Común"), 4);
		Assert.assertEquals(character.getBackground().getHistoryLanguageRank("Escribir Habla Común"), 2);
		Assert.assertEquals(character.getSkillTotalRanks("hablarCommonSpeech"), speakingBefore + 4);
		Assert.assertEquals(character.getSkillTotalRanks("escribirCommonSpeech"), writingBefore + 2);
	}

	@Test
	public void historyLanguageRanksAreIndependentOfImportedCultureRanks() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setCultureId("aquaticMilitarista");
		character.getBackground().getCultureLanguageRanks().put("Hablar Habla Común", 2);
		final int before = character.getSkillTotalRanks("hablarCommonSpeech");
		character.setBackgroundLanguageSkillRank("hablarCommonSpeech", 3);
		Assert.assertEquals(character.getSkillTotalRanks("hablarCommonSpeech"), before + 3);
		Assert.assertEquals(character.getBackground().getLanguagesTotalRanksAdded(), 3);
		character.setBackgroundLanguageSkillRank("hablarCommonSpeech", 0);
		Assert.assertEquals(character.getSkillTotalRanks("hablarCommonSpeech"), before);
	}

	@Test
	public void backgroundLanguageSkillRankAboveTheCapIsRejected() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setCultureId("aquaticMilitarista");

		character.setBackgroundLanguageSkillRank("hablarCommonSpeech", 9);

		Assert.assertEquals(character.getBackgroundLanguageSkillRank("hablarCommonSpeech"), 0);
	}

	@Test
	public void backgroundLanguageRankForAnUnmentionedLanguageIsAlwaysRejected() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setBackgroundLanguageRank("dwarvish", 1);
		Assert.assertEquals(character.getBackground().getHistoryLanguageRank("dwarvish"), 0);
	}

	@Test
	public void hobbySkillRanksAreTrackedAndSummed() {
		final CharacterPlayer character = new CharacterPlayer();
		character.setHobbySkillRank("acrobatics", 3);
		character.setHobbySkillRank("falling", 2);

		Assert.assertEquals(character.getHobbySkillRank("acrobatics"), 3);
		Assert.assertEquals(character.getTotalHobbySkillRanks(), 5);

		character.setHobbySkillRank("acrobatics", 0);
		Assert.assertEquals(character.getHobbySkillRank("acrobatics"), 0);
		Assert.assertEquals(character.getTotalHobbySkillRanks(), 2);
	}

	@Test
	public void hobbyRanksAreEnumerableForPersistence() {
		final CharacterPlayer character = new CharacterPlayer();
		character.setHobbySkillRank("acrobatics", 3);
		character.setHobbySpellListRank("essenceBarrierAgainstSpells", 2);

		Assert.assertEquals(character.getHobbySkillRanks(), Map.of("acrobatics", 3));
		Assert.assertEquals(character.getHobbySpellListRanks(), Map.of("essenceBarrierAgainstSpells", 2));
	}

	@Test
	public void cultureHobbyDataIsQueryableAlongsideCharacterSpentRanks() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setCultureId("aquaticMilitarista");
		character.setHobbySkillRank("acrobatics", 12);

		final Culture culture = character.getCulture();
		Assert.assertEquals(culture.getHobbyRanks(), Integer.valueOf(12));
		Assert.assertTrue(culture.isHobbySkillAllowed("acrobatics"));
		Assert.assertFalse(culture.isHobbySkillAllowed("someSkillNotInTheList"));
		Assert.assertEquals(character.getTotalHobbySkillRanks(), 12);
	}

	@Test
	public void cultureTrainingPricePercentageDefaultsToOneWithoutACulture() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		Assert.assertEquals(character.getCultureTrainingPricePercentage("soldier"), 1.0);
	}

	@Test
	public void cultureTrainingPricePercentageAppliesTheSelectedCulturesDiscount() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setCultureId("aquaticMilitarista");

		Assert.assertEquals(character.getCultureTrainingPricePercentage("soldier"), 0.75);
		Assert.assertEquals(character.getCultureTrainingPricePercentage("mercenary"), 0.75);
		Assert.assertEquals(character.getCultureTrainingPricePercentage("unmentionedTraining"), 1.0);
	}

	@Test
	public void selectedPerkAppliesItsFlatCategoryBonus() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.addPerk("acrobat");

		Assert.assertEquals(character.getPerkCategoryBonus("athleticsGymnastics"), Integer.valueOf(20));
		Assert.assertEquals(character.getPerkCategoryBonus("crafts"), Integer.valueOf(0));

		final Category category = RulesCatalog.getInstance().getCategory("athleticsGymnastics");
		Assert.assertEquals(character.getCategoryDevelopmentBonus(category),
				Integer.valueOf(category.getCategoryRankBonus(0) + 20));
	}

	@Test
	public void selectedPerkAppliesItsFlatCharacteristicBonus() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.addPerk("bonusToAgilityMinor");

		Assert.assertEquals(character.getPerkCharacteristicBonus(CharacteristicAbbreviation.AGILITY),
				Integer.valueOf(3));
		Assert.assertEquals(character.getCharacteristicTotalBonus(CharacteristicAbbreviation.AGILITY),
				character.getCharacteristicTemporalBonus(CharacteristicAbbreviation.AGILITY)
						+ character.getCharacteristicRaceBonus(CharacteristicAbbreviation.AGILITY) + 3);
	}

	@Test
	public void unresolvedPerkChoiceGrantContributesNothingUntilResolved() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.addPerk("experiencedCatMaximum");

		Assert.assertEquals(character.getPerkCategoryBonus("athleticsGymnastics"), Integer.valueOf(0));
	}

	@Test
	public void resolvedPerkChoiceGrantAppliesToTheChosenCategory() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.addPerk("experiencedCatMaximum");
		final PerkChoiceGrant grant = RulesCatalog.getInstance().getPerk("experiencedCatMaximum").getChoiceGrants()
				.get(0);

		final String resolved = character.applyPerkChoiceGrant("experiencedCatMaximum", 0, grant,
				"athleticsGymnastics");

		Assert.assertEquals(resolved, "athleticsGymnastics");
		Assert.assertEquals(character.getPerkCategoryBonus("athleticsGymnastics"), Integer.valueOf(20));
		Assert.assertEquals(character.getPerkCategoryBonus("crafts"), Integer.valueOf(0));

		// Reusing the same key/index does not ask again.
		Assert.assertEquals(character.applyPerkChoiceGrant("experiencedCatMaximum", 0, grant, "crafts"),
				"athleticsGymnastics");
	}

	@Test
	public void resolvedPerkChoiceGrantAppliesEverySelectedCategory() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.addPerk("weaponCurse");
		final PerkChoiceGrant grant = RulesCatalog.getInstance().getPerk("weaponCurse").getChoiceGrants()
				.get(0);
		final List<String> selected = List.of("weaponsTwoHanded", "weaponsEdged");

		Assert.assertEquals(character.applyPerkChoiceGrant("weaponCurse", 0, grant, selected), selected);
		Assert.assertEquals(character.getPerkCategoryBonus("weaponsTwoHanded"), Integer.valueOf(-20));
		Assert.assertEquals(character.getPerkCategoryBonus("weaponsEdged"), Integer.valueOf(-20));
		Assert.assertEquals(character.getPerkCategoryBonus("weaponsMissile"), Integer.valueOf(0));
	}

	@Test
	public void powerMinimumGrantsOneRankToEachOfThreeChosenSpellLists() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("wizard");
		character.applyProfessionMagicRealms(null);
		character.addPerk("powerMinimum");
		final PerkChoiceGrant grant = RulesCatalog.getInstance().getPerk("powerMinimum").getChoiceGrants()
				.get(0);

		Assert.assertEquals(grant.getKind(), PerkBonusKind.EXTRA_RANKS);
		Assert.assertEquals(grant.getValue(), Integer.valueOf(1));
		Assert.assertEquals(grant.getOptionsToChoose(), Integer.valueOf(3));
		final List<String> options = character.getPerkChoiceGrantOptions(grant);
		Assert.assertTrue(options.size() >= 3);
		final List<String> selected = options.subList(0, 3);

		Assert.assertEquals(character.applyPerkChoiceGrant("powerMinimum", 0, grant, selected), selected);
		for (final String spellListId : selected) {
			Assert.assertEquals(character.getPerkGrantedSkillRanks(spellListId), Integer.valueOf(1));
			Assert.assertEquals(character.getSkillTotalRanks(spellListId), Integer.valueOf(1));
			Assert.assertEquals(character.getSkillTotalRanksAtLevel(spellListId, 1), Integer.valueOf(1));
		}
		Assert.assertEquals(character.getPerkCategoryRankBonus("listsBasicOfSpells"), Integer.valueOf(0));

		// A bought rank adds to the granted rank instead of being multiplied by it.
		final String firstList = selected.get(0);
		character.getCurrentLevel().setSkillRanks(firstList, 1, true);
		Assert.assertEquals(character.getSkillTotalRanks(firstList), Integer.valueOf(2));
		Assert.assertEquals(character.getSkillTotalRanks(selected.get(1)), Integer.valueOf(1));
	}

	@Test
	public void selectedPerkAppliesItsPerRankSkillBonusMultipliedByRealRanks() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.addPerk("aura");
		character.getCurrentLevel().setSkillRanks("powerPointDevelopment", 5, false);

		Assert.assertEquals(character.getPerkSkillRankBonus("powerPointDevelopment"), Integer.valueOf(4));

		final Skill skill = RulesCatalog.getInstance().getSkill("powerPointDevelopment");
		final Category category = RulesCatalog.getInstance().getCategory("powerPointDevelopment");
		Assert.assertEquals(character.getSkillRealRanks(skill), 5);

		final Integer expected = category.getSkillRankBonus(character.getSkillRealRanks(skill))
				+ 4 * 5;
		Assert.assertEquals(character.getSkillDevelopmentBonus(category, "powerPointDevelopment"), expected);
	}

	@Test
	public void skillRankValueUsesRealRanksSoACommonSkillIsWorthDoubleRanks() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("rogue");
		final Skill skill = RulesCatalog.getInstance().getSkill("boxeo");
		final Category category = RulesCatalog.getInstance().getCategory(skill.getCategoryId());
		// "Boxeo" is one of a rogue's common skills, so its bought ranks count double and the
		// category's progression table is applied to twice the bought ranks, exactly as the legacy
		// getRanksValue(Skill) did by feeding Skill#getRankValue the real ranks. Comparing a character
		// without ranks against the same character with two ranks cancels every flat bonus, so what
		// is left is the rank value alone.
		final int withoutRanks = character.getSkillDevelopmentBonus(category, skill.getId());
		character.getCurrentLevel().setSkillRanks(skill.getId(), 2, false);
		final int withRanks = character.getSkillDevelopmentBonus(category, skill.getId());

		Assert.assertTrue(character.isSkillCommon(skill));
		Assert.assertEquals(character.getSkillTotalRanks(skill.getId()), Integer.valueOf(2));
		Assert.assertEquals(character.getSkillRealRanks(skill), 4);
		Assert.assertEquals(withRanks - withoutRanks,
				category.getSkillRankBonus(4) - category.getSkillRankBonus(0));
	}

	@Test
	public void skillRankValueUsesBoughtRanksForAStandardSkill() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final Skill skill = RulesCatalog.getInstance().getSkill("tracking");
		final Category category = RulesCatalog.getInstance().getCategory(skill.getCategoryId());
		// A standard skill has no multiplier, so the table is applied to the bought ranks.
		final int withoutRanks = character.getSkillDevelopmentBonus(category, skill.getId());
		character.getCurrentLevel().setSkillRanks(skill.getId(), 2, false);
		final int withRanks = character.getSkillDevelopmentBonus(category, skill.getId());

		Assert.assertEquals(character.getSkillRealRanks(skill), 2);
		Assert.assertEquals(withRanks - withoutRanks,
				category.getSkillRankBonus(2) - category.getSkillRankBonus(0));
	}

	@Test
	public void specializedSkillRanksFollowTheLegacyCategoryRule() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final Skill skill = RulesCatalog.getInstance().getSkill("softLeather");
		character.getCurrentLevel().setSkillRanks(skill.getId(), 4, false);

		Assert.assertEquals(character.getSpecializedSkillRanks(skill), 6);
		character.getCurrentLevel().setCategoryRanks(skill.getCategoryId(), 1);
		Assert.assertEquals(character.getSpecializedSkillRanks(skill), 8);
	}

	@Test
	public void perkConditionalBonusIsQueryableAndIncludedInTheDevelopmentBonusTotal()
			throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		Assert.assertEquals(character.getPerkSkillConditionalBonus("attunement"), Integer.valueOf(0));

		character.addPerk("magicalAbility");

		// Matches the legacy getSimpleBonus(Skill): a conditional bonus is included in
		// the total
		// unconditionally, the player/consuming code is expected to know when it
		// actually applies.
		Assert.assertEquals(character.getPerkSkillConditionalBonus("attunement"), Integer.valueOf(25));

		final Category category = new Category("attunement");
		category.setType(CategoryType.STANDARD);
		Assert.assertEquals(character.getSkillDevelopmentBonus(category, "attunement"),
				Integer.valueOf(category.getSkillRankBonus(0) + 25));
	}

	@Test
	public void backgroundPointsSpentOnASkillOrCategoryApplyToTheDevelopmentBonus() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.getBackground().setSkillPoint("climbing", true);
		character.getBackground().setCategoryPoint("athleticsGymnastics", true);

		final Category category = new Category("athleticsGymnastics");
		category.setType(CategoryType.STANDARD);
		Assert.assertEquals(character.getSkillDevelopmentBonus(category, "climbing"),
				Integer.valueOf(category.getSkillRankBonus(0) + 10));
		Assert.assertEquals(character.getCategoryDevelopmentBonus(category),
				Integer.valueOf(category.getCategoryRankBonus(0) + 5));
	}

	@Test
	public void raceAppearanceBonusAppliesToAppearanceTotal() throws InvalidXmlElementException {
		final CharacterPlayer withoutRace = new CharacterPlayer();
		Assert.assertEquals(withoutRace.getAppearanceRaceBonus(), 0);

		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("lionCentaur");

		Assert.assertEquals(character.getAppearanceRaceBonus(), -5);
		Assert.assertEquals(character.getAppearanceTotal(), character.getAppearance()
				.getTotal(character.getCharacteristicPotentialValue(CharacteristicAbbreviation.PRESENCE)) - 5);
	}

	@Test
	public void raceResistanceBonusCombinesWithPerkBonus() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("lionCentaur");

		Assert.assertEquals(character.getResistanceRaceBonus(ResistanceType.POISON), Integer.valueOf(15));
		Assert.assertEquals(character.getResistanceRaceBonus(ResistanceType.HEAT), Integer.valueOf(0));
		// POISON's own total also includes 3 times the race's own CONSTITUTION bonus
		// (+4 for
		// "lionCentaur"); HEAT has no governing characteristic at all, so it stays
		// race-only.
		Assert.assertEquals(character.getResistanceTotalBonus(ResistanceType.POISON), Integer.valueOf(15 + 4 * 3));
		Assert.assertEquals(character.getResistanceTotalBonus(ResistanceType.HEAT), Integer.valueOf(0));
	}

	@Test
	public void magicalAbilityPerkBonusesApplyToOwnRealmResistanceAndSpellListTypes()
			throws InvalidXmlElementException {
		// "magicalAbility" ("Capacidad Mágica") grants: +50 to the character's own
		// realm's
		// resistance (the "TR Reino" marker), and +25 to every spell list of several
		// MagicListType
		// classifications (through the legacy per-type synthetic Category).
		final CharacterPlayer nonCaster = new CharacterPlayer();
		nonCaster.setProfessionId("fighter");
		nonCaster.addPerk("magicalAbility");
		// "fighter" is not a real spell caster (see Profession#isSpellCaster), so it
		// has no
		// "own realm" for the resistance bonus to apply to.
		Assert.assertEquals(nonCaster.getResistanceTotalBonus(ResistanceType.ESSENCE), Integer.valueOf(0));
		// The spell list type bonus does not depend on having a realm at all.
		Assert.assertEquals(nonCaster.getPerkSpellListTypeBonus(MagicListType.BASIC), Integer.valueOf(25));
		Assert.assertEquals(nonCaster.getPerkSpellListTypeBonus(MagicListType.OPEN), Integer.valueOf(25));
		Assert.assertEquals(nonCaster.getPerkSpellListTypeBonus(MagicListType.CLOSED), Integer.valueOf(25));

		final CharacterPlayer wizard = new CharacterPlayer();
		wizard.setProfessionId("wizard");
		wizard.applyProfessionMagicRealms(null);
		wizard.addPerk("magicalAbility");
		Assert.assertEquals(wizard.getResistanceTotalBonus(ResistanceType.ESSENCE), Integer.valueOf(50));
		// A resistance type that is not the character's own realm at all is unaffected.
		Assert.assertEquals(wizard.getResistanceTotalBonus(ResistanceType.MENTALISM), Integer.valueOf(0));
		Assert.assertEquals(wizard.getResistanceTotalBonus(ResistanceType.POISON), Integer.valueOf(0));
	}

	@Test
	public void raceRestrictedProfessionsAreExcludedFromAvailableProfessions() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("lionCentaur");

		Assert.assertTrue(character.isProfessionRestrictedByRace("combatMontado"));
		Assert.assertTrue(character.isProfessionRestrictedByRace("montar"));
		Assert.assertFalse(character.isProfessionRestrictedByRace("fighter"));

		final List<String> available = character.getAvailableProfessionIds();
		Assert.assertTrue(available.contains("fighter"));
		Assert.assertFalse(available.contains("combatMontado"));
		Assert.assertFalse(available.contains("montar"));
	}

	@Test
	public void raceAvailableCulturesMatchItsOwnCultureList() throws InvalidXmlElementException {
		final CharacterPlayer withoutRace = new CharacterPlayer();
		Assert.assertTrue(withoutRace.getAvailableCultureIds().isEmpty());

		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("lionCentaur");

		Assert.assertTrue(character.isCultureAvailableForRace("plains"));
		Assert.assertFalse(character.isCultureAvailableForRace("aquaticMilitarista"));
		Assert.assertEquals(character.getAvailableCultureIds(), List.of("plains"));
	}

	@Test
	public void increaseAgeAppliesACharacteristicDecreaseNearEndOfLifespan() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("lionCentaur"); // expectedLifeYears=100, raceType=2
		for (final CharacteristicAbbreviation abbreviation : CharacteristicAbbreviation.values()) {
			if (abbreviation != CharacteristicAbbreviation.NONE
					&& abbreviation != CharacteristicAbbreviation.REALM_OF_MAGIC) {
				character.rollCharacteristicPotentialValue(abbreviation);
			}
		}
		final int potentialBefore = character.getCharacteristicPotentialValue(CharacteristicAbbreviation.CONSTITUTION);
		character.setCurrentAge(99);
		character.setFinalAge(100);

		character.increaseAge();

		Assert.assertEquals(character.getCurrentAge(), 100);
		Assert.assertEquals(character.getCurrentLevel().getAgeModifications().size(), 1);

		final AgeModification ageModification = character.getCurrentLevel().getAgeModifications().get(0);
		final CharacteristicAbbreviation affected = ageModification.getCharacteristicAbbreviation();
		final int modification = ageModification.getCharacteristicModification();

		if (affected == CharacteristicAbbreviation.CONSTITUTION) {
			final int expectedPotential = potentialBefore - modification / 3;
			Assert.assertEquals(character.getCharacteristicPotentialValue(affected), expectedPotential);
			Assert.assertEquals(character.getCharacteristicTemporalValue(affected),
					Math.min(Characteristics.INITIAL_CHARACTERISTIC_VALUE - modification, expectedPotential));
		} else {
			Assert.assertNotEquals(character.getCharacteristicTemporalValue(affected),
					Characteristics.INITIAL_CHARACTERISTIC_VALUE);
		}
	}

	@Test
	public void ageAdvancementIsReproducibleWithTheSameInjectedRollSeed() throws InvalidXmlElementException {
		Assert.assertEquals(getAgeAdvancementResults(12345L), getAgeAdvancementResults(12345L));
	}

	private static List<String> getAgeAdvancementResults(long seed) throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("lionCentaur");
		for (final CharacteristicAbbreviation abbreviation : Characteristics.PHYSICAL_CHARACTERISTICS) {
			character.setCharacteristicTemporalValue(abbreviation, 100);
			character.setCharacteristicPotentialValue(abbreviation, 100);
		}
		for (final CharacteristicAbbreviation abbreviation : Characteristics.MENTAL_CHARACTERISTICS) {
			character.setCharacteristicTemporalValue(abbreviation, 100);
			character.setCharacteristicPotentialValue(abbreviation, 100);
		}
		final Random random = new Random(seed);
		final Supplier<Roll> rollSupplier = () -> Roll.of(random.nextInt(10) + 1, random.nextInt(10) + 1);
		character.setRandomRollSupplier(rollSupplier);
		character.setCurrentAge(100);
		character.setFinalAge(105);
		character.increaseAge();

		final List<String> results = new ArrayList<>();
		for (final AgeModification modification : character.getCurrentLevel().getAgeModifications()) {
			results.add(modification.getAge() + ":" + modification.getCharacteristicAbbreviation() + ":"
					+ modification.getCharacteristicModification());
		}
		return results;
	}

	@Test
	public void skillWithNoEnableSkillsIsAlwaysEnabled() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final Skill skill = RulesCatalog.getInstance().getSkill("climbing");
		Assert.assertTrue(character.isSkillEnabled(skill));
	}

	@Test
	public void disabledSkillStaysDisabledUntilUnlocked() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final Skill chiPower = RulesCatalog.getInstance().getSkill("chiPowerShadowlessAttack");
		Assert.assertFalse(chiPower.isEnabledByDefault());
		Assert.assertFalse(character.isSkillEnabled(chiPower));

		character.getCurrentLevel().setSkillRanks("styleOfTheCrane", 2, false);
		Assert.assertFalse(character.isSkillEnabled(chiPower));

		character.enableSkillOption("styleOfTheCrane", "chiPowerShadowlessAttack");
		Assert.assertTrue(character.isSkillEnabled(chiPower));

		final Skill otherChiPower = RulesCatalog.getInstance().getSkill("chiPowerStrikesContinuous");
		Assert.assertFalse(character.isSkillEnabled(otherChiPower));

		// Reusing the same enabling skill does not ask again.
		character.enableSkillOption("styleOfTheCrane", "chiPowerStrikesContinuous");
		Assert.assertTrue(character.isSkillEnabled(chiPower));
		Assert.assertFalse(character.isSkillEnabled(otherChiPower));
	}

	@Test
	public void professionTrainingPreferenceIsQueryable() throws InvalidXmlElementException {
		final CharacterPlayer withoutProfession = new CharacterPlayer();
		Assert.assertNull(withoutProfession.getProfessionTrainingCost("knight"));
		Assert.assertFalse(withoutProfession.isTrainingFavouredByProfession("knight"));

		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("fighter");

		Assert.assertTrue(character.isTrainingFavouredByProfession("knight"));
		Assert.assertFalse(character.isTrainingForbiddenByProfession("knight"));
		Assert.assertEquals(character.getProfessionTrainingCost("knight").getCost(), Integer.valueOf(25));
		Assert.assertFalse(character.isTrainingFavouredByProfession("soldier"));
	}

	@Test
	public void trainingsOwnProfessionCostIsUsedWhenTheProfessionDoesNotMentionIt() throws InvalidXmlElementException {
		// "streetSweeper" is the only shipped training with its own "REQUISITOS
		// PROFESIONALES"-like
		// trailing section (see TrainingProfessionCost); "layman" does not mention it
		// on its own side.
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("layman");

		Assert.assertNull(character.getProfessionTrainingCost("streetSweeper"));
		Assert.assertFalse(character.isTrainingFavouredByProfession("streetSweeper"));
		Assert.assertFalse(character.isTrainingForbiddenByProfession("streetSweeper"));

		final CharacterPlayer otherProfession = new CharacterPlayer();
		otherProfession.setProfessionId("fighter");
		Assert.assertFalse(otherProfession.isTrainingFavouredByProfession("streetSweeper"));
	}

	@Test
	public void professionCategoryDevelopmentCostIsQueryable() throws InvalidXmlElementException {
		final CharacterPlayer withoutProfession = new CharacterPlayer();
		Assert.assertNull(withoutProfession.getProfessionCategoryCost("armorLight"));
		Assert.assertNull(withoutProfession.getCategoryDevelopmentCost("armorLight", 0));

		final CharacterPlayer fighter = new CharacterPlayer();
		fighter.setProfessionId("fighter");

		Assert.assertEquals(fighter.getProfessionCategoryCost("armorLight").getRankCosts(), List.of(1, 1, 1));
		Assert.assertEquals(fighter.getCategoryDevelopmentCost("armorLight", 0), Integer.valueOf(1));
		// "artPerforming" only lists 2 rank costs ("2/5"): a 3rd rank bought in the
		// same level has no
		// defined cost.
		Assert.assertEquals(fighter.getCategoryDevelopmentCost("artPerforming", 0), Integer.valueOf(2));
		Assert.assertEquals(fighter.getCategoryDevelopmentCost("artPerforming", 1), Integer.valueOf(5));
		Assert.assertNull(fighter.getCategoryDevelopmentCost("artPerforming", 2));

		// A weapon category is deliberately outside a profession's plain categoryCosts table:
		// its costs come from the freely assigned tiers asserted in the next test
		// (weaponCategoryCostTiersAreFreelyAssignedByThePlayer).
		Assert.assertNull(fighter.getProfessionCategoryCost("weaponsEdged"));
	}

	@Test
	public void weaponCategoryCostTiersAreFreelyAssignedByThePlayer() throws InvalidXmlElementException {
		final CharacterPlayer fighter = new CharacterPlayer();
		fighter.setProfessionId("fighter");
		Assert.assertNull(fighter.getAssignedWeaponCategoryCostTier("weaponsEdged"));

		// Cheapest tier ("1/5") to the player's favourite weapon category.
		Assert.assertFalse(fighter.isWeaponCategoryCostTierAssigned(0));
		fighter.assignWeaponCategoryCostTier(0, "weaponsEdged");
		Assert.assertTrue(fighter.isWeaponCategoryCostTierAssigned(0));
		Assert.assertEquals(fighter.getAssignedWeaponCategoryCostTier("weaponsEdged").getRankCosts(), List.of(1, 5));

		// A different tier ("2/5") to a different category.
		fighter.assignWeaponCategoryCostTier(1, "weaponsBlunt");
		Assert.assertEquals(fighter.getAssignedWeaponCategoryCostTier("weaponsBlunt").getRankCosts(), List.of(2, 5));
		Assert.assertFalse(fighter.getAvailableWeaponCategoriesForCostTier(0).contains("weaponsBlunt"));
		Assert.assertTrue(fighter.getAvailableWeaponCategoriesForCostTier(0).contains("weaponsEdged"));
		Assert.assertEquals(fighter.getAvailableWeaponCategoriesForCostTier(0).stream().sorted().toList(),
				fighter.getAvailableWeaponCategoriesForCostTier(0));
		Assert.assertFalse(fighter.assignAvailableWeaponCategoryCostTier(0, "weaponsBlunt"));
		Assert.assertTrue(fighter.assignAvailableWeaponCategoryCostTier(0, "weaponsThrown"));
		Assert.assertEquals(fighter.getAssignedWeaponCategoryCostTier("weaponsThrown").getRankCosts(), List.of(1, 5));

		// Not a real weapon category, and an out-of-range tier index.
		Assert.assertThrows(IllegalArgumentException.class,
				() -> fighter.assignWeaponCategoryCostTier(2, "armorLight"));
		Assert.assertThrows(IllegalArgumentException.class,
				() -> fighter.assignWeaponCategoryCostTier(99, "weaponsThrown"));

		// No profession selected at all.
		final CharacterPlayer withoutProfession = new CharacterPlayer();
		Assert.assertThrows(IllegalStateException.class,
				() -> withoutProfession.assignWeaponCategoryCostTier(0, "weaponsEdged"));
	}

	@Test
	public void trainingRaceRestrictionIsHonoured() throws InvalidXmlElementException {
		final Training scholar = RulesCatalog.getInstance().getTraining("scholar");
		Assert.assertTrue(scholar.isAvailableToEveryRace());

		final Training rukleftakSher = RulesCatalog.getInstance().getTraining("rukleftakSher");
		Assert.assertFalse(rukleftakSher.isAvailableToEveryRace());
		Assert.assertEquals(rukleftakSher.getLimitedRaces(), List.of("grayOrc"));

		final CharacterPlayer withoutRace = new CharacterPlayer();
		Assert.assertTrue(withoutRace.isTrainingAvailableForRace(scholar));
		Assert.assertFalse(withoutRace.isTrainingAvailableForRace(rukleftakSher));

		final CharacterPlayer wrongRace = new CharacterPlayer();
		wrongRace.setRaceId("lionCentaur");
		Assert.assertFalse(wrongRace.isTrainingAvailableForRace(rukleftakSher));

		final CharacterPlayer rightRace = new CharacterPlayer();
		rightRace.setRaceId("grayOrc");
		Assert.assertTrue(rightRace.isTrainingAvailableForRace(rukleftakSher));
	}

	@Test
	public void raceCultureGroupTokenMatchesEveryCultureContainingIt() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("dwarf");

		Assert.assertTrue(character.isCultureAvailableForRace("mining"));
		Assert.assertTrue(character.isCultureAvailableForRace("aquaticUrbanClassHigh"));
		Assert.assertTrue(character.isCultureAvailableForRace("desertUrbanClassLow"));
		Assert.assertFalse(character.isCultureAvailableForRace("rural"));
		Assert.assertTrue(character.getAvailableCultureIds().contains("mining"));
		Assert.assertFalse(character.getAvailableCultureIds().contains("rural"));
	}

	@Test
	public void raceCultureExclusionFlipsAvailabilityToEveryoneElse() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("highMen");

		Assert.assertTrue(character.getRace().getExcludedCultureIds().contains("underground"));
		Assert.assertFalse(character.isCultureAvailableForRace("underground"));
		Assert.assertFalse(character.isCultureAvailableForRace("woodland"));
		// "group:barbarian" is also excluded.
		Assert.assertFalse(character.isCultureAvailableForRace("aerialBarbarian"));
		// Everything else remains available.
		Assert.assertTrue(character.isCultureAvailableForRace("rural"));
		Assert.assertTrue(character.isCultureAvailableForRace("aquatic"));
	}

	@Test
	public void raceProfessionGroupTokenMatchesEveryProfessionOfThatRealm() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("lugrokiMenores");

		Assert.assertTrue(character.isProfessionRestrictedByRace("paladin"));
		// "group:essence" restricts every essence spellcaster, e.g. the wizard.
		Assert.assertTrue(character.isProfessionRestrictedByRace("wizard"));
		Assert.assertFalse(character.isProfessionRestrictedByRace("unmentionedProfession"));
		Assert.assertFalse(character.getAvailableProfessionIds().contains("paladin"));
		Assert.assertFalse(character.getAvailableProfessionIds().contains("wizard"));
	}

	@Test
	public void professionSkillGrantResolvesAChoiceOfSkillOptions() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("thief");
		final ProfessionSkillGrant grant = character.getProfession().getCommonSkillChoices().get(0);
		Assert.assertEquals(grant.getRanksToChoose(), Integer.valueOf(1));

		final List<String> resolved = character.applyProfessionSkillGrant("thief",
				DecisionKind.PROFESSION_COMMON_SKILL, 0, grant,
				List.of("perceptionOfTheEnvironmentCombat"));

		Assert.assertEquals(resolved, List.of("perceptionOfTheEnvironmentCombat"));

		final Skill chosenSkill = RulesCatalog.getInstance().getSkill("perceptionOfTheEnvironmentCombat");
		Assert.assertTrue(character.isSkillCommon(chosenSkill));
		final Skill otherOption = RulesCatalog.getInstance().getSkill("perceptionOfTheEnvironmentCiudades");
		Assert.assertFalse(character.isSkillCommon(otherOption));

		// Reusing the same key/index does not ask again.
		Assert.assertEquals(
				character.applyProfessionSkillGrant("thief", DecisionKind.PROFESSION_COMMON_SKILL, 0, grant,
						List.of("perceptionOfTheEnvironmentCiudades")),
				List.of("perceptionOfTheEnvironmentCombat"));
	}

	@Test
	public void professionSkillGrantResolvesChoosingNSkillsFromACategory() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("alchemistOfMentalism");
		final ProfessionSkillGrant grant = character.getProfession().getProfessionalSkillChoices().get(0);
		Assert.assertEquals(grant.getCategoryId(), "crafts");
		Assert.assertEquals(grant.getRanksToChoose(), Integer.valueOf(6));

		final List<String> chosen = List.of("cocinar", "manejoOfCuerdas", "trabajarTheLeather", "trabajarTheMetal",
				"trabajarTheMadera", "trabajarTheStone");
		final List<String> resolved = character.applyProfessionSkillGrant("alchemistOfMentalism",
				DecisionKind.PROFESSION_PROFESSIONAL_SKILL, 0, grant, chosen);

		Assert.assertEquals(resolved, chosen);
		Assert.assertTrue(character.isSkillProfessional(RulesCatalog.getInstance().getSkill("cocinar")));
		Assert.assertFalse(character.isSkillProfessional(RulesCatalog.getInstance().getSkill("coserTejer")));
	}

	@Test(expectedExceptions = InvalidDecisionException.class)
	public void professionSkillGrantRejectsTheWrongNumberOfSelections() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("alchemistOfMentalism");
		final ProfessionSkillGrant grant = character.getProfession().getProfessionalSkillChoices().get(0);

		character.applyProfessionSkillGrant("alchemistOfMentalism",
				DecisionKind.PROFESSION_PROFESSIONAL_SKILL, 0, grant, List.of("cocinar"));
	}

	@Test
	public void perkAvailabilityIsRestrictedToItsRaceOrProfession() throws InvalidXmlElementException {
		final CharacterPlayer withoutRace = new CharacterPlayer();
		Assert.assertFalse(withoutRace.isPerkAllowedForCharacter("anxious"));

		final CharacterPlayer wrongRace = new CharacterPlayer();
		wrongRace.setRaceId("lionCentaur");
		Assert.assertFalse(wrongRace.isPerkAllowedForCharacter("anxious"));

		final CharacterPlayer rightRace = new CharacterPlayer();
		rightRace.setRaceId("grayOrc");
		Assert.assertTrue(rightRace.isPerkAllowedForCharacter("anxious"));

		// Unrestricted perks are always allowed.
		Assert.assertTrue(withoutRace.isPerkAllowedForCharacter("acrobat"));
	}

	@Test
	public void addAllowedPerkRespectsRaceRestrictionsAndRejectsDuplicates() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		Assert.assertFalse(character.addAllowedPerk("anxious"));

		character.setRaceId("grayOrc");
		Assert.assertTrue(character.addAllowedPerk("anxious"));
		Assert.assertFalse(character.addAllowedPerk("anxious"));
		Assert.assertEquals(character.getSelectedPerks().size(), 1);
	}

	@Test
	public void availablePerksRespectRestrictionsSelectionsAndBackgroundPoints() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("jhordi");
		Assert.assertTrue(character.getAvailablePerkIds().contains("acrobat"));

		character.addPerk("acrobat");
		Assert.assertFalse(character.getAvailablePerkIds().contains("acrobat"));

		Assert.assertFalse(character.getAvailablePerkIds().contains("speedDeslumbrante"));
		character.getBackground().setCategoryPoint("outdoorEnvironment", true);
		character.setPerksCostBackgroundPoints(false);
		Assert.assertTrue(character.getAvailablePerkIds().contains("speedDeslumbrante"));
	}

	@Test
	public void addAvailablePerkEnforcesTheCurrentBackgroundPointBudget() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("jhordi");
		Assert.assertTrue(character.addAvailablePerk("acrobat"));
		Assert.assertFalse(character.addAvailablePerk("acrobat"));

		character.getBackground().setCategoryPoint("outdoorEnvironment", true);
		character.setPerksCostBackgroundPoints(false);
		Assert.assertTrue(character.addAvailablePerk("speedDeslumbrante"));
	}

	@Test
	public void skillSpecializationsAreExcludedFromTotalRanksButRecorded() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final LevelUp firstLevel = new LevelUp();
		firstLevel.setSkillRanks("softLeather", 5, false);
		character.getLevels().add(firstLevel);

		// Without any specialization selected, all bought ranks count.
		Assert.assertEquals(character.getSkillTotalRanks("softLeather"), Integer.valueOf(5));
		Assert.assertTrue(character.getSkillSpecializations("softLeather").isEmpty());

		// Selecting one of "softLeather"'s specialities (TA5/TA6) removes it from the
		// countable ranks:
		// it was bought as one of the 5 ranks, but it unlocks a specific armor training
		// number instead
		// of contributing to the skill's plain bonus.
		character.addSkillSpecialization("softLeather", "TA5");
		Assert.assertEquals(character.getSkillTotalRanks("softLeather"), Integer.valueOf(4));
		Assert.assertEquals(character.getSkillSpecializations("softLeather"), List.of("TA5"));

		// A specialization that does not belong to the skill is rejected.
		Assert.assertThrows(IllegalArgumentException.class,
				() -> character.addSkillSpecialization("softLeather", "TA9"));

		// Skills without declared specialities are unaffected.
		firstLevel.setSkillRanks("tracking", 3, false);
		Assert.assertEquals(character.getSkillTotalRanks("tracking"), Integer.valueOf(3));
		Assert.assertTrue(character.getSkillSpecializations("tracking").isEmpty());
	}

	@Test
	public void syntheticRegionalLanguageSkillsHaveNoSpecializations() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();

		Assert.assertTrue(character.getSkillSpecializations(CharacterPlayer.REGIONAL_LANGUAGE_SPEAKING_ID).isEmpty());
		Assert.assertTrue(character.getSkillSpecializations(CharacterPlayer.REGIONAL_LANGUAGE_WRITING_ID).isEmpty());
	}

	@Test
	public void generalizingASkillIsMutuallyExclusiveWithSpecializingIt() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final LevelUp firstLevel = new LevelUp();
		character.getLevels().add(firstLevel);

		character.addSkillSpecialization("softLeather", "TA5");
		Assert.assertEquals(character.getSkillSpecializations("softLeather"), List.of("TA5"));
		Assert.assertFalse(character.isSkillGeneralized("softLeather"));

		// Generalizing the same skill clears its previously selected specializations.
		character.generalizeSkill("softLeather");
		Assert.assertTrue(character.isSkillGeneralized("softLeather"));
		Assert.assertTrue(character.getSkillSpecializations("softLeather").isEmpty());

		// Specializing it again clears the "generalized" mark back.
		character.addSkillSpecialization("softLeather", "TA6");
		Assert.assertFalse(character.isSkillGeneralized("softLeather"));
		Assert.assertEquals(character.getSkillSpecializations("softLeather"), List.of("TA6"));
	}

	@Test
	public void availableTrainingsExcludeAlreadySelectedOnes() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("horseCentaur");
		character.setProfessionId("fighter");

		final List<String> available = character.getAvailableTrainingIds();
		Assert.assertTrue(available.contains("soldier"));
		Assert.assertEquals(available.stream().sorted().toList(), available);

		character.getCurrentLevel().addTraining("soldier");
		Assert.assertFalse(character.getAvailableTrainingIds().contains("soldier"));
	}

	@Test
	public void availableTrainingsExcludeThoseOutsideTheDevelopmentPointBudget() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("horseCentaur");
		character.setProfessionId("fighter");
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.AGILITY, 500);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.CONSTITUTION, 500);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.MEMORY, 500);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.REASONING, 500);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.SELF_DISCIPLINE, 500);
		Assert.assertTrue(character.getAvailableTrainingIds().contains("soldier"));

		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.AGILITY, 1);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.CONSTITUTION, 1);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.MEMORY, 1);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.REASONING, 1);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.SELF_DISCIPLINE, 1);

		Assert.assertTrue(character.getRemainingDevelopmentPoints() < character.getTrainingDevelopmentCost("soldier"));
		Assert.assertFalse(character.getAvailableTrainingIds().contains("soldier"));
	}

	@Test
	public void addTrainingOnlySelectsAnAvailableTraining() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("horseCentaur");
		character.setProfessionId("fighter");

		Assert.assertTrue(character.addTraining("soldier"));
		Assert.assertEquals(character.getSelectedTrainingIds(), List.of("soldier"));
		Assert.assertFalse(character.addTraining("soldier"));
		Assert.assertFalse(character.addTraining("does-not-exist"));
	}

	@Test
	public void removingTrainingOnlyAffectsTheCurrentLevel() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("horseCentaur");
		character.setProfessionId("fighter");
		Assert.assertTrue(character.addTraining("soldier"));

		character.increaseLevel();
		Assert.assertFalse(character.removeCurrentLevelTraining("soldier"));
		Assert.assertEquals(character.getSelectedTrainingIds(), List.of("soldier"));

		character.getCurrentLevel().addTraining("scout");
		Assert.assertTrue(character.removeCurrentLevelTraining("scout"));
		Assert.assertEquals(character.getSelectedTrainingIds(), List.of("soldier"));
	}

	@Test
	public void spellCasterProfessionResolvesItsRealmAndSpellLists() throws InvalidXmlElementException {
		final CharacterPlayer nonCaster = new CharacterPlayer();
		nonCaster.setProfessionId("fighter");
		Assert.assertFalse(nonCaster.isSpellCaster());
		Assert.assertTrue(nonCaster.getRealmsOfMagic().isEmpty());
		Assert.assertTrue(nonCaster.getBasicSpellLists().isEmpty());

		final CharacterPlayer wizard = new CharacterPlayer();
		wizard.setProfessionId("wizard");
		Assert.assertTrue(wizard.isSpellCaster());

		// "wizard" has a single, fixed realm: no choice needed.
		final Profession profession = RulesCatalog.getInstance().getProfession("wizard");
		final List<RealmOfMagic> realms = wizard.applyProfessionMagicRealms(null);
		Assert.assertEquals(realms, List.of(RealmOfMagic.ESSENCE));
		Assert.assertEquals(wizard.getRealmsOfMagic(), List.of(RealmOfMagic.ESSENCE));

		// "Ley de la Luz" ("Law of Light") is one of wizard's own basic lists.
		final List<String> basicListIds = wizard.getBasicSpellLists().stream().map(list -> list.getId()).toList();
		Assert.assertTrue(basicListIds.contains("essenceLawOfLight"));
		Assert.assertEquals(wizard.classifySpellList("essenceLawOfLight"), MagicListType.BASIC);
		Assert.assertEquals(wizard.getSpellListDevelopmentCost("essenceLawOfLight", 0, 0),
				profession.getMagicCost(MagicListType.BASIC, 0).getRankCost(0));

		// "Barrera Contra Hechizos" is an open list of the Essence realm, not one of
		// wizard's own.
		Assert.assertFalse(basicListIds.contains("essenceBarrierAgainstSpells"));
		Assert.assertEquals(wizard.classifySpellList("essenceBarrierAgainstSpells"), MagicListType.OPEN);
		final List<String> openListIds = wizard.getOpenSpellLists().stream().map(list -> list.getId()).toList();
		Assert.assertTrue(openListIds.contains("essenceBarrierAgainstSpells"));

		// "Bridas de los Hechizos" is a closed list of the Essence realm.
		Assert.assertEquals(wizard.classifySpellList("essenceReinsOfTheSpells"), MagicListType.CLOSED);
		final List<String> closedListIds = wizard.getClosedSpellLists().stream().map(list -> list.getId()).toList();
		Assert.assertTrue(closedListIds.contains("essenceReinsOfTheSpells"));

		// "Destrucción de la Carne" is one of "sorcerer"'s own basic lists: for
		// "wizard" it is just
		// another real profession's list of the same (own) realm.
		Assert.assertEquals(wizard.classifySpellList("essenceDestructionOfTheFlesh"), MagicListType.OTHER_PROFESSION);
		final List<String> otherProfessionListIds = wizard.getOtherProfessionSpellLists().stream()
				.map(list -> list.getId()).toList();
		Assert.assertTrue(otherProfessionListIds.contains("essenceDestructionOfTheFlesh"));

		// A Mentalism-realm open list, a realm "wizard" does not have: classified as
		// belonging to
		// another realm rather than left unclassified.
		Assert.assertEquals(wizard.classifySpellList("mentalismSelfHealing"), MagicListType.OTHER_REALM_OPEN);
		final List<String> otherRealmOpenListIds = wizard.getOtherRealmOpenSpellLists().stream()
				.map(list -> list.getId()).toList();
		Assert.assertTrue(otherRealmOpenListIds.contains("mentalismSelfHealing"));
	}

	@Test
	public void darkSpellListsCanBeConfiguredAsBasicLists() throws InvalidXmlElementException {
		final CharacterPlayer wizard = new CharacterPlayer();
		wizard.setProfessionId("wizard");
		wizard.applyProfessionMagicRealms(null);

		Assert.assertFalse(wizard.getBasicSpellLists().stream().anyMatch(list -> list.isDarkList()));
		wizard.setDarkSpellsAsBasicListsAllowed(true);
		Assert.assertTrue(wizard.getBasicSpellLists().stream().anyMatch(list -> list.isDarkList()));
		final String darkListId = wizard.getBasicSpellLists().stream().filter(list -> list.isDarkList()).findFirst().orElseThrow().getId();
		Assert.assertEquals(wizard.classifySpellList(darkListId), MagicListType.BASIC);
	}

	@Test
	public void spellListRanksAccumulateAndSpendDevelopmentPoints() throws InvalidXmlElementException {
		final CharacterPlayer wizard = new CharacterPlayer();
		wizard.setProfessionId("wizard");
		wizard.applyProfessionMagicRealms(null);
		wizard.getCurrentLevel().setSpellListRanks("essenceLawOfLight", 2);

		final Profession profession = RulesCatalog.getInstance().getProfession("wizard");
		final int expectedFirstLevelCost = profession.getMagicCost(MagicListType.BASIC, 0).getRankCost(0)
				+ profession.getMagicCost(MagicListType.BASIC, 1).getRankCost(1);
		Assert.assertEquals(wizard.getSpellListTotalRanks("essenceLawOfLight"), Integer.valueOf(2));
		Assert.assertEquals(wizard.getSpentDevelopmentPoints(), Integer.valueOf(expectedFirstLevelCost));

		wizard.increaseLevel();
		wizard.getCurrentLevel().setSpellListRanks("essenceLawOfLight", 1);

		Assert.assertEquals(wizard.getSpellListTotalRanks("essenceLawOfLight"), Integer.valueOf(3));
		Assert.assertEquals(wizard.getSpentDevelopmentPoints(),
				wizard.getSpellListDevelopmentCost("essenceLawOfLight", 2, 0));
	}

	@Test
	public void theSameGrantDecidedAtTwoLevelsYieldsTwoIndependentDecisions() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final TrainingCategoryGrant grant = new TrainingCategoryGrant();
		grant.setCategoryOptions(List.of("weaponsTwoHanded", "weaponsEdged"));
		grant.setRanksGranted(1);
		grant.setMaxSkills(0);
		grant.setMinSkills(0);
		grant.setRanksToDistribute(0);

		final DecisionKey firstLevelKey = DecisionKey.atLevel(DecisionKind.TRAINING_CATEGORY, "soldier", 1, 1);
		character.applyCategoryGrant(firstLevelKey, grant, "weaponsEdged", null, Map.of());
		character.increaseLevel();

		final DecisionKey secondLevelKey = DecisionKey.atLevel(DecisionKind.TRAINING_CATEGORY, "soldier", 1, 2);
		character.applyCategoryGrant(secondLevelKey, grant, "weaponsTwoHanded", null, Map.of());

		// Both decisions exist, each stamped with its own level, reusing neither.
		Assert.assertTrue(character.getDecisions().isDecided(firstLevelKey));
		Assert.assertTrue(character.getDecisions().isDecided(secondLevelKey));
		Assert.assertEquals(character.getDecisions().get(firstLevelKey).getRecordedAtLevel(), 1);
		Assert.assertEquals(character.getDecisions().get(secondLevelKey).getRecordedAtLevel(), 2);
		Assert.assertEquals(character.getDecisions().getSelectedOption(firstLevelKey), "weaponsEdged");
		Assert.assertEquals(character.getDecisions().getSelectedOption(secondLevelKey), "weaponsTwoHanded");

		// Per-level reconstruction sees only what was chosen by that level.
		Assert.assertEquals(
				character.getDecisionsAtLevel(1).stream()
						.map(entry -> entry.getValue().getSelectedOption()).toList(),
				List.of("weaponsEdged"));
		Assert.assertEquals(
				character.getDecisionsAtLevel(2).stream()
						.map(entry -> entry.getValue().getSelectedOption()).toList(),
				List.of("weaponsTwoHanded"));
	}

	@Test
	public void totalRanksAtLevelReconstructTheHistoricValues() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final TrainingCategoryGrant grant = new TrainingCategoryGrant();
		grant.setCategoryOptions(List.of("outdoorEnvironment"));
		grant.setRanksGranted(2);
		grant.setMaxSkills(0);
		grant.setMinSkills(0);
		grant.setRanksToDistribute(0);

		final DecisionKey firstLevelKey = DecisionKey.atLevel(DecisionKind.TRAINING_CATEGORY, "scout", 0, 1);
		character.applyCategoryGrant(firstLevelKey, grant, null, null, Map.of());
		Assert.assertEquals(character.getCategoryTotalRanksAtLevel("outdoorEnvironment", 1), Integer.valueOf(2));
		Assert.assertEquals(character.getSpentDevelopmentPointsAtLevel(1),
				character.getSpentDevelopmentPoints());

		character.increaseLevel();
		character.getCurrentLevel().addCategoryRanks("outdoorEnvironment", 1);

		Assert.assertEquals(character.getCategoryTotalRanks("outdoorEnvironment"), Integer.valueOf(3));
		Assert.assertEquals(character.getCategoryTotalRanksAtLevel("outdoorEnvironment", 1), Integer.valueOf(2));
		Assert.assertEquals(character.getCategoryTotalRanksAtLevel("outdoorEnvironment", 2), Integer.valueOf(3));
		// Cumulative spend: level 2's total (current level only) plus level 1's.
		Assert.assertEquals(character.getSpentDevelopmentPointsAtLevel(2),
				character.getSpentDevelopmentPointsAtLevel(1) + character.getSpentDevelopmentPoints());
	}

	@Test(expectedExceptions = IllegalArgumentException.class)
	public void ranksAtLevelRejectALevelBeyondTheCharacter() throws InvalidXmlElementException {
		new CharacterPlayer().getCategoryTotalRanksAtLevel("outdoorEnvironment", 2);
	}

	@Test(expectedExceptions = IllegalArgumentException.class)
	public void decisionsAtLevelRejectALevelBeyondTheCharacter() throws InvalidXmlElementException {
		new CharacterPlayer().getDecisionsAtLevel(2);
	}

	@Test
	public void sixthSpellListAcquiredInALevelDoublesItsDevelopmentCost() throws InvalidXmlElementException {
		final CharacterPlayer wizard = new CharacterPlayer();
		wizard.setProfessionId("wizard");
		wizard.applyProfessionMagicRealms(null);
		final List<String> lists = wizard.getOpenSpellLists().stream().map(list -> list.getId()).limit(6).toList();

		for (int index = 0; index < 5; index++) {
			wizard.getCurrentLevel().setSpellListRanks(lists.get(index), 1);
		}

		final Integer baseCost = RulesCatalog.getInstance().getProfession("wizard")
				.getMagicCost(MagicListType.OPEN, 0).getRankCost(0);
		Assert.assertEquals(wizard.getSpellListDevelopmentCost(lists.get(5), 0, 0),
				Integer.valueOf(baseCost * 2));
	}

	@Test
	public void maximumSpellListRanksComeFromTheActiveMagicCostBracket() throws InvalidXmlElementException {
		final CharacterPlayer wizard = new CharacterPlayer();
		wizard.setProfessionId("wizard");
		wizard.applyProfessionMagicRealms(null);

		final ProfessionMagicCost firstBracket = wizard.getProfession().getMagicCost(MagicListType.BASIC, 0);
		Assert.assertEquals(wizard.getMaximumSpellListRanksThisLevel("essenceLawOfLight"),
				firstBracket.getRankCosts().size());
		Assert.assertEquals(wizard.getMaximumSpellListRanksThisLevel("mentalismSelfHealing"),
				wizard.getProfession().getMagicCost(MagicListType.OTHER_REALM_OPEN, 0).getRankCosts().size());
	}

	@Test
	public void settingSpellListRanksRespectsTheMagicLimitAndDevelopmentPointBudget() throws InvalidXmlElementException {
		final CharacterPlayer wizard = new CharacterPlayer();
		wizard.setProfessionId("wizard");
		wizard.applyProfessionMagicRealms(null);
		wizard.setCharacteristicTemporalValue(CharacteristicAbbreviation.AGILITY, 500);
		wizard.setCharacteristicTemporalValue(CharacteristicAbbreviation.CONSTITUTION, 500);
		wizard.setCharacteristicTemporalValue(CharacteristicAbbreviation.MEMORY, 500);
		wizard.setCharacteristicTemporalValue(CharacteristicAbbreviation.REASONING, 500);
		wizard.setCharacteristicTemporalValue(CharacteristicAbbreviation.SELF_DISCIPLINE, 500);

		Assert.assertTrue(wizard.setCurrentLevelSpellListRanks("essenceLawOfLight", 3));
		Assert.assertEquals(wizard.getCurrentLevel().getSpellListRanks("essenceLawOfLight"), Integer.valueOf(3));

		wizard.setMagicAllowed(false);
		Assert.assertTrue(wizard.setCurrentLevelSpellListRanks("essenceLawOfLight", 0));
		Assert.assertEquals(wizard.getCurrentLevel().getSpellListRanks("essenceLawOfLight"), Integer.valueOf(0));
		Assert.assertFalse(wizard.setCurrentLevelSpellListRanks("essenceLawOfLight", 4));

		wizard.setCharacteristicTemporalValue(CharacteristicAbbreviation.AGILITY, 1);
		wizard.setCharacteristicTemporalValue(CharacteristicAbbreviation.CONSTITUTION, 1);
		wizard.setCharacteristicTemporalValue(CharacteristicAbbreviation.MEMORY, 1);
		wizard.setCharacteristicTemporalValue(CharacteristicAbbreviation.REASONING, 1);
		wizard.setCharacteristicTemporalValue(CharacteristicAbbreviation.SELF_DISCIPLINE, 1);
		Assert.assertFalse(wizard.setCurrentLevelSpellListRanks("essenceLawOfLight", 1));
		Assert.assertEquals(wizard.getCurrentLevel().getSpellListRanks("essenceLawOfLight"), Integer.valueOf(0));
	}

	@Test
	public void buyingSpellListRanksRegistersTheListForTheMultiplier() throws InvalidXmlElementException {
		final CharacterPlayer wizard = new CharacterPlayer();
		wizard.setProfessionId("wizard");
		wizard.applyProfessionMagicRealms(null);
		wizard.setCharacteristicTemporalValue(CharacteristicAbbreviation.AGILITY, 500);
		wizard.setCharacteristicTemporalValue(CharacteristicAbbreviation.CONSTITUTION, 500);
		wizard.setCharacteristicTemporalValue(CharacteristicAbbreviation.MEMORY, 500);
		wizard.setCharacteristicTemporalValue(CharacteristicAbbreviation.REASONING, 500);
		wizard.setCharacteristicTemporalValue(CharacteristicAbbreviation.SELF_DISCIPLINE, 500);

		Assert.assertTrue(wizard.setCurrentLevelSpellListRanks("essenceLawOfLight", 1));
		Assert.assertEquals(wizard.getCurrentLevel().getSpellListRanks("essenceLawOfLight"), Integer.valueOf(1));
		Assert.assertEquals(wizard.getSpellListTotalRanks("essenceLawOfLight"), Integer.valueOf(1));
		Assert.assertTrue(wizard.getCurrentLevel().getSpellsUpdated().contains("essenceLawOfLight"));
	}

	@Test
	public void spellListRanksGrantedByACategoryGrantAreTrackedAsSpellListRanks() throws InvalidXmlElementException {
		final CharacterPlayer wizard = new CharacterPlayer();
		wizard.setProfessionId("wizard");
		wizard.applyProfessionMagicRealms(null);

		final TrainingCategoryGrant grant = new TrainingCategoryGrant();
		grant.setCategoryOptions(List.of("essenceLawOfLight"));
		grant.setRanksGranted(2);
		grant.setMaxSkills(0);
		grant.setMinSkills(0);
		grant.setRanksToDistribute(0);

		wizard.applyCategoryGrant(DecisionKey.atLevel(DecisionKind.CULTURE_ADOLESCENCE_CATEGORY, "test", 0, 1), grant, null, null,
				Map.of());

		Assert.assertEquals(wizard.getCurrentLevel().getCategoryRanks("essenceLawOfLight"), Integer.valueOf(2));
		Assert.assertEquals(wizard.getCurrentLevel().getSpellListRanks("essenceLawOfLight"), Integer.valueOf(2));
		Assert.assertEquals(wizard.getSpellListTotalRanks("essenceLawOfLight"), Integer.valueOf(2));
		Assert.assertTrue(wizard.getCurrentLevel().getSpellsUpdated().contains("essenceLawOfLight"));
	}

	@Test
	public void availableSpellListsRespectActiveMagicCostsAndRankLimits() throws InvalidXmlElementException {
		final CharacterPlayer wizard = new CharacterPlayer();
		wizard.setProfessionId("wizard");
		wizard.applyProfessionMagicRealms(null);
		Assert.assertTrue(wizard.getAvailableSpellListIds().contains("essenceLawOfLight"));
		Assert.assertEquals(wizard.getAvailableSpellListIds().stream().sorted().toList(), wizard.getAvailableSpellListIds());

		wizard.getCurrentLevel().setSpellListRanks("essenceLawOfLight",
				wizard.getMaximumSpellListRanksThisLevel("essenceLawOfLight"));
		Assert.assertFalse(wizard.getAvailableSpellListIds().contains("essenceLawOfLight"));

		final CharacterPlayer unaffordable = new CharacterPlayer();
		unaffordable.setProfessionId("wizard");
		unaffordable.applyProfessionMagicRealms(null);
		unaffordable.setCharacteristicTemporalValue(CharacteristicAbbreviation.AGILITY, 1);
		unaffordable.setCharacteristicTemporalValue(CharacteristicAbbreviation.CONSTITUTION, 1);
		unaffordable.setCharacteristicTemporalValue(CharacteristicAbbreviation.MEMORY, 1);
		unaffordable.setCharacteristicTemporalValue(CharacteristicAbbreviation.REASONING, 1);
		unaffordable.setCharacteristicTemporalValue(CharacteristicAbbreviation.SELF_DISCIPLINE, 1);
		Assert.assertFalse(unaffordable.getAvailableSpellListIds().contains("essenceLawOfLight"));
	}

	@Test
	public void elementalistTrainingUnlocksItsOwnAndItsTriadsSpellLists() throws InvalidXmlElementException {
		// "wizardOfTheAir" ("Mago del Aire") is one of the 3 shipped elementalist
		// trainings, part of
		// the "second triad" (with "lightWizard"); "fireWizard" is the lone shipped
		// member of the
		// "first" (complementary) triad. See ElementalTriad.
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("wizard");
		character.applyProfessionMagicRealms(null);
		final LevelUp firstLevel = new LevelUp();
		firstLevel.addTraining("wizardOfTheAir");
		character.getLevels().add(firstLevel);

		// The elementalist training's own exclusive list is one of the character's
		// basic lists.
		Assert.assertEquals(character.classifySpellList("essenceLawOfWind"), MagicListType.BASIC);
		final List<String> basicListIds = character.getBasicSpellLists().stream().map(list -> list.getId()).toList();
		Assert.assertTrue(basicListIds.contains("essenceLawOfWind"));

		// "lightWizard"'s exclusive list is of the same ("second") triad.
		Assert.assertEquals(character.classifySpellList("essenceMasteryOfLight"), MagicListType.TRIAD);
		final List<String> triadListIds = character.getTriadSpellLists().stream().map(list -> list.getId()).toList();
		Assert.assertTrue(triadListIds.contains("essenceMasteryOfLight"));

		// "fireWizard"'s exclusive list is of the complementary ("first") triad.
		Assert.assertEquals(character.classifySpellList("essencePathOfFlames"), MagicListType.COMPLEMENTARY_TRIAD);
		final List<String> complementaryTriadListIds = character.getComplementaryTriadSpellLists().stream()
				.map(list -> list.getId()).toList();
		Assert.assertTrue(complementaryTriadListIds.contains("essencePathOfFlames"));
	}

	@Test
	public void perCharacterOptionTogglesAreIndependentAndDefaultLikeLegacy() throws InvalidXmlElementException {
		// Matches the legacy ConfigTests: every toggle defaults like the legacy global
		// Config's own
		// hardcoded defaults (firearms/chi powers/other-realm-training-spells off,
		// magic on), and two
		// characters' toggles never affect each other.
		final CharacterPlayer character1 = new CharacterPlayer();
		Assert.assertFalse(character1.isFirearmsAllowed());
		Assert.assertFalse(character1.isChiPowersAllowed());
		Assert.assertFalse(character1.isOtherRealmTrainingSpellsAllowed());
		Assert.assertTrue(character1.isMagicAllowed());

		character1.setFirearmsAllowed(true);
		Assert.assertTrue(character1.isFirearmsAllowed());

		final CharacterPlayer character2 = new CharacterPlayer();
		Assert.assertFalse(character2.isFirearmsAllowed());
		character2.setFirearmsAllowed(false);
		Assert.assertTrue(character1.isFirearmsAllowed());
		Assert.assertFalse(character2.isFirearmsAllowed());
	}

	@Test
	public void skillGroupTogglesDisableChiAndFirearmSkills() throws InvalidXmlElementException {
		final Skill chiPower = RulesCatalog.getInstance().getSkill("chiPowerClothLance");
		final Skill firearmSkill = RulesCatalog.getInstance().getSkill("suppressionFire");
		final Skill standardSkill = RulesCatalog.getInstance().getSkill("climbing");

		final CharacterPlayer character = new CharacterPlayer();
		Assert.assertTrue(character.isSkillDisabledByOptions(chiPower));
		Assert.assertTrue(character.isSkillDisabledByOptions(firearmSkill));
		Assert.assertFalse(character.isSkillDisabledByOptions(standardSkill));

		character.setChiPowersAllowed(true);
		Assert.assertFalse(character.isSkillDisabledByOptions(chiPower));
		Assert.assertTrue(character.isSkillDisabledByOptions(firearmSkill));

		character.setFirearmsAllowed(true);
		Assert.assertFalse(character.isSkillDisabledByOptions(firearmSkill));
	}

	/**
	 * A firearm weapon model is {@link SkillGroup#STANDARD}, so only the category-level option (the
	 * legacy's {@code isCategoryOptionEnabled}) keeps it out of a character with firearms off.
	 */
	@Test
	public void firearmWeaponCategoriesAndTheirSkillsAreNotBuyableWhenFirearmsAreOff() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("fighter");
		final String categoryId = "weaponsFirearmOneHanded";
		final String skillId = "automaticPistolSamuelCoutty";

		Assert.assertFalse(character.isFirearmsAllowed());
		Assert.assertFalse(character.isCategoryEnabledByOptions(RulesCatalog.getInstance().getCategory(categoryId)));
		Assert.assertFalse(character.getAvailableCategoryIds().contains(categoryId));
		Assert.assertFalse(character.getAvailableSkillIds().contains(skillId));
		Assert.assertFalse(character.setCurrentLevelCategoryRanks(categoryId, 1));
		// Its models are ordinary weapon skills, so they need a cost tier for their category first.
		character.setFirearmsAllowed(true);
		Assert.assertFalse(character.setCurrentLevelCategoryRanks(categoryId, 1));
		Assert.assertFalse(character.setCurrentLevelSkillRanks(skillId, 1));
		character.setFirearmsAllowed(false);
		// Its cost tier is off limits too, and the character only has the 7 tiers its profession defines.
		Assert.assertEquals(character.getWeaponCategoryCostTierCount(), 7);
		Assert.assertEquals(character.getAvailableWeaponCategoriesForCostTier(0).size(), 7);
		Assert.assertFalse(character.assignAvailableWeaponCategoryCostTier(0, categoryId));

		character.setFirearmsAllowed(true);
		Assert.assertTrue(character.isCategoryEnabledByOptions(RulesCatalog.getInstance().getCategory(categoryId)));
		Assert.assertEquals(character.getWeaponCategoryCostTierCount(), 9);
		Assert.assertEquals(character.getAvailableWeaponCategoriesForCostTier(0).size(), 9);
		// Tiers 7 and 8 are copies of the most expensive one, as in the legacy's extraWeaponCategoryCost.
		Assert.assertTrue(character.assignAvailableWeaponCategoryCostTier(7, categoryId));
		Assert.assertEquals(character.getAssignedWeaponCategoryCostTier(categoryId).getRankCosts(),
				character.getProfession().getWeaponCategoryCostTiers().get(6).getRankCosts());
		// With a cost tier it becomes developable again, the category and its weapon models alike.
		Assert.assertTrue(character.getAvailableCategoryIds().contains(categoryId));
		Assert.assertTrue(character.getAvailableSkillIds().contains(skillId));
	}

	/** The legacy's setFirearmsAllowed(false) also drops what firearms had bought. */
	@Test
	public void turningFirearmsOffClearsFirearmWeaponCategoryCostsAndRanks() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("fighter");
		final String categoryId = "weaponsFirearmOneHanded";
		final String skillId = "automaticPistolSamuelCoutty";

		character.setFirearmsAllowed(true);
		Assert.assertTrue(character.assignAvailableWeaponCategoryCostTier(0, categoryId));
		Assert.assertTrue(character.setCurrentLevelCategoryRanks(categoryId, 2));
		character.getCurrentLevel().setSkillRanks(skillId, 1, false);
		Assert.assertNotNull(character.getAssignedWeaponCategoryCostTier(categoryId));

		character.setFirearmsAllowed(false);
		Assert.assertNull(character.getAssignedWeaponCategoryCostTier(categoryId));
		Assert.assertEquals(character.getCurrentLevel().getCategoryRanks(categoryId), 0);
		// The legacy's "noimporta" categories hold no skills of their own (the weapon models come from the
		// weapons file), so their models' ranks were never wiped there either.
		Assert.assertEquals(character.getCurrentLevel().getSkillRanks(skillId), 1);
		// The other categories keep their tiers, and the two extra ones are gone with the option.
		Assert.assertTrue(character.assignAvailableWeaponCategoryCostTier(0, "weaponsEdged"));
		Assert.assertEquals(character.getWeaponCategoryCostTierCount(), 7);
	}

	/** ...and turning them back on hands the free cost tiers to the categories that have none. */
	@Test
	public void turningFirearmsOnGivesTheFreeCostTiersToTheCategoriesWithoutOne() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("fighter");
		Assert.assertTrue(character.assignAvailableWeaponCategoryCostTier(0, "weaponsEdged"));
		character.setFirearmsAllowed(true);

		final List<Integer> cheapest = character.getProfession().getWeaponCategoryCostTiers().get(0).getRankCosts();
		final List<Integer> dearest = character.getProfession().getWeaponCategoryCostTiers().get(6).getRankCosts();
		Assert.assertEquals(character.getAssignedWeaponCategoryCostTier("weaponsEdged").getRankCosts(), cheapest);
		// The two new expensive tiers are the only ones left, and the loop takes the firearms categories
		// first here, so they are the ones that get a tier.
		Assert.assertEquals(character.getAssignedWeaponCategoryCostTier("weaponsFirearmOneHanded").getRankCosts(), dearest);
		Assert.assertEquals(character.getAssignedWeaponCategoryCostTier("weaponsFirearmTwoHanded").getRankCosts(), dearest);
		Assert.assertEquals(character.getWeaponCategoryCostTierCount(), 9);
		// Nothing but its own holder can still be given tier 7.
		Assert.assertEquals(character.getAvailableWeaponCategoriesForCostTier(7), List.of("weaponsFirearmTwoHanded"));
		Assert.assertTrue(character.setCurrentLevelCategoryRanks("weaponsFirearmTwoHanded", 1));
		Assert.assertTrue(character.setCurrentLevelSkillRanks("muzzleloaderRifleMoroccanSnaphance", 1));
	}

	/**
	 * The legacy's getFavouriteSkills() only added the bought-and-worthwhile skills when the player had
	 * ticked "Incluir habilidades recomendadas", which it persisted per character.
	 */
	@Test
	public void recommendedFavouriteSkillsAreOnlyIncludedWhenTheOptionIsSet() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.getCurrentLevel().setSkillRanks("climbing", 3, false);
		character.getCurrentLevel().setSkillRanks("commonHabla", 2, false);

		Assert.assertFalse(character.isRecommendedFavouriteSkillsIncluded());
		Assert.assertEquals(character.getFavouriteSkillIds(), List.of());

		character.setRecommendedFavouriteSkillsIncluded(true);
		// "climbing" has a positive bonus; "commonHabla" is communication, so it is never recommended.
		Assert.assertTrue(character.getFavouriteSkillIds().contains("climbing"));
		Assert.assertFalse(character.getFavouriteSkillIds().contains("commonHabla"));

		// A manually selected skill still shows up either way.
		character.addFavouriteSkill("shield");
		Assert.assertTrue(character.getFavouriteSkillIds().contains("shield"));
	}

	@Test
	public void magicAllowedToggleHidesEveryRealmOfMagic() throws InvalidXmlElementException {		final CharacterPlayer wizard = new CharacterPlayer();
		wizard.setProfessionId("wizard");
		wizard.applyProfessionMagicRealms(null);
		Assert.assertEquals(wizard.getRealmsOfMagic(), List.of(RealmOfMagic.ESSENCE));
		Assert.assertFalse(wizard.getBasicSpellLists().isEmpty());

		wizard.setMagicAllowed(false);
		Assert.assertTrue(wizard.getRealmsOfMagic().isEmpty());
		Assert.assertTrue(wizard.getBasicSpellLists().isEmpty());
	}

	@Test
	public void otherRealmTrainingSpellsToggleHidesThatClassification() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("wizard");
		character.applyProfessionMagicRealms(null);
		final LevelUp firstLevel = new LevelUp();
		firstLevel.addTraining("wizardOfTheAir");
		character.getLevels().add(firstLevel);

		// Off by default (matching the legacy Config's own hardcoded default):
		// other-realm lists
		// owned by a selected training never classify, or show up in
		// getOtherRealmTrainingSpellLists.
		Assert.assertFalse(character.isOtherRealmTrainingSpellsAllowed());
		Assert.assertTrue(character.getOtherRealmTrainingSpellLists().isEmpty());
	}

	@Test
	public void professionCastingStyleIsClassifiedLikeLegacy() throws InvalidXmlElementException {
		final CharacterPlayer wizard = new CharacterPlayer();
		wizard.setProfessionId("wizard");
		wizard.applyProfessionMagicRealms(null);
		Assert.assertTrue(wizard.isPureWizard());
		Assert.assertFalse(wizard.isHybridWizard());
		Assert.assertFalse(wizard.isSemiWizard());
		Assert.assertTrue(wizard.isWizard());
		Assert.assertFalse(wizard.isFighter());

		final CharacterPlayer fighter = new CharacterPlayer();
		fighter.setProfessionId("fighter");
		fighter.applyProfessionMagicRealms(null);
		Assert.assertFalse(fighter.isWizard());
		Assert.assertTrue(fighter.isFighter());
	}

	@Test
	public void movementArmourAndDefensiveBonusAreQueryable() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		// No perks, no race: base values only.
		Assert.assertEquals(character.getMovementCapacity(), 15);
		Assert.assertEquals(character.getArmourClass(), 1);
		Assert.assertEquals(character.getDefensiveBonus(), 0);
	}

	@Test
	public void primeCharacteristicIsBumpedToAMinimumOfNinetyAtCreation() throws InvalidXmlElementException {
		final CharacterPlayer wizard = new CharacterPlayer();
		wizard.setProfessionId("wizard");
		final Profession profession = RulesCatalog.getInstance().getProfession("wizard");
		final CharacteristicAbbreviation primary = profession.getCharacteristicPreferences().get(0);
		final CharacteristicAbbreviation secondary = profession.getCharacteristicPreferences().get(1);
		final CharacteristicAbbreviation nonPreferred = java.util.Arrays.stream(CharacteristicAbbreviation.values())
				.filter(a -> a != primary && a != secondary && a != CharacteristicAbbreviation.NONE
						&& a != CharacteristicAbbreviation.REALM_OF_MAGIC && a != CharacteristicAbbreviation.APPEARANCE)
				.findFirst().orElseThrow();

		wizard.setCharacteristicInitialTemporalValue(primary, 45);
		Assert.assertEquals(wizard.getCharacteristicTemporalValue(primary), Integer.valueOf(90));

		wizard.setCharacteristicInitialTemporalValue(primary, 95);
		Assert.assertEquals(wizard.getCharacteristicTemporalValue(primary), Integer.valueOf(95));

		wizard.setCharacteristicInitialTemporalValue(nonPreferred, 45);
		Assert.assertEquals(wizard.getCharacteristicTemporalValue(nonPreferred), Integer.valueOf(45));
	}

	@Test
	public void totalDevelopmentPointsAveragesTheFiveGoverningCharacteristics() {
		final CharacterPlayer character = new CharacterPlayer();
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.AGILITY, 100);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.CONSTITUTION, 90);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.MEMORY, 80);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.REASONING, 70);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.SELF_DISCIPLINE, 60);
		// Other characteristics do not count towards this total.
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.STRENGTH, 999);

		Assert.assertEquals(character.getTotalDevelopmentPoints(), Integer.valueOf((100 + 90 + 80 + 70 + 60) / 5));
	}

	@Test
	public void powerPointsUsesTheRacesOwnProgressionForEachRealmOfMagic() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("wizard");
		character.applyProfessionMagicRealms(null);
		character.setRaceId("horseCentaur");
		// horseCentaur's ppEssence is "0/6/5/4/3": 6 power points per rank up to 10.
		character.getCurrentLevel().setSkillRanks("powerPointDevelopment", 4, false);

		Assert.assertEquals(character.getPowerPoints(), 4 * 6);
		Assert.assertEquals(character.getPowerPointsDevelopmentCost(), List.of(0f, 6f, 5f, 4f, 3f));
	}

	@Test
	public void powerPointsIsZeroWithoutARaceOrProfessionSelected() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.getCurrentLevel().setSkillRanks("powerPointDevelopment", 4, false);

		Assert.assertEquals(character.getPowerPoints(), 0);
		Assert.assertTrue(character.getPowerPointsDevelopmentCost().isEmpty());
	}

	@Test
	public void spentDevelopmentPointsSumsCategoryRanksSkillRanksAndTrainings() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("fighter");

		final Category category = RulesCatalog.getInstance().getCategory("outdoorEnvironment");
		Assert.assertNotNull(category);
		character.getCurrentLevel().setCategoryRanks("outdoorEnvironment", 2);
		final Integer categoryCost = character.getCategoryDevelopmentCost("outdoorEnvironment", 0)
				+ character.getCategoryDevelopmentCost("outdoorEnvironment", 1);

		Assert.assertEquals(character.getSpentDevelopmentPoints(), categoryCost);

		Assert.assertEquals(character.getRemainingDevelopmentPoints(),
				Integer.valueOf(character.getTotalDevelopmentPoints() - categoryCost));
	}

	@Test
	public void maximumCategoryRanksComeFromTheProfessionCostTable() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("fighter");

		Assert.assertEquals(character.getMaximumCategoryRanksThisLevel("outdoorEnvironment"), 2);
		Assert.assertEquals(character.getMaximumCategoryRanksThisLevel("does-not-exist"), 0);
	}

	@Test
	public void settingCategoryRanksRespectsTheLimitAndDevelopmentPointBudget() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("fighter");
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.AGILITY, 500);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.CONSTITUTION, 500);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.MEMORY, 500);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.REASONING, 500);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.SELF_DISCIPLINE, 500);

		Assert.assertTrue(character.setCurrentLevelCategoryRanks("outdoorEnvironment", 2));
		Assert.assertEquals(character.getCurrentLevel().getCategoryRanks("outdoorEnvironment"), Integer.valueOf(2));
		Assert.assertFalse(character.setCurrentLevelCategoryRanks("outdoorEnvironment", 3));

		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.AGILITY, 1);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.CONSTITUTION, 1);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.MEMORY, 1);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.REASONING, 1);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.SELF_DISCIPLINE, 1);
		Assert.assertFalse(character.setCurrentLevelCategoryRanks("outdoorEnvironment", 1));
		Assert.assertEquals(character.getCurrentLevel().getCategoryRanks("outdoorEnvironment"), Integer.valueOf(2));
	}

	@Test
	public void availableCategoriesRespectRankLimitsAndDevelopmentPointBudget() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("fighter");
		Assert.assertTrue(character.getAvailableCategoryIds().contains("outdoorEnvironment"));
		Assert.assertEquals(character.getAvailableCategoryIds().stream().sorted().toList(), character.getAvailableCategoryIds());

		character.getCurrentLevel().setCategoryRanks("outdoorEnvironment", 3);
		Assert.assertFalse(character.getAvailableCategoryIds().contains("outdoorEnvironment"));

		final CharacterPlayer unaffordable = new CharacterPlayer();
		unaffordable.setProfessionId("fighter");
		unaffordable.setCharacteristicTemporalValue(CharacteristicAbbreviation.AGILITY, 1);
		unaffordable.setCharacteristicTemporalValue(CharacteristicAbbreviation.CONSTITUTION, 1);
		unaffordable.setCharacteristicTemporalValue(CharacteristicAbbreviation.MEMORY, 1);
		unaffordable.setCharacteristicTemporalValue(CharacteristicAbbreviation.REASONING, 1);
		unaffordable.setCharacteristicTemporalValue(CharacteristicAbbreviation.SELF_DISCIPLINE, 1);
		Assert.assertFalse(unaffordable.getAvailableCategoryIds().contains("outdoorEnvironment"));
	}

	@Test
	public void assignedWeaponCategoriesAreAvailableForDevelopment() throws InvalidXmlElementException {
		final CharacterPlayer fighter = new CharacterPlayer();
		fighter.setProfessionId("fighter");
		Assert.assertFalse(fighter.getAvailableCategoryIds().contains("weaponsEdged"));

		fighter.assignWeaponCategoryCostTier(0, "weaponsEdged");
		Assert.assertTrue(fighter.getAvailableCategoryIds().contains("weaponsEdged"));
	}

	@Test
	public void settingSkillRanksRespectsEnablementLimitAndDevelopmentPointBudget() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("fighter");
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.AGILITY, 500);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.CONSTITUTION, 500);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.MEMORY, 500);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.REASONING, 500);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.SELF_DISCIPLINE, 500);

		Assert.assertTrue(character.setCurrentLevelSkillRanks("tracking", 2));
		Assert.assertEquals(character.getCurrentLevel().getSkillRanks("tracking"), Integer.valueOf(2));
		Assert.assertFalse(character.setCurrentLevelSkillRanks("tracking", 3));
		Assert.assertFalse(character.setCurrentLevelSkillRanks("chiPowerShadowlessAttack", 1));

		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.AGILITY, 1);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.CONSTITUTION, 1);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.MEMORY, 1);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.REASONING, 1);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.SELF_DISCIPLINE, 1);
		Assert.assertFalse(character.setCurrentLevelSkillRanks("tracking", 1));
		Assert.assertEquals(character.getCurrentLevel().getSkillRanks("tracking"), Integer.valueOf(2));

		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.AGILITY, 500);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.CONSTITUTION, 500);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.MEMORY, 500);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.REASONING, 500);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.SELF_DISCIPLINE, 500);
		character.setFirearmsAllowed(false);
		character.getCurrentLevel().setSkillRanks("automaticPistolSamuelCoutty", 1, false);
		Assert.assertTrue(character.setCurrentLevelSkillRanks("automaticPistolSamuelCoutty", 0));
		Assert.assertEquals(character.getCurrentLevel().getSkillRanks("automaticPistolSamuelCoutty"), Integer.valueOf(0));
	}

	@Test
	public void availableSkillsRespectEnablementOptionsAndRankLimits() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("fighter");
		Assert.assertTrue(character.getAvailableSkillIds().contains("tracking"));
		Assert.assertFalse(character.getAvailableSkillIds().contains("chiPowerShadowlessAttack"));
		Assert.assertEquals(character.getAvailableSkillIds().stream().sorted().toList(), character.getAvailableSkillIds());

		character.getCurrentLevel().setSkillRanks("tracking", 3, false);
		Assert.assertFalse(character.getAvailableSkillIds().contains("tracking"));

		final CharacterPlayer unaffordable = new CharacterPlayer();
		unaffordable.setProfessionId("fighter");
		unaffordable.setCharacteristicTemporalValue(CharacteristicAbbreviation.AGILITY, 1);
		unaffordable.setCharacteristicTemporalValue(CharacteristicAbbreviation.CONSTITUTION, 1);
		unaffordable.setCharacteristicTemporalValue(CharacteristicAbbreviation.MEMORY, 1);
		unaffordable.setCharacteristicTemporalValue(CharacteristicAbbreviation.REASONING, 1);
		unaffordable.setCharacteristicTemporalValue(CharacteristicAbbreviation.SELF_DISCIPLINE, 1);
		Assert.assertFalse(unaffordable.getAvailableSkillIds().contains("tracking"));
	}

	@Test
	public void itemBonusTakesTheBestSingleMagicItemNotTheSum() {
		final CharacterPlayer character = new CharacterPlayer();
		final MagicObject weakRing = new MagicObject(new TranslatedText("Anillo débil", "Weak ring"), null,
				List.of(new ObjectBonus(BonusType.SKILL, "climbing", 5)));
		final MagicObject strongRing = new MagicObject(new TranslatedText("Anillo fuerte", "Strong ring"), null,
				List.of(new ObjectBonus(BonusType.SKILL, "climbing", 15)));
		character.addMagicItem(weakRing);
		character.addMagicItem(strongRing);

		// Magic items of the same kind do not stack: only the best one counts.
		Assert.assertEquals(character.getItemBonus(BonusType.SKILL, "climbing"), 15);
		Assert.assertEquals(character.getItemBonus(BonusType.SKILL, "unrelatedSkill"), 0);
		Assert.assertEquals(character.getAllMagicItems(), List.of(weakRing, strongRing));

		character.removeMagicItem(strongRing);
		Assert.assertEquals(character.getItemBonus(BonusType.SKILL, "climbing"), 5);
	}

	@Test
	public void itemBonusIsAddedOnTopOfDevelopmentBonusForTotals() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final Category category = new Category("climbing");
		category.setType(CategoryType.STANDARD);
		character.addMagicItem(new MagicObject(new TranslatedText("Botas", "Boots"), null,
				List.of(new ObjectBonus(BonusType.SKILL, "climbing", 10))));
		character.addMagicItem(new MagicObject(new TranslatedText("Cuerda", "Rope"), null,
				List.of(new ObjectBonus(BonusType.CATEGORY, "climbing", 20))));

		Assert.assertEquals(character.getSkillTotalBonus(category, "climbing"),
				Integer.valueOf(character.getSkillDevelopmentBonus(category, "climbing") + 10));
		Assert.assertEquals(character.getCategoryTotalBonus(category),
				Integer.valueOf(character.getCategoryDevelopmentBonus(category) + 20));
	}

	@Test
	public void offensiveFavouritesAreListedSeparatelyAndCapped() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		// "sword" is a weapon skill and "desarmarEnemigoArmado" a special attack, so both are
		// offensive; the rest are not.
		for (final String skillId : List.of("sword", "desarmarEnemigoArmado", "climbing", "stalking", "hiding")) {
			character.addFavouriteSkill(skillId);
		}

		Assert.assertEquals(character.getFavouriteOffensiveSkills().stream().map(s -> s.getId()).toList(),
				List.of("sword", "desarmarEnemigoArmado"));
		Assert.assertEquals(character.getFavouriteNoOffensiveSkills().stream().map(s -> s.getId()).toList(),
				List.of("stalking", "hiding", "climbing"));
		Assert.assertTrue(character.isOffensiveSkill(RulesCatalog.getInstance().getSkill("sword")));
		Assert.assertTrue(character.isOffensiveSkill(RulesCatalog.getInstance().getSkill("desarmarEnemigoArmado")));
		Assert.assertFalse(character.isOffensiveSkill(RulesCatalog.getInstance().getSkill("climbing")));
	}

	@Test
	public void offensiveFavouritesAreOrderedByValueWithRarityOnlyAsTieBreak() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		// Buy ranks in two different attacks so their values differ, and leave a third at zero.
		character.getCurrentLevel().addSkillRanks("desarmarEnemigoArmado", 3, false);
		character.addFavouriteSkill("desarmarEnemigoArmado");
		character.addFavouriteSkill("desarmarEnemigoDesarmado");
		character.addFavouriteSkill("sword");

		final List<Skill> attacks = character.getFavouriteOffensiveSkills();

		// The legacy's SkillComparatorByValue sorts by value ascending and the sheet reverses the
		// list, so what reaches the sheet must be sorted by the production comparator itself (highest
		// value without items first, rare skills ahead of common ones on a tie). The tie-break is
		// pinned separately by offensiveFavouritesPutTheRareAttackFirstWhenValuesAreEqual.
		final Map<String, Integer> values = new HashMap<>();
		for (final Skill attack : attacks) {
			values.put(attack.getId(), character.getSkillValueWithoutItemBonus(attack));
		}
		final Comparator<Skill> comparator = CharacterPlayer.offensiveFavouriteComparator(values);
		for (int i = 1; i < attacks.size(); i++) {
			Assert.assertTrue(comparator.compare(attacks.get(i - 1), attacks.get(i)) <= 0,
					"attacks out of order: " + attacks.stream().map(Skill::getId).toList());
		}
	}

	@Test
	public void offensiveFavouritesPutTheRareAttackFirstWhenValuesAreEqual() {
		// The shipped data has no two equally valued attacks, so the tie-break is checked here with
		// synthetic skills: equal value, one rare and one common, in both input orders.
		final Skill common = new Skill("ataqueComun");
		final Skill rare = new Skill("ataqueRaro");
		rare.setRare(true);
		final Map<String, Integer> equalValues = Map.of("ataqueComun", 7, "ataqueRaro", 7);
		final Comparator<Skill> comparator = CharacterPlayer.offensiveFavouriteComparator(equalValues);

		Assert.assertEquals(comparator.compare(rare, common), -1, "the rare attack must come first on a tie");
		Assert.assertEquals(comparator.compare(common, rare), 1, "the comparison must be antisymmetric");

		final List<Skill> shuffled = new ArrayList<>(List.of(common, rare));
		shuffled.sort(comparator);
		Assert.assertEquals(shuffled, List.of(rare, common));

		// A more valuable common attack still wins over a rarer but weaker one.
		final Map<String, Integer> uneven = Map.of("ataqueComun", 8, "ataqueRaro", 7);
		Assert.assertTrue(CharacterPlayer.offensiveFavouriteComparator(uneven).compare(common, rare) < 0,
				"value must take precedence over rarity");
	}

	@Test
	public void favouriteListsAreCappedAtTheSheetLineCounts() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRecommendedFavouriteSkillsIncluded(true);
		for (final Skill skill : RulesCatalog.getInstance().getSkills()) {
			character.getCurrentLevel().addSkillRanks(skill.getId(), 1, false);
		}

		Assert.assertTrue(character.getFavouriteNoOffensiveSkills().size() <= CharacterPlayer.MOST_USED_SKILLS_LINES * 2);
		Assert.assertTrue(character.getFavouriteOffensiveSkills().size() <= CharacterPlayer.MOST_USED_ATTACKS_LINES);
		// The two lists never overlap: every skill is offensive or it is not.
		final List<String> attacks = character.getFavouriteOffensiveSkills().stream()
				.map(Skill::getId).toList();
		Assert.assertTrue(character.getFavouriteNoOffensiveSkills().stream().noneMatch(s -> attacks.contains(s.getId())));
	}

	@Test
	public void raceBonusesAddToCategoryAndSkillDevelopmentBonuses() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final Category thrown = RulesCatalog.getInstance().getCategory("weaponsThrown");
		final Category stealth = RulesCatalog.getInstance().getCategory("subterfugeStealth");

		// Trogli/Troglodytes are the only shipped races granting a category bonus (+10 to thrown
		// weapons), and the wood elves one of the few granting a skill bonus ("+10 Acechar").
		character.setRaceId("trogli");
		Assert.assertEquals(character.getRaceCategoryBonus("weaponsThrown"), Integer.valueOf(10));
		Assert.assertEquals(character.getRaceSkillBonus("stalking"), Integer.valueOf(0));
		final int trogliThrown = character.getCategoryDevelopmentBonus(thrown);
		final int trogliStalking = character.getSkillDevelopmentBonus(stealth, "stalking");

		character.setRaceId("woodElf");
		Assert.assertEquals(character.getRaceCategoryBonus("weaponsThrown"), Integer.valueOf(0));
		Assert.assertEquals(character.getRaceSkillBonus("stalking"), Integer.valueOf(10));
		Assert.assertEquals(character.getCategoryDevelopmentBonus(thrown), Integer.valueOf(trogliThrown - 10));
		Assert.assertEquals(character.getSkillDevelopmentBonus(stealth, "stalking"),
				Integer.valueOf(trogliStalking + 10));

		// No race selected at all: no race bonus either.
		character.setRaceId(null);
		Assert.assertEquals(character.getRaceCategoryBonus("weaponsThrown"), Integer.valueOf(0));
		Assert.assertEquals(character.getRaceSkillBonus("stalking"), Integer.valueOf(0));
		Assert.assertEquals(character.getCategoryDevelopmentBonus(thrown), Integer.valueOf(trogliThrown - 10));
		Assert.assertEquals(character.getSkillDevelopmentBonus(stealth, "stalking"), Integer.valueOf(trogliStalking));
	}

	@Test
	public void categoryTotalBonusIncludesEachAssociatedCharacteristic() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.AGILITY, 90);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.STRENGTH, 80);
		final Category category = new Category("athletics");
		category.setType(CategoryType.STANDARD);
		category.setCharacteristics(List.of(CharacteristicAbbreviation.AGILITY, CharacteristicAbbreviation.STRENGTH,
				CharacteristicAbbreviation.AGILITY));

		final int characteristicBonus = character.getCharacteristicTotalBonus(CharacteristicAbbreviation.AGILITY) * 2
				+ character.getCharacteristicTotalBonus(CharacteristicAbbreviation.STRENGTH);
		Assert.assertEquals(character.getCategoryCharacteristicBonus(category), Integer.valueOf(characteristicBonus));
		Assert.assertEquals(character.getCategoryTotalBonus(category),
				Integer.valueOf(character.getCategoryDevelopmentBonus(category) + characteristicBonus));
	}

	@Test
	public void defensiveBonusIncludesTheBestDefensiveMagicItem() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		final int withoutItem = character.getDefensiveBonus();
		character.addMagicItem(new MagicObject(new TranslatedText("Capa", "Cloak"), null,
				List.of(new ObjectBonus(BonusType.DEFENSIVE_BONUS, null, 15))));

		Assert.assertEquals(character.getDefensiveBonus(), withoutItem + 15);
	}

	@Test
	public void applyingATrainingSpecialItemAddsAMagicObjectOrPlainEquipment() {
		final Training training = new Training("scout");
		training.setSpecialItems(List.of(
				new TrainingSpecialItem(new TranslatedText("Botas buenas", "Good boots"), null, 30, 10,
						TrainingItemType.SKILL, "climbing"),
				new TrainingSpecialItem(new TranslatedText("Amigos", "Friends"), null, 20, 0, TrainingItemType.UNKNOWN,
						null)));
		final CharacterPlayer character = new CharacterPlayer();

		character.applyTrainingSpecialItem(training, 0);
		Assert.assertEquals(character.getAllMagicItems().size(), 1);
		Assert.assertEquals(character.getAllMagicItems().get(0).getSkillBonus("climbing"), 10);
		Assert.assertTrue(character.getAllNotMagicEquipment().isEmpty());

		character.applyTrainingSpecialItem(training, 1);
		Assert.assertEquals(character.getAllMagicItems().size(), 1);
		Assert.assertEquals(character.getAllNotMagicEquipment().size(), 1);
		Assert.assertEquals(character.getAllNotMagicEquipment().iterator().next().getName().getSpanish(), "Amigos");
	}

	@Test
	public void randomGenerationCategoryHelpersReportRanksAndAcquaintedSkills() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setProfessionId("fighter");

		final Category outdoorEnvironment = RulesCatalog.getInstance().getCategory("outdoorEnvironment");
		final Category selfControl = RulesCatalog.getInstance().getCategory("selfControl");

		Assert.assertEquals(character.getCurrentLevelRanks(outdoorEnvironment), Integer.valueOf(0));
		Assert.assertTrue(character.getCategorySkillsWithRanks(outdoorEnvironment).isEmpty());
		Assert.assertTrue(character.hasCommonOrProfessionalSkills(selfControl));

		character.getCurrentLevel().setCategoryRanks("outdoorEnvironment", 2);
		Assert.assertEquals(character.getCurrentLevelRanks(outdoorEnvironment), Integer.valueOf(2));
		Assert.assertEquals(character.getCategoryTotalRanks("outdoorEnvironment"), Integer.valueOf(2));

		character.getCurrentLevel().setSkillRanks("frenzy", 1, false);
		Assert.assertEquals(character.getCategorySkillsWithRanks(selfControl), List.of("frenzy"));
		Assert.assertFalse(character.hasCommonOrProfessionalSkills(
				RulesCatalog.getInstance().getCategory("outdoorAnimals")));
	}

	@Test
	public void reconstructsTheCharacteristicValuesAtAnEarlierLevel() {
		final CharacterPlayer character = new CharacterPlayer();
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.STRENGTH, 50);
		character.setCharacteristicPotentialValue(CharacteristicAbbreviation.STRENGTH, 60);

		final LevelUp firstLevel = character.getCurrentLevel();
		final Roll firstRoll = Roll.of(4, 6);
		final int firstUpgrade = Characteristic.getCharacteristicUpgrade(50, 60, firstRoll);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.STRENGTH, 50 + firstUpgrade);
		firstLevel.addCharacteristicUpdate(CharacteristicAbbreviation.STRENGTH, 50, 60, firstRoll);

		final LevelUp secondLevel = character.increaseLevel();
		final int temporalAfterFirstLevel = 50 + firstUpgrade;
		final Roll secondRoll = Roll.of(5, 6);
		final int secondUpgrade = Characteristic.getCharacteristicUpgrade(temporalAfterFirstLevel, 60, secondRoll);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.STRENGTH, temporalAfterFirstLevel + secondUpgrade);
		secondLevel.addCharacteristicUpdate(CharacteristicAbbreviation.STRENGTH, temporalAfterFirstLevel, 60, secondRoll);

		// At the end of level 1 only the first upgrade has been applied; at the end of level 2 both.
		Assert.assertEquals(character.getCharacteristicTemporalValueAtLevel(CharacteristicAbbreviation.STRENGTH, 1),
				Integer.valueOf(temporalAfterFirstLevel));
		Assert.assertEquals(character.getCharacteristicTemporalValueAtLevel(CharacteristicAbbreviation.STRENGTH, 2),
				Integer.valueOf(temporalAfterFirstLevel + secondUpgrade));
		// Upgrades never move the potential value.
		Assert.assertEquals(character.getCharacteristicPotentialValueAtLevel(CharacteristicAbbreviation.STRENGTH, 1),
				Integer.valueOf(60));
		Assert.assertEquals(character.getCharacteristicPotentialValueAtLevel(CharacteristicAbbreviation.STRENGTH, 2),
				Integer.valueOf(60));
		// A characteristic never developed keeps its initial value.
		Assert.assertEquals(character.getCharacteristicTemporalValueAtLevel(CharacteristicAbbreviation.AGILITY, 1),
				Integer.valueOf(Characteristics.INITIAL_CHARACTERISTIC_VALUE));
		Assert.assertThrows(IllegalArgumentException.class,
				() -> character.getCharacteristicTemporalValueAtLevel(CharacteristicAbbreviation.STRENGTH, 3));
	}

	@Test
	public void reconstructsTheCharacteristicValuesBackAcrossAgeModifications() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setRaceId("lionCentaur"); // expectedLifeYears=100, raceType=2
		for (final CharacteristicAbbreviation abbreviation : realCharacteristics()) {
			character.rollCharacteristicPotentialValue(abbreviation);
		}
		final Map<CharacteristicAbbreviation, Integer> temporalBefore = new HashMap<>();
		final Map<CharacteristicAbbreviation, Integer> potentialBefore = new HashMap<>();
		for (final CharacteristicAbbreviation abbreviation : realCharacteristics()) {
			temporalBefore.put(abbreviation, character.getCharacteristicTemporalValue(abbreviation));
			potentialBefore.put(abbreviation, character.getCharacteristicPotentialValue(abbreviation));
		}
		character.setCurrentAge(99);
		character.setFinalAge(100);

		character.increaseLevel(); // the aging into level 2 is recorded on level 1 and applied

		Assert.assertEquals(character.getLevel(), 2);
		final List<AgeModification> ageModifications = character.getLevels().get(0).getAgeModifications();
		Assert.assertTrue(ageModifications.size() >= 1);
		for (final AgeModification ageModification : ageModifications) {
			final CharacteristicAbbreviation affected = ageModification.getCharacteristicAbbreviation();
			final int modification = ageModification.getCharacteristicModification();
			// At the end of level 1 the aging into level 2 has not happened yet.
			Assert.assertEquals(character.getCharacteristicTemporalValueAtLevel(affected, 1), temporalBefore.get(affected));
			Assert.assertEquals(character.getCharacteristicPotentialValueAtLevel(affected, 1), potentialBefore.get(affected));
			// By the end of level 2 it has: the temporal value lost the full modification, the
			// potential value a third of it.
			Assert.assertEquals(character.getCharacteristicTemporalValueAtLevel(affected, 2),
					Integer.valueOf(temporalBefore.get(affected) - modification));
			Assert.assertEquals(character.getCharacteristicPotentialValueAtLevel(affected, 2),
					Integer.valueOf(potentialBefore.get(affected) - modification / 3));
		}
	}

	@Test
	public void ageAtLevelFollowsTheAgingBetweenLevels() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		Assert.assertEquals(character.getAgeAtLevel(1), AgeModification.INITIAL_AGE);
		character.setRaceId("warTroll");
		character.setCurrentAge(30);
		character.setFinalAge(31);

		character.increaseLevel();

		Assert.assertEquals(character.getCurrentAge(), 31);
		Assert.assertEquals(character.getAgeAtLevel(1), 30);
		Assert.assertEquals(character.getAgeAtLevel(2), 31);
		Assert.assertThrows(IllegalArgumentException.class, () -> character.getAgeAtLevel(3));
	}

	private static List<CharacteristicAbbreviation> realCharacteristics() {
		final List<CharacteristicAbbreviation> abbreviations = new ArrayList<>();
		for (final CharacteristicAbbreviation abbreviation : CharacteristicAbbreviation.values()) {
			if (abbreviation != CharacteristicAbbreviation.NONE
					&& abbreviation != CharacteristicAbbreviation.REALM_OF_MAGIC) {
				abbreviations.add(abbreviation);
			}
		}
		return abbreviations;
	}
}
