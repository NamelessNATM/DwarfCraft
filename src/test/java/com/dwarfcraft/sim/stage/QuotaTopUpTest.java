package com.dwarfcraft.sim.stage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorCategories;
import com.dwarfcraft.sim.actor.ActorCategory;
import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.quota.ActorMint;
import com.dwarfcraft.sim.quota.ActorQuota;
import com.dwarfcraft.sim.quota.Quotas;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.worklist.WorkListScope;

import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * §A6: a floor of actors is guaranteed; the population is not managed.
 */
class QuotaTopUpTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, 3, -2);

	private static final List<SiteId> SITES = List.of(SiteId.of(REGION, 0), SiteId.of(REGION, 1),
			SiteId.of(REGION, 2), SiteId.of(REGION, 3));

	/** Predators sit at full floor from year one (§A6.2). */
	@Test
	void anEmptyRegionIsFilledToItsPredatorFloorInTheFirstYear() {
		Recruiter recruiter = new Recruiter();

		run(recruiter, ActorRoster.EMPTY, 1);

		assertEquals(Quotas.BEASTS.floor(), recruiter.count(ActorCategories.BEAST),
			"a young world is dangerous and its predators do not ramp (§A6.2)");
	}

	/** And heroes do not: a world earns its legends over {@link ActorQuota#HERO_RAMP} years. */
	@Test
	void heroesRampWithTheAgeOfTheWorld() {
		assertEquals(0, heroesRecruitedIn(0));
		assertEquals(0, heroesRecruitedIn(1), "year one has no history to have produced a hero");
		assertEquals(Quotas.HEROES.floor() / 2, heroesRecruitedIn(ActorQuota.HERO_RAMP / 2));
		assertEquals(Quotas.HEROES.floor(), heroesRecruitedIn(ActorQuota.HERO_RAMP));
		assertEquals(Quotas.HEROES.floor(), heroesRecruitedIn(ActorQuota.HERO_RAMP * 3),
			"the ramp is a clamp, not a curve that keeps climbing");
	}

	/**
	 * §A2 reaches the floor too: a region catching up at year 40 is held to a year-40 quota. Filling
	 * it to the present's would hand the deep past a cast only a long history should have earned.
	 */
	@Test
	void aRegionCatchingUpIsHeldToTheFloorOfTheYearItIsIn() {
		assertTrue(heroesRecruitedIn(40) < heroesRecruitedIn(300));
	}

	/** The floor is a floor: a region above it is left alone, and nobody is ever removed. */
	@Test
	void aRegionAboveItsFloorIsLeftAlone() {
		ActorRoster crowded = ActorRoster.EMPTY;

		for (int ordinal = 0; ordinal < Quotas.BEASTS.floor() * 3; ordinal++) {
			crowded = crowded.with(FigureId.of(REGION, ordinal), ActorCategories.BEAST, 1);
		}

		Recruiter recruiter = new Recruiter();
		WorkListScope scope = run(recruiter, crowded, 300);

		assertEquals(0, recruiter.count(ActorCategories.BEAST));

		// Counted in beasts, not in the whole roster: the same pass legitimately recruited heroes,
		// which this region was short of. A floor is per category.
		assertEquals(Quotas.BEASTS.floor() * 3, standings(scope.actors(), ActorCategories.BEAST),
			"the top-up culled somebody; §A6 is a floor and nothing above it is a problem");
	}

	/** Only the shortfall is minted, not the whole floor again. */
	@Test
	void onlyTheShortfallIsRecruited() {
		ActorRoster oneBeast = ActorRoster.EMPTY.with(FigureId.of(REGION, 0), ActorCategories.BEAST, 1);

		Recruiter recruiter = new Recruiter();
		run(recruiter, oneBeast, 1);

		assertEquals(Quotas.BEASTS.floor() - 1, recruiter.count(ActorCategories.BEAST));
	}

	/** §A6.3: placement is random, not the most plausible site by any criterion. */
	@Test
	void actorsArePlacedAtRandomSites() {
		Set<SiteId> used = new java.util.HashSet<>();

		for (int year = 1; year <= 40; year++) {
			Recruiter recruiter = new Recruiter();
			run(recruiter, ActorRoster.EMPTY, year);
			used.addAll(recruiter.sites);
		}

		assertEquals(Set.copyOf(SITES), used,
			"placement is not reaching every site; it is picking by some criterion rather than at "
					+ "random (§A6.3)");
	}

	/** Deterministic, like everything else the pass does: the same year places identically. */
	@Test
	void placementIsReproducible() {
		Recruiter once = new Recruiter();
		Recruiter again = new Recruiter();

		run(once, ActorRoster.EMPTY, 300);
		run(again, ActorRoster.EMPTY, 300);

		assertEquals(once.sites, again.sites);
	}

	/** A region with nowhere to put anybody recruits nobody, rather than failing. */
	@Test
	void aRegionWithNoSitesRecruitsNobody() {
		Recruiter recruiter = new Recruiter();

		assertEquals(300,
			runOver(machine(), scopeWith(recruiter, ActorRoster.EMPTY, List.of()), 300).year());

		assertEquals(0, recruiter.sites.size(),
			"an actor was placed in a region that has nowhere to put one (§A6)");
	}

	/**
	 * An exhausted site is an ordinary outcome, not an error: the floor is what the world tries for,
	 * and a region with nobody left to spare stays short until a year when it is not.
	 */
	@Test
	void aSiteThatCannotSupplyAnybodyLeavesTheFloorShort() {
		Recruiter empty = new Recruiter();
		empty.supply = false;

		runOver(machine(), scopeWith(empty, ActorRoster.EMPTY, SITES), 300);

		assertEquals(0, empty.recruited.size());
	}

	/** A scope wired without a recruiter answers the same way, and the pass still completes. */
	@Test
	void aScopeThatCannotRecruitStillRunsItsYear() {
		WorkListScope scope = WorkListScope.of("region:3,-2", List.of(), SITES, ActorRoster.EMPTY);

		assertEquals(300, runOver(machine(), scope, 300).year());
	}

	/**
	 * The loop closes (§A3): an actor recruited this year is on next year's list, because the
	 * recruiter recorded their standing and the list is rebuilt from it.
	 */
	@Test
	void anActorRecruitedThisYearIsCountedNextYear() {
		Recruiter recruiter = new Recruiter();
		ActorRoster roster = ActorRoster.EMPTY;

		roster = run(recruiter, roster, 1).actors();
		assertEquals(Quotas.BEASTS.floor(), recruiter.count(ActorCategories.BEAST));

		Recruiter second = new Recruiter();
		run(second, roster, 2);

		assertEquals(0, second.count(ActorCategories.BEAST),
			"last year's recruits were not counted, so the floor is topped up again every year");
	}

	/** Plotters have no floor: a conspirator is somebody a thing happened to (§A3). */
	@Test
	void plottersAreNotToppedUp() {
		Recruiter recruiter = new Recruiter();
		run(recruiter, ActorRoster.EMPTY, 300);

		assertEquals(0, recruiter.count(ActorCategories.PLOTTER));
	}

	/** Counting a quota on a list that holds somebody else would never close the shortfall. */
	@Test
	void aQuotaCountedOnTheWrongListIsRefused() {
		assertThrows(IllegalArgumentException.class, () -> QuotaTopUpStage.over(
			ActorQuota.fixed(ActorCategories.CIV_ACTOR, 3), Quotas.HEROES));
	}

	/** The floors themselves: predators fixed, heroes ramped, and nothing capped globally (§A6.1). */
	@Test
	void theShippedFloorsAreAFloorPerRegion() {
		assertFalse(Quotas.BEASTS.ramps());
		assertTrue(Quotas.HEROES.ramps());
		assertEquals(Quotas.BEASTS.floor(), Quotas.BEASTS.floorIn(1));
		assertEquals(Quotas.BEASTS.floor(), Quotas.BEASTS.floorIn(10_000));

		// Two regions, one machine, one year: neither knows the other exists, and both fill.
		Recruiter here = new Recruiter();
		Recruiter there = new Recruiter();

		runOver(machine(), scopeWith(here, ActorRoster.EMPTY, SITES), 300);
		runOver(machine(), scopeWith(there, ActorRoster.EMPTY, SITES), 300);

		assertEquals(here.recruited.size(), there.recruited.size());
		assertTrue(here.recruited.size() > 0, "neither region got a cast");
	}

	private static int heroesRecruitedIn(int year) {
		Recruiter recruiter = new Recruiter();
		run(recruiter, ActorRoster.EMPTY, year);
		return recruiter.count(ActorCategories.CIV_ACTOR);
	}

	private static WorkListScope run(Recruiter recruiter, ActorRoster roster, int year) {
		WorkListScope scope = scopeWith(recruiter, roster, SITES);
		runOver(machine(), scope, year);
		return scopeWith(recruiter, recruiter.rosterOver(roster, year), SITES);
	}

	private static StageMachine.PassReport runOver(StageMachine machine, WorkListScope scope, int year) {
		try (RandomScope root = RandomScope.root(SEED, scope.name());
				RandomScope yearStream = root.push("year:" + year)) {
			return machine.runYear(scope, year, yearStream);
		}
	}

	private static StageMachine machine() {
		return AnnualCycle.machine();
	}

	private static WorkListScope scopeWith(Recruiter recruiter, ActorRoster roster,
			List<SiteId> sites) {
		return new WorkListScope() {
			private final WorkListScope lists =
					WorkListScope.of("region:3,-2", figuresOf(roster), sites, roster);

			@Override
			public String name() {
				return lists.name();
			}

			@Override
			public Collection<FigureId> figures() {
				return lists.figures();
			}

			@Override
			public Collection<SiteId> sites() {
				return lists.sites();
			}

			@Override
			public ActorRoster actors() {
				return lists.actors();
			}

			@Override
			public ActorMint actorMint() {
				return recruiter;
			}
		};
	}

	/** How many figures in {@code roster} hold {@code category}. */
	private static long standings(ActorRoster roster, ActorCategory category) {
		return roster.standings().values().stream()
				.filter(standing -> standing.category().equals(category))
				.count();
	}

	private static List<FigureId> figuresOf(ActorRoster roster) {
		return List.copyOf(roster.standings().keySet());
	}

	/** An {@link ActorMint} that writes down who it was asked for and where, and mints nobody. */
	private static final class Recruiter implements ActorMint {
		private final List<SiteId> sites = new ArrayList<>();
		private final Map<ActorCategory, Integer> byCategory = new HashMap<>();
		private final List<FigureId> recruited = new ArrayList<>();

		private boolean supply = true;

		@Override
		public Optional<FigureId> recruit(ActorCategory category, SiteId site, int year,
				RandomSource random) {
			if (!supply) {
				return Optional.empty();
			}

			FigureId recruit = FigureId.of(REGION, 1_000 + recruited.size());
			sites.add(site);
			byCategory.merge(category, 1, Integer::sum);
			recruited.add(recruit);
			return Optional.of(recruit);
		}

		int count(ActorCategory category) {
			return byCategory.getOrDefault(category, 0);
		}

		/** The roster a real recruiter would have written: everybody it produced, in category. */
		ActorRoster rosterOver(ActorRoster roster, int year) {
			ActorRoster updated = roster;
			int index = 0;

			for (Map.Entry<ActorCategory, Integer> entry : byCategory.entrySet()) {
				for (int made = 0; made < entry.getValue(); made++) {
					updated = updated.with(recruited.get(index++), entry.getKey(), year);
				}
			}

			return updated;
		}
	}
}
