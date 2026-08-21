package com.dwarfcraft.sim.sizing;

import java.util.Locale;
import java.util.Objects;

/**
 * What a {@link WorldSizing} works out to: the numbers the sizing menu shows before a world exists.
 *
 * <p><b>Pure arithmetic over {@link SizingConstants}, on the server side of the mod.</b> The menu
 * renders this; it does not compute it. That keeps the one model in a place the {@code
 * /dwarfcraft sizing} command, the founding log line and a headless test can all reach, and it
 * keeps the client from being the thing that decides what a world is going to be.
 *
 * <p><b>Population is a number rather than a range, because it was measured</b> (§E6). It used to be
 * a band between a census model and one hot region-scale run, forty times apart, and a band was the
 * honest thing to show while that was all there was. {@link SizingConstants#FIGURES_PER_SITE_YEAR}
 * is now four whole-world foundings that agree to about a percent, so a range here would be
 * uncertainty theatre rather than uncertainty.
 *
 * <p><b>Two rates, not one, because a world's people and its monsters scale with different things.</b>
 * Settlements accumulate residents and children; regions accumulate beasts (§A6.5). Multiplying one
 * composite rate by site count would be right only at the density that has a site to a region, which
 * is what the old anchor did and flagged.
 *
 * <p><b>Two populations, and they are not interchangeable.</b> {@link #figures} is what a founding
 * simulates; {@link #recordedFigures} is what survives the commit cut and gets written down
 * (§S7.4). Cost follows the second — the per-figure byte and heap costs were measured over recorded
 * figures — and this used to multiply them by the first, which on the census world overstated the
 * save by 1.8x. The shares are per term, not blended: a settlement's people are recorded almost to
 * a person and fewer than a third of a region's beasts are, so the mix moves with density.
 *
 * <p><b>The civilization count is read, not derived here</b> (§S3.2.1). It used to be civilized
 * regions over an anchored ratio — a density nothing derived, and a shape Dwarf Fortress does not
 * have anywhere. It is now {@link WorldSizing#civilizationCount()}: a dial the player owns, whose
 * default is {@link CivilizationCount}'s measured band. So this record carries the number and works
 * out none of it, which is the difference between a count somebody chose and a count that fell out
 * of a constant.
 *
 * <p><b>And it is honoured exactly</b> (T3.1). {@code CivFounding} seats this many civilizations at
 * year 1 and the census behind that task measured every shape on the menu seating the whole dial. So
 * it is a dial read back rather than a projection — which is what separates it from the population
 * and byte figures beside it, and why the readout marks it differently. <b>There is no longer a world
 * it cannot be honoured in</b> (F1.2): seats were once exclusive and a dial larger than the civilized
 * extent was refused at creation, and a crowded region is now seated again rather than skipped.
 *
 * <p><b>Region counts are expectations.</b> Whether a given frontier region is civilized is a draw
 * against {@link CivDensity#civilizedChance}; this sums that curve instead of sampling it, so a
 * finished world lands a few percent either side of what the menu said. The alternative — deriving
 * the real extent — needs a seed, and the seed box is allowed to be empty right up until the world
 * is created.
 */
public record SizingEstimate(
		WorldSizing sizing,
		int radiusRegions,
		int blocksAcross,
		int regionsInRadius,
		int civilizedRegions,
		int civilizations,
		int sites,
		long figures,
		long recordedFigures,
		long bytes,
		long heapBytes,
		long scopeYears,
		GenerationTime generationTime) {

	public SizingEstimate {
		Objects.requireNonNull(sizing, "sizing");
		Objects.requireNonNull(generationTime, "generationTime");
	}

	/** Everything {@code sizing} implies. */
	public static SizingEstimate of(WorldSizing sizing) {
		Objects.requireNonNull(sizing, "sizing");

		WorldSize size = sizing.size();
		CivDensity density = sizing.density();
		int radius = size.radiusRegions();
		int civilized = expectedCivilizedRegions(density, radius);
		int sites = (int) Math.round(civilized * density.sitesPerCivilizedRegion());
		int years = sizing.preHistoryYears();

		// The year dial enters here and nowhere else (§S7.1c). A site accumulates people and a region
		// accumulates beasts for as long as the world has been standing, so pre-history length
		// multiplies the population directly — which is what makes a 500-year crowded world and a
		// 50-year crowded world different files rather than different labels on the same one.
		double people = sites * (double) years * SizingConstants.FIGURES_PER_SITE_YEAR;
		double beasts = civilized * (double) years * SizingConstants.BEASTS_PER_REGION_YEAR;
		long figures = Math.round(people + beasts);

		// What the world keeps, which is what it costs. Most of a founding is simulated and thrown
		// away — a beast that was killed, left no trace and nobody descends from is never written
		// (§S7.4) — and the byte and heap costs below were measured over the survivors, so they have
		// to be multiplied by the survivors. The two shares are applied to their own terms rather
		// than blended, because they differ by a factor of three and the mix moves with density.
		long recorded = Math.round(people * SizingConstants.RECORDED_SHARE_OF_CIVILIZED
				+ beasts * SizingConstants.RECORDED_SHARE_OF_BEASTS);

		// Both tiers of the founding, in the unit its progress bar counts: the world scope plus
		// every civilized region, each running the same span.
		long scopeYears = (long) years * (1 + civilized);

		return new SizingEstimate(sizing, radius, size.blocksAcross(), size.regionsInRadius(),
				civilized, sizing.civilizationCount(), sites, figures, recorded,
				bytes(recorded, civilized),
				recorded * SizingConstants.HEAP_BYTES_PER_FIGURE,
				scopeYears, GenerationTime.forScopeYears(scopeYears));
	}

	/**
	 * The expected number of civilized regions: the origin, plus each Chebyshev ring weighted by the
	 * chance a region in it is civilized.
	 *
	 * <p>Ring {@code d} holds {@code 8d} regions under the Chebyshev metric {@code RegionPos} uses,
	 * which is the same metric the generator's distance check uses — the two have to agree or the
	 * menu is describing a differently-shaped world than the one that gets built.
	 *
	 * <p>Public because {@link CivilizationCount} derives its default from it and has no estimate to
	 * read it off: the estimate is what holds the count, so an estimate that had to exist first
	 * would be circular.
	 */
	public static int expectedCivilizedRegions(CivDensity density, int radiusRegions) {
		double expected = 1.0;

		for (int distance = 1; distance <= radiusRegions; distance++) {
			expected += 8.0 * distance * density.civilizedChance(distance, radiusRegions);
		}

		return (int) Math.round(expected);
	}

	private static long bytes(long recordedFigures, int civilizedRegions) {
		return recordedFigures * SizingConstants.BYTES_PER_FIGURE_ON_DISK
				+ (long) civilizedRegions * SizingConstants.BYTES_PER_REGION_ENTRY;
	}

	/** The world's dimensions, as the menu shows them. */
	public String describeDimensions() {
		return blocksAcross + " x " + blocksAcross + " blocks (" + civilizedRegions
				+ " civilized regions of " + regionsInRadius + ")";
	}

	/**
	 * The civilization count, as the menu shows it: the count itself, and whether it was set or
	 * derived from the size.
	 *
	 * <p>That it is a dial read back rather than a prediction is said by {@link Grounding#AS_SET},
	 * which every readout stamps on this term — a marker rather than wording, because wording only
	 * marks the terms whoever wrote it thought to mark, and this failure has already happened once.
	 */
	public String describeCivilizations() {
		return civilizations + (sizing.civilizations().isPresent() ? " civilizations" : " civilizations (derived)");
	}

	/** The save size, as the menu shows it. A number on purpose; see the class note. */
	public String describeWorldData() {
		return megabytes(bytes);
	}

	/**
	 * The population, as the menu shows it: the people and beasts the world's history will actually
	 * hold a record of.
	 *
	 * <p>The recorded count rather than the simulated one, because a figure the cut dropped is not
	 * in the world in any sense a player can reach — it cannot be looked up, descended from or
	 * referred to. Quoting the simulated number here would be quoting the size of a working set.
	 */
	public String describeFigures() {
		return recordedFigures + " figures";
	}

	private static String megabytes(long bytes) {
		double mb = bytes / (1024.0 * 1024.0);

		if (mb >= 1024.0) {
			return String.format(Locale.ROOT, "%.1f GB", mb / 1024.0);
		}

		return mb < 1.0
				? String.format(Locale.ROOT, "%.1f MB", mb)
				: String.format(Locale.ROOT, "%.0f MB", mb);
	}

	/** Human-readable bytes, for the feasibility report and the command. */
	public static String bytesToString(long bytes) {
		return megabytes(bytes);
	}
}
