package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.sizing.CivDensity;
import com.dwarfcraft.sim.sizing.SizingConstants;
import com.dwarfcraft.sim.skeleton.Skeleton;

import net.minecraft.util.RandomSource;

import java.util.Objects;
import java.util.Optional;

/**
 * Founds the settlements a civilized region holds, before its history starts running (§S3.1,
 * §S7.1).
 *
 * <p><b>Once, not annually.</b> A region's places are decided when it is generated and the annual
 * cycle steps them; a stage that founded settlements every year would make a region's map a
 * function of how long its history is, and a region re-entered after eviction would grow a second
 * set of villages on top of the ones already committed. The pass owes years, not places.
 *
 * <p><b>The count is the density dial, and nothing else.</b>
 * {@link CivDensity#sitesPerCivilizedRegion()} is the number the sizing menu multiplies by to tell
 * the player how many settlements they are about to get, and this is the code that has to honour
 * it, or the menu is quietly lying (§S7.1b). A fractional expectation — Sparse promises half a site
 * per civilized region — is settled by a draw rather than rounded, so half a site per region means
 * half of them have one, not that every one of them has none.
 *
 * <p><b>The base is §S3.6 stated once.</b> A settlement can employ as many people as it has
 * workstations, so {@link SizingConstants#WORKSTATIONS_PER_SITE} is what a site is founded to hold,
 * and it is founded full: the people are already there when history starts, and everything the pass
 * records is a life drawn out of that headcount. Nothing puts anybody back — statistical births do
 * not exist yet — so this number is also the hard ceiling on how many figures a site can ever
 * produce, which is exactly the bound §S3.6 promises and the first thing to revisit when growth
 * lands.
 *
 * <p>Pure and thread-confined, like everything else a worker runs: a position, a seed, the immutable
 * Skeleton and the immutable {@link RegionTables} decide the whole result.
 */
public final class RegionSites {
	private RegionSites() {
	}

	/**
	 * Founds {@code region}'s settlements into its scratch buffer. Does nothing for a region outside
	 * the civilized extent, and nothing for a world whose packs ship no peoples to put in them.
	 */
	public static void found(RegionScratch region, Skeleton skeleton, RandomSource random) {
		Objects.requireNonNull(region, "region");
		Objects.requireNonNull(skeleton, "skeleton");
		Objects.requireNonNull(random, "random");

		if (!region.isCivilized() || !region.tables().populates()) {
			return;
		}

		int count = count(skeleton.shape().density(), random);

		for (int i = 0; i < count; i++) {
			// Peoples only: a wild race is a beast's body and not a village's headcount (§A6.5).
			Optional<Race> people = region.tables().races().randomPeople(random);

			if (people.isEmpty()) {
				// Guarded by populates() above; kept because a site with an empty population would
				// be a settlement nobody can be recruited out of, which reads as an exhausted region
				// rather than as the empty race table it is.
				return;
			}

			// One number, and it is both the headcount and the base: a site is born full and the
			// two halves of the pair are always equal at birth (§59.5).
			region.addSite(new SiteDraft(region.nextSiteId(), people.get().id(),
					SizingConstants.WORKSTATIONS_PER_SITE));
		}
	}

	/**
	 * How many settlements this region gets: the whole part of the density's expectation, plus the
	 * fraction as a coin. Over a world of many regions this averages to exactly what the sizing
	 * estimate predicted.
	 */
	private static int count(CivDensity density, RandomSource random) {
		double expected = density.sitesPerCivilizedRegion();
		int whole = (int) expected;

		return random.nextDouble() < expected - whole ? whole + 1 : whole;
	}
}
