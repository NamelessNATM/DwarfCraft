package com.dwarfcraft.sim.region;

import java.util.Objects;

/**
 * What the ground is like at one surveyed column: the whole of what {@link RegionSurveyor} learns
 * from a single sample, and the whole of what {@link RegionProbe} is allowed to tell it (§59.1).
 *
 * <p><b>Classified at the probe, counted at the surveyor.</b> The probe answers in these four terms
 * and nothing else — no biome, no height, no registry holder — so the counting half has no
 * Minecraft type in reach and can be driven by a hand-written grid in a test. That is not only a
 * testing convenience: it is the same seam {@link RegionCharacter} draws one layer up, where the
 * scoring half cannot reach past what it was handed, and for the same reason. <b>A fifth term
 * cannot appear in the survey without a field appearing here first.</b>
 *
 * <h2>Two of these four are translations and two are stand-ins</h2>
 *
 * <p>{@link #land} and {@link #mountainous} are things Minecraft already says about itself: an
 * ocean is an ocean and vanilla ships the tag that says which biomes are highland. Those are read,
 * not decided.
 *
 * <p>{@link #savage} and {@link #alignment} are not. DF's savagery is an independent 0–100 noise
 * field with no biome correlate, laid over the map to drive wildlife density; Minecraft generates
 * no such field and has no per-position analogue of it. DF's region alignment is placed by a
 * generator that deliberately makes good and evil country; Minecraft's makes neither. <b>Both
 * arrive here as biome tags rather than as computations</b>, which is the honest shape for a
 * judgment: a tag is a claim the mod is making about Minecraft's biomes, sited in data where a
 * datapack can disagree with it, rather than an arithmetic dressed up as a measurement.
 *
 * @param land whether anybody could live here — false for ocean, which is the one thing that makes
 *        one region's habitable area differ from another's on a fixed grid
 * @param mountainous whether this column is highland, which is DF's {@code region type == 3} asked
 *        one sample at a time
 * @param savage DF's savagery band, standing in as a tag. Subtracted outright rather than weighted,
 *        because that is how DF subtracts {@code origsavagenum}
 * @param alignment good, evil or neither here, tallied into the region's own alignment
 */
public record TerrainClass(boolean land, boolean mountainous, boolean savage,
		RegionAlignment alignment) {
	/** Open water: not land, and therefore none of the rest. What an ocean column surveys as. */
	public static final TerrainClass OCEAN =
			new TerrainClass(false, false, false, RegionAlignment.NORMAL);

	/** Ordinary habitable country: land, not highland, not savage, unaligned. */
	public static final TerrainClass PLAIN =
			new TerrainClass(true, false, false, RegionAlignment.NORMAL);

	public TerrainClass {
		Objects.requireNonNull(alignment, "alignment");

		// Every term below land is a fact about a place people could be; asking whether the open
		// ocean is savage or evil-aligned is a question with no answer rather than one answered no,
		// and letting it be recorded would put tiles into the region's counts that its area does not
		// include — which is exactly the subset invariant RegionCharacter throws on.
		if (!land && (mountainous || savage || alignment.aligned())) {
			throw new IllegalArgumentException("a water column classified as mountainous, savage or "
					+ "aligned; every term but land is counted out of the region's habitable area, so "
					+ "a water column carrying one would be counted into an area it is not part of");
		}
	}
}
