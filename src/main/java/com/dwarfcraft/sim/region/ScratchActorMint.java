package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.actor.ActorCategory;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.name.NameComposer;
import com.dwarfcraft.sim.quota.ActorDrafts;
import com.dwarfcraft.sim.quota.ActorMint;
import com.dwarfcraft.sim.race.Race;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.Objects;
import java.util.Optional;

/**
 * How a region being generated recruits an actor it is short of (§A6.3): the region-scope twin of
 * {@link com.dwarfcraft.sim.quota.LedgerActorMint}.
 *
 * <p><b>Nothing is minted here in the ledger's sense.</b> The person is drawn out of a site's
 * generated headcount and written into the worker's scratch buffer as a draft; they become a figure
 * only if the commit stage installs them (§S7.4), and the population debit that pays for them
 * happens there, against the pool this region is about to establish. That is the whole difference
 * between the two implementations, and the quota stage cannot tell which one it has — which is
 * §A1's rule holding at the one seam where the tiers genuinely differ.
 *
 * <p><b>An absence means the site is spent, not that something failed.</b> A settlement is bounded
 * (§S3.6) and a long history uses it up; the floor is a floor on what the world tries for, not a
 * promise it can always be met (§A6).
 *
 * <p><b>Who they turn out to be.</b> §A6.3 makes <em>where</em> an actor appears arbitrary and says
 * nothing about who they are, so nothing here is arbitrary that does not have to be: their race is
 * whoever the site actually holds, their name is composed in that people's own tongue (§S10.3), and
 * they are an adult, because a floor that filled itself with newborns would be a cast that cannot
 * act. Their profession is {@link ActorDrafts#UNEXPLAINED}: nobody took a workstation, and recording
 * one they did not take to satisfy §S3.2's shape would make the ledger say something untrue (§A6.4).
 */
final class ScratchActorMint implements ActorMint {
	/** The youngest and oldest an actor is when the world first needs them. */
	private static final int YOUNGEST = 20;
	private static final int OLDEST = 50;

	private final RegionScope scope;

	ScratchActorMint(RegionScope scope) {
		this.scope = Objects.requireNonNull(scope, "scope");
	}

	@Override
	public Optional<FigureId> recruit(ActorCategory category, SiteId site, int year,
			RandomSource random) {
		Objects.requireNonNull(category, "category");
		Objects.requireNonNull(site, "site");
		Objects.requireNonNull(random, "random");

		Optional<FigureDraft> recruited = scope.region().mintFrom(site, random,
				(id, race) -> describe(id, race, site, year, random));

		if (recruited.isEmpty()) {
			return Optional.empty();
		}

		FigureId id = recruited.get().id();

		// Without this they are on no list next year, the floor is short again, and the region grows
		// a population of people the world has no idea are its monsters (§A3).
		scope.recruited(id, category, year);
		return Optional.of(id);
	}

	/**
	 * A person old enough to be worth noticing, born whenever that makes them so.
	 *
	 * <p>The birth year runs off the end of recorded time in a young world — somebody thirty years
	 * old in year five was born before the world's records start — and that is left alone rather
	 * than clamped. Clamping would make every actor of a new world an infant, which is a worse lie
	 * than a date the chronicle does not cover, and §S7.1's pre-history dial is what decides how
	 * much of a life the record can see.
	 */
	private FigureDraft describe(FigureId id, Identifier race, SiteId site, int year,
			RandomSource random) {
		int age = YOUNGEST + random.nextInt(OLDEST - YOUNGEST);

		return FigureDraft.living(id, name(race, random), race, year - age, ActorDrafts.UNEXPLAINED,
				Optional.of(site), Optional.empty());
	}

	private Name name(Identifier race, RandomSource random) {
		RegionTables tables = scope.region().tables();
		Race people = tables.races().get(race).orElseThrow(() -> new IllegalStateException(
				"a site holds " + race + ", which is not a loaded people; the headcount and the "
						+ "race table were built from different worlds"));

		return NameComposer.person(tables.requireLexicon(), people.language(), random);
	}
}
