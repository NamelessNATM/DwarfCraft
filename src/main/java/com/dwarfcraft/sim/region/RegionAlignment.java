package com.dwarfcraft.sim.region;

/**
 * Whether a stretch of the world is good, evil, or neither — DF's region alignment, and the one
 * thing region selection compares a founder against (§59.1).
 *
 * <p>It appears twice in one rule and the two sides are different facts. A <b>region</b> is aligned
 * by the world that generated it; a <b>template</b> is aligned by whether its animals and plants are
 * (DF's entity flag bits 21/30 for evil, 31/32 for good). The {@code +100000} override fires only
 * where the two agree and the region has taken nobody yet, which is what seats one goblin
 * civilization in a virgin evil waste and then stops mattering.
 *
 * <p><b>{@link #NORMAL} matches nothing, including itself.</b> The override is gated on the region
 * being good or evil, so an ordinary people founding in ordinary country takes the base score and no
 * bonus — an unaligned match is not a match.
 *
 * <p><b>{@link #GOOD} has a producer on one side only, and the missing side is authoring.</b> Regions
 * carry alignments as of F2.10 — {@link RegionSurveyor} names good and evil country from the biome
 * tags the mod ships — so a good region is generated and reachable. On the template side nothing
 * shipped declares good-aligned animals or plants: {@link com.dwarfcraft.sim.race.CivTemplate#evil}
 * is the only alignment flag a file can write, so a founder is evil or it is normal, and good country
 * earns nobody the override. That is one line in a JSON file and no lines here, which is what the
 * rule below being written whole was for.
 */
public enum RegionAlignment {
	/** Ordinary country. Never matches, so it never earns the override. */
	NORMAL,

	/** Good-aligned. Reachable on the region side, and on the founder side once a file can say it. */
	GOOD,

	/** Evil-aligned: the goblins' country, and the one alignment a shipped template can declare. */
	EVIL;

	/** Whether this is an alignment at all, rather than the absence of one. */
	public boolean aligned() {
		return this != NORMAL;
	}

	/**
	 * Whether a founder of {@code founder} earns the virgin-region override here.
	 *
	 * <p>Agreement <em>and</em> alignment: two normals agree and earn nothing, because DF's gate is
	 * on the region being good or evil before it is on the two matching.
	 */
	public boolean matches(RegionAlignment founder) {
		return aligned() && this == founder;
	}
}
