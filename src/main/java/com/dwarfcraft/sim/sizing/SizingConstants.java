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
	 * 300 years — 36,703 simulated, 15,503 recorded).
	 *
	 * <p>Stable across load, which is what lets a save-size estimate be composed from a population
	 * estimate at all: the same run measures 63 B/figure at 15 figures to a region, 63 at 25, 66 at
	 * 150 and 67 at 450.
	 *
	 * <p><b>Up from 55, and births are the whole of it.</b> The old number was taken when a link was
	 * two actors who had met; parentage is now 55.8% of every row in the link store, and a figure
	 * carries its share of that. A figure record itself did not grow.
	 *
	 * <p><b>Per recorded figure, not per simulated one.</b> The two differ by more than a factor of
	 * two and the multiplication below has to use the same denominator this was measured over —
	 * see {@link #RECORDED_SHARE_OF_BEASTS}.
	 */
	public static final int BYTES_PER_FIGURE_ON_DISK = 63;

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
	 * <p><b>0.0602, against the 0.5–19.2 band this replaces</b>: an order below the floor of a band
	 * that was modelling a world with births in it before there were any. Four whole-world foundings
	 * at four seeds give 0.0592, 0.0593, 0.0593 and 0.0602 — a spread of under two percent, which is
	 * why the estimate reports a number rather than a range.
	 *
	 * <p><b>Recruitment is the larger half again</b> (0.0345 recruited against 0.0257 born), which is
	 * a reversal: births used to be two thirds of it. The founding stock is what the births are drawn
	 * out of, so the two are not independent — a world that recruits its pools down faster has fewer
	 * couples to bear the next generation, and the census's 183 exhausted sites of 614 are where that
	 * shows.
	 *
	 * <p>The generation shape is why this is not a flood rather than a rate that will keep climbing.
	 * Over three centuries the births per fifty years run 0, 0, 7, 738, 2285, 1704 — a first
	 * generation that has to wait for the founding stock to marry, a second that is 1.6% of the first
	 * (4,660 against 74), and a fall in the last span. About one figure in ten (9.5% measured)
	 * marries nobody at all, because the two orientation axes are independent and a figure can land
	 * outside the marry bucket on both (§C1); that is DF's own distribution and a real cut in the
	 * couple supply.
	 */
	public static final double FIGURES_PER_SITE_YEAR = 0.0602;

	/**
	 * MEASURED. Bodies a region accumulates per year out of the wilds ({@code FoundingCensusTest}).
	 *
	 * <p><b>Separate from the rate above, because it scales with something else.</b> The beast floor
	 * is per region (§A6.5) and a settlement's people are per site, so a single composite per-site
	 * rate is only the truth at the density that happens to have one site to a region — the exact
	 * assumption the old high anchor folded in and flagged. At sparse, half a site to a region, a
	 * composite would understate the file by more than half.
	 *
	 * <p>It is also the larger number by some way: 69.8% of every figure a founding produces is a
	 * beast that was killed and replaced, which is what a save is mostly made of.
	 *
	 * <p><b>The loosest of the four across seeds, and the one to re-read first.</b> Four seeds give
	 * 0.1307, 0.1328, 0.1351 and 0.1391 — a six percent spread where the other three sit inside two,
	 * because the beast floor is a per-region minimum and how many regions sit under it at all is a
	 * property of the draw. The literal is the shipped seed's, which is the only one that can be
	 * checked against: {@code FoundingCensusTest} refuses to rewrite the census record at any other.
	 */
	public static final double BEASTS_PER_REGION_YEAR = 0.1391;

	/**
	 * MEASURED. The share of a settlement's own accumulation that survives the commit cut and is
	 * actually written down ({@code FoundingCensusTest}, the census named on
	 * {@link #BYTES_PER_FIGURE_ON_DISK}: 7,486 of 11,087).
	 *
	 * <p><b>No longer all of them, and that is the movement to know about.</b> This was 1.0, and the
	 * note under it said so: the cut keeps anyone the world wrote something down about, and after F2
	 * that was every civilized figure. It is two thirds now — a third of a settlement's people reach
	 * year 300 with no counter against their name and are dropped. The census's own breakdown is
	 * where that went: of the 15,503 kept, 8,633 are kept for being alive, 6,791 for a composed work
	 * and 613 for a slain beast, and nobody at all is kept on ancestry.
	 *
	 * <p>The constant was written as a constant rather than an inlined 1.0 against exactly this day.
	 * Four seeds give 0.618, 0.639, 0.647 and 0.675, so the shipped seed is the generous end of a
	 * six-percent band rather than a typical draw.
	 */
	public static final double RECORDED_SHARE_OF_CIVILIZED = 7_486 / 11_087.0;

	/**
	 * MEASURED. The share of a region's beasts that survives the cut (same census: 8,017 of
	 * 25,616).
	 *
	 * <p><b>A separate share from the one above, for the same reason the two rates above it are
	 * separate.</b> Seven in ten of every figure a founding produces is a beast, and under a third
	 * of those are ever written down — they are killed, they left no trace, and nobody
	 * descends from them. Blending the two shares into one would be right only at the density that
	 * has a site to a region, and wrong by most of the file at sparse, where beasts are nearly the
	 * whole population.
	 *
	 * <p><b>This is the correction F2 is really about.</b> Widening the cut raised what a founding
	 * records, and every total composed from a per-figure cost had been multiplying that cost by the
	 * <em>simulated</em> population — a denominator the cost was never measured over. On the census
	 * world the two mistakes ran in opposite directions and the estimate came out 1.8x the truth.
	 */
	public static final double RECORDED_SHARE_OF_BEASTS = 8_017 / 25_616.0;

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

	private SizingConstants() {
	}
}
