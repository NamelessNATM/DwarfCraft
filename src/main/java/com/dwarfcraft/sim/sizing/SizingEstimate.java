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
 * <p><b>Populations are a range, not a number, and so is everything downstream of one.</b> The
 * figure model has a low anchor and a high anchor nearly forty times apart (see
 * {@link SizingConstants#FIGURES_PER_SITE_YEAR_HIGH}), and collapsing that to a single figure would
 * be inventing precision the mod does not have. Every count that depends on population is therefore
 * reported as {@code low..high}, and anything that has to pick one — the feasibility check — picks
 * the high end, because being wrong in the direction of a warning is cheap and being wrong in the
 * other direction costs a player their session.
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
		long figuresLow,
		long figuresHigh,
		long bytesLow,
		long bytesHigh,
		long heapBytesHigh,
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

		// The year dial enters here and nowhere else (§S7.1c). A site accumulates people for as
		// long as the world has been standing, so pre-history length multiplies the population
		// directly — which is what makes a 500-year crowded world and a 50-year crowded world
		// different files rather than different labels on the same one.
		long figuresLow = Math.round((double) sites * years * SizingConstants.FIGURES_PER_SITE_YEAR_LOW);
		long figuresHigh = Math.round((double) sites * years * SizingConstants.FIGURES_PER_SITE_YEAR_HIGH);

		// Both tiers of the founding, in the unit its progress bar counts: the world scope plus
		// every civilized region, each running the same span.
		long scopeYears = (long) years * (1 + civilized);

		return new SizingEstimate(sizing, radius, size.blocksAcross(), size.regionsInRadius(),
				civilized, Math.max(1, Math.round((float) civilized / SizingConstants.REGIONS_PER_CIVILIZATION)),
				sites, figuresLow, figuresHigh,
				bytes(figuresLow, civilized), bytes(figuresHigh, civilized),
				figuresHigh * SizingConstants.HEAP_BYTES_PER_FIGURE,
				scopeYears, GenerationTime.forScopeYears(scopeYears));
	}

	/**
	 * The expected number of civilized regions: the origin, plus each Chebyshev ring weighted by the
	 * chance a region in it is civilized.
	 *
	 * <p>Ring {@code d} holds {@code 8d} regions under the Chebyshev metric {@code RegionPos} uses,
	 * which is the same metric the generator's distance check uses — the two have to agree or the
	 * menu is describing a differently-shaped world than the one that gets built.
	 */
	private static int expectedCivilizedRegions(CivDensity density, int radiusRegions) {
		double expected = 1.0;

		for (int distance = 1; distance <= radiusRegions; distance++) {
			expected += 8.0 * distance * density.civilizedChance(distance, radiusRegions);
		}

		return (int) Math.round(expected);
	}

	private static long bytes(long figures, int civilizedRegions) {
		return figures * SizingConstants.BYTES_PER_FIGURE_ON_DISK
				+ (long) civilizedRegions * SizingConstants.BYTES_PER_REGION_ENTRY;
	}

	/** The world's dimensions, as the menu shows them. */
	public String describeDimensions() {
		return blocksAcross + " x " + blocksAcross + " blocks (" + civilizedRegions
				+ " civilized regions of " + regionsInRadius + ")";
	}

	/** The save-size range, as the menu shows it. A range on purpose; see the class note. */
	public String describeWorldData() {
		return megabytes(bytesLow) + " – " + megabytes(bytesHigh);
	}

	/** The population range the save size is derived from. */
	public String describeFigures() {
		return figuresLow + " – " + figuresHigh + " figures";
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
