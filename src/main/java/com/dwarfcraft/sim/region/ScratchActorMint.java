package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.actor.ActorCategories;
import com.dwarfcraft.sim.actor.ActorCategory;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.gene.Genes;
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
 * <p><b>A beast is not drawn out of a settlement (§A6.5).</b> Its body comes out of the wilds:
 * no site, no headcount, no debit, and no home village on the record. Both branches in this class
 * are on the category rather than on anything about the person: where the world found them, and
 * what it calls them — a beast's name goes through the epithet layer (§S10.10) and a villager's does
 * not. The quota stage still cannot tell — it asks for an actor of a category and gets one.
 *
 * <p><b>An absence means the site is spent, not that something failed.</b> A settlement is bounded
 * (§S3.6) and a long history uses it up; the floor is a floor on what the world tries for, not a
 * promise it can always be met (§A6). The wilds are not bounded, so a beast is refused only by a
 * pack that ships no wild races at all.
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

		boolean beast = category.equals(ActorCategories.BEAST);

		// The whole of §A6.5, at the one place the two sources are told apart. A beast's body comes
		// out of the wilds and a hero's out of a village, and everything after this point — the id,
		// the name, the roster entry — is identical, because who they are was never the difference.
		Optional<FigureDraft> recruited = beast
				? scope.region().mintWild(random,
						(id, race) -> describe(id, race, Optional.empty(), year, true, random))
				: scope.region().mintFrom(site, random,
						(id, race) -> describe(id, race, Optional.of(site), year, false, random));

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
	private FigureDraft describe(FigureId id, Identifier race, Optional<SiteId> home, int year,
			boolean beast, RandomSource random) {
		int age = YOUNGEST + random.nextInt(OLDEST - YOUNGEST);
		Race people = people(race);

		// Founding stock (§D3): nobody here has recorded parents, so their genes are drawn across the
		// bands their people declares and stored on them. Not off the random source — the draw is a
		// function of their id, so the same person gets the same face however the roster was walked.
		RegionTables tables = scope.region().tables();

		// The second thing the category decides, and the only one that is about who they are: a
		// monster's name goes through §S10.10's epithet layer, which is what puts The Blessed Sword of
		// Legends in a chronicle otherwise full of Ironoaths. Beasts are the layer's one live
		// consumer (§S10.10) and this call is what makes it reachable.
		Name name = beast
				? NameComposer.beast(tables.requireLexicon(), people.language(), random)
				: NameComposer.person(tables.requireLexicon(), people.language(),
						tables.requireGrammar(), random);

		return FigureDraft.living(id, name, race, year - age, ActorDrafts.UNEXPLAINED, home,
				Genes.roll(id, people.traits()));
	}

	private Race people(Identifier race) {
		RegionTables tables = scope.region().tables();

		return tables.races().get(race).orElseThrow(() -> new IllegalStateException(
				"a site holds " + race + ", which is not a loaded people; the headcount and the "
						+ "race table were built from different worlds"));
	}
}
