package com.dwarfcraft.sim.race;

import net.minecraft.util.RandomSource;

import java.util.Objects;
import java.util.Optional;

/**
 * DF's STANDARD adult band: adulthood up to the bottom of a people's death band (§59.7).
 *
 * <p>The age of somebody the world has just decided exists and has to be an ordinary grown member
 * of their people — a founder of a settlement, and a stranger promoted out of one afterwards. Both
 * are drawn across the whole band rather than at its bottom, so a settlement of ten is founded by
 * people of ten different ages and its first deaths are staggered rather than simultaneous.
 *
 * <p><b>The ceiling is strictly below the bottom of the death band</b>, so nobody is minted already
 * past the year age would have killed them (§A7.2) — a person who dies in the year they are named
 * is a record the ledger and the ageing pass would immediately disagree about.
 *
 * <p><b>Wider than a founding ruler's draw, which is deliberately not here.</b> A ruler is drawn in
 * the bottom third of the same band so that he outlives his own accession by a reign rather than by
 * a year (T4.1b); he has an office to outlive and these people do not.
 *
 * <p>A people that declares no lifespan (§A7.3) has no band, so its adults are drawn at adulthood
 * exactly: age never kills them and their relative ages therefore decide nothing.
 */
public final class AdultBand {
	private AdultBand() {
	}

	/** An age in {@code people}'s adult band, drawn from {@code random}. */
	public static int draw(Race people, RandomSource random) {
		Objects.requireNonNull(people, "people");
		Objects.requireNonNull(random, "random");

		int adult = people.adultAge();
		Optional<Race.Lifespan> band = people.lifespan();

		if (band.isEmpty()) {
			return adult;
		}

		return adult + random.nextInt(Math.max(1, band.get().min() - adult));
	}
}
