package com.softwaremagico.librodeesher.persistence;

import com.softwaremagico.librodeesher.exceptions.InvalidXmlElementException;
import com.softwaremagico.librodeesher.age.AgeModification;
import com.softwaremagico.librodeesher.character.CharacterPlayer;
import com.softwaremagico.librodeesher.character.SexType;
import com.softwaremagico.librodeesher.characteristic.Appearance;
import com.softwaremagico.librodeesher.characteristic.CharacteristicAbbreviation;
import com.softwaremagico.librodeesher.characteristic.CharacteristicRoll;
import com.softwaremagico.librodeesher.decision.Decision;
import com.softwaremagico.librodeesher.decision.DecisionKey;
import com.softwaremagico.librodeesher.decision.DecisionKind;
import com.softwaremagico.librodeesher.dice.Roll;
import com.softwaremagico.librodeesher.equipment.BonusType;
import com.softwaremagico.librodeesher.equipment.Equipment;
import com.softwaremagico.librodeesher.equipment.MagicObject;
import com.softwaremagico.librodeesher.equipment.ObjectBonus;
import com.softwaremagico.librodeesher.language.TranslatedText;
import com.softwaremagico.librodeesher.level.LevelUp;
import com.softwaremagico.librodeesher.perk.SelectedPerk;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Verifies {@link CharacterDataMapper} snapshots a character into its flat DTO and rebuilds it
 * through the model's own mutators without losing or inventing state.
 */
@Test(groups = "persistence")
public class CharacterDataMapperTest {

	@Test
	public void roundTripsEveryFieldOfAFullyPopulatedCharacter() throws InvalidXmlElementException {
		final CharacterPlayer original = newFullyPopulatedCharacter();
		final CharacterPlayer restored = CharacterDataMapper.toCharacter(CharacterDataMapper.toData(original));
		assertCharactersEqual(original, restored);
	}

	@Test
	public void roundTripsAnEmptyCharacter() throws InvalidXmlElementException {
		final CharacterPlayer original = new CharacterPlayer();
		final CharacterPlayer restored = CharacterDataMapper.toCharacter(CharacterDataMapper.toData(original));
		Assert.assertEquals(restored.getLevel(), 1);
		assertCharactersEqual(original, restored);
	}

	@Test
	public void oldMixedLanguageMapsKeepTheirOriginalTotalsOnLoadAndSave() throws InvalidXmlElementException {
		final CharacterPlayer original = new CharacterPlayer();
		original.setCultureId("aquaticMilitarista");
		final CharacterData oldData = CharacterDataMapper.toData(original);
		oldData.getBackground().setLanguageRanksSeparated(null);
		oldData.getBackground().getLanguageRanks().put("Hablar Habla Común", 3);
		final CharacterPlayer restored = CharacterDataMapper.toCharacter(oldData);
		Assert.assertTrue(restored.getBackground().hasLegacyMixedLanguageRanks());
		Assert.assertEquals(restored.getSkillTotalRanks("hablarCommonSpeech"), Integer.valueOf(6));
		final CharacterData savedAgain = CharacterDataMapper.toData(restored);
		Assert.assertEquals(savedAgain.getBackground().getLanguageRanksSeparated(), Boolean.FALSE);
		Assert.assertEquals(CharacterDataMapper.toCharacter(savedAgain).getSkillTotalRanks("hablarCommonSpeech"),
				Integer.valueOf(6));
	}

	@Test
	public void recommendedFavouriteSkillsFlagSurvivesTheJsonRoundTrip() throws InvalidXmlElementException {
		final CharacterPlayer original = new CharacterPlayer();
		Assert.assertFalse(CharacterDataMapper.toData(original).isRecommendedFavouriteSkillsIncluded());
		Assert.assertFalse(CharacterDataMapper.toCharacter(CharacterDataMapper.toData(original))
				.isRecommendedFavouriteSkillsIncluded());

		original.setRecommendedFavouriteSkillsIncluded(true);
		final CharacterData data = CharacterDataMapper.toData(original);
		Assert.assertTrue(data.isRecommendedFavouriteSkillsIncluded());
		Assert.assertTrue(CharacterJsonManager.fromJson(CharacterJsonManager.toJson(data))
				.isRecommendedFavouriteSkillsIncluded());
		Assert.assertTrue(CharacterDataMapper.toCharacter(data).isRecommendedFavouriteSkillsIncluded());
	}

	@Test
	public void perkHistoryPointOptionSurvivesTheJsonRoundTrip() throws InvalidXmlElementException {
		final CharacterPlayer original = new CharacterPlayer();
		Assert.assertTrue(original.isPerksCostBackgroundPoints());

		original.setPerksCostBackgroundPoints(false);
		final CharacterData data = CharacterDataMapper.toData(original);
		Assert.assertFalse(data.isPerksCostBackgroundPoints());
		Assert.assertFalse(CharacterDataMapper.toCharacter(data).isPerksCostBackgroundPoints());
		Assert.assertFalse(CharacterJsonManager.fromJson(CharacterJsonManager.toJson(data))
				.isPerksCostBackgroundPoints());
	}

	@Test
	public void categoryCostLimitAndHandwritingDefaultSurviveTheJsonRoundTrip() throws InvalidXmlElementException {
		final CharacterPlayer original = new CharacterPlayer();
		Assert.assertEquals(original.getCategoryMaxCost(), 50);
		Assert.assertTrue(original.isHandWritingFont());

		original.setCategoryMaxCost(75);
		original.setHandWritingFont(false);
		final CharacterData data = CharacterDataMapper.toData(original);
		final CharacterPlayer restored = CharacterDataMapper.toCharacter(
				CharacterJsonManager.fromJson(CharacterJsonManager.toJson(data)));

		Assert.assertEquals(restored.getCategoryMaxCost(), 75);
		Assert.assertFalse(restored.isHandWritingFont());
		Assert.assertThrows(IllegalArgumentException.class, () -> original.setCategoryMaxCost(4));
		Assert.assertThrows(IllegalArgumentException.class, () -> original.setCategoryMaxCost(1000));
	}

	@Test
	public void snapshotMapsAreKeySortedForStableOutput() throws InvalidXmlElementException {
		final CharacterData data = CharacterDataMapper.toData(newFullyPopulatedCharacter());
		Assert.assertTrue(isSorted(new ArrayList<>(data.getCharacteristicTemporalValues().keySet())));
		Assert.assertTrue(isSorted(new ArrayList<>(data.getCharacteristicPotentialValues().keySet())));
		Assert.assertTrue(isSorted(new ArrayList<>(data.getDecisions().keySet())));
		Assert.assertTrue(isSorted(new ArrayList<>(data.getHobbySkillRanks().keySet())));
		Assert.assertTrue(isSorted(new ArrayList<>(data.getHobbySpellListRanks().keySet())));
		Assert.assertTrue(isSorted(new ArrayList<>(data.getBackground().getLanguageRanks().keySet())));
		Assert.assertTrue(isSorted(new ArrayList<>(data.getLevels().get(0).getCategoryRanks().keySet())));
	}

	@Test
	public void toDataAtLevelAtTheCurrentLevelEquatesToData() throws InvalidXmlElementException {
		final CharacterPlayer character = newFullyPopulatedCharacter();
		final CharacterData atCurrentLevel = CharacterDataMapper.toDataAtLevel(character, character.getLevel());
		Assert.assertEquals(CharacterJsonManager.toJson(atCurrentLevel),
				CharacterJsonManager.toJson(CharacterDataMapper.toData(character)));
	}

	@Test
	public void toDataAtLevelReconstructsTheCharacterAsItWasAtThatLevel() throws InvalidXmlElementException {
		final CharacterPlayer character = newFullyPopulatedCharacter();
		final CharacterData atLevelOne = CharacterDataMapper.toDataAtLevel(character, 1);

		// Only the first level is kept, with the age and (reconstructed) characteristics of then.
		Assert.assertEquals(atLevelOne.getLevels().size(), 1);
		Assert.assertEquals(atLevelOne.getCurrentAge(), character.getAgeAtLevel(1));
		Assert.assertEquals(atLevelOne.getFinalAge(), character.getAgeAtLevel(1));
		for (final CharacteristicAbbreviation abbreviation : realCharacteristics()) {
			Assert.assertEquals(atLevelOne.getCharacteristicTemporalValues().get(abbreviation.name()),
					character.getCharacteristicTemporalValueAtLevel(abbreviation, 1));
			Assert.assertEquals(atLevelOne.getCharacteristicPotentialValues().get(abbreviation.name()),
					character.getCharacteristicPotentialValueAtLevel(abbreviation, 1));
		}

		// Only the decisions taken at or before level 1 survive.
		Assert.assertEquals(atLevelOne.getDecisions().size(), 3);
		Assert.assertTrue(atLevelOne.getDecisions().containsKey(
				DecisionKey.atLevel(DecisionKind.TRAINING_CATEGORY, "martialArtist", 0, 1).toString()));

		// Reimporting the snapshot restores a character stuck at level 1.
		final CharacterPlayer stuck = CharacterDataMapper.toCharacter(atLevelOne);
		Assert.assertEquals(stuck.getLevel(), 1);
		Assert.assertEquals(stuck.getAgeAtLevel(1), character.getAgeAtLevel(1));
	}

	@Test
	public void levelAgesSurviveTheRoundTrip() throws InvalidXmlElementException {
		final CharacterPlayer character = newFullyPopulatedCharacter();
		final CharacterPlayer restored = CharacterDataMapper.toCharacter(CharacterDataMapper.toData(character));
		for (int i = 1; i <= character.getLevel(); i++) {
			Assert.assertEquals(restored.getAgeAtLevel(i), character.getAgeAtLevel(i));
		}
	}

	public static CharacterPlayer newFullyPopulatedCharacter() throws InvalidXmlElementException {
		final CharacterPlayer character = new CharacterPlayer();
		character.setName("Ánforo Élfico");
		character.setSex(SexType.MALE);
		character.setRaceId("warTroll");
		character.setCultureId("aquaticMilitarista");
		character.setProfessionId("fighter");
		character.setHistoryText("Trasfondo con acentos: áéíóú ñ.");

		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.STRENGTH, 60);
		character.setCharacteristicPotentialValue(CharacteristicAbbreviation.STRENGTH, 65);
		character.setCharacteristicTemporalValue(CharacteristicAbbreviation.AGILITY, 50);
		character.setCharacteristicPotentialValue(CharacteristicAbbreviation.AGILITY, 52);
		character.setCharacteristicsAsConfirmed();
		character.setAppearance(new Appearance(37));
		character.setCurrentAge(25);
		character.setFinalAge(140);

		final LevelUp firstLevel = character.getCurrentLevel();
		firstLevel.setCategoryRanks("arms", 3);
		firstLevel.setSkillRanks("sword", 2, false);
		firstLevel.setSkillRanks("hardenedLeather", 1, false);
		firstLevel.setSpellListRanks("defensive", 1);
		firstLevel.setGeneralizedSkills(new HashSet<>(List.of("ng_healing")));
		firstLevel.setSpellsUpdated(new ArrayList<>(List.of("fire_ball")));
		firstLevel.setTrainings(new ArrayList<>(List.of("martialArtist")));
		firstLevel.setSkillSpecializations(new HashSet<>(List.of("TA9")));
		firstLevel.setFavouriteSkills(new HashSet<>(List.of("sword")));
		firstLevel.addCharacteristicUpdate(CharacteristicAbbreviation.STRENGTH, 60, 65, Roll.of(4, 6));
		firstLevel.getAgeModifications().add(new AgeModification(25, 2));

		final LevelUp secondLevel = character.increaseLevel();
		secondLevel.setSkillRanks("boxing", 1, false);

		character.getBackground().setCategoryIds(new ArrayList<>(List.of("soft_arms")));
		character.getBackground().setSkillIds(new ArrayList<>(List.of("running")));
		character.getBackground().addCharacteristicUpdate(CharacteristicAbbreviation.AGILITY, 50, 52, Roll.of(5, 5));
		character.getBackground().getLanguageRanks().put("human_language", 2);
		character.getBackground().getCultureLanguageRanks().put("Hablar Habla Común", 3);

		character.getDecisions().set(DecisionKey.atLevel(DecisionKind.TRAINING_CATEGORY, "martialArtist", 0, 1),
				Decision.select(List.of("arms", "artistic", "athletic"), "arms").recordedAtLevel(1));
		character.getDecisions().set(DecisionKey.atLevel(DecisionKind.TRAINING_CHARACTERISTIC, "martialArtist", 0, 1),
				Decision.fixed(List.of("STRENGTH")).recordedAtLevel(1));
		character.getDecisions().set(
				DecisionKey.characterWide(DecisionKind.PROFESSION_COMMON_SKILL, "multichoice", 0),
				Decision.selectMultiple(List.of("a", "b", "c"), List.of("a", "c"), 2));

		final SelectedPerk skeptic = new SelectedPerk();
		skeptic.setPerkId("skeptic");
		character.getSelectedPerks().add(skeptic);
		final SelectedPerk randomPerk = new SelectedPerk();
		randomPerk.setPerkId("acrobat");
		randomPerk.setWeaknessId("minorAddiction");
		randomPerk.setRandom(true);
		character.getSelectedPerks().add(randomPerk);

		character.setHobbySkillRank("seamanship", 3);
		character.setHobbySpellListRank("trick", 1);

		character.addMagicItem(new MagicObject(new TranslatedText("Espada Mágica", "Magic Sword"),
				new TranslatedText("Brilla en la oscuridad", "It glows in the dark"),
				List.of(new ObjectBonus(BonusType.SKILL, "sword", 3))));
		character.addStandardEquipment(new Equipment(new TranslatedText("Daga", "Dagger"),
				new TranslatedText("Pequeña y ligera", "Small and light")));

		character.setFirearmsAllowed(true);
		character.setChiPowersAllowed(true);
		character.setOtherRealmTrainingSpellsAllowed(true);
		character.setMagicAllowed(true);
		character.setRecommendedFavouriteSkillsIncluded(true);
		character.setDarkSpellsAsBasicListsAllowed(true);
		return character;
	}

	private static void assertCharactersEqual(CharacterPlayer original, CharacterPlayer restored) throws InvalidXmlElementException {
		Assert.assertEquals(restored.getName(), original.getName());
		Assert.assertEquals(restored.getSex(), original.getSex());
		Assert.assertEquals(restored.getRaceId(), original.getRaceId());
		Assert.assertEquals(restored.getCultureId(), original.getCultureId());
		Assert.assertEquals(restored.getProfessionId(), original.getProfessionId());
		Assert.assertEquals(restored.getHistoryText(), original.getHistoryText());

		for (final CharacteristicAbbreviation abbreviation : realCharacteristics()) {
			Assert.assertEquals(restored.getCharacteristicTemporalValue(abbreviation),
					original.getCharacteristicTemporalValue(abbreviation), abbreviation + " temporal");
			Assert.assertEquals(restored.getCharacteristicPotentialValue(abbreviation),
					original.getCharacteristicPotentialValue(abbreviation), abbreviation + " potential");
		}
		Assert.assertEquals(restored.isCharacteristicsConfirmed(), original.isCharacteristicsConfirmed());
		Assert.assertEquals(restored.getAppearance().getDicesResult(), original.getAppearance().getDicesResult());
		Assert.assertEquals(restored.getCurrentAge(), original.getCurrentAge());
		Assert.assertEquals(restored.getFinalAge(), original.getFinalAge());

		Assert.assertEquals(restored.getLevel(), original.getLevel());
		final List<LevelUp> originalLevels = original.getLevels();
		final List<LevelUp> restoredLevels = restored.getLevels();
		Assert.assertEquals(restoredLevels.size(), originalLevels.size());
		for (int i = 0; i < originalLevels.size(); i++) {
			assertLevelsEqual(originalLevels.get(i), restoredLevels.get(i), i);
		}

		Assert.assertEquals(restored.getBackground().getCategoryIds(), original.getBackground().getCategoryIds());
		Assert.assertEquals(restored.getBackground().getSkillIds(), original.getBackground().getSkillIds());
		Assert.assertEquals(restored.getBackground().getLanguageRanks(), original.getBackground().getLanguageRanks());
		Assert.assertEquals(restored.getBackground().getCultureLanguageRanks(),
				original.getBackground().getCultureLanguageRanks());
		assertCharacteristicRollsEqual(restored.getBackground().getCharacteristicUpdates(),
				original.getBackground().getCharacteristicUpdates(), "background characteristic updates");

		Assert.assertEquals(restored.getDecisions().getAll().keySet(), original.getDecisions().getAll().keySet());
		for (final DecisionKey key : original.getDecisions().getAll().keySet()) {
			final Decision originalDecision = original.getDecisions().get(key);
			final Decision restoredDecision = restored.getDecisions().get(key);
			Assert.assertEquals(restoredDecision.getOfferedOptions(), originalDecision.getOfferedOptions(), key.toString());
			Assert.assertEquals(restoredDecision.getSelectedOptions(), originalDecision.getSelectedOptions(), key.toString());
			Assert.assertEquals(restoredDecision.getSelectedOption(), originalDecision.getSelectedOption(), key.toString());
		}

		Assert.assertEquals(restored.getSelectedPerks().size(), original.getSelectedPerks().size());
		for (int i = 0; i < original.getSelectedPerks().size(); i++) {
			final SelectedPerk originalPerk = original.getSelectedPerks().get(i);
			final SelectedPerk restoredPerk = restored.getSelectedPerks().get(i);
			Assert.assertEquals(restoredPerk.getPerkId(), originalPerk.getPerkId());
			Assert.assertEquals(restoredPerk.getWeaknessId(), originalPerk.getWeaknessId());
			Assert.assertEquals(restoredPerk.isRandom(), originalPerk.isRandom());
		}

		Assert.assertEquals(restored.getHobbySkillRanks(), original.getHobbySkillRanks());
		Assert.assertEquals(restored.getHobbySpellListRanks(), original.getHobbySpellListRanks());

		Assert.assertEquals(restored.getAllMagicItems().size(), original.getAllMagicItems().size());
		for (int i = 0; i < original.getAllMagicItems().size(); i++) {
			final MagicObject originalItem = original.getAllMagicItems().get(i);
			final MagicObject restoredItem = restored.getAllMagicItems().get(i);
			Assert.assertEquals(restoredItem.getName().getSpanish(), originalItem.getName().getSpanish());
			Assert.assertEquals(restoredItem.getName().getEnglish(), originalItem.getName().getEnglish());
			Assert.assertEquals(restoredItem.getDescription().getSpanish(), originalItem.getDescription().getSpanish());
			Assert.assertEquals(restoredItem.getBonuses().size(), originalItem.getBonuses().size());
			for (int bonusIndex = 0; bonusIndex < originalItem.getBonuses().size(); bonusIndex++) {
				final ObjectBonus originalBonus = originalItem.getBonuses().get(bonusIndex);
				final ObjectBonus restoredBonus = restoredItem.getBonuses().get(bonusIndex);
				Assert.assertEquals(restoredBonus.getType(), originalBonus.getType());
				Assert.assertEquals(restoredBonus.getBonusName(), originalBonus.getBonusName());
				Assert.assertEquals(restoredBonus.getBonus(), originalBonus.getBonus());
			}
		}

		Assert.assertEquals(restored.getAllNotMagicEquipment(), original.getAllNotMagicEquipment());

		Assert.assertEquals(restored.isFirearmsAllowed(), original.isFirearmsAllowed());
		Assert.assertEquals(restored.isChiPowersAllowed(), original.isChiPowersAllowed());
		Assert.assertEquals(restored.isOtherRealmTrainingSpellsAllowed(), original.isOtherRealmTrainingSpellsAllowed());
		Assert.assertEquals(restored.isMagicAllowed(), original.isMagicAllowed());
		Assert.assertEquals(restored.isDarkSpellsAsBasicListsAllowed(), original.isDarkSpellsAsBasicListsAllowed());
		Assert.assertEquals(original.isRecommendedFavouriteSkillsIncluded(), restored.isRecommendedFavouriteSkillsIncluded());
		Assert.assertEquals(original.getFavouriteSkillIds(), restored.getFavouriteSkillIds());
	}

	private static void assertLevelsEqual(LevelUp original, LevelUp restored, int index) {
		Assert.assertEquals(restored.getCategoryRanks(), original.getCategoryRanks(), "level " + index + " category ranks");
		Assert.assertEquals(restored.getSkillRanks(), original.getSkillRanks(), "level " + index + " skill ranks");
		Assert.assertEquals(restored.getSpellListRanks(), original.getSpellListRanks(), "level " + index + " spell list ranks");
		Assert.assertEquals(restored.getGeneralizedSkills(), original.getGeneralizedSkills(), "level " + index + " generalized skills");
		Assert.assertEquals(restored.getSkillSpecializations(), original.getSkillSpecializations(), "level " + index + " specializations");
		Assert.assertEquals(restored.getFavouriteSkills(), original.getFavouriteSkills(), "level " + index + " favourite skills");
		Assert.assertEquals(restored.getSpellsUpdated(), original.getSpellsUpdated(), "level " + index + " spells updated");
		Assert.assertEquals(restored.getTrainings(), original.getTrainings(), "level " + index + " trainings");
		assertCharacteristicRollsEqual(restored.getCharacteristicUpdates(), original.getCharacteristicUpdates(),
				"level " + index + " characteristic updates");
		Assert.assertEquals(restored.getAgeModifications().size(), original.getAgeModifications().size(),
				"level " + index + " age modifications");
		for (int i = 0; i < original.getAgeModifications().size(); i++) {
			final AgeModification originalModification = original.getAgeModifications().get(i);
			final AgeModification restoredModification = restored.getAgeModifications().get(i);
			Assert.assertEquals(restoredModification.getAge(), originalModification.getAge());
			Assert.assertEquals(restoredModification.getCharacteristicAbbreviation(),
					originalModification.getCharacteristicAbbreviation());
			Assert.assertEquals(restoredModification.getCharacteristicModification(),
					originalModification.getCharacteristicModification());
		}
	}

	private static void assertCharacteristicRollsEqual(List<CharacteristicRoll> restored, List<CharacteristicRoll> original,
			String what) {
		Assert.assertEquals(restored.size(), original.size(), what);
		for (int i = 0; i < original.size(); i++) {
			final CharacteristicRoll originalRoll = original.get(i);
			final CharacteristicRoll restoredRoll = restored.get(i);
			Assert.assertEquals(restoredRoll.getCharacteristicAbbreviation(), originalRoll.getCharacteristicAbbreviation(), what);
			Assert.assertEquals(restoredRoll.getCharacteristicTemporalValue(), originalRoll.getCharacteristicTemporalValue(), what);
			Assert.assertEquals(restoredRoll.getCharacteristicPotentialValue(), originalRoll.getCharacteristicPotentialValue(), what);
			Assert.assertEquals(restoredRoll.getRoll().getFirstDice(), originalRoll.getRoll().getFirstDice(), what);
			Assert.assertEquals(restoredRoll.getRoll().getSecondDice(), originalRoll.getRoll().getSecondDice(), what);
		}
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

	private static boolean isSorted(List<String> values) {
		for (int i = 1; i < values.size(); i++) {
			if (values.get(i - 1).compareTo(values.get(i)) > 0) {
				return false;
			}
		}
		return true;
	}
}
