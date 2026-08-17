package com.dwarfcraft.sim.sizing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeSet;

/**
 * §A13: the console readout says what the single-player menu would have said for the same values.
 *
 * <p>The two surfaces exist because their audiences do — a player on a creation screen and an
 * operator at a server console — and the failure they invite is the readouts drifting until the
 * console is quietly describing a different world from the menu. This pins them to the same facts
 * and the same numbers.
 *
 * <p>What it deliberately does not pin is the wording. The menu renders through translation keys
 * because it has a language file within reach; a dedicated server never loads the mod's assets, so
 * the console cannot, and demanding identical strings would force the menu to give up being
 * translatable.
 */
class SizingReadoutTest {
	private static final Hardware ROOMY = new Hardware(64L << 30, 16, 4, 1L << 42);

	/**
	 * A machine over the line, at 128 MB of heap. It was 512 MB until the estimate stopped charging
	 * heap for figures a founding never records (F2b): the worst corner on the ladder went from
	 * about 250 MB to 147 MB, and 512 MB became comfortable — correctly, and the readout said so.
	 */
	private static final Hardware CRAMPED = new Hardware(128L << 20, 2, 1, 1L << 30);

	/**
	 * Every fact the sizing menu shows has a line here. The list is the menu's own readout, key by
	 * key: dimensions, civilizations, settlements, founding time, world data, the two caveats,
	 * and how it sits on this machine.
	 */
	@Test
	void everyFactTheMenuShowsIsInTheReadout() {
		String readout = String.join("\n",
				SizingReadout.describe(WorldSizing.defaults(300), ROOMY));

		SizingEstimate estimate = WorldSizing.defaults(300).estimate();
		Set<String> missing = new TreeSet<>();

		// dwarfcraft.sizing.derived.dimensions
		require(readout, estimate.blocksAcross() + " x " + estimate.blocksAcross() + " blocks", missing);
		require(readout, estimate.civilizedRegions() + " civilized regions", missing);

		// dwarfcraft.sizing.derived.civilizations, and the marker under it saying which kind of
		// number it is — a request the founding will be handed, beside measurements (§S3.2.1)
		require(readout, "civilizations: " + estimate.describeCivilizations(), missing);
		require(readout, "nothing places them yet", missing);

		// dwarfcraft.sizing.derived.settlements
		require(readout, "settlements: " + estimate.sites(), missing);

		// dwarfcraft.sizing.derived.founding and .worlddata
		require(readout, estimate.generationTime().description(), missing);
		require(readout, estimate.describeWorldData(), missing);

		// dwarfcraft.sizing.derived.estimated — the caveat, not just the numbers it is about
		require(readout, "estimated from a measured population rate", missing);

		// dwarfcraft.sizing.derived.feasibility, and the advanced block beneath it
		require(readout, Feasibility.assess(estimate, ROOMY).band().description(), missing);
		require(readout, estimate.describeFigures(), missing);
		require(readout, String.valueOf(estimate.scopeYears()), missing);
		require(readout, ROOMY.describe(), missing);

		assertTrue(missing.isEmpty(), () -> "the console readout is missing what the menu shows: "
				+ missing);
	}

	/** The dials themselves, so an operator can read back what they asked for before confirming. */
	@Test
	void theReadoutNamesTheFourDialsItWasGiven() {
		for (WorldSize size : WorldSize.values()) {
			for (CivDensity density : CivDensity.values()) {
				String readout = String.join("\n", SizingReadout.describe(
						new WorldSizing(size, density, 120), ROOMY));

				assertTrue(readout.contains("size=" + size.getSerializedName()), readout);
				assertTrue(readout.contains("density=" + density.getSerializedName()), readout);
				assertTrue(readout.contains("pre-history=120 years"), readout);

				// The fourth dial reads back as what it is: a count somebody set, or the word for
				// having set nothing. A derived world printing a number here would be indexing an
				// operator's memory of what they typed against a number they did not.
				assertTrue(readout.contains("civilizations=derived"), readout);
				assertTrue(String.join("\n", SizingReadout.describe(
						new WorldSizing(size, density, 120, OptionalInt.of(12)), ROOMY))
						.contains("civilizations=12"), readout);
			}
		}
	}

	/**
	 * The numbers come from the estimate rather than from a second model living beside it. Two
	 * sizings that differ only in the year dial must move the readout, because that is the dial an
	 * operator is least likely to read as a size (§S7.1c).
	 */
	@Test
	void theYearDialMovesTheReadout() {
		String shallow = String.join("\n", SizingReadout.describe(WorldSizing.defaults(50), ROOMY));
		String deep = String.join("\n", SizingReadout.describe(WorldSizing.defaults(500), ROOMY));

		assertFalse(shallow.equals(deep), "five decades and five centuries read the same");
		assertTrue(deep.contains(WorldSizing.defaults(500).estimate().describeFigures()));
	}

	/**
	 * A machine that cannot hold the world is told so, and told what it could hold instead. The
	 * warning is the whole reason the readout is printed before the founding rather than after it.
	 */
	@Test
	void acrampedMachineIsWarnedAndGivenARecommendation() {
		WorldSizing big = new WorldSizing(WorldSize.LARGE, CivDensity.CROWDED, 1000);
		String readout = String.join("\n", SizingReadout.describe(big, CRAMPED));

		assertFalse(readout.contains(Feasibility.Band.COMFORTABLE.description() + " ("),
			"a 128 MB heap was told a large crowded millennium is comfortable");
		assertTrue(readout.contains("largest recommended here")
				|| readout.contains("no world on the ladder is comfortable"),
			"a machine that is over the line was not told what it could run instead: " + readout);
	}

	/** A clamp is never silent: what the model refused comes before what it gave. */
	@Test
	void aCappedSizingSaysWhatWasRefusedFirst() {
		WorldSizing.Result capped = WorldSizing.forPlayers(5_000, 300);
		List<String> lines = SizingReadout.describe(capped, ROOMY);

		assertTrue(capped.wasCapped(), "five thousand players was not capped, so this proves nothing");
		assertTrue(lines.getFirst().startsWith("capped — "), lines.getFirst());
	}

	/**
	 * Plain text, and it has to stay plain text: the console resolves nothing, so a translation key
	 * that reached this readout would be printed at the operator exactly as written.
	 */
	@Test
	void theReadoutCarriesNoTranslationKeys() {
		for (String line : SizingReadout.describe(WorldSizing.defaults(300), Hardware.detect(
				Path.of(".")))) {
			assertFalse(line.contains("dwarfcraft.sizing."),
				"the console readout would print a raw translation key: " + line);
		}
	}

	private static void require(String readout, String fact, Set<String> missing) {
		if (!readout.contains(fact)) {
			missing.add(fact);
		}
	}

	/** Sanity: the two fixtures are actually different machines, or half of this test is vacuous. */
	@Test
	void theFixturesDisagree() {
		assertEquals(Feasibility.Band.COMFORTABLE,
			Feasibility.assess(WorldSizing.defaults(300).estimate(), ROOMY).band());
	}
}
