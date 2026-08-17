package com.dwarfcraft.sim.legends;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorCategories;
import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.ethics.CultureBook;
import com.dwarfcraft.sim.ethics.Cultures;
import com.dwarfcraft.sim.ethics.EthicLayer;
import com.dwarfcraft.sim.ethics.EthicShift;
import com.dwarfcraft.sim.ethics.EthicTier;
import com.dwarfcraft.sim.ethics.Ethics;
import com.dwarfcraft.sim.ethics.EthicsLoader;
import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.dwarfcraft.sim.figure.DeathCauses;
import com.dwarfcraft.sim.figure.Deeds;
import com.dwarfcraft.sim.figure.DraftBook;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.RelationBook;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.history.Civilization;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.quota.ActorMint;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.CatchUpSpan;
import com.dwarfcraft.sim.region.GeneratedRegion;
import com.dwarfcraft.sim.region.RegionCache;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionState;
import com.dwarfcraft.sim.region.RegionStateData;
import com.dwarfcraft.sim.stage.AnnualCycle;
import com.dwarfcraft.sim.stage.StageMachine;
import com.dwarfcraft.sim.text.TextSet;
import com.dwarfcraft.sim.title.Binding;
import com.dwarfcraft.sim.title.TitleTuple;
import com.dwarfcraft.sim.work.Forms;
import com.dwarfcraft.sim.work.Judge;
import com.dwarfcraft.sim.work.Library;
import com.dwarfcraft.sim.work.RegionLibrary;
import com.dwarfcraft.sim.worklist.WorkListScope;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * <b>A7's done criterion, and the first test that 0 figures is genuinely fixed.</b>
 *
 * <p>Three hundred years in one pass, through the shipped machine, with nothing stubbed but the
 * things §S10 and §S3 own — naming and who a recruited actor is. That pass is the <em>founding</em>
 * every civilized region runs at world creation (§S7.1), not a cold entry: §S7.2 withdrew
 * presence-generates-density, so a region nobody has walked into has already run these years. What
 * comes out has to be a world with history in it: books that were copied, people who knew each
 * other, and a culture that ended up believing something its civilization does not.
 *
 * <p>Everything here is deterministic. The streams are addressed by {@code (region, year, stage)},
 * so this is the same three centuries on every run and on every machine — the numbers asserted below
 * are what this world produces, not what it usually produces. The same addressing is what makes the
 * one lazy path left in a founded world work: a region evicted and walked back into fifty years
 * later runs 301..350 and draws exactly what those years drew in a world that never left (§S7.3).
 */
class ThreeCenturiesTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;

	private static final RegionPos HOME = new RegionPos(3, -2);
	private static final RegionId REGION = HOME.id(SEED);

	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);

	/** The founding: the years every civilized region runs at world creation (§S7.1). */
	private static final int FOUNDED = 300;

	/** How long the player is away. Years of play, not centuries of pre-history (§S7.3). */
	private static final int GAP = 50;

	private static final int PRESENT = FOUNDED + GAP;

	private static final CatchUpSpan FOUNDING = new CatchUpSpan(RegionState.FIRST_YEAR, FOUNDED);

	private static final Identifier DWARF = id("dwarf");
	private static final Identifier MASON = Identifier.withDefaultNamespace("mason");

	private static final EthicsLoader.Tables SHIPPED = ShippedRegistries.load();

	@Test
	void threeCenturiesOfCatchUpProduceALegendsRecord() {
		World world = new World();
		world.catchUp(FOUNDING);

		Legends legends = world.legends();

		assertFalse(legends.isEmpty(), "three hundred years produced no history at all");

		// Books somebody wanted a second copy of (§S9.3).
		assertFalse(legends.works().isEmpty(), "no work was ever copied; fame has no source");

		for (Legends.FamousWork work : legends.works()) {
			assertTrue(work.copies() > 1, work.id() + " is on the famous list at one copy");
		}

		// People who know each other (§A4 stage 8).
		assertFalse(legends.bonds().isEmpty(), "nobody in three centuries met anybody");
		assertTrue(legends.figuresWithRelationships().size() >= 2);

		// And at least one culture that has drifted from its civ baseline (§E3).
		assertFalse(legends.cultures().isEmpty(),
			"no culture drifted in three hundred years; the cultural tier is decorative");

		Legends.DriftedCulture culture = legends.cultures().getFirst();
		assertEquals(MOUNTAINHOME, culture.civ());
		assertTrue(culture.shifts() > 0);
		assertFalse(culture.layer().isEmpty());
	}

	/** The drifted culture disagrees with its civ: the layer is not a copy of the baseline (§E3). */
	@Test
	void aDriftedCultureHoldsAStanceItsCivilizationDoesNot() {
		World world = new World();
		world.catchUp(FOUNDING);

		EthicLayer baseline = world.baseline;
		EthicLayer drifted = world.cultures.layer(MOUNTAINHOME);

		assertFalse(drifted.isEmpty(), "the culture never moved");

		List<Identifier> disagreements = new ArrayList<>();

		for (EthicShift shift : world.cultures.shifts(MOUNTAINHOME)) {
			Identifier trigger = shift.trigger();
			Optional<Identifier> theirs = drifted.stance(trigger).map(stance -> stance.id());
			Optional<Identifier> civs = baseline.stance(trigger).map(stance -> stance.id());

			if (theirs.isPresent() && !theirs.equals(civs)) {
				disagreements.add(trigger);
			}
		}

		assertFalse(disagreements.isEmpty(),
			"the culture's every stance still matches the baseline it supposedly drifted from");
	}

	/** Deeds and deaths came out of the actor step, dated to the years they happened in (§A7.1). */
	@Test
	void heroesHaveDeedsAndBeastsWereSlain() {
		World world = new World();
		world.catchUp(FOUNDING);

		int deeds = 0;
		int slain = 0;

		for (FigureDraft draft : world.people.drafts()) {
			deeds += draft.deeds().count(Deeds.SLEW_BEAST);

			if (draft.deathCause().equals(Optional.of(DeathCauses.SLAIN))) {
				slain++;
			}
		}

		assertTrue(deeds > 0, "nobody in three centuries killed anything");
		assertEquals(deeds, slain, "every kill is one beast's death and one hero's deed");
	}

	/** Old age still runs underneath it all: the universal pass is not switched off by the rest. */
	@Test
	void peopleAlsoDiedOfOldAge() {
		World world = new World();
		world.catchUp(FOUNDING);

		long ofAge = world.people.drafts().stream()
				.filter(draft -> draft.deathCause().equals(Optional.of(DeathCauses.OLD_AGE)))
				.count();

		assertTrue(ofAge > 0, "in three hundred years nobody grew old");
	}

	/** §S7.7: the same region founded twice produces the identical history. */
	@Test
	void theCatchUpIsReproducible() {
		World once = new World();
		once.catchUp(FOUNDING);

		World again = new World();
		again.catchUp(FOUNDING);

		assertEquals(once.legends().toString(), again.legends().toString());
		assertEquals(once.people.drafts(), again.people.drafts());
		assertEquals(once.bonds.all(), again.bonds.all());
	}

	/**
	 * §S7.3: the one lazy path a founded world still has, and the only place this machine runs a
	 * span that does not start at the beginning.
	 *
	 * <p>Not "a shallow region against a deep one" — that was §S7.2's withdrawn rule, and under eager
	 * founding both regions ran the same three hundred years, which is what
	 * {@code RegionFoundingTest} pins. What is left to test is the gap: a region founded, evicted, and
	 * walked back into fifty years later runs 301..350 and <em>only</em> 301..350.
	 *
	 * <p>The span is asserted before the pass is handed it, because a span this test wrote down
	 * itself would be a span production never computes — which is how the old cold arm stayed green
	 * while guarding nothing. And what the gap pass lacks is characterised rather than counted: its
	 * record is dated wholly inside the years it owed and shares not one year with the founding in
	 * front of it. A re-entry that recomputed from a baseline of zero would be caught here by the
	 * dates, where a count of bonds would only have got smaller (§S6.4).
	 */
	@Test
	void aRegionWalkedBackIntoRunsTheYearsItWasAwayAndNoOthers() {
		World founded = new World();
		StageMachine.PassReport founding = founded.catchUp(FOUNDING);

		CatchUpSpan owed = owedAfterAGap(founding);

		assertEquals(new CatchUpSpan(FOUNDED, PRESENT), owed,
			"the re-entry was handed a span the eviction path would not have produced");

		World away = new World();
		StageMachine.PassReport reEntry = away.catchUp(owed);

		assertEquals(PRESENT, reEntry.year(), "the gap pass stopped short of the year the world is in");
		assertFalse(away.legends().isEmpty(), "fifty owed years produced no history at all");

		Set<Integer> gap = datedYears(away.legends());
		Set<Integer> preHistory = datedYears(founded.legends());

		// There is a drop set at all: the founding's record reaches back over years the gap pass has
		// no business holding, so the subset claim below is not satisfied by an empty founding.
		assertFalse(preHistory.isEmpty(), "the founding dated nothing to be missing from");

		for (int year : preHistory) {
			assertTrue(year <= FOUNDED, "the founding dated history to year " + year + ", past the "
					+ FOUNDING + " it ran");
		}

		// And what the gap pass holds is dated wholly inside the years it owed — so the drop set is
		// the three centuries in front of it, exactly and only. A re-entry that recomputed from a
		// baseline of zero would show up here as a bond dated to a founding year.
		assertFalse(gap.isEmpty(), "the gap pass dated nothing; there is nothing to place in time");

		for (int year : gap) {
			assertTrue(year > owed.fromYear() && year <= owed.toYear(),
				"the gap pass dated history to year " + year + ", outside the " + owed
						+ " it owed; a region re-entered after eviction ran years it did not owe");
		}
	}

	/**
	 * The span a re-entry is handed, produced the way a shipped world produces one (§S6.4).
	 *
	 * <p>The founding pass says how far it carried the region; that goes through install and eviction
	 * like any other write-back, and the span comes back off the persisted baseline rather than out of
	 * this test. Capacity one, so the filler region's install <em>is</em> the eviction — there is no
	 * {@code evict} to call, by design.
	 */
	private static CatchUpSpan owedAfterAGap(StageMachine.PassReport founding) {
		RegionStateData states = new RegionStateData();

		try (RegionCache cache = new RegionCache(states, 1)) {
			cache.install(founded(HOME, founding.year()));
			cache.install(founded(new RegionPos(99, 99), founding.year()));

			assertFalse(cache.isResident(HOME), "the region was never evicted, so there is no gap");

			return cache.catchUpSpan(HOME, PRESENT);
		}
	}

	/** The bookkeeping half of a founded region: no drafts, just how far its pass carried it. */
	private static GeneratedRegion founded(RegionPos pos, int simulatedTo) {
		return new GeneratedRegion(pos, pos.id(SEED), true, OptionalInt.of(simulatedTo),
			List.of(), List.of());
	}

	/** Every year the record places something in, which is the only handle it gives on when. */
	private static Set<Integer> datedYears(Legends legends) {
		Set<Integer> years = new LinkedHashSet<>();

		for (Legends.Bond bond : legends.bonds()) {
			years.add(bond.since());
		}

		return years;
	}

	/** And a year of it costs what §A7 says it costs: no stage walks everybody but the cheap one. */
	@Test
	void theWholeCatchUpRunsInOnePass() {
		World world = new World();
		StageMachine.PassReport last = world.catchUp(FOUNDING);

		assertEquals(FOUNDED, last.year());
		assertTrue(last.ran().contains("per_site"));
		assertTrue(last.ran().contains("actor_step"));
		assertTrue(last.ran().contains("aging_and_death"));
		assertNotEquals(0, world.people.size(), "the region caught up with nobody in it");
	}

	/**
	 * One region's three centuries, with the seams filled in.
	 *
	 * <p>What is real here: the machine, all eleven stages, the work-lists, the shuffle, the
	 * mortality curve, the quota floors, the copy counts, the relationship web and the ethics table.
	 * What is supplied: names and who a recruited actor is — §S10 and §S3.2 own those, and inventing
	 * them here would be inventing content rather than exercising the pass.
	 */
	private static final class World {
		private final DraftBook people = new DraftBook();
		private final RelationBook bonds = new RelationBook();
		private final RegionLibrary library;
		private final CultureBook cultures;
		private final EthicLayer baseline;

		private ActorRoster roster = ActorRoster.EMPTY;

		private final List<SiteId> sites = List.of(SiteId.of(REGION, 0), SiteId.of(REGION, 1),
				SiteId.of(REGION, 2));

		private long nextFigure;
		private long nextWork;
		private long nextEvent;

		private World() {
			Ethics ethics = SHIPPED.ethics();
			this.baseline = baselineOf(ethics);
			this.library = new RegionLibrary(
					() -> Optional.of(WorkId.of(REGION, nextWork++)),
					RegionLibrary.ObjectIds.none(),
					(form, about, year, random) -> bookTitle(random),
					Judge.rolled(), Forms.unlearned());
			this.cultures = new CultureBook(ethics, baseline,
					() -> Optional.of(EventId.of(REGION, nextEvent++)));
		}

		/**
		 * Runs the years {@code owed} covers, oldest first — the loop {@code AnnualPass} runs, with
		 * its baseline semantics: a span of 300..350 runs 301 through 350, because 300 is the year
		 * the region has already been simulated to.
		 *
		 * <p>The year's stream is named for the year and not for how many years in this pass is, so
		 * year 301 of a gap pass draws what year 301 of a world that never left drew.
		 */
		private StageMachine.PassReport catchUp(CatchUpSpan owed) {
			StageMachine machine = AnnualCycle.machine();
			StageMachine.PassReport report = null;

			try (RandomScope root = RandomScope.root(SEED, "region:3,-2")) {
				for (int year = owed.fromYear() + 1; year <= owed.toYear(); year++) {
					try (RandomScope yearStream = root.push("year:" + year)) {
						report = machine.runYear(scope(), year, yearStream);
					}
				}
			}

			return report;
		}

		private Legends legends() {
			return Legends.of(library, bonds, cultures, List.of(MOUNTAINHOME));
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
					return sites;
				}

				@Override
				public ActorRoster actors() {
					return roster;
				}

				@Override
				public FigureBook book() {
					return people;
				}

				@Override
				public Races races() {
					return TestRaces.PEOPLES;
				}

				@Override
				public Relations relations() {
					return bonds;
				}

				@Override
				public Library library() {
					return library;
				}

				@Override
				public Cultures cultures() {
					return cultures;
				}

				@Override
				public Chronicle history() {
					return Chronicle.inMemory(WorldHistory.EMPTY.with(
							Civilization.founded(MOUNTAINHOME, TestRaces.MOUNTAIN, TestRaces.DWARF,
									title(RandomSource.create(SEED)), new RegionPos(0, 0), 0)));
				}

				@Override
				public ActorMint actorMint() {
					return World.this::recruit;
				}
			};
		}

		/** The quota's recruiter: a person appears at the site, and the roster is told what they are. */
		private Optional<FigureId> recruit(com.dwarfcraft.sim.actor.ActorCategory category,
				SiteId site, int year, RandomSource random) {
			FigureId id = FigureId.of(REGION, nextFigure++);

			// Born some years before they are noticed, so the cast is not all newborns and the
			// mortality curve has somebody to act on.
			people.add(FigureDraft.living(id, title(random), DWARF, year - 20 - random.nextInt(30),
					MASON, Optional.of(site), Genome.EMPTY));

			roster = roster.with(id, category, year);
			return Optional.of(id);
		}

		private Optional<FigureId> anyLivingFigure(RandomSource random) {
			List<FigureBook.Life> living = new ArrayList<>(people.living());
			return living.isEmpty()
					? Optional.empty()
					: Optional.of(living.get(random.nextInt(living.size())).figure());
		}
	}

	/** A name of concepts, which is what §S10.1 says a name is. Rendered only where displayed. */
	/** What §2.2's pipeline hands back: the choices that made a title, never the text (§2.2). */
	private static Optional<TitleTuple> bookTitle(RandomSource random) {
		return Optional.of(new TitleTuple(id("book_art"), TextSet.keyOf("[NAME]"), Binding.FALLBACK,
				random.nextLong()));
	}

	private static Name title(RandomSource random) {
		return new Name(id("dwarvish"), id("work"),
				List.of(new Name.Part(id("concept_" + random.nextInt(64)), id("noun"))));
	}

	/** A complete civ baseline over the shipped table: every trigger has a stance (§E3). */
	private static EthicLayer baselineOf(Ethics ethics) {
		java.util.Map<Identifier, Identifier> stances = new java.util.LinkedHashMap<>();
		Identifier middle = ethics.continuum().get(ethics.continuum().size() / 2).id();

		for (Identifier trigger : ethics.triggers()) {
			stances.put(trigger, middle);
		}

		return EthicLayer.of(EthicTier.CIV, ethics, stances);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
