package com.dwarfcraft.sim.ethics;

import com.dwarfcraft.sim.id.CivId;

import net.minecraft.util.RandomSource;

import java.util.List;
import java.util.Set;

/**
 * The cultural tier of the ethics chain (§E3), and the actor step's write surface for drifting it.
 *
 * <p>§E3 puts a sparse cultural layer between the civilization baseline and the personal override,
 * and says it "may drift from the baseline over time". This is where that over-time happens: a
 * culture that has never drifted has an empty layer and resolves to its civ's stance, and one that
 * has resolves to its own.
 *
 * <p><b>Current values, not spans</b> — deliberately, and in contrast to §A8. §E6 requires that a
 * figure minted in year 40 answer with their culture's <em>year-300</em> stance, because the chain
 * is assembled at the point of asking rather than flattened at mint. Dating the cultural layer
 * would produce the opposite behaviour and break the one rule §E6 is about. What is dated is the
 * shift log underneath it, so "when did they start believing that" is still answerable.
 *
 * <p>The stage decides only that a culture drifted this year. Which trigger moved and to what
 * stance is the implementation's, in the same division as every other seam the stages use.
 */
public interface Cultures {
	/** Which civilizations have a culture that has drifted at all. Nearly none, early on. */
	Set<CivId> drifted();

	/** The cultural layer for {@code civ} — empty for a culture that has never drifted (§E3). */
	EthicLayer layer(CivId civ);

	/** What has happened to this culture's conscience, dated, oldest first (§E5.2's shape). */
	List<EthicShift> shifts(CivId civ);

	/**
	 * Drifts {@code civ}'s culture in {@code year}: one trigger moves to a stance the culture did
	 * not hold before.
	 *
	 * @return whether anything actually moved — a culture that rolled its way back to the stance it
	 *         already held has not drifted, and recording that would inflate every count of how
	 *         changeable the world's cultures are
	 */
	boolean drift(CivId civ, int year, RandomSource random);

	/** A scope whose cultures never move. */
	static Cultures none() {
		return new Cultures() {
			@Override
			public Set<CivId> drifted() {
				return Set.of();
			}

			@Override
			public EthicLayer layer(CivId civ) {
				return EthicLayer.empty(EthicTier.CULTURE);
			}

			@Override
			public List<EthicShift> shifts(CivId civ) {
				return List.of();
			}

			@Override
			public boolean drift(CivId civ, int year, RandomSource random) {
				return false;
			}
		};
	}
}
