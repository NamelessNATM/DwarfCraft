package com.dwarfcraft.sim.stage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.birth.Conception;
import com.dwarfcraft.sim.birth.ConceptionBook;
import com.dwarfcraft.sim.birth.Conceptions;
import com.dwarfcraft.sim.figure.DeathCauses;
import com.dwarfcraft.sim.figure.DraftBook;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.LinkKind;
import com.dwarfcraft.sim.figure.RelationBook;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.population.Settlements;
import com.dwarfcraft.sim.race.Races;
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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The site sweep, run through the shipped machine (§4).
 *
 * <p>Everything below goes through {@link AnnualCycle#machine()} rather than calling the stage
 * directly, for the reason {@link ProposalStageTest} does: the claims worth making are about the
 * cycle as assembled — that the pool is a work-list the build phase produced and threw away, that
 * the year a booking is due is the pass's own, and that a beast is excluded by living nowhere rather
 * than by anything asking what it is.
 *
 * <p>Runs are short on purpose. A marriage takes two passes to become a spouse link (§3.1), so a
 * fixture whose couples are already married and whose sites hold nobody single is a fixture the
 * other stages cannot change underneath the claim being made.
 */
class BirthSweepStageTest {
	private static final long SEED = 0x0BE7_0BAD_5EEDL;

	private static final RegionPos HOME = new RegionPos(3, -2);
	private static final RegionId REGION = HOME.id(SEED);

	private static final Identifier DWARF = TestRaces.DWARF;
	private static final Identifier MASON = Identifier.withDefaultNamespace("mason");

	/** Two settlements, so "living apart" is a thing this fixture can express at all. */
	private static final SiteId HERE = SiteId.of(REGION, 0);
	private static final SiteId THERE = SiteId.of(REGION, 1);

	/** Everybody is an adult of the same people, born the same year. */
	private static final int BORN = -30;

	/** The year the fixture's marriages date from: before every pass any of these tests runs. */
	private static final int MARRIED_IN = 0;

	/**
	 * <b>The done criterion.</b> A married couple living in one settlement is booked to conceive in
	 * the coming year — the mother the woman, the father her husband, and the due year the pass's own
	 * plus one (§4.2, §4.3).
	 */
	@Test
	void aCoupleAtOneSiteIsBookedForTheComingYear() {
		World world = new World();
		FigureId wife = world.woman(HERE);
		FigureId husband = world.man(HERE);
		world.marry(wife, husband);

		world.run(40);

		assertEquals(List.of(new Conception(wife, husband, 40, 41)), world.booked(),
			"the sweep did not book the one couple in the world, or dated the booking against some "
					+ "year other than the pass's (§A2)");
	}

	/**
	 * <b>The done criterion.</b> The quota closes against the people a site already tracks and floors
	 * at zero (§4.1), so a full settlement books nobody however many couples live in it — no
	 * cooldown, and nothing to reset.
	 */
	@Test
	void aFullSiteBooksNobody() {
		World world = new World();
		world.capacity(HERE, 2);

		FigureId wife = world.woman(HERE);
		FigureId husband = world.man(HERE);
		world.marry(wife, husband);

		world.run(40);

		assertTrue(world.booked().isEmpty(),
			"a settlement of capacity two holding two tracked people booked a child anyway; the "
					+ "wanted count is not closing against its residents (§4.1)");
	}

	/**
	 * <b>Co-location is checked here and nowhere else</b> (§4.2). A couple may marry across sites —
	 * the marriage gate compares no location at all (§3.2) — and only a couple living together has
	 * children.
	 */
	@Test
	void aCoupleLivingApartNeverEnrols() {
		World world = new World();
		FigureId wife = world.woman(HERE);
		FigureId husband = world.man(THERE);
		world.marry(wife, husband);

		world.run(40);

		assertTrue(world.booked().isEmpty(),
			"a marriage across two settlements produced a child; co-location is the sweep's to "
					+ "check, and nothing moves a spouse to their partner (§4.2)");
	}

	/**
	 * <b>A widow does not conceive by her dead husband.</b> Widowhood converts the link rather than
	 * deleting it (§3.4), so the sweep reads the kind and not merely the presence of a bond.
	 */
	@Test
	void aWidowNeverEnrols() {
		World world = new World();
		FigureId wife = world.woman(HERE);
		FigureId husband = world.man(HERE);
		world.marry(wife, husband);
		world.widow(wife, husband);

		world.run(40);

		assertTrue(world.booked().isEmpty(),
			"a deceased-spouse link enrolled its survivor; the sweep is reading that a bond exists "
					+ "rather than what kind it is (§3.4)");
	}

	/**
	 * <b>A same-sex couple never enrols, and no case is written for them</b> (§4.2). It falls out of
	 * who the two of them are: nothing here reads an orientation and nothing branches on the couple
	 * being same-sex.
	 *
	 * <p>Both directions, because the stated condition — "the spouse is alive and male" — answers
	 * only one of them. Two women fail it; two men pass it, and one of them would have been enrolled
	 * as a mother.
	 */
	@Test
	void aSameSexCoupleNeverEnrols() {
		World women = new World();
		women.marry(women.woman(HERE), women.woman(HERE));
		women.run(40);

		assertTrue(women.booked().isEmpty(), "two married women were booked a conception");

		World men = new World();
		men.marry(men.man(HERE), men.man(HERE));
		men.run(40);

		assertTrue(men.booked().isEmpty(),
			"two married men were booked a conception, which is a male mother — the enrolment is "
					+ "testing the spouse's sex and not the pair's (§4.2)");
	}

	/** Nobody unmarried enrols, and the spouse link is the whole of what admits a candidate. */
	@Test
	void theUnmarriedNeverEnrol() {
		World world = new World();
		world.woman(HERE);
		world.man(HERE);

		world.run(40);

		assertTrue(world.booked().isEmpty(), "two unmarried residents were booked a conception");
	}

	/**
	 * <b>Draws are without replacement</b> (§4.2). A site whose quota is larger than its pool books
	 * every candidate once and stops, rather than drawing its whole quota against a pool that keeps
	 * offering the same two women — which the store would hide, being keyed by the mother, so this
	 * counts the writes and not the rows.
	 */
	@Test
	void aSiteShortOfCandidatesBooksEachOfThemOnce() {
		World world = new World();
		FigureId oneWife = world.woman(HERE);
		FigureId otherWife = world.woman(HERE);
		world.marry(oneWife, world.man(HERE));
		world.marry(otherWife, world.man(HERE));

		world.run(40);

		assertEquals(2, world.writes(),
			"a site wanting sixteen children out of a pool of two made " + world.writes()
					+ " bookings; the pool is being drawn from with replacement (§4.2)");

		assertEquals(Set.of(oneWife, otherWife), world.mothers());
	}

	/** <b>And the quota is the ceiling</b>: a pool larger than the wanted count is not drained. */
	@Test
	void aSiteBooksNoMoreThanItsQuota() {
		World world = new World();
		// Four residents, so the wanted count is capacity − 4; a cap of five leaves room for one.
		world.capacity(HERE, 5);

		List<FigureId> wives = List.of(world.woman(HERE), world.woman(HERE));
		List<FigureId> husbands = List.of(world.man(HERE), world.man(HERE));
		world.marry(wives.get(0), husbands.get(0));
		world.marry(wives.get(1), husbands.get(1));

		world.run(40);

		assertEquals(1, world.booked().size(),
			"a site whose quota was one booked " + world.booked().size() + " conceptions");

		assertTrue(wives.contains(world.booked().get(0).mother()),
			"the sweep booked somebody who is not one of the two candidates");
	}

	/**
	 * <b>The pool is rebuilt from scratch every pass and is never persisted</b> (§4.2). There is no
	 * membership to keep in sync and nothing to remove from: a couple that stopped qualifying is
	 * simply not produced this year, and nothing had to notice they had gone.
	 */
	@Test
	void thePoolIsRebuiltEveryPass() {
		World world = new World();
		FigureId oneWife = world.woman(HERE);
		FigureId oneHusband = world.man(HERE);
		FigureId otherWife = world.woman(HERE);
		FigureId otherHusband = world.man(HERE);
		world.marry(oneWife, oneHusband);
		world.marry(otherWife, otherHusband);

		world.run(40);

		assertEquals(Set.of(oneWife, otherWife), world.mothers(),
			"a site with room for both couples booked neither, or only one");

		// The store is emptied rather than drained, because the drain is a later task: what the
		// second year has to show is what the pool was rebuilt as, not what last year left behind.
		world.forget();
		world.kill(otherHusband, 40);
		world.run(41);

		assertEquals(Set.of(oneWife), world.mothers(),
			"the widow of last year's second couple was booked again; the pool is being kept rather "
					+ "than rebuilt (§4.2)");
	}

	/**
	 * <b>The stage steps work-lists</b> (§A3), which is what makes the pool a thing the build phase
	 * produces and throws away rather than a store the sweep owns.
	 */
	@Test
	void theStageStepsWorkListsRatherThanTheFigureLedger() {
		assertEquals(List.of(WorkListKeys.SITE, WorkListKeys.RESIDENT), BirthSweepStage.consumes());

		assertTrue(AnnualCycle.registry().built().contains(WorkListKeys.RESIDENT.id()),
			"the resident list is not built by the shipped cycle, so the stage would step nothing");

		String code = SourceScan.code(read(Path.of(
				"src/main/java/com/dwarfcraft/sim/stage/BirthSweepStage.java")));

		for (String forbidden : List.of("book()", "FigureBook", "figures()", "FigureLedger")) {
			assertFalse(code.contains(forbidden),
				"the site sweep reads " + forbidden + " rather than the lists it consumes (§A3)");
		}
	}

	/** A world of one region: two settlements, and only the people a test puts in them. */
	private static final class World {
		private final DraftBook people = new DraftBook();
		private final RelationBook bonds = new RelationBook();
		private final ConceptionBook bookings = new ConceptionBook();
		private final Map<SiteId, Integer> capacities = new HashMap<>();

		/** Every write the sweep made, duplicates included — what the store itself does not keep. */
		private final List<Conception> writes = new ArrayList<>();

		/** Ordinals handed out in order, so who is who does not depend on which test ran first. */
		private int nextOrdinal;

		private World() {
			capacities.put(HERE, 20);
			capacities.put(THERE, 20);
		}

		/** Re-bounds a settlement, which is the only way a test says "this place is full". */
		private void capacity(SiteId site, int capacity) {
			capacities.put(site, capacity);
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

				if (Sexes.derive(id, TestRaces.DWARVES.sex()) != sex) {
					continue;
				}

				people.add(FigureDraft.living(id, name(nextOrdinal), DWARF, BORN, MASON,
						Optional.of(site), Genome.EMPTY));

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

		/** Empties the store between two passes, so a year's bookings are that year's alone. */
		private void forget() {
			for (Conception booking : bookings.all()) {
				bookings.drop(booking.mother());
			}
		}

		private int writes() {
			return writes.size();
		}

		private List<Conception> booked() {
			return bookings.all();
		}

		private Set<FigureId> mothers() {
			Set<FigureId> mothers = new HashSet<>();

			for (Conception booking : bookings.all()) {
				mothers.add(booking.mother());
			}

			return mothers;
		}

		private void run(int year) {
			StageMachine machine = AnnualCycle.machine();

			try (RandomScope root = RandomScope.root(SEED, "region:3,-2");
					RandomScope yearStream = root.push("year:" + year)) {
				machine.runYear(scope(), year, yearStream);
			}
		}

		/** The store the stage writes into, with every write also counted for the run to read. */
		private Conceptions store() {
			return new Conceptions() {
				@Override
				public void book(Conception booking) {
					writes.add(booking);
					bookings.book(booking);
				}

				@Override
				public List<Conception> all() {
					return bookings.all();
				}

				@Override
				public boolean drop(FigureId mother) {
					return bookings.drop(mother);
				}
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
					return TestRaces.PEOPLES;
				}

				@Override
				public Relations relations() {
					return bonds;
				}

				@Override
				public Conceptions conceptions() {
					return store();
				}
			};
		}
	}

	private static Name name(int ordinal) {
		return new Name(Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish"),
				Identifier.fromNamespaceAndPath("dwarfcraft", "person"),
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
