package com.dwarfcraft.sim.stage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.figure.DraftBook;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.work.CopyEvent;
import com.dwarfcraft.sim.work.Forms;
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
import java.util.stream.IntStream;

/**
 * Copying in the generation clock (§2.4, §A4 stage 6), run through the shipped machine.
 *
 * <p>The claims are the ones §2.4 rests on: a place's copying is bounded by its budget and by nothing
 * else, a work reaches places that did not write it, and the number of copies is a fold over the
 * events rather than a count anybody kept. The last of those is why literature survives a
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
	 * <b>The done criterion (D8b).</b> Nothing on this clock stops a place at a count. §2.4 gives the
	 * generation pass a budget over what the destination holds and no desired count at all — the
	 * per-work target is the live census's — so a place that already holds a work copies it again, and
	 * the only control on how much copying a century produces is how many attempts the budget bought.
	 *
	 * <p>Asserted past {@link Library#DESIRED_COPIES} specifically, because that is the number the
	 * refusal used to stop at: a shelf holding three of something is the old rule being gone rather
	 * than merely unexercised.
	 */
	@Test
	void nothingStopsAPlaceAtACountOfCopies() {
		World world = new World();
		world.run(YEARS);

		assertFalse(world.library.works().isEmpty(), "four centuries produced no literature at all");
		assertFalse(world.library.copyEvents().isEmpty(), "four centuries copied nothing at all");

		int deepest = 0;

		for (SiteId site : world.sites) {
			for (WrittenContent work : world.library.works()) {
				deepest = Math.max(deepest, world.library.copies(work.id(), site));
			}
		}

		assertTrue(deepest > Library.DESIRED_COPIES,
			"no place anywhere went past " + Library.DESIRED_COPIES + " copies of anything in four "
					+ "centuries (deepest shelf: " + deepest + "), which is where the refusal used to "
					+ "stop them; the live clock's desired count is back on the generation clock");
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

	/**
	 * <b>D8's done criterion, still red, and D8b is not what closes it.</b> The budget rule is in and
	 * it feeds back correctly — a place holding more titles gets more attempts. What is missing is a
	 * source: the set a place can draw from is what its own region wrote, so given four centuries every
	 * settlement in this harness ends up holding all of it and the sets converge instead of spreading.
	 *
	 * <p><b>The refusal was one flattener and it is gone (D8b), but it was not this one.</b> Taking it
	 * off moved the quantity that grows from titles known to books on the shelf; the sets still
	 * saturate, because a second copy of something already held is not a new title. <b>Do not re-point
	 * {@link Library#copyBudget} at {@link Library#volumes} to make this green.</b> DF's budget is over
	 * the deduped set too, and what makes it diverge there is a place acquiring titles held
	 * <em>elsewhere</em> — its libraries draw from other sites' collections. Ours has no site network
	 * to acquire from, so the budget reading volumes would only be this test's arithmetic bent to fit
	 * it, and a great library would then be one that owns four copies of one book.
	 *
	 * <p><b>And a real founding has one site per region</b>, so nothing travels there either: the
	 * literature census reports 115 places in 115 regions, collections equal to what each region
	 * composed, and no place empty. Copying raised the event count by 59% and moved no collection.
	 *
	 * <p>Closed by cross-site copying — a draw whose source is another place's collection rather than
	 * the region's list of everything ever written — at which point a place that reaches further holds
	 * more titles than one that does not, which is the divergence §2.4 describes.
	 */
	@Test
	void collectionSizesDiverge() {
		World world = new World(6, 36);
		world.run(YEARS);

		List<Integer> sizes = world.sites.stream()
				.map(site -> world.library.held(site).size())
				.sorted()
				.toList();

		int largest = sizes.getLast();
		int median = sizes.get(sizes.size() / 2);

		assertTrue(largest > 0, "no place holds anything, so there is nothing to diverge");

		fail("D8's spread is not observable while every place draws from the same regional list "
				+ "(§2.4): the sets saturate at everything the region wrote — largest " + largest
				+ ", median " + median + " of " + world.library.works().size() + " works. Closes with "
				+ "cross-site copying, not by re-pointing the budget at volumes.");
	}

	/** A world of one region and some settlements, so a work has somewhere else to get to. */
	private static final class World {
		private final DraftBook people = new DraftBook();
		private final RegionLibrary library;

		private final List<SiteId> sites;

		private long nextWork;
		private long nextObject;

		private World() {
			this(2, 12);
		}

		private World(int settlements, int figures) {
			this.sites = IntStream.range(0, settlements)
					.mapToObj(ordinal -> SiteId.of(REGION, ordinal))
					.toList();

			// Real ids rather than ObjectIds.none(): copying makes objects (Artifacts §8.1), and a
			// harness that named none of them would exercise the path a region with no object
			// register takes and would pass however copying was wired.
			this.library = new RegionLibrary(() -> Optional.of(WorkId.of(REGION, nextWork++)),
					() -> Optional.of(ArtifactId.of(REGION, nextObject++)),
					Titles.untitled(), Judge.rolled(), Forms.unlearned());

			for (int i = 0; i < figures; i++) {
				people.add(FigureDraft.living(FigureId.of(REGION, i), name(i), DWARF, -20 - i, MASON,
						Optional.of(sites.get(i % sites.size())), Genome.EMPTY));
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
				public Races races() {
					return TestRaces.PEOPLES;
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
