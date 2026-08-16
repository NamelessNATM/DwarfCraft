package com.dwarfcraft.sim.stage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.figure.DeathCauses;
import com.dwarfcraft.sim.figure.DraftBook;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.LinkKind;
import com.dwarfcraft.sim.figure.RelationBook;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.figure.Relationship;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.marriage.Betrothals;
import com.dwarfcraft.sim.marriage.MarriageBook;
import com.dwarfcraft.sim.marriage.SingleListProducer;
import com.dwarfcraft.sim.marriage.Suitor;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.worklist.WorkListScope;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Widowhood, run through the shipped machine (§3.4, C5).
 *
 * <p><b>The claim under test is one claim.</b> A marriage that ends is retyped rather than kept or
 * dropped, and the survivor goes back into the pool — which is what keeps two centuries from ending
 * in a settlement of widows nobody may marry. Everything below is that from a different side: the
 * row's shape, the pool's membership the following year, and a long run in which somebody actually
 * marries again.
 *
 * <p>Deaths are recorded directly where a specific year matters, because what is under test is the
 * conversion and not the lifespans. The long run does the opposite and touches nothing: it lets the
 * fixture's people die of age on the years {@link NaturalDeath} derives for them, because a
 * remarriage that only happens when a test kills somebody on cue is not evidence of a world that
 * recovers on its own.
 */
class WidowhoodStageTest {
	private static final long SEED = 0x0BE7_0BAD_5EEDL;

	private static final RegionPos HOME = new RegionPos(3, -2);
	private static final RegionId REGION = HOME.id(SEED);

	private static final Identifier DWARF = TestRaces.DWARF;
	private static final Identifier MASON = Identifier.withDefaultNamespace("mason");

	/**
	 * Eight, because a proposal is per site per year (§3.1): one settlement of a hundred people makes
	 * a marriage about as often as one settlement of ten, and the long run below needs the two
	 * centuries to contain enough marriages to have some of them end.
	 */
	private static final List<SiteId> SITES = List.of(
			SiteId.of(REGION, 0), SiteId.of(REGION, 1), SiteId.of(REGION, 2), SiteId.of(REGION, 3),
			SiteId.of(REGION, 4), SiteId.of(REGION, 5), SiteId.of(REGION, 6), SiteId.of(REGION, 7));

	private static final Races PEOPLES = TestRaces.PEOPLES;

	/** The settled fixture: sixteen adults of one age, in one settlement. */
	private static final int BORN = -30;
	private static final int VILLAGERS = 16;

	/** The generational fixture: eight people born every ten years, for two centuries of them. */
	private static final int COHORT = 8;
	private static final int COHORT_YEARS = 10;
	private static final int COHORTS = 20;

	private static final int MARRIED = 40;
	private static final int WIDOWED = 60;

	/**
	 * <b>The marriage is retyped, not deleted and not left standing.</b> One row for the pair after
	 * the death, under the deceased-spouse kind, still dated to the year they married. That is the
	 * whole decision C5 had to make: everything downstream that reads descent reads one row per
	 * marriage whose kind says whether it is still one.
	 */
	@Test
	void aDeathRetypesTheMarriageAndKeepsTheYearItBegan() {
		World world = World.settled();
		FigureId widow = world.villager(0);
		FigureId died = world.villager(1);

		world.marry(widow, died, MARRIED);
		world.people.recordDeath(died, WIDOWED, DeathCauses.OLD_AGE);

		world.runYear(WIDOWED);

		assertEquals(List.of(), world.spousesOf(widow), "the dead are still married");
		assertEquals(List.of(died), world.formerSpousesOf(widow));
		assertEquals(1, world.rowsBetween(widow, died),
			"the pair holds more than one row for one marriage, so two readers can disagree about it");
		assertEquals(MARRIED, world.marriedIn(widow, died),
			"the conversion overwrote the year they married with something else");
	}

	/**
	 * <b>And the survivor is drawn again</b> — the reason the conversion is worth doing at all.
	 * Asserted from both sides of the death, because "the widow is in the pool" also passes in a
	 * build where nothing ever removed her.
	 *
	 * <p>Next year and not this one. The {@code single} list is built in the build phase (§A3), before
	 * anybody in the year has died, so the year somebody was widowed is not a year they were also
	 * available — which is the honest answer rather than a rounding of it.
	 */
	@Test
	void theSurvivorIsBackInThePoolTheFollowingYear() {
		World world = World.settled();
		FigureId widow = world.villager(0);
		FigureId died = world.villager(1);

		world.marry(widow, died, MARRIED);

		assertFalse(world.pool(WIDOWED).contains(widow), "a married figure is in the singles pool");

		world.people.recordDeath(died, WIDOWED, DeathCauses.OLD_AGE);
		world.runYear(WIDOWED);

		assertFalse(world.pool(WIDOWED + 1).contains(died), "the dead are in the singles pool");
		assertTrue(world.pool(WIDOWED + 1).contains(widow),
			"a widow is out of the pool for good, which is how two centuries end in nothing but widows");
	}

	/**
	 * <b>Both of them dying ends one marriage once.</b> The sweep reads the pair and not the person,
	 * so the second death finds nothing left to convert — and no second row appears for a couple who
	 * were only ever married to each other.
	 */
	@Test
	void bothOfThemDyingEndsTheMarriageOnce() {
		World world = World.settled();
		FigureId one = world.villager(0);
		FigureId other = world.villager(1);

		world.marry(one, other, MARRIED);
		world.people.recordDeath(one, WIDOWED, DeathCauses.OLD_AGE);
		world.people.recordDeath(other, WIDOWED, DeathCauses.OLD_AGE);

		world.runYear(WIDOWED);
		world.runYear(WIDOWED + 1);

		assertEquals(1, world.rowsBetween(one, other));
		assertEquals(List.of(other), world.formerSpousesOf(one));
	}

	/**
	 * <b>Only marriages are retyped.</b> The sweep filters on the kind before it looks at anybody's
	 * death, so a dead figure's friendships and parentage are untouched — a widowhood that swept every
	 * link of every dead figure would quietly be rewriting the record of who was whose mother.
	 */
	@Test
	void aDeadFiguresOtherLinksAreUntouched() {
		World world = World.settled();
		FigureId died = world.villager(0);
		FigureId friend = world.villager(1);
		FigureId child = world.villager(2);

		world.bonds.relate(died, LinkKind.FRIEND, friend, MARRIED);
		world.bonds.relate(child, LinkKind.MOTHER, died, BORN);
		world.people.recordDeath(died, WIDOWED, DeathCauses.OLD_AGE);

		world.runYear(WIDOWED);

		assertEquals(Set.of(LinkKind.FRIEND, LinkKind.MOTHER), world.kindsHeldBy(died));
	}

	/**
	 * <b>A widow marries again through the ordinary proposal.</b> Nothing is staged but the death: the
	 * pool, the proposal, the year's wait and the gate are the shipped ones, and what this asserts is
	 * a spouse link dated after the marriage that ended. It is the whole return on the conversion —
	 * before C5 the survivor was out of the pool and this could not happen at any odds.
	 *
	 * <p>The widow is young, and that is the fixture doing its job rather than flattering the result.
	 * Age alone kills the old, so a widow made by the universal pass is old too, and §C2's tolerance —
	 * {@code max(10, younger age / 2)} — leaves somebody of 150 needing a partner within about a third
	 * of their age. Old widows therefore rarely remarry here, which is DF's answer and not a defect;
	 * asserting the mechanism on one is asserting the odds instead.
	 */
	@Test
	void aWidowMarriesAgainThroughTheOrdinaryProposal() {
		World world = World.settled();
		FigureId widow = world.villager(0);
		FigureId died = world.villager(1);

		world.marry(widow, died, MARRIED);
		world.people.recordDeath(died, WIDOWED, DeathCauses.OLD_AGE);

		for (int year = WIDOWED; year <= WIDOWED + 60; year++) {
			world.runYear(year);
		}

		List<Relationship> marriages = world.marriagesOf(widow);

		// Both kinds, and not "holds a live spouse": she is old, and sixty years is long enough for her
		// second husband to die too. A widow twice over is two marriages in the record, which is the
		// claim — the first draft of this test asked for a live spouse and failed on a run where the
		// mechanism had worked twice.
		assertEquals(2, marriages.size(),
			"sixty years of proposals never matched a widow who is in the pool");
		assertTrue(marriages.stream().anyMatch(marriage -> marriage.since() > WIDOWED),
			"the second marriage is dated before the first one ended");
		assertEquals(MARRIED, world.marriedIn(widow, died),
			"remarrying disturbed the record of the marriage that ended");
	}

	/**
	 * <b>Two centuries, and the pool is not a pool of widows</b> — the done criterion, on a fixture
	 * left alone to marry, age and die on its own numbers.
	 *
	 * <p>Three things together, because each alone passes in a build that is wrong in a different way.
	 * Marriages ended, so the sweep ran on real deaths rather than on none. Every widow still alive is
	 * in the year's pool, so widowhood is a return to it and not a removal from it — the shape that
	 * fails if the conversion appended a superseding row instead of rewriting, because
	 * {@code SingleListProducer} would still see a live spouse link. And the pool holds people who are
	 * not widows, which is what "not a pool of widows" says: two centuries of marriage and death leave
	 * a settlement still able to marry, and a run whose pool had degenerated into the permanently
	 * ineligible would fail here even with both other claims true.
	 *
	 * <p>Nothing here gives birth (§4 is unbuilt), so the fixture supplies a cohort every ten years.
	 * That is the population turnover births will provide, stated as a fixture rather than faked as a
	 * system: with one cohort and no other, everybody is the same age, dies inside twenty years of
	 * everybody else, and there is nobody left for a criterion about the pool to be about.
	 */
	@Test
	void twoCenturiesLeaveAPoolThatIsNotOnlyWidows() {
		World world = new World();

		for (int year = 1; year <= 200; year++) {
			world.arrivals(year);
			world.runYear(year);
		}

		Set<FigureId> widows = world.widows();
		Set<FigureId> pool = world.pool(201);

		assertFalse(widows.isEmpty(), "two centuries of marriages and deaths ended no marriage at all");
		assertTrue(pool.containsAll(widows),
			"a widow is out of the pool for good, which is how two centuries end in nothing but widows");

		Set<FigureId> notWidowed = new HashSet<>(pool);
		notWidowed.removeAll(widows);

		assertFalse(notWidowed.isEmpty(), "the pool is " + pool.size() + " people and every one of them "
				+ "is widowed; the settlement has nobody left it has not already buried a spouse of");
		assertTrue(world.marriagesMadeAfter(world.firstWidowing()) > 0,
			"no marriage was made after the first widowing, so the pool stopped producing them");
	}

	/**
	 * A world of one region and nowhere else to marry into, in two shapes: {@link #settled()} for the
	 * tests that stage a death in a known year, and {@link #arrivals} for the one that needs two
	 * centuries of people rather than two centuries of the same people.
	 */
	private static final class World {
		private final DraftBook people = new DraftBook();
		private final RelationBook bonds = new RelationBook();
		private final MarriageBook betrothals = new MarriageBook();

		/** The settlement the short tests use: one cohort of adults, all of an age. */
		private static World settled() {
			World world = new World();

			for (int ordinal = 0; ordinal < VILLAGERS; ordinal++) {
				// One settlement, so the pool the proposal draws from is the fixture itself.
				world.people.add(draft(ordinal, BORN, SITES.getFirst()));
			}

			return world;
		}

		/** The cohort born in {@code year}, if this is one of the years a cohort arrives. */
		private void arrivals(int year) {
			if (year < 1 || year > COHORTS * COHORT_YEARS || (year - 1) % COHORT_YEARS != 0) {
				return;
			}

			int cohort = (year - 1) / COHORT_YEARS;

			for (int index = 0; index < COHORT; index++) {
				int ordinal = cohort * COHORT + index;
				people.add(draft(ordinal, year, SITES.get(ordinal % SITES.size())));
			}
		}

		/** Everyone still alive who holds a marriage that ended. */
		private Set<FigureId> widows() {
			Set<FigureId> widows = new HashSet<>();

			for (Relationship ended : bondsOfKind(LinkKind.DECEASED_SPOUSE)) {
				for (FigureId party : List.of(ended.from(), ended.to())) {
					if (!people.isDead(party)) {
						widows.add(party);
					}
				}
			}

			return widows;
		}

		/** The earliest year a marriage in this world ended. */
		private int firstWidowing() {
			int first = Integer.MAX_VALUE;

			for (Relationship ended : bondsOfKind(LinkKind.DECEASED_SPOUSE)) {
				// The row keeps the year the marriage began, so the year it ended is the survivor's
				// spouse's death year — which is what this fixture reads it off.
				first = Math.min(first, people.draft(ended.from()).orElseThrow().deathYear()
						.orElse(people.draft(ended.to()).orElseThrow().deathYear().orElse(first)));
			}

			return first;
		}

		private long marriagesMadeAfter(int year) {
			return bonds.all().stream()
					.filter(bond -> bond.kind() == LinkKind.SPOUSE
							|| bond.kind() == LinkKind.DECEASED_SPOUSE)
					.filter(bond -> bond.since() > year)
					.count();
		}

		private void runYear(int year) {
			try (RandomScope root = RandomScope.root(SEED, "region:3,-2");
					RandomScope yearStream = root.push("year:" + year)) {
				AnnualCycle.machine().runYear(scope(), year, yearStream);
			}
		}

		private FigureId villager(int ordinal) {
			return FigureId.of(REGION, ordinal);
		}

		/**
		 * Marries the two directly. The proposal and the drain are C3's and C4's, and a widowhood test
		 * that waited for the odds to produce a couple would be testing them instead.
		 */
		private void marry(FigureId one, FigureId other, int year) {
			bonds.relate(one, LinkKind.SPOUSE, other, year);
		}

		/** This year's singles, asked of the producer the two marriage stages draw from. */
		private Set<FigureId> pool(int year) {
			Set<FigureId> single = new HashSet<>();

			for (Suitor suitor : SingleListProducer.INSTANCE.produce(scope(), year)) {
				single.add(suitor.life().figure());
			}

			return single;
		}

		private List<FigureId> spousesOf(FigureId figure) {
			return partiesTo(figure, LinkKind.SPOUSE);
		}

		private List<FigureId> formerSpousesOf(FigureId figure) {
			return partiesTo(figure, LinkKind.DECEASED_SPOUSE);
		}

		private List<FigureId> partiesTo(FigureId figure, LinkKind kind) {
			List<FigureId> found = new ArrayList<>();

			for (Relationship bond : bonds.of(figure)) {
				if (bond.kind() == kind) {
					found.add(bond.other(figure));
				}
			}

			return found;
		}

		private Set<LinkKind> kindsHeldBy(FigureId figure) {
			Set<LinkKind> kinds = new HashSet<>();

			for (Relationship bond : bonds.of(figure)) {
				kinds.add(bond.kind());
			}

			return kinds;
		}

		/** Every marriage {@code figure} holds, over and ongoing alike. */
		private List<Relationship> marriagesOf(FigureId figure) {
			return bonds.of(figure).stream()
					.filter(bond -> bond.kind() == LinkKind.SPOUSE
							|| bond.kind() == LinkKind.DECEASED_SPOUSE)
					.toList();
		}

		private int rowsBetween(FigureId one, FigureId other) {
			int rows = 0;

			for (Relationship bond : bonds.of(one)) {
				if (bond.involves(other)) {
					rows++;
				}
			}

			return rows;
		}

		private int marriedIn(FigureId one, FigureId other) {
			for (Relationship bond : bonds.of(one)) {
				if (bond.kind() == LinkKind.DECEASED_SPOUSE && bond.involves(other)) {
					return bond.since();
				}
			}

			throw new AssertionError(one.display() + " and " + other.display() + " hold no ended "
					+ "marriage");
		}

		private List<Relationship> bondsOfKind(LinkKind kind) {
			return bonds.all().stream().filter(bond -> bond.kind() == kind).toList();
		}

		private WorkListScope scope() {
			return new WorkListScope() {
				@Override
				public String name() {
					return "region:3,-2";
				}

				@Override
				public Collection<FigureId> figures() {
					return people.figures();
				}

				@Override
				public Collection<SiteId> sites() {
					return SITES;
				}

				@Override
				public ActorRoster actors() {
					return ActorRoster.EMPTY;
				}

				@Override
				public FigureBook book() {
					return people;
				}

				@Override
				public Races races() {
					return PEOPLES;
				}

				@Override
				public Relations relations() {
					return bonds;
				}

				@Override
				public Betrothals betrothals() {
					return betrothals;
				}
			};
		}
	}

	private static FigureDraft draft(int ordinal, int born, SiteId home) {
		return FigureDraft.living(FigureId.of(REGION, ordinal), name(ordinal), DWARF, born, MASON,
				Optional.of(home), Genome.EMPTY);
	}

	private static Name name(int ordinal) {
		return new Name(Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish"),
				Identifier.fromNamespaceAndPath("dwarfcraft", "person"),
				List.of(new Name.Part(Identifier.fromNamespaceAndPath("dwarfcraft",
						"concept_" + ordinal),
						Identifier.fromNamespaceAndPath("dwarfcraft", "noun"))));
	}
}
