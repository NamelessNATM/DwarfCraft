package com.dwarfcraft.sim.sizing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.registry.ModRegistries;

import org.junit.jupiter.api.Test;

import java.util.OptionalInt;

/**
 * What the civilization dial reads when nobody has turned it.
 *
 * <p><b>Why this test exists.</b> The sizing menu rendered {@code Civilizations: 1} at T2.3b, on a
 * world whose size implies nine, and the suite was green while it did. Everything under the menu
 * was right: the rule defaults to the sentinel, the sentinel becomes an empty {@link OptionalInt},
 * and an empty one resolves against the world's shape. What was wrong was reachable only through
 * the widget — the absence of a choice was one step of 302 on the dial, so a click two pixels from
 * its end turned the default into a count — and no test could see it, because the decision the
 * menu was making lived in client source that the test source set does not compile against.
 *
 * <p>So the decision moved: {@link CivilizationCount#read} is the model's answer to which of the
 * two states the dial is in and what number is in it, the menu renders that answer rather than
 * working one out, and this is the test of it. It would not have caught the pixel — nothing but a
 * running client would — but it does catch the two failures that pixel was mistaken for, and those
 * are the ones that found a world with a number nobody chose.
 */
class CivilizationDialTest {
	private static final int YEARS = ModRegistries.DEFAULT_PRE_HISTORY_YEARS;

	@Test
	void anUntouchedDialReadsWhatTheWorldSizeImplies() {
		for (WorldSize size : WorldSize.values()) {
			for (CivDensity density : CivDensity.values()) {
				WorldShape shape = new WorldShape(size, density);
				CivilizationCount.Reading reading = CivilizationCount.read(OptionalInt.empty(), shape);

				assertTrue(reading.derived(), () -> shape + " reads as a chosen count");
				assertEquals(CivilizationCount.defaultFor(shape), reading.count(),
						() -> shape + " reads a number that is not the one its size implies");
			}
		}
	}

	/**
	 * The rendered case, pinned: medium/normal is what the create-world screen opens on, and nine is
	 * what {@code clamp(round(9 * 617 / 362), 3, 9)} gives at the 617 civilized regions that shape
	 * estimates. This is the line the screen was showing as 1.
	 */
	@Test
	void theShapeTheMenuOpensOnReadsNine() {
		WorldShape shape = WorldShape.DEFAULT;
		SizingEstimate estimate = shape.over(YEARS).estimate();

		assertEquals(617, estimate.civilizedRegions());
		assertEquals(9, CivilizationCount.read(OptionalInt.empty(), shape).count());
		assertEquals(9, estimate.civilizations());
	}

	/**
	 * The readout and the dial are the same number, on every rung. Two ways to the same answer is
	 * how the menu came to show one thing beside a world that would have been founded as another.
	 */
	@Test
	void theReadoutAgreesWithTheDialOnEveryShape() {
		for (WorldSize size : WorldSize.values()) {
			for (CivDensity density : CivDensity.values()) {
				WorldShape shape = new WorldShape(size, density);
				WorldSizing untouched = WorldSizing.of(size, density, YEARS).sizing();

				assertEquals(CivilizationCount.read(OptionalInt.empty(), shape).count(),
						untouched.estimate().civilizations(),
						() -> "the readout and the dial disagree at " + shape);
				assertEquals(untouched.civilizationCount(), untouched.estimate().civilizations(),
						() -> "the readout and the founded world disagree at " + shape);
			}
		}
	}

	/**
	 * Asking for the number the default happens to be is not the same as asking for the default.
	 * They render alike and they found alike today; they stop agreeing the moment the band moves,
	 * and only one of them is a decision somebody made.
	 */
	@Test
	void aChosenCountIsADifferentStateFromTheDefaultThatEqualsIt() {
		WorldShape shape = WorldShape.DEFAULT;
		int derived = CivilizationCount.defaultFor(shape);

		CivilizationCount.Reading untouched = CivilizationCount.read(OptionalInt.empty(), shape);
		CivilizationCount.Reading chosen = CivilizationCount.read(OptionalInt.of(derived), shape);

		assertEquals(untouched.count(), chosen.count());
		assertNotEquals(untouched, chosen);
		assertTrue(untouched.derived());
		assertFalse(chosen.derived());
	}

	/** A chosen count is read back as itself, including the two ends and the one that is none. */
	@Test
	void aChosenCountIsReadBackAsItself() {
		for (int count : new int[] {CivilizationCount.NONE, 1, CivilizationCount.FLOOR,
				CivilizationCount.CAP, CivilizationCount.MAX}) {
			CivilizationCount.Reading reading =
					CivilizationCount.read(OptionalInt.of(count), WorldShape.DEFAULT);

			assertFalse(reading.derived(), () -> count + " was read as the size-derived default");
			assertEquals(count, reading.count());
		}
	}

	/**
	 * The sentinel the game rule carries is not a count. It is the absence of one, it is what an
	 * untouched dial travels as, and the world founded from it gets the size-derived default.
	 *
	 * <p>Only the constant is read here, not {@code ModRegistries.civilizationsRuleValue}: the
	 * registry class registers game rules and attachments in its static initialiser and cannot be
	 * loaded outside a running game, so the rule side of the round trip belongs to a client or
	 * server run rather than to this suite.
	 */
	@Test
	void theSentinelIsNotAValueTheDialCanHold() {
		assertFalse(CivilizationCount.isInRange(ModRegistries.CIVILIZATIONS_DERIVED));

		WorldSizing untouched = WorldSizing.defaults(YEARS);

		assertTrue(untouched.civilizations().isEmpty());
		assertEquals(CivilizationCount.defaultFor(untouched.shape()), untouched.civilizationCount());
	}
}
