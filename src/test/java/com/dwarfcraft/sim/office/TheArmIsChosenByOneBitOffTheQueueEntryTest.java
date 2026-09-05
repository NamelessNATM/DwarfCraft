package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.harness.TestPacks;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.history.FigureEntityLink;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SeatId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.profession.ProfessionMint;
import com.dwarfcraft.sim.quota.ActorDrafts;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.race.ShippedRaces;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * V6.1's done-criteria (§6, §60.4): two arms, one bit, and the bit is read off the office while the
 * departing holder is read off the queue entry.
 *
 * <p>Four claims. A hereditary office with a departing holder takes the heir arm; the same office
 * with no departing holder takes the by-position arm; a non-hereditary office with a departing
 * holder takes the by-position arm; and the entry the drain hands the switch is pushed in exactly
 * one place, so a departing holder is only ever a tenure that ended.
 *
 * <h2>Which arm ran is asserted on the walk, not on the answer</h2>
 *
 * <p>The two arms can agree, and in the shipped world they nearly always do — the by-position arm
 * admits nobody (§1.2) and a dry heir search falls through into it, so "empty" is what both answer
 * for most seats of most years. A fixture that only compared returned ids would therefore pass for a
 * switch wired backwards on every seat whose line happens to be dry.
 *
 * <p>So the fixture is built so that the two arms answer with <em>different living people</em> — a
 * king with one eligible child, and an unrelated hammerer sitting in the office the castellan names
 * by position — and each criterion additionally asserts on the seams: whether the lineage was walked
 * at all, and whether the by-position pool ever asked the world to produce the hammerer. A switch
 * that took the heir arm and fell through would return the hammerer too, and the lineage record is
 * what tells that apart from the by-position arm having been chosen.
 *
 * <h2>The bit comes from a pack, and the departing holder from the entry</h2>
 *
 * <p>The castellan is loaded from a datapack, hereditary or not, because {@code hereditary} is a
 * declaration only a template author writes ({@link OfficeLoaderTest}) and an office assembled by
 * calling a constructor would be a shape no pack can author.
 *
 * <p>And the last criterion of the four is the one that keeps the other three honest.
 * {@link Seat#lastHolder()} names the same figure as the entry in every world this tree can build
 * today and is carried for parity (§1.7) — so a switch reading the field would pass every
 * behavioural assertion above. What separates them is asserted directly, through the pass, on a
 * queue entry that deliberately names somebody else.
 */
class TheArmIsChosenByOneBitOffTheQueueEntryTest {
	private static final long SEED = 0x6B17_0001L;

	private static final RegionId REGION = RegionId.of(SEED, 2, 5);
	private static final SiteId ORIGIN = SiteId.of(REGION, 0);
	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);

	private static final Identifier CASTELLAN = dwarfcraft("castellan");
	private static final Identifier HAMMERER = dwarfcraft("hammerer");
	private static final Identifier THRONE = dwarfcraft("monarch");

	private static final Races PEOPLES = ShippedRaces.load();

	private static final int YEAR = 240;
	private static final int BORN = 100;

	private static final SeatId THE_THRONE = SeatId.of(MOUNTAINHOME, THRONE, 0);

	/** Where the push lives. The scan below is only as good as this being the one that has it. */
	private static final Pattern ENQUEUE = Pattern.compile("\\.\\s*vacate\\s*\\(\\s*[^)\\s]");

	/**
	 * <b>Criterion 1.</b> A departing holder and an office that declares hereditary succession: the
	 * heir arm, asserted as the child taking the seat <em>and</em> as the by-position pool never
	 * being built.
	 */
	@Test
	void aHereditaryOfficeWithADepartingHolderTakesTheHeirArm(@TempDir Path pack) throws IOException {
		World world = new World();
		FigureId king = world.adult();
		FigureId heir = world.adult();
		FigureId hammerer = world.adult();

		world.begets(king, heir);

		assertEquals(Optional.of(heir), world.fill(castellan(pack, true), Optional.of(king), hammerer),
				"the eligible child did not take the hereditary seat");
		assertTrue(world.walked(king), "the lineage was never read, so the heir arm never ran");
		assertEquals(0, world.resolutions(hammerer),
				"the by-position pool was built as well. The second arm is what the first falls "
						+ "through into and not a second opinion on it (§6)");
	}

	/**
	 * <b>Criterion 2.</b> The same hereditary office with nobody to search from: the by-position
	 * arm, and the lineage is not walked at all.
	 *
	 * <p>This is the seat's first fill, the year a title is created, and §2.5 is what it demonstrates
	 * — the bit is static and the arm is not, so a hereditary office is filled from the ranks until
	 * somebody has left it.
	 */
	@Test
	void aHereditaryOfficeWithNoDepartingHolderTakesByPosition(@TempDir Path pack) throws IOException {
		World world = new World();
		FigureId king = world.adult();
		FigureId heir = world.adult();
		FigureId hammerer = world.adult();

		world.begets(king, heir);

		assertEquals(Optional.of(hammerer), world.fill(castellan(pack, true), Optional.empty(),
				hammerer), "a seat nobody has ever held was filled by descent from somebody");
		assertFalse(world.walked(king), "a lineage was walked with no departing holder to walk it "
				+ "from; the heir arm's whole input is somebody to gather child links from (§1.6)");
	}

	/**
	 * <b>Criterion 3.</b> A departing holder whose office does not declare hereditary succession:
	 * the by-position arm, with the line standing there unwalked.
	 *
	 * <p>The king's child is eligible and would take the seat under criterion 1's office. What is
	 * different is one boolean in one JSON file, which is the whole of the switch.
	 */
	@Test
	void aNonHereditaryOfficeWithADepartingHolderTakesByPosition(@TempDir Path pack)
			throws IOException {
		World world = new World();
		FigureId king = world.adult();
		FigureId heir = world.adult();
		FigureId hammerer = world.adult();

		world.begets(king, heir);

		assertEquals(Optional.of(hammerer),
				world.fill(castellan(pack, false), Optional.of(king), hammerer),
				"an office declaring nothing about inheritance seated the departing holder's child");
		assertFalse(world.walked(king),
				"the heir arm ran for an office that does not declare hereditary succession. The "
						+ "answers would agree the day the line is dry, which is most of them (§6)");
	}

	/**
	 * And the fall-through still belongs to the heir arm: a hereditary office whose departing holder
	 * has no line lands in the by-position arm, and the lineage was read on the way (§1.6).
	 */
	@Test
	void aHereditaryOfficeWithADryLineFallsThroughRatherThanSkippingTheArm(@TempDir Path pack)
			throws IOException {
		World world = new World();
		FigureId king = world.adult();
		FigureId hammerer = world.adult();

		assertEquals(Optional.of(hammerer),
				world.fill(castellan(pack, true), Optional.of(king), hammerer));
		assertTrue(world.walked(king), "the arm was skipped rather than fallen through. The two are "
				+ "the same answer here and different call graphs, and §11's parity census measures "
				+ "the second one");
	}

	/**
	 * An entry naming a figure the world can no longer produce reaches the switch as an absence, and
	 * an absence is a by-position opening. The drain degrades rather than aborting the entity's year
	 * over one forgotten holder (§S2.3, §4.3), and the switch has one case for that and for a seat
	 * nobody ever sat in.
	 */
	@Test
	void anEntryNamingAFigureTheWorldCannotProduceArrivesAsAnAbsence() {
		World world = new World();
		FigureId king = world.adult();
		FigureId forgotten = FigureId.of(REGION, 900);

		Polity vacated = world.court(king).vacate(THE_THRONE);
		Polity misnamed = new Polity(MOUNTAINHOME, YEAR, List.of(THRONE), vacated.seats(), 20,
				Set.of(), List.of(new Departure(THE_THRONE, forgotten)));

		List<Optional<FigureId>> handed = new ArrayList<>();

		SuccessionPass.of(misnamed, ShippedOffices.load(), world, recorder(handed));

		assertEquals(List.of(Optional.empty()), handed,
				"the drain aborted, or invented a holder for a figure the ledger has stopped "
						+ "remembering. What it does is hand the arm an absence, which is the same "
						+ "by-position opening a seat nobody ever held is (§4.3)");
	}

	/**
	 * <b>Criterion 4, first half.</b> The departing holder the drain hands the switch is the queue
	 * entry's, not the seat's.
	 *
	 * <p>The throne is vacant and names the king as its last holder; the entry naming it names a
	 * pretender instead. That world is not one the vacate can produce — the two are written by one
	 * call — and it is assembled here precisely because it is the one shape that tells the two
	 * readers apart. A drain reading {@link Seat#lastHolder()} answers with the king.
	 */
	@Test
	void theDrainHandsTheArmTheEntrysFigureAndNotTheSeatsLastHolder() {
		World world = new World();
		FigureId king = world.adult();
		FigureId pretender = world.adult();

		Polity vacated = world.court(king).vacate(THE_THRONE);
		Polity misnamed = new Polity(MOUNTAINHOME, YEAR, List.of(THRONE), vacated.seats(), 20,
				Set.of(), List.of(new Departure(THE_THRONE, pretender)));

		List<Optional<FigureId>> handed = new ArrayList<>();

		SuccessionPass.of(misnamed, ShippedOffices.load(), world, recorder(handed));

		assertEquals(Optional.of(king), vacated.seats().get(0).lastHolder(),
				"the fixture's premise: the seat names the king, and the entry does not");
		assertEquals(List.of(Optional.of(pretender)), handed,
				"the drain resolved the seat's last-holder field. That field is carried for parity "
						+ "and has no reader (§1.7); what the arm switches on is the pair the vacate "
						+ "wrote onto the queue, which is the one record about a single event (§6)");
	}

	/**
	 * <b>Criterion 4, second half, as a scan.</b> The enqueue has exactly one caller in the whole
	 * build, and it is {@link TenureEnd} — the routes of §5, which is the only way a tenure ends.
	 *
	 * <p>{@link Polity#vacate} writes the seat empty and pushes the pair in one call (V2.1), so this
	 * is what says a departing holder can only enter a drain by somebody having left a seat. The
	 * one-shot shape of the heir arm rests on it: one entry per departure, offered once and consumed
	 * however it went (§4.3). A second pusher is a second heir search for one death — silently, in
	 * the same year or in a later one — and the arms have no way to know they are answering twice.
	 *
	 * <p>Written as a scan rather than as a behaviour for {@code ThereIsOneVacateAndItEnqueuesTest}'s
	 * reason: three routes exist and five are held with a named trigger (§1.7), so the call sites
	 * arrive over versions and from packages nobody has written yet. A behavioural test binds the
	 * route it was written against; this binds the ones that are still coming.
	 */
	@Test
	void theEnqueueHasExactlyOneCaller() {
		assertEquals(Set.of("TenureEnd.java"), SourceScan.filesMatching(ENQUEUE),
				"a second file pushes onto a succession queue. Every route that ends a tenure goes "
						+ "through TenureEnd and out through Polity.vacate (§5); a pusher elsewhere "
						+ "is a departing holder the heir arm is handed for a departure nothing "
						+ "recorded");
	}

	/** Arms that fill nobody and write down which departing holder the drain resolved. */
	private static SeatFill recorder(List<Optional<FigureId>> handed) {
		return new SeatFill() {
			@Override
			public Optional<FigureId> byDeclaredRule(Opening opening,
					Optional<FigureView> departing) {
				handed.add(departing.map(FigureView::id));
				return Optional.empty();
			}

			@Override
			public Optional<FigureId> byCascade(Opening opening) {
				return Optional.empty();
			}
		};
	}

	/**
	 * The pack castellan, hereditary or not, naming the hammerer by position — the two arms with a
	 * different living answer each, over one office file that differs by one boolean.
	 */
	private static Offices castellan(Path pack, boolean hereditary) throws IOException {
		Path file = pack.resolve("data/dwarfcraft/dwarfcraft/office/castellan.json");
		Files.createDirectories(file.getParent());
		Files.writeString(file, "{\"precedence\": 30, \"population_threshold\": 0, "
				+ "\"by_position\": [\"" + HAMMERER + "\"], \"hereditary\": " + hereditary + "}");

		return ShippedOffices.load(List.of(TestPacks.SHIPPED, pack));
	}

	private static Identifier dwarfcraft(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}

	/**
	 * The tree, the ledger and both seams, with the lineage reads and the candidate resolutions kept
	 * — V4.2's fixture, because "which arm ran" is asserted as which seam was touched.
	 */
	private final class World implements Candidates, Lineage, SuccessionPass.Figures {
		private static final Name NAME = new Name(dwarfcraft("dwarvish"), dwarfcraft("person"),
				List.of(new Name.Part(dwarfcraft("iron"), dwarfcraft("noun"))));

		private final PopulationPoolData pools = new PopulationPoolData();
		private final FigureLedger figures;
		private final Map<FigureId, Candidate> known = new HashMap<>();
		private final Map<FigureId, List<FigureId>> children = new HashMap<>();
		private final Map<FigureId, Integer> resolutions = new HashMap<>();
		private final List<FigureId> walked = new ArrayList<>();

		private int minted;

		private World() {
			pools.establish(ORIGIN, TestRaces.DWARF, 4096);
			figures = new FigureLedger(new FigureLedgerData(), new TombstoneLedgerData(),
					new PooledRegionStorage(pools));
		}

		@Override
		public Optional<Candidate> at(FigureId figure) {
			resolutions.merge(figure, 1, Integer::sum);
			return Optional.ofNullable(known.get(figure));
		}

		@Override
		public List<FigureId> childrenOf(FigureId figure) {
			walked.add(figure);
			return children.getOrDefault(figure, List.of());
		}

		@Override
		public Optional<FigureView> resolve(FigureId figure) {
			return known.containsKey(figure) ? Optional.of(known.get(figure).figure())
					: Optional.empty();
		}

		/**
		 * The switch over the castellan of {@code table}, with {@code seated} standing in the office
		 * it names by position.
		 */
		private Optional<FigureId> fill(Offices table, Optional<FigureId> departing,
				FigureId seated) {
			Seat.Vacant vacancy = Seat.materialised(MOUNTAINHOME, CASTELLAN, 0).activated();
			Seat held = Seat.materialised(MOUNTAINHOME, HAMMERER, 0).activated().install(seated);
			Opening opening = new Opening(vacancy, table.get(CASTELLAN).orElseThrow(),
					List.of(vacancy, held), YEAR);

			return DeclaredRule.fill(opening, departing.map(figure -> known.get(figure).figure()),
					this, this, PEOPLES, table, RandomSource.create(SEED));
		}

		/** A civilization with {@code king} on the throne and nothing queued. */
		private Polity court(FigureId king) {
			return new Polity(MOUNTAINHOME, YEAR, List.of(THRONE),
					List.of(Seat.materialised(MOUNTAINHOME, THRONE, 0).activated().install(king)), 20,
					Set.of(), List.of());
		}

		private void begets(FigureId parent, FigureId... born) {
			children.put(parent, List.of(born));
		}

		private boolean walked(FigureId figure) {
			return walked.contains(figure);
		}

		private int resolutions(FigureId figure) {
			return resolutions.getOrDefault(figure, 0);
		}

		/** Somebody the shipped gate list admits: an adult of the entity, in no other office. */
		private FigureId adult() {
			Figure figure = new ProfessionMint(figures).professionTaken(ORIGIN,
					FigureDraft.living(FigureId.of(REGION, minted++), NAME, TestRaces.DWARF, BORN,
							ActorDrafts.UNEXPLAINED, Optional.of(ORIGIN), Genome.EMPTY));

			known.put(figure.id(),
					new Candidate(figure, List.of(FigureEntityLink.member(figure.id(), MOUNTAINHOME))));

			return figure.id();
		}
	}
}
