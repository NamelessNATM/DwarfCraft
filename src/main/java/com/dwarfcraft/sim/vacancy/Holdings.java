package com.dwarfcraft.sim.vacancy;

import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.SiteId;

import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Optional;

/**
 * The places an entity could draw a stranger out of, as the residue cascade's third tier reads them
 * (§7.3).
 *
 * <p>{@link MintTier}'s draw is over this and nothing else, which is what makes the tier a walk of
 * one entity's own settlements rather than a search of the world for somewhere with people left in
 * it. The seam is to tier 3 what {@link com.dwarfcraft.sim.office.Roster} is to tier 2: the pass is
 * handed what the entity holds and cannot reach past it.
 *
 * <h2>It answers with the sites that cannot pay as well as the ones that can</h2>
 *
 * <p><b>Not a filter, and the tier would be a different mechanism if it were.</b> §7.3 draws one
 * site and abandons the seat if that site cannot pay — the absence of a retry is the whole point,
 * because it is what makes a fill a function of one draw rather than of site-list order. A seam that
 * answered with the payable sites only would make the drained site unreachable and turn every draw
 * into a guaranteed mint, which is the retry written one layer down where no test of the tier can
 * see it.
 *
 * <p>The order is the holder's own and has to be stable, for {@link com.dwarfcraft.sim.office.Roster}'s
 * reason: the draw is uniform over positions, so two runs of one world that enumerate an entity's
 * sites differently mint out of different settlements from the same seed, and §11's census is what
 * goes red with nothing to point at.
 *
 * <h2>The people is on this rather than beside it</h2>
 *
 * <p>Because the debit will not accept a race the site does not hold: {@code PopulationPoolData}
 * refuses a debit against a different people outright, so a site drawn from one source and a race
 * read from another is a thrown accounting error at the mint rather than a wrong answer. One seam
 * makes the pair known to be about a single place.
 *
 * <p>Satisfied in production by the population pool, which keeps a site's race tag past its last
 * resident on purpose — a settlement drained to nobody is still a settlement of whoever lived there.
 */
public interface Holdings {
	/**
	 * Every site {@code entity} holds, in a stable order — the ones that can pay a promotion and the
	 * ones that cannot alike.
	 *
	 * <p>An entity that holds none answers with an empty list, which is tier 3 answering with nobody
	 * and advancing to tier 4 (§7.5) rather than a failure.
	 */
	List<SiteId> of(EntityId entity);

	/**
	 * What people {@code site} is a settlement of — the race a promoted stranger is one of, and the
	 * race the debit is made against.
	 *
	 * <p>Absent for a place this scope cannot see, which is the same answer as a headcount of zero
	 * and reaches the same outcome: nobody here can be promoted.
	 */
	Optional<Identifier> peopleOf(SiteId site);

	/** A scope that holds no places. What a tier with no statistical layer answers, rather than null. */
	static Holdings none() {
		return new Holdings() {
			@Override
			public List<SiteId> of(EntityId entity) {
				return List.of();
			}

			@Override
			public Optional<Identifier> peopleOf(SiteId site) {
				return Optional.empty();
			}

			@Override
			public String toString() {
				return "Holdings.none()";
			}
		};
	}
}
