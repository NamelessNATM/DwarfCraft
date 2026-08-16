package com.dwarfcraft.sim.stage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.birth.Conception;
import com.dwarfcraft.sim.birth.ConceptionBook;
import com.dwarfcraft.sim.birth.Conceptions;
import com.dwarfcraft.sim.birth.Midwife;
import com.dwarfcraft.sim.birth.Newborn;
import com.dwarfcraft.sim.birth.Pregnancies;
import com.dwarfcraft.sim.birth.Pregnancy;
import com.dwarfcraft.sim.birth.PregnancyBook;
import com.dwarfcraft.sim.figure.DeathCauses;
import com.dwarfcraft.sim.figure.Descent;
import com.dwarfcraft.sim.figure.DraftBook;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.LinkKind;
import com.dwarfcraft.sim.figure.RelationBook;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.gene.Gene;
import com.dwarfcraft.sim.gene.Genes;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.gene.Trait;
import com.dwarfcraft.sim.gene.Traits;
import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.population.Settlements;
import com.dwarfcraft.sim.orientation.OrientationOdds;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.sex.SexOdds;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.sex.Sex;
import com.dwarfcraft.sim.sex.Sexes;
import com.dwarfcraft.sim.worklist.WorkListKeys;
import com.dwarfcraft.sim.worklist.WorkListScope;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * §4.3's three hops, end to end through the shipped machine: booked, conceived, born.
 *
 * <p>Everything below runs {@link AnnualCycle#machine()} a year at a time rather than calling a
 * stage, for the reason {@link BirthSweepStageTest} does — the claims worth making are about the
 * cycle as assembled, and a hop landing a year after the one before it is a fact about the cycle
 * rather than about either stage.
 *
 * <p><b>The two stores are handed to a fresh scope each year on purpose.</b> A queue outlives the
 * pass that wrote it and the region the couple lives in; keeping one scope across three years would
 * quietly test the opposite of what §4.3 claims.
 */
class ThreeHopsTest {
	private static final long SEED = 0x0BE7_0BAD_5EEDL;

	private static final RegionPos HOME = new RegionPos(3, -2);
	private static final RegionId REGION = HOME.id(SEED);

	private static final Identifier DWARF = TestRaces.DWARF;
	private static final Identifier DWARVISH = Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish");
	private static final Identifier MASON = Identifier.withDefaultNamespace("mason");

	private static final SiteId HERE = SiteId.of(REGION, 0);
	private static final SiteId THERE = SiteId.of(REGION, 1);

	private static final int BORN = -30;
	private static final int MARRIED_IN = 0;

	/** The year the sweep runs in; the conception lands in 41 and the birth in 42. */
	private static final int SWEPT = 40;

	/**
	 * A people that declares a trait, so a genome is something a test can compare. No shipped race
	 * does (§D1), which would make every assertion about inheritance an assertion about two empty
	 * tables being equal.
	 */
	private static final Identifier BEARD = Identifier.fromNamespaceAndPath("dwarfcraft", "beard");

	private static final Traits TRAITS = Traits.of(Map.of(BEARD, new Trait(0, 255)));

	private static final Race HAIRY = new Race(DWARF, DWARVISH, 150, 170, 12, false,
			OrientationOdds.DEFAULT, SexOdds.DEFAULT, TRAITS);

	private static final Races HAIRY_PEOPLES = Races.of(Map.of(DWARF, HAIRY));

	/**
	 * <b>The done criterion.</b> One couple, three passes, one child: the sweep books in year 40, the
	 * conception drain honours it in 41, and the birth drain delivers in 42 — with the descent
	 * recorded as the two links that are the whole record of it (§5.2).
	 */
	@Test
	void aBookingBecomesAConceptionAndThenAChild() {
		World world = new World();
		FigureId wife = world.woman(HERE);
		FigureId husband = world.man(HERE);
		world.marry(wife, husband);

		world.run(SWEPT);
		assertEquals(List.of(new Conception(wife, husband, SWEPT, SWEPT + 1)), world.booked(),
			"the sweep booked nothing, so the hops under test have no input");

		world.run(SWEPT + 1);
		assertTrue(world.booked().isEmpty(),
			"the booking outlived the pass it was owed to; a booking is spent by its drain (§4.3)");
		assertEquals(1, world.expecting().size(),
			"the conception drain honoured a booking whose couple was intact and produced no "
					+ "pregnancy");
		assertTrue(world.children().isEmpty(),
			"a child was born in the year of its own conception; the gap is the design (§4.3)");

		world.run(SWEPT + 2);
		assertTrue(world.expecting().isEmpty(),
			"the pregnancy outlived the pass it was owed to");

		List<FigureId> children = world.children();
		assertEquals(1, children.size(), "the birth drain delivered no child, or delivered two");

		FigureId child = children.get(0);
		assertEquals(Optional.of(wife), Descent.mother(world.bonds, child),
			"the child names no mother; parentage is the link and there is nothing else (§5.2)");
		assertEquals(Optional.of(husband), Descent.father(world.bonds, child),
			"the child names no father");
		assertEquals(SWEPT + 2, world.draft(child).birthYear(),
			"the child was born in a year other than the pass that delivered it (§A2)");
		assertEquals(Optional.of(HERE), world.draft(child).homeSite(),
			"the child was not placed at its mother's settlement (§5)");
	}

	/**
	 * <b>The done criterion: every hop re-runs eligibility rather than trusting the booking.</b> The
	 * couple is widowed inside the year between the sweep and the conception, which is one of the
	 * things §3.1 chose to let happen rather than reserve against — so the booking fails at the drain
	 * and is spent there rather than retried.
	 */
	@Test
	void aCoupleTheWorldHasMovedPastConceivesNothing() {
		World world = new World();
		FigureId wife = world.woman(HERE);
		FigureId husband = world.man(HERE);
		world.marry(wife, husband);

		world.run(SWEPT);
		assertFalse(world.booked().isEmpty(), "the sweep booked nothing");

		world.widow(wife, husband);
		world.run(SWEPT + 1);

		assertTrue(world.expecting().isEmpty(),
			"a widow conceived by her booking; the drain trusted the booking over the world (§4.3)");
		assertTrue(world.booked().isEmpty(),
			"the failed booking was left in the queue to be retried next year; a booking is spent by "
					+ "the pass it was owed to, conceived or not (§4.3)");

		world.run(SWEPT + 2);
		assertTrue(world.children().isEmpty(), "a child arrived out of a booking that failed");
	}

	/**
	 * The same re-validation one hop later, and the same shape: a mother who is not on this year's
	 * resident list is not delivered, and her pregnancy leaves the queue where it failed.
	 */
	@Test
	void aMotherWhoDiesInTheGapIsNotDelivered() {
		World world = new World();
		FigureId wife = world.woman(HERE);
		FigureId husband = world.man(HERE);
		world.marry(wife, husband);

		world.run(SWEPT);
		world.run(SWEPT + 1);
		assertEquals(1, world.expecting().size(), "the couple did not conceive");

		world.kill(wife, SWEPT + 1);
		world.run(SWEPT + 2);

		assertTrue(world.children().isEmpty(),
			"a dead woman gave birth; the birth hop re-validates the mother (§4.3)");
		assertTrue(world.expecting().isEmpty(),
			"the pregnancy was kept for a mother who is never coming back");
	}

	/**
	 * <b>The done criterion: a father who dies between conception and birth still produces a child
	 * with his genes.</b> The snapshot taken at the conception is what makes it so — the birth mixes
	 * against stored genes and resolves nobody (§4.3), so the child's face is the one it would have
	 * had if he had lived, to the byte.
	 */
	@Test
	void aFatherWhoDiesBeforeTheBirthStillFathersTheChild() {
		World world = new World(HAIRY_PEOPLES);
		FigureId wife = world.woman(HERE);
		FigureId husband = world.man(HERE);
		world.marry(wife, husband);

		Genome maternal = world.draft(wife).genes();
		Genome paternal = world.draft(husband).genes();
		assertNotEquals(Genome.EMPTY, paternal, "the fixture's people declares no trait to inherit");

		world.run(SWEPT);
		world.run(SWEPT + 1);

		Pregnancy conceived = world.expecting().get(0);
		assertEquals(paternal, conceived.fatherGenes(),
			"the conception did not snapshot the father's genes, so the birth has nothing to mix "
					+ "against once he is gone (§4.3)");

		world.kill(husband, SWEPT + 1);
		world.run(SWEPT + 2);

		List<FigureId> children = world.children();
		assertEquals(1, children.size(),
			"a widow did not give birth; the whole point of the snapshot is that the father need not "
					+ "exist at the birth (§4.3)");

		FigureId child = children.get(0);
		assertEquals(Optional.of(husband), Descent.father(world.bonds, child),
			"the dead father is not recorded as the father");
		assertEquals(Genes.mix(child, TRAITS, maternal, paternal), world.draft(child).genes(),
			"the child's genes are not the mix of its parents'; the birth read something other than "
					+ "the snapshot");

		Optional<Gene> inherited = world.draft(child).genes().get(BEARD);
		assertTrue(inherited.isPresent(), "the declared trait did not reach the child at all");
	}

	/**
	 * <b>The done criterion: a booking survives its couple's region being evicted.</b> The queues are
	 * world state and nothing about either hop is written on the couple (§4.3), so a pass whose scope
	 * — its buffer, its link book, its lists — is thrown away entirely and rebuilt still meets the
	 * rows it left behind. Every {@code run} above already builds a fresh scope; this one throws away
	 * the region between the hops and says so.
	 */
	@Test
	void bothHopsSurviveTheirRegionBeingEvicted() {
		World world = new World();
		FigureId wife = world.woman(HERE);
		FigureId husband = world.man(HERE);
		world.marry(wife, husband);

		world.run(SWEPT);

		// Evicted: the buffer that made the booking is gone, and what comes back is a region
		// regenerated from the same seed — the same ids, and nothing carried over but the queues.
		world.evict();
		world.run(SWEPT + 1);

		assertEquals(1, world.expecting().size(),
			"the booking was lost with the region that made it; the queue is world state precisely "
					+ "so that it is not (§4.3)");

		world.evict();
		world.run(SWEPT + 2);

		assertEquals(1, world.children().size(),
			"the pregnancy was lost with the region that conceived it");
	}

	/**
	 * <b>The two hops step work-lists</b> (§A3), and the birth resolves no father. The second half is
	 * a source scan because the behavioural test above can only show that a <em>dead</em> father
	 * works — a lookup that happened to succeed for a living one would pass every assertion here and
	 * fail the first time somebody was paged out.
	 */
	@Test
	void theHopsStepWorkListsAndTheBirthResolvesNoFather() {
		assertEquals(List.of(WorkListKeys.RESIDENT), ConceptionStage.consumes());
		assertEquals(List.of(WorkListKeys.RESIDENT), BirthStage.consumes());

		assertTrue(AnnualCycle.registry().built().contains(WorkListKeys.RESIDENT.id()),
			"the resident list is not built by the shipped cycle, so the drains would step nothing");

		String birth = SourceScan.code(read(Path.of(
				"src/main/java/com/dwarfcraft/sim/stage/BirthStage.java")));

		assertFalse(birth.contains("genes(pregnancy.father())"),
			"the birth stage reads the father's genes out of the book rather than off the row; the "
					+ "snapshot exists so that he need not be there (§4.3)");

		assertFalse(birth.contains("byFigure.get(pregnancy.father())"),
			"the birth stage resolves the father on this year's resident list, which is exactly the "
					+ "lookup a dead father fails (§4.3)");

		String conception = SourceScan.code(read(Path.of(
				"src/main/java/com/dwarfcraft/sim/stage/ConceptionStage.java")));

		assertTrue(conception.contains("BirthEnrolment.enrol("),
			"the conception stage does not re-run the enrolment, so it is trusting the booking — "
					+ "which is the one thing the three-hop shape exists to prevent (§4.3)");
	}

	/** A world of one region: two settlements, two queues that outlive it, and nothing else. */
	private static final class World {
		/**
		 * The queues. Held by the world rather than by the scope, because that is what they are —
		 * world state that outlives every region and every pass (§4.3).
		 */
		private final ConceptionBook bookings = new ConceptionBook();
		private final PregnancyBook expecting = new PregnancyBook();

		private final Map<SiteId, Integer> capacities = new HashMap<>();
		private final Races peoples;

		/**
		 * The region: its people and its web. Replaced wholesale by {@link #evict()}, which is what
		 * makes "the region went away and came back" something this fixture can say.
		 */
		private DraftBook people = new DraftBook();
		private RelationBook bonds = new RelationBook();

		/** Who was born here, in the order they arrived. The queues keep no record of a birth. */
		private final List<FigureId> children = new ArrayList<>();

		private int nextOrdinal;

		private World() {
			this(TestRaces.PEOPLES);
		}

		private World(Races peoples) {
			this.peoples = peoples;
			capacities.put(HERE, 20);
			capacities.put(THERE, 20);
		}

		/** A woman living at {@code site}. Sex is derived, so she is found rather than declared. */
		private FigureId woman(SiteId site) {
			return resident(site, Sex.FEMALE);
		}

		private FigureId man(SiteId site) {
			return resident(site, Sex.MALE);
		}

		private FigureId resident(SiteId site, Sex sex) {
			while (true) {
				FigureId id = FigureId.of(REGION, nextOrdinal++);

				if (Sexes.derive(id, peoples.get(DWARF).orElseThrow().sex()) != sex) {
					continue;
				}

				people.add(FigureDraft.living(id, name(nextOrdinal), DWARF, BORN, MASON,
						Optional.of(site), Genes.roll(id, peoples.get(DWARF).orElseThrow().traits())));

				return id;
			}
		}

		private void marry(FigureId one, FigureId other) {
			bonds.relate(one, LinkKind.SPOUSE, other, MARRIED_IN);
		}

		private void widow(FigureId one, FigureId other) {
			bonds.widow(one, other);
		}

		private void kill(FigureId figure, int year) {
			people.recordDeath(figure, year, DeathCauses.OLD_AGE);
		}

		/**
		 * Throws the region away and builds it again from what is on record: the same people, the
		 * same web, a different buffer. Nothing about a pending hop lived here, so nothing is lost —
		 * which is the claim, not a convenience.
		 */
		private void evict() {
			DraftBook rebuilt = new DraftBook(people.drafts());
			people = rebuilt;
			bonds = new RelationBook(bonds.all());
		}

		private FigureDraft draft(FigureId figure) {
			return people.draft(figure).orElseThrow(
					() -> new AssertionError(figure.display() + " is not in this region"));
		}

		private List<Conception> booked() {
			return bookings.all();
		}

		private List<Pregnancy> expecting() {
			return expecting.all();
		}

		private List<FigureId> children() {
			return List.copyOf(children);
		}

		private void run(int year) {
			StageMachine machine = AnnualCycle.machine();

			try (RandomScope root = RandomScope.root(SEED, "region:3,-2");
					RandomScope yearStream = root.push("year:" + year)) {
				machine.runYear(scope(), year, yearStream);
			}
		}

		/**
		 * The tier's half of a birth (§5): an id out of this region's ordinals, a name in the
		 * mother's tongue, and the draft written into the buffer. The production twin is
		 * {@code ScratchMidwife}, and it is this short there too.
		 */
		private Midwife midwife() {
			return (mother, father, year, random) -> {
				FigureId id = FigureId.of(REGION, nextOrdinal++);
				FigureDraft child = Newborn.of(id, name(nextOrdinal), mother, father, peoples, bonds,
						year);

				people.add(child);
				children.add(id);
				return Optional.of(id);
			};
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
					return List.of(HERE, THERE);
				}

				@Override
				public Settlements settlements() {
					return site -> capacities.getOrDefault(site, 0);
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
					return peoples;
				}

				@Override
				public Relations relations() {
					return bonds;
				}

				@Override
				public Conceptions conceptions() {
					return bookings;
				}

				@Override
				public Pregnancies pregnancies() {
					return expecting;
				}

				@Override
				public Midwife midwife() {
					return World.this.midwife();
				}
			};
		}
	}

	private static Name name(int ordinal) {
		return new Name(DWARVISH, Identifier.fromNamespaceAndPath("dwarfcraft", "person"),
				List.of(new Name.Part(Identifier.fromNamespaceAndPath("dwarfcraft",
						"concept_" + ordinal),
						Identifier.fromNamespaceAndPath("dwarfcraft", "noun"))));
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}
}
