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
 * <li><b>Provisional.</b> A model standing in for a system that does not exist yet, and the ones to
 *     delete first when there is something real to measure. The population model used to be two of
 *     these and is now measured (§E6); {@link #HEAP_BYTES_PER_FIGURE} is what is left.</li>
 * </ul>
 */
public final class SizingConstants {
	/**
	 * MEASURED. What one <em>recorded</em> figure costs in a gzipped save file, in bytes
	 * ({@code RegionByteCostTest}, on the census at seed {@code 0x5eed0fdec15105}, medium/normal,
	 * 300 years — 48,078 simulated, 22,759 recorded).
	 *
	 * <p>Stable across load, which is what lets a save-size estimate be composed from a population
	 * estimate at all: the same run measures 63 B/figure at 15 figures to a region, 65 at 37, 69 at
	 * 150 and 70 at 450.
	 *
	 * <p><b>Up from 55, and births are the whole of it.</b> The old number was taken when a link was
	 * two actors who had met; parentage is now 52.7% of every row in the link store, and a figure
	 * carries its share of that. A figure record itself did not grow.
	 *
	 * <p><b>Per recorded figure, not per simulated one.</b> The two differ by more than a factor of
	 * two and the multiplication below has to use the same denominator this was measured over —
	 * see {@link #RECORDED_SHARE_OF_BEASTS}.
	 */
	public static final int BYTES_PER_FIGURE_ON_DISK = 65;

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
	 * count. It bounds a site's living headcount and the birth quota that fills it (§4.1), which is
	 * why it survived the population model it used to be half of being measured.
	 */
	public static final int WORKSTATIONS_PER_SITE = 20;

	/**
	 * MEASURED. Civilized figures a settlement accumulates per year — the people it recruits plus the
	 * children born there ({@code FoundingCensusTest}, §E6).
	 *
	 * <p><b>0.0665, against the 0.5–19.2 band this replaces</b>: an order below the floor of a band
	 * that was modelling a world with births in it before there were any. Four whole-world foundings
	 * at four seeds give 0.0659, 0.0665, 0.0666 and 0.0669 — a spread of about one percent, which is
	 * why the estimate now reports a number rather than a range.
	 *
	 * <p><b>Roughly two thirds of it is births</b> (0.041 born against 0.025 recruited), so this is a
	 * rate that only exists after Phase E. Before the drains it was recruitment alone, and it was
	 * bounded: a site's founding headcount is finite and nothing put anybody back.
	 *
	 * <p>The generation shape is why this is not a flood rather than a rate that will keep climbing.
	 * Over three centuries the births per fifty years run 0, 0, 10, 1358, 4019, 2236 — a first
	 * generation that has to wait for the founding stock to marry, a second that is 3% of the first,
	 * and a fall in the last span. About one figure in ten (9.6% measured) marries nobody at all,
	 * because the two orientation axes are independent and a figure can land outside the marry bucket
	 * on both (§C1); that is DF's own distribution and a real cut in the couple supply.
	 */
	public static final double FIGURES_PER_SITE_YEAR = 0.0665;

	/**
	 * MEASURED. Bodies a region accumulates per year out of the wilds ({@code FoundingCensusTest}).
	 *
	 * <p><b>Separate from the rate above, because it scales with something else.</b> The beast floor
	 * is per region (§A6.5) and a settlement's people are per site, so a single composite per-site
	 * rate is only the truth at the density that happens to have one site to a region — the exact
	 * assumption the old high anchor folded in and flagged. At sparse, half a site to a region, a
	 * composite would understate the file by more than half.
	 *
	 * <p>It is also the larger number by some way: three quarters of every figure a founding produces
	 * is a beast that was killed and replaced, which is what a save is mostly made of. Four seeds give
	 * 0.1937 to 0.1953.
	 */
	public static final double BEASTS_PER_REGION_YEAR = 0.195;

	/**
	 * MEASURED. The share of a settlement's own accumulation that survives the commit cut and is
	 * actually written down ({@code FoundingCensusTest}, the census named on
	 * {@link #BYTES_PER_FIGURE_ON_DISK}: 12,245 of 12,245).
	 *
	 * <p><b>All of them, and that is a measurement rather than a missing filter.</b> The cut keeps
	 * anyone the world wrote something down about, and after F2 that is every declared counter
	 * (§S8.1) — a civilized figure holds one. Whether it should is Substrate open item 3 and a
	 * tuning question for when "notable" needs to mean less than "recorded at all"; until it does,
	 * a settlement's people cost a save what they cost.
	 *
	 * <p>It is a constant rather than an inlined 1.0 because the day that tuning happens, this is
	 * the number that moves, and the estimate should move with it rather than have to be found.
	 */
	public static final double RECORDED_SHARE_OF_CIVILIZED = 1.0;

	/**
	 * MEASURED. The share of a region's beasts that survives the cut (same census: 10,514 of
	 * 35,833).
	 *
	 * <p><b>A separate share from the one above, for the same reason the two rates above it are
	 * separate.</b> Three quarters of every figure a founding produces is a beast, and fewer than a
	 * third of those are ever written down — they are killed, they left no trace, and nobody
	 * descends from them. Blending the two shares into one would be right only at the density that
	 * has a site to a region, and wrong by most of the file at sparse, where beasts are nearly the
	 * whole population.
	 *
	 * <p><b>This is the correction F2 is really about.</b> Widening the cut raised what a founding
	 * records, and every total composed from a per-figure cost had been multiplying that cost by the
	 * <em>simulated</em> population — a denominator the cost was never measured over. On the census
	 * world the two mistakes ran in opposite directions and the estimate came out 1.8x the truth.
	 */
	public static final double RECORDED_SHARE_OF_BEASTS = 10_514 / 35_833.0;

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
