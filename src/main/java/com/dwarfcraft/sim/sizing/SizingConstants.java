package com.dwarfcraft.sim.sizing;

/**
 * Every number the sizing estimate multiplies by, and where each one came from.
 *
 * <p>They are collected here rather than inlined so that the honest ones and the provisional ones
 * sit side by side and cannot be confused for each other. Three kinds live in this file:
 *
 * <ul>
 * <li><b>Measured.</b> Produced by a test that encodes real records through real codecs, and
 *     reproducible by running it. {@code RegionByteCostTest} owns these.</li>
 * <li><b>Anchored.</b> Derived from something vanilla does or something the design notes fix, by
 *     stated arithmetic. Not measured, but not invented either.</li>
 * <li><b>Provisional.</b> A model standing in for a system that does not exist yet. These are why
 *     the estimate reports a band instead of a number, and they are the ones to delete first when
 *     there is something real to measure.</li>
 * </ul>
 */
public final class SizingConstants {
	/**
	 * MEASURED. What one figure costs in a gzipped save file, in bytes ({@code RegionByteCostTest}).
	 *
	 * <p>Stable across load: the same test measures 55 B/figure at 150 figures per region and 56 B
	 * at 450, which is what lets a save-size estimate be composed from a population estimate at all.
	 */
	public static final int BYTES_PER_FIGURE_ON_DISK = 55;

	/**
	 * MEASURED. What one region's write-back baseline costs on disk ({@code RegionByteCostTest}).
	 *
	 * <p>Three bytes. It is in the estimate for completeness rather than weight: at every sizing the
	 * menu offers it is a rounding error against the figures, which is the whole finding of §S4.6 —
	 * region count is not what a save costs.
	 */
	public static final int BYTES_PER_REGION_ENTRY = 3;

	/**
	 * ANCHORED. Job sites in a settlement (§S3.6), taken from a vanilla plains village's workstation
	 * count. Job sites bound figures, so this is the first half of the population model.
	 */
	public static final int WORKSTATIONS_PER_SITE = 20;

	/**
	 * ANCHORED. How many times a settlement's workforce turns over in a century, from a working life
	 * of about forty years. The second half of the population model.
	 */
	public static final double TURNOVERS_PER_CENTURY = 2.5;

	/**
	 * PROVISIONAL, LOW ANCHOR. Figures a site accumulates per year, by the census model above:
	 * twenty workstations turning over two and a half times a century.
	 *
	 * <p>This is the number the byte census composed its per-region loads from, and the byte census
	 * flagged figures-per-region as the open variable while doing so. It is the low end of the band
	 * because it counts only the people who held a job.
	 */
	public static final double FIGURES_PER_SITE_YEAR_LOW =
			WORKSTATIONS_PER_SITE * TURNOVERS_PER_CENTURY / 100.0;

	/**
	 * PROVISIONAL, HIGH ANCHOR. Figures a site accumulates per year, as actually observed: the
	 * region-scale run in the R2 report committed 961 figures over 50 years in one region.
	 *
	 * <p><b>This is nearly forty times the census model,</b> and the gap is the reason the estimate
	 * reports a range rather than a number. Two things could explain it — the population model is
	 * hotter than §S3.6 assumed, or that run is not representative — and until the History system
	 * exists there is no way to tell which. Showing a player the low anchor alone would understate a
	 * crowded, long-history world by an order of magnitude at exactly the corner §S7.1c warns about.
	 *
	 * <p><b>The one assumption folded in here:</b> the observed figure is per region-year, and it is
	 * used as a per-site-year rate. That equivalence holds only because the density anchor is about
	 * one site per region (§S7.1b, {@link CivDensity#NORMAL}). If that region held more sites than
	 * one, this anchor is correspondingly too high — which is the first thing to check when there is
	 * a real measurement to replace it with.
	 */
	public static final double FIGURES_PER_SITE_YEAR_HIGH = 961.0 / 50.0;

	/**
	 * PROVISIONAL. What one figure costs in heap while the ledgers hold it.
	 *
	 * <p>The global ledgers are always-resident by design (§S6.2), so a world's whole population is
	 * in memory whenever it is open, and heap — not disk — is what the feasibility check is really
	 * about. This is a model, not a measurement: a {@code Figure} record plus its {@code Name}, its
	 * ids and the map entry holding it, at object-header-and-reference rates. It is deliberately
	 * pessimistic; a feasibility warning that fires slightly early costs a player nothing, and one
	 * that fires slightly late costs them the session.
	 */
	public static final int HEAP_BYTES_PER_FIGURE = 400;

	/**
	 * ANCHORED. Civilized regions per civilization.
	 *
	 * <p>Nothing founds civilizations yet, so this is a target the sizing menu promises and the
	 * founding system will honour rather than a count read back from a world. Forty regions puts a
	 * Medium Normal world in the low double digits of civilizations, which is the scale the design
	 * notes' worked examples assume and roughly what Dwarf Fortress generates.
	 */
	public static final int REGIONS_PER_CIVILIZATION = 40;

	private SizingConstants() {
	}
}
