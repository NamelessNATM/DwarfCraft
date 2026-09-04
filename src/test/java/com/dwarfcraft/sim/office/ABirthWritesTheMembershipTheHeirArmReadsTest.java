package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.birth.BirthMint;
import com.dwarfcraft.sim.birth.Newborn;
import com.dwarfcraft.sim.figure.DraftBook;
import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.LedgerBook;
import com.dwarfcraft.sim.figure.RelationBook;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.EntityLinkKind;
import com.dwarfcraft.sim.history.FigureEntityLink;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.profession.ProfessionMint;
import com.dwarfcraft.sim.quota.ActorDrafts;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.race.ShippedRaces;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

/**
 * V5.1a's done-criterion: <b>a birth writes the entity membership its mother holds</b>, and the
 * member gate that refused every heir before it now admits them.
 *
 * <h2>Why this is a task of its own and why it lands before the arm</h2>
 *
 * <p>V5.1 built the gate list and, having no caller, produced a finding instead of a bug: the
 * founding writes memberships and birth did not, so <em>every</em> child the heir arm could ever
 * gather failed {@link Gate#MEMBERSHIP} (§6.2). An arm built on top of that would have seated
 * nobody for a reason nothing in its own code could be pointed at, and a wiring mistake in V6.1
 * would have been indistinguishable from the known inertness. So the producer lands first, and the
 * contrast this suite asserts — a child of a member is admitted, a child of nobody in particular is
 * refused by name — is what makes the two distinguishable afterwards.
 *
 * <h2>Driven from the producers, on §6.2's terms</h2>
 *
 * <p>The mother's affiliation is written by {@code FigureDraft#withPrimaryEntity}, which is the
 * write {@code CivFounder} makes for a founding ruler and the vacancy pass makes for a stranger
 * promoted in year 200. The child's membership is written by {@link BirthMint}, which is the third
 * door. The gate reads {@link WorldHistory#linksOf}, which is where the door put it. Nothing here
 * hands the gate a link a test made up.
 */
class ABirthWritesTheMembershipTheHeirArmReadsTest {
	private static final long SEED = 0x60A7_051AL;

	private static final RegionId REGION = RegionId.of(SEED, 2, -3);
	private static final SiteId HALL = SiteId.of(REGION, 0);

	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);

	private static final Identifier BROKER = Identifier.fromNamespaceAndPath("dwarfcraft", "broker");

	private static final Races PEOPLES = ShippedRaces.load();
	private static final Race DWARVES = PEOPLES.get(TestRaces.DWARF).orElseThrow();
	private static final Offices TABLE = ShippedOffices.load();

	private static final Name NAME = new Name(
			Identifier.fromNamespaceAndPath("dwarfcraft", "dwarvish"),
			Identifier.fromNamespaceAndPath("dwarfcraft", "person"),
			List.of(new Name.Part(Identifier.fromNamespaceAndPath("dwarfcraft", "iron"),
					Identifier.fromNamespaceAndPath("dwarfcraft", "noun"))));

	/** Late enough that the children below are adults in it, so no other gate has anything to say. */
	private static final int YEAR = 400;

	private static final int BORN = 100;

	/**
	 * <b>The copy itself.</b> DF moves race, civilisation id and population id from the parent it is
	 * stepping; §5 makes that the mother, and this is the second of the three finally having
	 * somewhere to go — the affiliation slot arrived with T3.1 and the founding writes it.
	 */
	@Test
	void theChildTakesTheAffiliationItsMotherHolds() {
		World world = new World();
		Figure mother = world.citizen(MOUNTAINHOME);

		FigureDraft child = world.childOf(mother);

		assertEquals(Optional.of(MOUNTAINHOME), child.primaryEntity(),
				"a child was born to a member of the mountainhome and belongs to nothing");
	}

	/** And a mother who belongs to nothing bears a child who belongs to nothing, not to a default. */
	@Test
	void theChildOfNobodyInParticularInheritsNothing() {
		World world = new World();
		Figure mother = world.stranger();

		assertEquals(Optional.empty(), world.childOf(mother).primaryEntity());
	}

	/**
	 * <b>The door mints the person and writes the tie in one call</b>, which is the property that
	 * makes forgetting it unrepresentable rather than merely unlikely. A membership is a link in
	 * world history and not a field (§59.7), so the draft's slot alone would have put the child on
	 * no roster and in front of no gate.
	 */
	@Test
	void theThirdDoorWritesTheMembershipAndTheRosterSeesIt() {
		World world = new World();
		Figure mother = world.citizen(MOUNTAINHOME);

		FigureId child = world.born(world.childOf(mother)).id();

		assertEquals(List.of(FigureEntityLink.member(child, MOUNTAINHOME)),
				world.history().linksOf(child),
				"the third door minted a child and wrote no membership; the member gate refuses "
						+ "every candidate without one (§6.2)");
		assertTrue(world.history().rosterOf(MOUNTAINHOME).contains(child),
				"a child of the civilization is not on its roster, so it is invisible to the "
						+ "dissolution predicate and to the universal ageing pass (§S3.6.1)");
	}

	/**
	 * <b>At {@link FigureEntityLink#MAXIMUM}, and of one kind only.</b> A worship link is drawn per
	 * figure and never per civilization (§59.7) — which is what makes one settlement's faith
	 * heterogeneous from year 0 — so a child inheriting its mother's god would be the one thing that
	 * rule exists to prevent, and a child drawing its own would make a birth consume randomness.
	 */
	@Test
	void oneMembershipDescendsAndNoFaithDoes() {
		World world = new World();
		Figure mother = world.citizen(MOUNTAINHOME);
		world.chronicle().record(FigureEntityLink.worship(mother.id(), world.god(), 73));

		FigureId child = world.born(world.childOf(mother)).id();
		List<FigureEntityLink> held = world.history().linksOf(child);

		assertEquals(1, held.size(), "a birth wrote more than the one tie it copies: " + held);
		assertEquals(EntityLinkKind.MEMBER, held.get(0).kind());
		assertEquals(FigureEntityLink.MAXIMUM, held.get(0).strength(),
				"a membership is written at the strength a founding writes it at, and a birth is "
						+ "not a weaker way to belong to the polity you were born in");
	}

	/**
	 * A pass replayed over the year a child was born records one child and one membership. The door
	 * is idempotent per person and the chronicle merges by the tie, so a re-commit updates the
	 * membership rather than appending a second, disagreeing one.
	 */
	@Test
	void aReplayedBirthWritesOneMembership() {
		World world = new World();
		Figure mother = world.citizen(MOUNTAINHOME);
		FigureDraft child = world.childOf(mother);

		world.born(child);
		world.born(child);

		assertEquals(1, world.history().linksOf(child.id()).size());
	}

	/**
	 * <b>The affiliation is read off whichever book the tier holds</b>, which is what the birth
	 * stage does with it: a probe per birth in the shape the genome probe already has, so the
	 * universal pass does not grow a field for it (§A7). Both books are asserted, because a region
	 * catch-up reads drafts and global scope reads records, and a birth cannot tell which it is on.
	 */
	@Test
	void bothBooksAnswerWhatTheMotherBelongsTo() {
		World world = new World();
		FigureDraft mother = world.draft(Optional.of(MOUNTAINHOME));
		Figure recorded = world.mint(mother);

		FigureBook drafts = new DraftBook(List.of(mother));
		FigureBook records = new LedgerBook(() -> List.of(recorded.id()), world.ledger());

		assertEquals(Optional.of(MOUNTAINHOME), drafts.primaryEntity(mother.id()));
		assertEquals(Optional.of(MOUNTAINHOME), records.primaryEntity(recorded.id()));
		assertEquals(Optional.empty(), drafts.primaryEntity(world.stranger().id()),
				"a book answered an affiliation for somebody it has never heard of");
	}

	/**
	 * <b>V5.1's finding, closed.</b> The same gate list, the same office, two children who differ
	 * only in what their mothers belonged to — and the refusal is reported by name, so a later arm
	 * that seats nobody cannot be read as this gate still refusing everybody.
	 */
	@Test
	void theMemberGateAdmitsTheChildOfAMemberAndRefusesTheChildOfAStranger() {
		World world = new World();

		FigureId heir = world.born(world.childOf(world.citizen(MOUNTAINHOME))).id();
		FigureId nobody = world.born(world.childOf(world.stranger())).id();

		assertEquals(Optional.empty(),
				CandidateGates.refusal(world.candidate(heir), opening(BROKER), PEOPLES, TABLE),
				"a child born to a member of the mountainhome was refused one of its offices; "
						+ "before V5.1a this was every heir the arm could gather (§6.2)");
		assertEquals(Optional.of(Gate.MEMBERSHIP),
				CandidateGates.refusal(world.candidate(nobody), opening(BROKER), PEOPLES, TABLE),
				"a child born to nobody in particular was seated in a civilization's office");
	}

	/** And the child is an adult by the year asked about, so the contrast above is the member gate. */
	@Test
	void theContrastIsTheMemberGateAndNotChildhood() {
		World world = new World();
		FigureId heir = world.born(world.childOf(world.citizen(MOUNTAINHOME))).id();

		assertFalse(YEAR - BORN < DWARVES.adultAge(),
				"the fixture year is inside dwarvish childhood, so the admitted candidate above "
						+ "would have been passing the child gate by luck");
		assertTrue(CandidateGates.admits(world.candidate(heir), opening(BROKER), PEOPLES, TABLE));
	}

	private static Opening opening(Identifier office) {
		Seat.Vacant seat = Seat.materialised(MOUNTAINHOME, office, 0).activated();

		return new Opening(seat, TABLE.get(office).orElseThrow(), List.of(seat), YEAR);
	}

	/** A ledger, a history, and the two producers a membership can come out of. */
	private static final class World {
		private final PopulationPoolData pools = new PopulationPoolData();
		private final FigureLedger figures;
		private final Chronicle chronicle = Chronicle.inMemory(WorldHistory.EMPTY);
		private final RelationBook bonds = new RelationBook();

		private int minted;

		private World() {
			pools.establish(HALL, TestRaces.DWARF, 4096);
			figures = new FigureLedger(new FigureLedgerData(), new TombstoneLedgerData(),
					new PooledRegionStorage(pools));
		}

		private FigureLedger ledger() {
			return figures;
		}

		private Chronicle chronicle() {
			return chronicle;
		}

		private WorldHistory history() {
			return chronicle.state();
		}

		/** The god a mother of this civilization worships, for the link that must not descend. */
		private EntityId god() {
			return com.dwarfcraft.sim.id.DeityId.of(MOUNTAINHOME, 0);
		}

		/** Somebody minted through the profession door and affiliated the way a founding does. */
		private Figure citizen(EntityId entity) {
			return mint(Optional.of(entity));
		}

		/** Somebody the same door minted into nothing, which is every person a region founds. */
		private Figure stranger() {
			return mint(Optional.empty());
		}

		private Figure mint(Optional<EntityId> entity) {
			return mint(draft(entity));
		}

		private FigureDraft draft(Optional<EntityId> entity) {
			FigureDraft draft = FigureDraft.living(FigureId.of(REGION, minted++), NAME,
					TestRaces.DWARF, BORN - 40, ActorDrafts.UNEXPLAINED, Optional.of(HALL),
					Genome.EMPTY);

			return entity.map(draft::withPrimaryEntity).orElse(draft);
		}

		private Figure mint(FigureDraft draft) {
			return new ProfessionMint(figures).professionTaken(HALL, draft);
		}

		/** Her child, as the procedure makes one: everything decided from her and from the father. */
		private FigureDraft childOf(Figure mother) {
			return Newborn.of(FigureId.of(REGION, minted++), NAME,
					new Newborn.Mother(mother.id(), mother.race(), mother.homeSite(),
							mother.primaryEntity(), Genome.EMPTY),
					new Newborn.Father(stranger().id(), Genome.EMPTY), PEOPLES, bonds, BORN);
		}

		/** Through the third door, which is the only thing that can record a birth. */
		private Figure born(FigureDraft child) {
			return new BirthMint(figures, chronicle).born(child);
		}

		/** Them as the gate list reads them: the record, and the ties the history holds for them. */
		private Candidate candidate(FigureId figure) {
			return new Candidate(figures.resolve(figure).orElseThrow(), history().linksOf(figure));
		}
	}
}
