package com.dwarfcraft.sim.name;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.TestPacks;
import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.lexicon.PaletteSet;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * <b>Names N8 — the epithet layer.</b> Slots 2–6 layered onto a compound at §S10.10's rates, for the one
 * kind of thing that reaches the layer: beasts.
 *
 * <p><b>What this suite is here to hold down is that the layer adds and never re-draws.</b> §S10.10's
 * whole shape is a compound that already exists and a second grammar on top of it, so the failure
 * worth catching is a layered name whose compound is a different pair of words from the one the
 * beast was minted with — which is invisible in output, because both pairs are well-formed names.
 * The compound handed to the layer here is therefore built from concepts the lexicon does not
 * contain: any re-draw necessarily produces something else, so the assertion is a proof rather than
 * a probability.
 *
 * <p>The rare arms are <b>forced</b> through the package-private seam for §S10.12's reason — the
 * epithet-only arm is one beast in ten and the slots inside it are rarer still, so a suite that
 * composed beasts and looked would be green whether or not the wipe works.
 */
class EpithetLayerTest {
	private static final Lexicon LEXICON = ShippedLexicon.load();
	private static final Grammar GRAMMAR = shippedGrammar();

	private static final Identifier DWARVISH = id("dwarvish");

	private static final Identifier FRONT_COMPOUND = id("front_compound");
	private static final Identifier REAR_COMPOUND = id("rear_compound");
	private static final Identifier NAME_NOUN = id("name_noun");
	private static final Identifier OF_X = id("of_x");

	/** Enough for a 10% arm to land within a fifth of a point, and it runs in well under a second. */
	private static final int SAMPLE = 200_000;

	/**
	 * A compound of two concepts no pack ships. Nothing validates a name against the lexicon — the
	 * renderer falls back to the id's path (§S10.4) — so this is a legal name that the layer cannot
	 * have produced, which is what makes the never-re-drawn assertions provable.
	 */
	private static final Name MOONSTONE = new Name(DWARVISH, NameTypes.BEAST, List.of(
			new Name.Part(id("moonstone"), FRONT_COMPOUND),
			new Name.Part(id("sunstone"), REAR_COMPOUND)));

	/**
	 * <b>§S10.10's rates, and they are the Figure row.</b> Two fifths of beasts carry an epithet on top
	 * of their name, a tenth carry one instead of it, and the remaining half are the bare compound
	 * the mint drew.
	 *
	 * <p><b>The two numbers are pinned before the arms are counted, and that is not redundant.</b>
	 * A sampling test that reads its expectation off the constants it is checking passes whatever
	 * they say — including with the two swapped, which is a real defect and the mutation this caught.
	 * The rates are the entry's claim rather than a pack's authoring (§S10.14), so the literal belongs
	 * in the test.
	 */
	@Test
	void theArmsLandAtTheirRates() {
		assertEquals(0.40, Epithets.LAYERED, "§S10.10's Figure row");
		assertEquals(0.10, Epithets.ONLY, "§S10.10's Figure row");

		Map<NameShape, Integer> arms = new EnumMap<>(NameShape.class);

		for (NameShape shape : NameShape.values()) {
			arms.put(shape, 0);
		}

		RandomSource random = RandomSource.create(20_260_815L);

		for (int i = 0; i < SAMPLE; i++) {
			arms.merge(Epithets.draw(random), 1, Integer::sum);
		}

		assertRate("layered", Epithets.LAYERED, arms.get(NameShape.BOTH));
		assertRate("epithet-only", Epithets.ONLY, arms.get(NameShape.FULL_FORM_ONLY));
		assertRate("no epithet", 1 - Epithets.LAYERED - Epithets.ONLY,
				arms.get(NameShape.COMPOUND_ONLY));
	}

	/**
	 * One draw whichever arm wins, so what a beast is called cannot depend on the rates through the
	 * stream. The mutation this catches is an arm that returns before touching the stream: retuning
	 * the layer would then move every word drawn after it, and beasts would rename themselves for a
	 * change to how often they are garnished.
	 */
	@Test
	void theArmTakesOneDrawWhicheverItIs() {
		for (long seed = 0; seed < 200; seed++) {
			RandomSource drawn = RandomSource.create(seed);
			Epithets.draw(drawn);

			RandomSource expected = RandomSource.create(seed);
			expected.nextDouble();

			assertEquals(expected.nextLong(), drawn.nextLong(),
					"seed " + seed + ": the arm did not take exactly one value from the stream");
		}
	}

	/**
	 * <b>The done-criterion, on the public path.</b> A run of beasts shows all three arms: the bare
	 * compound, the compound with an epithet layered on it, and the epithet standing alone.
	 *
	 * <p>Each is identified by its slots rather than by counting arms, so this fails if the layer
	 * produces the right mix of shapes with the wrong slots in them. The first of each kind is also
	 * pinned as rendered English, because "a beast is named" is the claim and a slot list is not what
	 * anybody reads.
	 */
	@Test
	void beastsShowTheLayeredFormAndTheEpithetOnlyForm() {
		RandomSource random = RandomSource.create(97);
		int bare = 0;
		int layered = 0;
		int epithetOnly = 0;

		for (int i = 0; i < 500; i++) {
			Name beast = NameComposer.beast(LEXICON, DWARVISH, random);
			List<Identifier> slots = slots(beast);

			assertEquals(NameTypes.BEAST, beast.nameType());

			// The first three beasts of this stream, one of each arm, in the order they came out.
			switch (i) {
				case 0 -> assertEquals("Kingoath", english(beast));
				case 1 -> assertEquals("The War of Delvings", english(beast));
				case 3 -> assertEquals("Deathwater the Warlike Hammer of Axes", english(beast));
				default -> {
				}
			}

			if (slots.equals(List.of(FRONT_COMPOUND, REAR_COMPOUND))) {
				bare++;
			} else if (slots.get(0).equals(FRONT_COMPOUND)) {
				layered++;
				assertEquals(REAR_COMPOUND, slots.get(1));
				assertTrue(slots.contains(NAME_NOUN) && slots.contains(OF_X),
						"a layered name carries the descriptive form's own slots: " + slots);
			} else {
				epithetOnly++;
				assertFalse(slots.contains(FRONT_COMPOUND) || slots.contains(REAR_COMPOUND),
						"the epithet-only arm wipes the personal name outright (§S10.10): " + slots);
				assertTrue(slots.contains(NAME_NOUN) && slots.contains(OF_X), slots.toString());
			}
		}

		assertTrue(bare > 0 && layered > 0 && epithetOnly > 0,
				"500 beasts produced " + bare + " bare, " + layered + " layered and " + epithetOnly
						+ " epithet-only; all three arms are reachable (§S10.10)");
	}

	/**
	 * <b>§S10.10: the compound is layered on, never drawn again.</b> The pair handed in comes back
	 * untouched — same concepts, same slots, same order, still first — for every gate combination the
	 * descriptive form has, including the ones that draw four more words after it.
	 */
	@Test
	void theLayeringPathNeverRedrawsTheCompound() {
		RandomSource random = RandomSource.create(41);

		for (FullForm gates : everyGateCombination()) {
			for (int i = 0; i < 50; i++) {
				Name layered = NameComposer.layer(LEXICON, PaletteSet.UNRESTRICTED, MOONSTONE,
						NameShape.BOTH, Optional.of(gates), random);

				assertEquals(MOONSTONE.parts(), layered.parts().subList(0, 2),
						gates + " re-drew the compound it was handed");
				assertTrue(layered.parts().size() > 2, "nothing was layered on: " + slots(layered));
			}
		}
	}

	/**
	 * And the wipe throws the compound away rather than replacing it. A layer that drew a fresh pair
	 * and then dropped it would pass the test above's sibling on output and be a different mechanism
	 * — so what is asserted is the absence of the slots, on every gate combination.
	 */
	@Test
	void theEpithetOnlyArmCarriesNoCompoundAtAll() {
		RandomSource random = RandomSource.create(43);

		for (FullForm gates : everyGateCombination()) {
			Name wiped = NameComposer.layer(LEXICON, PaletteSet.UNRESTRICTED, MOONSTONE,
					NameShape.FULL_FORM_ONLY, Optional.of(gates), random);

			assertFalse(slots(wiped).contains(FRONT_COMPOUND), gates.toString());
			assertFalse(slots(wiped).contains(REAR_COMPOUND), gates.toString());
			assertEquals(DWARVISH, wiped.language());
			assertEquals(NameTypes.BEAST, wiped.nameType());
		}
	}

	/**
	 * <b>§S10.10, rendered.</b> The epithet-only arm reads as <i>the Blessed Sword of Legends</i> with
	 * nothing in front of it — no personal name, and the article at the very front of the name rather
	 * than in the middle of it. <b>Intended output, asserted so it is not filed as a bug the first
	 * time it appears in a founding.</b>
	 *
	 * <p>The layered form beside it is the same gates on the same stream, so the two strings differ
	 * only by the wipe.
	 */
	@Test
	void theEpithetOnlyFormIsANameWithNothingInFrontOfIt() {
		FullForm gates = new FullForm(0, true, false, false, 0);

		String layered = english(NameComposer.layer(LEXICON, PaletteSet.UNRESTRICTED, MOONSTONE,
				NameShape.BOTH, Optional.of(gates), RandomSource.create(5)));
		String only = english(NameComposer.layer(LEXICON, PaletteSet.UNRESTRICTED, MOONSTONE,
				NameShape.FULL_FORM_ONLY, Optional.of(gates), RandomSource.create(5)));

		assertEquals("Moonstonesunstone " + only.substring(0, 1).toLowerCase(java.util.Locale.ROOT)
				+ only.substring(1), layered,
				"the two arms differ by the personal name and by nothing else");
		assertTrue(only.startsWith("The "), only);
		assertFalse(only.contains("Moonstone") || only.contains("Sunstone"),
				"the reset block wipes the personal name outright (§S10.10): " + only);
		assertTrue(only.contains(" of "), only);
	}

	/**
	 * <b>Beasts have a name type and no row, and both halves are the design (§S10.7, §S10.10).</b> The
	 * type is stored on every beast — the tombstone ledger interns it, and a chronicle that could not
	 * tell a monster's name from a villager's would be storing less than it renders. The row is
	 * absent because the epithet layer already answers what a row would answer, and two answers to
	 * one question is the drift this project keeps hitting.
	 */
	@Test
	void beastsHaveTheirOwnNameTypeAndNoRowInTheGrammarTable() {
		NameGrammar shipped = ShippedNameTypes.load();

		assertNotEquals(NameTypes.PERSON, NameTypes.BEAST);
		assertFalse(shipped.defines(NameTypes.BEAST),
				"a beast row would be a second shape selector for the one kind that has a layer");
		assertThrows(IllegalArgumentException.class, () -> shipped.of(NameTypes.BEAST));

		// And composing one does not go looking for the row it does not have.
		assertEquals(NameTypes.BEAST,
				NameComposer.beast(LEXICON, DWARVISH, RandomSource.create(13)).nameType());
	}

	/**
	 * Layering onto a name that already carries a descriptive form fails loudly. It is the shape a
	 * second pass through the helper would produce — two head nouns, two of-phrases, an article in
	 * the middle — and §S10.7's algebra has no such outcome, so it is a defect rather than a rare name.
	 */
	@Test
	void aNameThatHasAlreadyBeenLayeredIsRefused() {
		Name layered = NameComposer.layer(LEXICON, PaletteSet.UNRESTRICTED, MOONSTONE, NameShape.BOTH,
				Optional.of(new FullForm(0, true, false, false, 0)), RandomSource.create(2));

		IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
				() -> NameComposer.layer(LEXICON, PaletteSet.UNRESTRICTED, layered, NameShape.BOTH,
						Optional.of(new FullForm(0, true, false, false, 0)), RandomSource.create(2)));

		assertTrue(thrown.getMessage().contains("adjective"), thrown.getMessage());
		assertTrue(thrown.getMessage().contains("bare compound"), thrown.getMessage());
	}

	/** The gates and the arm have to agree, the same way the composer's do. */
	@Test
	void anArmWithoutItsGatesIsRefused() {
		assertThrows(IllegalArgumentException.class,
				() -> NameComposer.layer(LEXICON, PaletteSet.UNRESTRICTED, MOONSTONE, NameShape.BOTH,
						Optional.empty(), RandomSource.create(2)));
		assertThrows(IllegalArgumentException.class,
				() -> NameComposer.layer(LEXICON, PaletteSet.UNRESTRICTED, MOONSTONE,
						NameShape.COMPOUND_ONLY, Optional.of(new FullForm(0, false, false, false, 0)),
						RandomSource.create(2)));
	}

	/** Every shape of descriptive form the gates can produce, including the two rare slots. */
	private static List<FullForm> everyGateCombination() {
		return List.of(
				new FullForm(0, false, false, false, 1),
				new FullForm(1, true, false, false, 0),
				new FullForm(0, true, true, false, 0),
				new FullForm(1, true, false, true, 1),
				new FullForm(0, true, true, true, 1));
	}

	private static List<Identifier> slots(Name name) {
		return name.parts().stream().map(Name.Part::partOfSpeech).toList();
	}

	private static String english(Name name) {
		return new EnglishRenderer(GRAMMAR, LEXICON).render(name);
	}

	private static void assertRate(String arm, double expected, int count) {
		double actual = count / (double) SAMPLE;

		assertTrue(Math.abs(actual - expected) <= 0.005,
				arm + " landed at " + actual + ", expected " + expected + " ± 0.005");
	}

	private static Grammar shippedGrammar() {
		try (CloseableResourceManager resources = TestPacks.shipped()) {
			return new GrammarLoader().reloadFrom(resources);
		}
	}

	private static Identifier id(String path) {
		return Identifier.parse("dwarfcraft:" + path);
	}
}
