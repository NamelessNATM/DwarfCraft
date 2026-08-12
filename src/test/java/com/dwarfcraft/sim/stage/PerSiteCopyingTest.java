package com.dwarfcraft.sim.stage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.figure.DraftBook;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.work.CopyEvent;
import com.dwarfcraft.sim.work.Judge;
import com.dwarfcraft.sim.work.Library;
import com.dwarfcraft.sim.work.RegionLibrary;
import com.dwarfcraft.sim.work.Titles;
import com.dwarfcraft.sim.work.WrittenContent;
import com.dwarfcraft.sim.worklist.WorkListScope;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Copying in the generation clock (§2.4, §A4 stage 6), run through the shipped machine.
 *
 * <p>The claims are the ones §2.4 rests on: a place works toward two copies of what it knows and
 * stops there, a work reaches places that did not write it, and the number of copies is a fold over
 * the events rather than a count anybody kept. The last of those is why literature survives a
 * civilization — by the time one falls, the copies are already in several buildings.
 */
class PerSiteCopyingTest {
	private static final long SEED = 0x600D_B00C_5EEDL;

	private static final RegionPos HOME = new RegionPos(3, -2);
	private static final RegionId REGION = HOME.id(SEED);

	private static final Identifier DWARF = Identifier.fromNamespaceAndPath("dwarfcraft", "dwarf");
	private static final Identifier MASON = Identifier.withDefaultNamespace("mason");

	/** Long enough that everything anybody wants a copy of has one, so what stops it is the rule. */
	private static final int YEARS = 400;

	/**
	 * <b>The done criterion.</b> Every place worked toward two copies of every work it knows, and no
	 * place went past two. Nothing in the stage knows the number — it is the library's, and it is
	 * the only control on how much copying a century produces.
	 */
	@Test
	void noPlaceEverHoldsMoreThanTheCopiesItWants() {
		World world = new World();
		world.run(YEARS);

		assertFalse(world.library.works().isEmpty(), "four centuries produced no literature at all");
		assertFalse(world.library.copyEvents().isEmpty(), "four centuries copied nothing at all");

		for (SiteId site : world.sites) {
			for (WrittenContent work : world.library.works()) {
				assertTrue(world.library.copies(work.id(), site) <= Library.DESIRED_COPIES,
					site.display() + " holds " + world.library.copies(work.id(), site) + " copies of "
							+ work.id().display() + ", wanting " + Library.DESIRED_COPIES);
			}
		}

		// And it is a target rather than a ceiling nothing reaches: something got its second copy.
		assertTrue(world.library.works().stream()
				.anyMatch(work -> world.library.copies(work.id(), world.sites.getFirst())
						== Library.DESIRED_COPIES),
			"no place ever reached the count it wanted, so the target was never what stopped it");
	}

	/**
	 * <b>This is why literature survives collapse (§2.4).</b> A work ends up in buildings that did
	 * not write it, because a library that has heard of something it has no copy of wants one — no
	 * rule mentions collapse, and nothing models a courier.
	 */
	@Test
	void aWorkReachesPlacesThatDidNotWriteIt() {
		World world = new World();
		world.run(YEARS);

		Set<WorkId> travelled = new HashSet<>();

		for (Library.CompositionEvent composed : world.library.compositions()) {
			for (SiteId site : world.sites) {
				// Through what the place holds rather than through the count, because "a library
				// stores ids" (§2.4) is the half of this that a physical shelf is derived from.
				if (!site.equals(composed.site()) && world.library.held(site).contains(composed.work())) {
					travelled.add(composed.work());
				}
			}
		}

		assertFalse(travelled.isEmpty(),
			"four centuries of copying left every work in the building it was written in");
	}

	/**
	 * The count is a query (§2.1). Asserted from two directions — folded over the log, and summed
	 * over what the places actually hold — because a stored count would satisfy neither on its own
	 * and both are what a stored count would eventually disagree with.
	 */
	@Test
	void theCopyCountIsAFoldOverTheEventsAndOverTheShelves() {
		World world = new World();
		world.run(YEARS);

		for (WrittenContent work : world.library.works()) {
			long fromEvents = world.library.copyEvents().stream()
					.filter(event -> event.work().equals(work.id()))
					.count();

			int onShelves = 0;

			for (SiteId site : world.sites) {
				onShelves += world.library.copies(work.id(), site);
			}

			assertEquals(fromEvents + 1, world.library.copies(work.id()),
				work.id().display() + " has a copy count the events do not support");
			assertEquals(world.library.copies(work.id()), onShelves,
				work.id().display() + " has copies the places holding it do not account for");
		}
	}

	/**
	 * Copying mints no content record (§2.1): four centuries of it leave exactly as many works as
	 * there were acts of composition, so every copy points at a record that already existed.
	 */
	@Test
	void copyingNeverMintsAWork() {
		World world = new World();
		world.run(YEARS);

		assertEquals(world.library.compositions().size(), world.library.works().size(),
			"a work exists that nobody composed; copying minted a record");

		// And every event names one of them rather than a work of its own.
		for (CopyEvent event : world.library.copyEvents()) {
			assertTrue(world.library.copies(event.work()) > 1,
				event + " copies something the library does not hold a record of");

			assertTrue(event.scribe().isEmpty(),
				event + " names a scribe; a generation pass has a place and not a person (§2.4)");
		}
	}

	/** A world of one region and two settlements, so a work has somewhere else to get to. */
	private static final class World {
		private final DraftBook people = new DraftBook();
		private final RegionLibrary library;

		private final List<SiteId> sites = List.of(SiteId.of(REGION, 0), SiteId.of(REGION, 1));

		private long nextWork;

		private World() {
			this.library = new RegionLibrary(() -> Optional.of(WorkId.of(REGION, nextWork++)),
					Titles.untitled(), Judge.rolled());

			for (int i = 0; i < 12; i++) {
				people.add(FigureDraft.living(FigureId.of(REGION, i), name(i), DWARF, -20 - i, MASON,
						Optional.of(sites.get(i % sites.size())), Optional.empty()));
			}
		}

		private void run(int years) {
			StageMachine machine = AnnualCycle.machine();

			try (RandomScope root = RandomScope.root(SEED, "region:3,-2")) {
				for (int year = 1; year <= years; year++) {
					try (RandomScope yearStream = root.push("year:" + year)) {
						machine.runYear(scope(), year, yearStream);
					}
				}
			}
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
					return ActorRoster.EMPTY;
				}

				@Override
				public FigureBook book() {
					return people;
				}

				@Override
				public Relations relations() {
					return Relations.none();
				}

				@Override
				public Library library() {
					return library;
				}
			};
		}

		private static Name name(int ordinal) {
			return new Name(Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish"),
					Identifier.fromNamespaceAndPath("dwarfcraft", "person"),
					List.of(new Name.Part(Identifier.fromNamespaceAndPath("dwarfcraft",
							"concept_" + ordinal),
							Identifier.fromNamespaceAndPath("dwarfcraft", "noun"))));
		}
	}
}
