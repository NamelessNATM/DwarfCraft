package com.dwarfcraft.sim.sizing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.time.WorldAge;
import com.mojang.serialization.Codec;

import net.minecraft.nbt.NbtOps;

import org.junit.jupiter.api.Test;

import java.util.OptionalInt;

/**
 * The dials themselves: what they mean, what they refuse, and what they say when they refuse it.
 */
class WorldSizingTest {
	/**
	 * The multiplayer collapse, and the property that makes it worth having: a bigger world is
	 * fuller, not emptier. Density is held constant, so more players buy more ground <em>and</em>
	 * proportionally more civilization on it.
	 */
	@Test
	void moreExpectedPlayersMeansMoreWorldAtTheSameDensity() {
		SizingEstimate four = WorldSizing.forPlayers(4, 300).sizing().estimate();
		SizingEstimate forty = WorldSizing.forPlayers(40, 300).sizing().estimate();

		assertTrue(forty.blocksAcross() > four.blocksAcross(), "more players must buy more ground");
		assertTrue(forty.sites() > four.sites(), "and more civilization standing on it");

		// The same density throughout: sites per civilized region does not thin out as the world
		// grows, which is the whole of "fuller, not emptier".
		double smallDensity = (double) four.sites() / four.civilizedRegions();
		double largeDensity = (double) forty.sites() / forty.civilizedRegions();
		assertEquals(smallDensity, largeDensity, 0.05);
		assertEquals(CivDensity.DEFAULT, WorldSizing.forPlayers(40, 300).sizing().density());
	}

	/**
	 * Above the top of the ladder the world stops growing, and the menu says so. A silent clamp here
	 * is a host who asked for a thousand-player world, got the two-hundred-player one, and has no
	 * way to find that out.
	 */
	@Test
	void anExtremePlayerCountIsCappedOutLoud() {
		WorldSizing.Result huge = WorldSizing.forPlayers(5_000, 300);

		assertTrue(huge.wasCapped(), "a clamp nobody is told about is the failure this prevents");
		assertEquals(WorldSize.LARGE, huge.sizing().size());
		assertTrue(huge.caps().getFirst().describe().contains("5000"),
				"the cap must name what was actually asked for");

		// Same world as the largest uncapped ask, and that is exactly why it has to be reported.
		assertEquals(WorldSizing.forPlayers(WorldSizing.MAX_SIZED_PLAYERS, 300).sizing(),
				huge.sizing());
	}

	/** A pre-history past the ceiling is clamped and reported, never refused (§A9). */
	@Test
	void anImpossiblePreHistoryIsClampedAndReported() {
		WorldSizing.Result result = WorldSizing.of(WorldSize.MEDIUM, CivDensity.NORMAL, 5_000);

		assertTrue(result.wasCapped());
		assertEquals(WorldAge.MAX_PRE_HISTORY_YEARS, result.sizing().preHistoryYears());
		assertTrue(result.caps().getFirst().describe().contains("5000 years"));
	}

	/** Nothing in range is capped, so a cap always means something. */
	@Test
	void anOrdinaryChoiceIsNotCapped() {
		WorldSizing.Result result = WorldSizing.of(WorldSize.MEDIUM, CivDensity.NORMAL, 300);

		assertFalse(result.wasCapped());
		assertEquals(new WorldSizing(WorldSize.MEDIUM, CivDensity.NORMAL, 300), result.sizing());
	}

	/**
	 * The rule values are the transport, and they are hand-editable. A nonsense one is clamped onto
	 * the ladder rather than throwing a world open.
	 */
	@Test
	void aHandEditedRuleValueLandsOnTheLadder() {
		assertEquals(WorldSize.SMALL, WorldSize.fromRuleValue(-7));
		assertEquals(WorldSize.LARGE, WorldSize.fromRuleValue(99));
		assertEquals(CivDensity.SPARSE, CivDensity.fromRuleValue(Integer.MIN_VALUE));
		assertEquals(CivDensity.CROWDED, CivDensity.fromRuleValue(Integer.MAX_VALUE));

		for (WorldSize size : WorldSize.values()) {
			assertEquals(size, WorldSize.fromRuleValue(size.ruleValue()));
		}

		for (CivDensity density : CivDensity.values()) {
			assertEquals(density, CivDensity.fromRuleValue(density.ruleValue()));
		}
	}

	/**
	 * The civilization dial's absence is a value, and it is not the same value as the number it
	 * resolves to.
	 *
	 * <p>The distinction is the whole reason the field is optional. A sizing that stored the derived
	 * count would say a player asked for nine when they asked for nothing, and the day the band
	 * moves it would hold a number nobody chose and no build ships.
	 */
	@Test
	void anUnturnedCivilizationDialIsAbsentRatherThanItsDefault() {
		WorldSizing derived = WorldSizing.defaults(300);

		assertTrue(derived.civilizations().isEmpty(), "an untouched dial recorded a choice");
		assertEquals(CivilizationCount.defaultFor(derived.shape()), derived.civilizationCount());

		WorldSizing asked = WorldSizing.of(WorldSize.MEDIUM, CivDensity.NORMAL, 300,
				OptionalInt.of(40)).sizing();

		assertEquals(40, asked.civilizationCount());
		assertFalse(asked.equals(derived), "asking for the default and asking for nothing are the "
				+ "same sizing, so nothing can tell them apart later");
	}

	/**
	 * Nought is a world, not an error. A player who wants Minecraft with a simulated wilderness and
	 * no peoples in it is asking for something the dial can express (§S3.2.1).
	 */
	@Test
	void aWorldOfNoCivilizationsIsAskable() {
		WorldSizing.Result none = WorldSizing.of(WorldSize.MEDIUM, CivDensity.NORMAL, 300,
				OptionalInt.of(CivilizationCount.NONE));

		assertFalse(none.wasCapped(), "nought was refused, so the bottom of the dial is unreachable");
		assertEquals(0, none.sizing().civilizationCount());
	}

	/**
	 * The dial arrives from a hand-editable game rule, so a count off the end is clamped and said
	 * out loud rather than throwing a world open.
	 */
	@Test
	void aCountOffTheEndOfTheDialIsClampedAndReported() {
		WorldSizing.Result over = WorldSizing.of(WorldSize.LARGE, CivDensity.NORMAL, 300,
				OptionalInt.of(5_000));

		assertTrue(over.wasCapped());
		assertEquals(CivilizationCount.MAX, over.sizing().civilizationCount());

		WorldSizing.Result under = WorldSizing.of(WorldSize.SMALL, CivDensity.SPARSE, 300,
				OptionalInt.of(-4));

		assertTrue(under.wasCapped(), "a negative count is not the same thing as an absent dial");
		assertEquals(CivilizationCount.NONE, under.sizing().civilizationCount());
	}

	/** The shape is what the Skeleton stores, so it has to survive the trip (§S6.5). */
	@Test
	void theShapeRoundTripsThroughItsCodec() {
		Codec<WorldShape> codec = WorldShape.CODEC.codec();

		for (WorldSize size : WorldSize.values()) {
			for (CivDensity density : CivDensity.values()) {
				WorldShape shape = new WorldShape(size, density);

				assertEquals(shape, codec.parse(NbtOps.INSTANCE,
						codec.encodeStart(NbtOps.INSTANCE, shape).getOrThrow()).getOrThrow());
			}
		}
	}

	/**
	 * Worlds created before the menu existed drew a radius of 4 to 8 and used what is now the Normal
	 * curve, so their reconstruction has to land on a real ladder step and keep that density.
	 */
	@Test
	void anOldWorldsShapeReconstructsOntoTheLadder() {
		for (int radius = 4; radius <= 8; radius++) {
			int drawn = radius;
			WorldShape shape = WorldShape.reconstructed(drawn);

			assertEquals(CivDensity.NORMAL, shape.density());
			assertEquals(WorldSize.SMALL, shape.size(),
					() -> "radius " + drawn + " should reconstruct onto the smallest step covering it");
		}

		assertEquals(WorldSize.MEDIUM, WorldShape.reconstructed(16).size());
		assertEquals(WorldSize.LARGE, WorldShape.reconstructed(31).size());
		assertEquals(WorldSize.LARGE, WorldShape.reconstructed(999).size());
	}
}
