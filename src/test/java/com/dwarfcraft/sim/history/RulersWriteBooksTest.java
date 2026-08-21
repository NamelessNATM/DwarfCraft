package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.LedgerBook;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.harness.ForbiddenRegionStorage;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.sizing.CivilizationCount;
import com.dwarfcraft.sim.skeleton.CivilizedExtent;
import com.dwarfcraft.sim.stage.AnnualCycle;
import com.dwarfcraft.sim.stage.StageMachine;
import com.dwarfcraft.sim.worklist.WorkListKeys;
import com.dwarfcraft.sim.worklist.WorkListScope;
import com.dwarfcraft.sim.work.CopyEvent;
import com.dwarfcraft.sim.work.Library;
import com.dwarfcraft.sim.work.Library.CompositionEvent;
import com.dwarfcraft.sim.work.WrittenContent;
import com.dwarfcraft.sim.ethics.ShippedRegistries;

import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * T4.1e: rulers are authors, decided here rather than left to an early return somewhere else.
 *
 * <p>T4.1b handed the world tier a book so that its kings could age and die (§A7). Every producer
 * that reads a book woke with it, and the {@code scribe} list reads one — so the world tier's list
 * of people who could write something now names every founding ruler. Only the aging pass actually
 * ran, because composition returns at its own door for a scope with no sites and no library, and
 * that gate is site-shaped: it says nothing about who was on the list, and it disappears the day the
 * world tier declares either source.
 *
 * <p><b>So the question is answered rather than deferred: they are authors.</b> §2.4 bounds
 * authorship by a scholarly profession and a domain-matched knowledge test and never by rank, DF's
 * own rulers write books, and a "not a king" check on this list would be a hardcoded exception
 * standing in for §2.9's gate — one that would also strike a resident scholar off the list for
 * having been crowned.
 *
 * <p><b>What that costs is a fact about the world tier's membership and is measured here</b>
 * ({@link #everySheetTheWorldTierWouldWriteOnIsRoyal()}): at that tier the only living people are
 * rulers, so a world scope that composed at all would produce a literature written entirely by
 * kings. §2.9's eligibility gate is what fixes that, by refusing most kings for the same reason it
 * refuses most farmers — not a rank check, which would only hide it.
 */
class RulersWriteBooksTest {
	private static final long SEED = 0x4C10_0005L;

	private static final RegionTables TABLES = RegionTables.of(
			ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());

	private static final CivTemplates TEMPLATES = ShippedCivTemplates.load();

	private static final Races PEOPLES = ShippedRaces.load();

	/** A place to write, for the scope that has none. Any id: nothing here resolves one. */
	private static final SiteId SOMEWHERE = SiteId.of(RegionId.of(SEED, 0, 0), 0);

	/**
	 * <b>The world tier's scribe list is its kings, and that is the shipped producer's answer over
	 * the shipped scope.</b> Not a claim about what a list ought to contain — the list is built here
	 * the way the build phase builds it, through the registry, over the scope a founding runs.
	 */
	@Test
	void theWorldTiersScribesAreItsRulers() {
		World world = found();
		WorkListScope scope = world.scope();

		Set<FigureId> scribes = new LinkedHashSet<>(scribes(scope, CivFounding.FOUNDING_YEAR));

		assertFalse(world.rulers.isEmpty(), "the founding seated nobody, so nothing below is measured");
		assertEquals(world.rulers, scribes,
			"the world tier's scribe list is no longer exactly its living rulers. If a gate was "
					+ "added, it belongs at the eligibility gate §2.9 owes and not at an office "
					+ "check (T4.1e)");
	}

	/**
	 * <b>And nothing but the absent sources keeps them from writing.</b> The same scope with a site
	 * and a library in it — nothing else changed, no list rebuilt by hand — and the shipped machine
	 * offers the composer a king within a few years.
	 *
	 * <p>This is the assertion the decision is worth making: the composer being asked is what the
	 * site early return is standing in front of today, so anyone who wants kings kept out has to add
	 * a gate rather than rely on this staying quiet.
	 */
	@Test
	void aWorldScopeWithSomewhereToWriteHandsAKingThePen() {
		World world = found();
		RecordingLibrary library = new RecordingLibrary();

		runYears(withSomewhereToWrite(world.scope(), library), 40);

		assertFalse(library.asked.isEmpty(),
			"the composer was never offered anyone, so this scope is gated by something other than "
					+ "its missing sites and the rest of this test measures nothing");

		assertTrue(world.rulers.containsAll(library.asked),
			"the composer was offered somebody who is not a founding ruler; the world tier's book "
					+ "holds people it did not mint");
	}

	/**
	 * <b>The measurement, written down because it looks like a decision and is not one.</b> Every
	 * author a world scope can offer is a ruler, because rulers are all it holds — so its literature
	 * would be royal end to end. The number is asserted rather than described so that the day §S3.5
	 * gives the world tier ordinary people, this test fails and says why.
	 */
	@Test
	void everySheetTheWorldTierWouldWriteOnIsRoyal() {
		World world = found();
		WorkListScope scope = world.scope();

		List<FigureId> scribes = scribes(scope, CivFounding.FOUNDING_YEAR);
		long royal = scribes.stream().filter(world.rulers::contains).count();

		assertEquals(scribes.size(), royal,
			"the world tier now holds an author who rules nothing. That is the good outcome and not "
					+ "a failure — re-read whether §2.9's eligibility gate landed with it (T4.1e)");
	}

	// ---- fixtures ----

	/** A founded world, committed to a ledger and a chronicle: what the world tier steps. */
	private record World(Set<FigureId> rulers, FigureLedger ledger, Chronicle chronicle) {
		WorkListScope scope() {
			FigureBook book = new LedgerBook(() -> chronicle.state().everyRosterFigure(), ledger);
			return PreHistory.worldScope(chronicle, ActorRoster.EMPTY, book, PEOPLES);
		}
	}

	private static World found() {
		FigureLedger ledger = new FigureLedger(new FigureLedgerData(), new TombstoneLedgerData(),
				ForbiddenRegionStorage.INSTANCE);
		Chronicle chronicle = Chronicle.inMemory(WorldHistory.EMPTY);
		Set<FigureId> rulers = new LinkedHashSet<>();

		for (CivFounder.Founding founding : place()) {
			// The real commit, minus the two stores that need a server — the same subset
			// RulersDieOfAgeTest installs.
			ledger.mint(founding.minting());
			chronicle.record(founding.civilization());
			chronicle.record(founding.reign());
			chronicle.record(founding.office());
			rulers.add(founding.ruler().id());
		}

		return new World(rulers, ledger, chronicle);
	}

	private static List<CivFounder.Founding> place() {
		try (RandomScope attempts = RandomScope.root(SEED, "founding");
				RandomScope stream = attempts.push("attempt:0")) {
			return CivFounding.place(SEED, 0, CivilizationCount.CAP, TABLES, TEMPLATES,
					ShippedRegistries.values(), extent(4), stream).placement().founded();
		}
	}

	/** The list the build phase would build, built the way it builds it. */
	private static List<FigureId> scribes(WorkListScope scope, int year) {
		return AnnualCycle.registry()
				.rebuild(scope, year, List.of(WorkListKeys.SCRIBE))
				.get(WorkListKeys.SCRIBE)
				.members();
	}

	/**
	 * The same scope with one site and a library in it, and nothing else touched. What the world
	 * tier becomes the day it owns a settlement (§S3.5).
	 */
	private static WorkListScope withSomewhereToWrite(WorkListScope scope, Library library) {
		return new WorkListScope() {
			@Override
			public String name() {
				return scope.name();
			}

			@Override
			public Collection<FigureId> figures() {
				return scope.figures();
			}

			@Override
			public Collection<SiteId> sites() {
				return List.of(SOMEWHERE);
			}

			@Override
			public FigureBook book() {
				return scope.book();
			}

			@Override
			public Races races() {
				return scope.races();
			}

			@Override
			public ActorRoster actors() {
				return scope.actors();
			}

			@Override
			public Chronicle history() {
				return scope.history();
			}

			@Override
			public Library library() {
				return library;
			}
		};
	}

	private static void runYears(WorkListScope scope, int years) {
		StageMachine machine = AnnualCycle.machine();

		try (RandomScope world = RandomScope.root(SEED, "global")) {
			for (int year = CivFounding.FOUNDING_YEAR; year <= years; year++) {
				PreHistory.runYear(machine, scope, year, world);
			}
		}
	}

	private static CivilizedExtent extent(int radius) {
		Set<RegionPos> regions = new HashSet<>();

		for (int x = -radius; x <= radius; x++) {
			for (int z = -radius; z <= radius; z++) {
				regions.add(new RegionPos(x, z));
			}
		}

		return new CivilizedExtent(radius, regions);
	}

	/**
	 * A library that writes nothing and remembers who it was asked about. Composing for real needs a
	 * form registry, a judge and a titler, and none of them decide the question here: what is being
	 * measured is whether the stage offers a king the pen, which is the call itself.
	 */
	private static final class RecordingLibrary implements Library {
		private final List<FigureId> asked = new ArrayList<>();

		@Override
		public Collection<WorkId> held(SiteId site) {
			return List.of();
		}

		@Override
		public Optional<WorkId> wanted(SiteId site, RandomSource random) {
			return Optional.empty();
		}

		@Override
		public Optional<WrittenContent> compose(FigureId author, int practice, SiteId site, int year,
				RandomSource random) {
			asked.add(author);
			return Optional.empty();
		}

		@Override
		public void copy(WorkId work, SiteId site, int year) {
			throw new IllegalStateException("nothing here has anything to copy");
		}

		@Override
		public List<WrittenContent> works() {
			return List.of();
		}

		@Override
		public List<CompositionEvent> compositions() {
			return List.of();
		}

		@Override
		public int copies(WorkId work) {
			return 0;
		}

		@Override
		public int copies(WorkId work, SiteId site) {
			return 0;
		}

		@Override
		public List<CopyEvent> copyEvents() {
			return List.of();
		}
	}
}
