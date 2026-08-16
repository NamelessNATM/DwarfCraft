package com.dwarfcraft.sim.stage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.figure.DraftBook;
import com.dwarfcraft.sim.figure.Deeds;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.work.Forms;
import com.dwarfcraft.sim.work.Judge;
import com.dwarfcraft.sim.work.Library;
import com.dwarfcraft.sim.work.RegionLibrary;
import com.dwarfcraft.sim.work.Titles;
import com.dwarfcraft.sim.work.Volumes;
import com.dwarfcraft.sim.work.WorkCarrier;
import com.dwarfcraft.sim.work.WrittenContent;
import com.dwarfcraft.sim.worklist.ScribeListProducer;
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
 * Composition, run through the shipped machine (§2.4).
 *
 * <p>Everything below goes through {@link AnnualCycle#machine()} rather than calling the stage
 * directly, because the claims worth making are about the machine as assembled: that who writes is
 * settled by the {@code scribe} list rather than by the stage, and that a work reaching the world
 * came out of the ordinary stage order. Driving the stage by hand would let both pass while the
 * cycle was wired wrong.
 */
class CompositionStageTest {
	private static final long SEED = 0x5EED_0C0FFEEL;

	private static final RegionPos HOME = new RegionPos(3, -2);
	private static final RegionId REGION = HOME.id(SEED);

	private static final Identifier DWARF = Identifier.fromNamespaceAndPath("dwarfcraft", "dwarf");
	private static final Identifier MASON = Identifier.withDefaultNamespace("mason");

	/** Long enough that a prolific author writes well past the three the old cap allowed. */
	private static final int YEARS = 400;

	/**
	 * <b>The done criterion.</b> A long-lived author writes as many works as the years give them:
	 * nothing counts what they have written in order to stop them (§2.4).
	 *
	 * <p>Asserted as a fourth work actually appearing rather than as the absence of a check. A
	 * scan proves no cap is written down ({@code AuthorshipIsNotCappedTest}); this proves the world
	 * behaves like one that has none, which a scan cannot see.
	 */
	@Test
	void anAuthorWritesPastWhatTheOldCapAllowed() {
		World world = new World();
		world.run(YEARS);

		assertFalse(world.library.works().isEmpty(), "four centuries produced no literature at all");

		assertTrue(world.everyone().stream()
				.anyMatch(scribe -> world.people.deeds(scribe).count(Deeds.COMPOSED_WORK) > 3),
			"nobody wrote a fourth work in four centuries, which is what a surviving cap looks "
					+ "like from outside");
	}

	/**
	 * And the {@code scribe} list is the living, with no term about anybody's works in it: an
	 * author who has written is on it exactly as long as an author who has not (§2.4).
	 */
	@Test
	void theScribeListIsEveryoneAlive() {
		World world = new World();

		// Short of the founding cast's own lifetimes, because the claim is about a living author
		// who has already written: a world run until everybody is dead asks the list nothing.
		int years = 60;
		world.run(years);

		Set<FigureId> scribes = Set.copyOf(ScribeListProducer.INSTANCE.produce(world.scope(), years));
		Set<FigureId> living = new HashSet<>();

		for (FigureBook.Life life : world.people.living()) {
			living.add(life.figure());
		}

		assertEquals(living, scribes, "the scribe list is not simply everyone alive");

		assertTrue(scribes.stream()
				.anyMatch(scribe -> world.people.deeds(scribe).count(Deeds.COMPOSED_WORK) > 0),
			"nobody on the list had written anything, so an author being kept on it was never "
					+ "tested");
	}

	/** Every work names who wrote it and when, as an event rather than as a field somewhere. */
	@Test
	void everyWorkLeavesACompositionEvent() {
		World world = new World();
		world.run(YEARS);

		List<Library.CompositionEvent> compositions = world.library.compositions();

		assertEquals(world.library.works().size(), compositions.size(),
			"a work exists that nothing recorded anybody composing");

		Set<WorkId> named = new HashSet<>();

		for (Library.CompositionEvent composition : compositions) {
			assertTrue(named.add(composition.work()),
				composition.work().display() + " was composed twice");
			assertTrue(world.people.figures().contains(composition.author()),
				"a work was composed by somebody this region has never heard of");
		}
	}

	/**
	 * The tally the cap reads and the events the library holds are two views of one fact, and
	 * neither is derived from the other. They agree, or one of them is wrong.
	 */
	@Test
	void theDeedTallyAndTheCompositionEventsAgree() {
		World world = new World();
		world.run(YEARS);

		for (FigureId scribe : world.everyone()) {
			long fromEvents = world.library.compositions().stream()
					.filter(composition -> composition.author().equals(scribe))
					.count();

			assertEquals(fromEvents, world.people.deeds(scribe).count(Deeds.COMPOSED_WORK),
				scribe.display() + " has a deed tally the composition events do not support");
		}
	}

	/**
	 * <b>No work is built with a placeholder.</b> The old composing path supplied quality zero and
	 * one page for everything; a judgement that varies is the evidence something actually judged.
	 *
	 * <p>Zero quality stays legal — it means judged worthless — so this asserts spread rather than
	 * absence of zero. A constant is what a placeholder looks like from outside, whatever its value.
	 */
	@Test
	void worksAreJudgedRatherThanStamped() {
		World world = new World();
		world.run(YEARS);

		Set<Integer> qualities = new HashSet<>();

		for (WrittenContent work : world.library.works()) {
			qualities.add(work.quality());
		}

		assertTrue(qualities.size() > 1, "every work came out at the same quality: " + qualities);
	}

	/**
	 * A composed work binds into numbered volumes covering exactly what it narrates to, and nothing
	 * along the way stores a page number (§2.1). The length is supplied here because that is the
	 * only place it can come from now — no record holds one to guess from.
	 */
	@Test
	void everyComposedWorkBindsIntoVolumesCoveringItsNarratedLength() {
		World world = new World();
		world.run(YEARS);

		int narrated = Volumes.PAGES_PER_VOLUME + 7;

		for (WrittenContent work : world.library.works()) {
			List<WorkCarrier> volumes = Volumes.bind(work.id(), narrated);

			assertFalse(volumes.isEmpty(), work.id().display() + " bound into no object at all");

			int bound = 0;
			int expected = 1;

			for (WorkCarrier volume : volumes) {
				WorkCarrier.Excerpt only = volume.excerpts().getFirst();

				assertTrue(volume.carries(work.id()));
				assertEquals(expected++, only.volume(),
					work.id().display() + " bound its volumes out of order");
				bound += Volumes.rangeOf(only.volume(), narrated).orElseThrow().pageCount();
			}

			assertEquals(narrated, bound,
				work.id().display() + " was bound into volumes covering a different number of pages "
						+ "than it narrates to");
		}
	}

	/** A world of one region, with the seams §S10 and §S3.2 own supplied and nothing else. */
	private static final class World {
		private final DraftBook people = new DraftBook();
		private final RegionLibrary library;

		private final List<SiteId> sites = List.of(SiteId.of(REGION, 0), SiteId.of(REGION, 1));

		private long nextWork;

		private World() {
			this.library = new RegionLibrary(() -> Optional.of(WorkId.of(REGION, nextWork++)),
					RegionLibrary.ObjectIds.none(), Titles.untitled(), Judge.rolled(), Forms.unlearned());

			// A cast that exists from year one, so how much literature there is depends on the
			// composition path and not on how long it took anybody to be born.
			for (int i = 0; i < 12; i++) {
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

		private List<FigureId> everyone() {
			return new ArrayList<>(people.figures());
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
