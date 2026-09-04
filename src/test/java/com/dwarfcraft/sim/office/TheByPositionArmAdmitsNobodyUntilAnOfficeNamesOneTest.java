package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.harness.TestPacks;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.history.FigureEntityLink;
import com.dwarfcraft.sim.id.CivId;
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
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * V4.3's done-criterion (§6, §1.2): the by-position arm is built, it admits nobody on the shipped
 * data, and an office that names a source admits through it.
 *
 * <h2>Both halves, because either alone is a test of nothing</h2>
 *
 * <p>The arm's shipped behaviour is to refuse everybody, and an arm that had never been written
 * would produce the same output for the same eleven offices. So the emptiness is asserted
 * <em>with</em> its cause — no shipped office names a source, read off the loaded table rather than
 * asserted as a constant — and beside a pack that names one and does get somebody seated. A guard
 * that only had the first half would go on passing if the arm were deleted, which is exactly the
 * confusion §7.5 keeps having to resolve: "nobody qualified" and "nothing ran" are not the same
 * finding.
 *
 * <p>The fixtures go through the loader for {@link OfficeLoaderTest}'s reason: a source declared by
 * a datapack is the only kind that exists, and an office built by calling a constructor would test
 * a shape no pack can author.
 */
class TheByPositionArmAdmitsNobodyUntilAnOfficeNamesOneTest {
	private static final long SEED = 0x4A3_0B05EL;

	private static final RegionId REGION = RegionId.of(SEED, 2, -3);
	private static final SiteId ORIGIN = SiteId.of(REGION, 0);

	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);

	private static final Identifier CASTELLAN = dwarfcraft("castellan");
	private static final Identifier HAMMERER = dwarfcraft("hammerer");
	private static final Identifier LASHER = dwarfcraft("lasher");
	private static final Identifier BROKER = dwarfcraft("broker");
	private static final Identifier MONARCH = dwarfcraft("monarch");

	private static final Offices SHIPPED = ShippedOffices.load();
	private static final Races PEOPLES = ShippedRaces.load();
	private static final Race DWARVES = PEOPLES.get(TestRaces.DWARF).orElseThrow();

	private static final int YEAR = 240;
	private static final int BORN_LONG_AGO = 100;

	/**
	 * <b>The cause.</b> Every shipped office leaves the source empty, read off the table the arm
	 * itself reads. A pack is free to declare one — that is what the field is for — and the day the
	 * shipped data does, the emptiness below stops being the shipped world and this says so first.
	 */
	@Test
	void noShippedOfficeNamesAByPositionSource() {
		Set<String> naming = new TreeSet<>();

		for (Office office : SHIPPED.all()) {
			if (!office.byPosition().isEmpty()) {
				naming.add(office.id() + " -> " + office.byPosition());
			}
		}

		assertEquals(Set.of(), naming,
				"a shipped office names a by-position source. The arm now seats somebody through "
						+ "the declared rule where it seated nobody before, and every seat it takes "
						+ "is one the residue cascade no longer reaches (§1.2)");
	}

	/**
	 * <b>And the outcome.</b> Every shipped office, offered to somebody already holding every other
	 * shipped office — the whole of the pool the arm could possibly draw from — and nobody is
	 * seated. Walked over the table rather than named, so an office added to the shipped data is
	 * covered by this on the day it lands.
	 */
	@Test
	void theArmSeatsNobodyForAnyShippedOffice() {
		World world = new World();
		Map<Identifier, FigureId> holders = new HashMap<>();

		for (Identifier office : SHIPPED.ids()) {
			holders.put(office, world.member(BORN_LONG_AGO).id());
		}

		for (Office target : SHIPPED.all()) {
			List<Seat> standing = new ArrayList<>();
			int index = 1;

			for (Identifier office : SHIPPED.ids()) {
				standing.add(seat(office, index++).install(holders.get(office)));
			}

			assertEquals(Optional.empty(),
					ByPositionArm.fill(opening(target, standing), world, PEOPLES, SHIPPED,
							RandomSource.create(SEED)),
					() -> "the by-position arm seated somebody in " + target + ", which names no "
							+ "source; an office declaring none admits nobody through the arm and "
							+ "the seat is the residue cascade's (§6)");
		}
	}

	/**
	 * <b>The contrast, and the half that says the arm exists.</b> One pack office naming one
	 * shipped one, and its holder takes the seat.
	 */
	@Test
	void anOfficeNamingASourceSeatsItsHolder(@TempDir Path pack) throws IOException {
		Offices table = castellanNaming(pack, HAMMERER);
		World world = new World();
		FigureId hammerer = world.member(BORN_LONG_AGO).id();

		assertEquals(Optional.of(hammerer),
				ByPositionArm.fill(
						opening(table.get(CASTELLAN).orElseThrow(),
								List.of(seat(HAMMERER, 1).install(hammerer))),
						world, PEOPLES, table, RandomSource.create(SEED)),
				"an office naming a by-position source refused the holder of the office it names, "
						+ "which is the one thing the arm admits anybody for (§1.2)");
	}

	/** Somebody sitting in an office the source does not name is not in the pool at all. */
	@Test
	void aHolderOfSomeOtherOfficeIsNotACandidate(@TempDir Path pack) throws IOException {
		Offices table = castellanNaming(pack, HAMMERER);
		World world = new World();

		assertEquals(Optional.empty(),
				ByPositionArm.fill(
						opening(table.get(CASTELLAN).orElseThrow(),
								List.of(seat(BROKER, 1).install(world.member(BORN_LONG_AGO).id()))),
						world, PEOPLES, table, RandomSource.create(SEED)),
				"the arm seated somebody who holds none of the offices its source names");
	}

	/**
	 * The source is the gate the arm adds and not the gate list it replaces: a child holding the
	 * named office is still a child (§6.2). Driven off the people's own {@code adult_age}, so a
	 * pack moving the threshold moves the fixture.
	 */
	@Test
	void theWholeGateListStillRuns(@TempDir Path pack) throws IOException {
		Offices table = castellanNaming(pack, HAMMERER);
		World world = new World();
		FigureId child = world.member(YEAR - DWARVES.adultAge() + 1).id();

		assertEquals(Optional.empty(),
				ByPositionArm.fill(
						opening(table.get(CASTELLAN).orElseThrow(),
								List.of(seat(HAMMERER, 1).install(child))),
						world, PEOPLES, table, RandomSource.create(SEED)),
				"a dwarf under their people's adult age was seated because they held the office the "
						+ "source names. The arm passes the source to the gate list rather than "
						+ "asking it instead of the list (§1.5)");
	}

	/** And a stranger holding it is still a stranger: the membership gate is asked here too. */
	@Test
	void aStrangerHoldingTheNamedOfficeIsRefused(@TempDir Path pack) throws IOException {
		Offices table = castellanNaming(pack, HAMMERER);
		World world = new World();
		FigureId stranger = world.stranger(BORN_LONG_AGO).id();

		assertEquals(Optional.empty(),
				ByPositionArm.fill(
						opening(table.get(CASTELLAN).orElseThrow(),
								List.of(seat(HAMMERER, 1).install(stranger))),
						world, PEOPLES, table, RandomSource.create(SEED)),
				"somebody with no member link to the entity whose seat this is was seated by the "
						+ "by-position arm (§6.2)");
	}

	/**
	 * The precedence gate outranks the source: an office naming one more senior than itself is a
	 * declaration that reads as a rule and seats nobody, because taking the seat would not be
	 * moving up (§7.4).
	 */
	@Test
	void aSourceMoreSeniorThanTheSeatSeatsNobody(@TempDir Path pack) throws IOException {
		Offices table = castellanNaming(pack, MONARCH);
		World world = new World();

		assertEquals(Optional.empty(),
				ByPositionArm.fill(
						opening(table.get(CASTELLAN).orElseThrow(),
								List.of(seat(MONARCH, 1).install(world.member(BORN_LONG_AGO).id()))),
						world, PEOPLES, table, RandomSource.create(SEED)),
				"the monarch was seated in an office below the throne. The by-position source says "
						+ "who may be considered; precedence says the move has to be up (§7.4)");
	}

	/** A source naming an office no pack declares is an absence, and an absence seats nobody. */
	@Test
	void aSourceNamingAnOfficeNothingDeclaresSeatsNobody(@TempDir Path pack) throws IOException {
		Offices table = castellanNaming(pack, dwarfcraft("chancellor"));
		World world = new World();

		assertEquals(Optional.empty(),
				ByPositionArm.fill(
						opening(table.get(CASTELLAN).orElseThrow(),
								List.of(seat(HAMMERER, 1).install(world.member(BORN_LONG_AGO).id()))),
						world, PEOPLES, table, RandomSource.create(SEED)),
				"a source naming an office the table cannot resolve admitted the holder of a "
						+ "different one; a dangling id is an absence (§S3.6.3)");
	}

	/**
	 * <b>§10.1: a single candidate consumes no draw.</b> Asserted as stream parity rather than by
	 * counting calls — the arm is handed a source whose next value is then compared against an
	 * untouched one of the same seed, so a draw spent anywhere inside the arm moves it.
	 */
	@Test
	void oneCandidateSpendsNoRandomness(@TempDir Path pack) throws IOException {
		Offices table = castellanNaming(pack, HAMMERER);
		World world = new World();
		RandomSource spent = RandomSource.create(SEED);

		assertTrue(ByPositionArm.fill(
				opening(table.get(CASTELLAN).orElseThrow(),
						List.of(seat(HAMMERER, 1).install(world.member(BORN_LONG_AGO).id()))),
				world, PEOPLES, table, spent).isPresent(),
				"the fixture seated nobody, so this measured the draw of an arm that did nothing");

		assertEquals(RandomSource.create(SEED).nextInt(Integer.MAX_VALUE),
				spent.nextInt(Integer.MAX_VALUE),
				"the arm spent a draw on a pool of one. A single candidate is taken "
						+ "deterministically (§10.1), and §11's parity census measures a world where "
						+ "that is every seat");
	}

	/** And one person holding two of the named offices is one candidate, not two. */
	@Test
	void holdingTwoOfTheNamedOfficesIsOneCandidate(@TempDir Path pack) throws IOException {
		Offices table = castellanNaming(pack, HAMMERER, LASHER);
		World world = new World();
		FigureId both = world.member(BORN_LONG_AGO).id();
		RandomSource spent = RandomSource.create(SEED);

		assertEquals(Optional.of(both),
				ByPositionArm.fill(
						opening(table.get(CASTELLAN).orElseThrow(),
								List.of(seat(HAMMERER, 1).install(both), seat(LASHER, 2).install(both))),
						world, PEOPLES, table, spent));
		assertEquals(RandomSource.create(SEED).nextInt(Integer.MAX_VALUE),
				spent.nextInt(Integer.MAX_VALUE),
				"one person appeared in the pool twice, so the arm drew uniformly over a pool of "
						+ "two that holds one candidate — which spends a draw and is not uniform "
						+ "over people");
	}

	/**
	 * <b>§10.2: several candidates are a uniform draw</b>, not the first eligible and not a score.
	 * Two holders and enough draws that a first-eligible pick would show as one name.
	 *
	 * <p>One stream advanced 64 times rather than 64 seeds: the first value a legacy source gives
	 * for a small seed is not spread over a two-element pool at all, so a fixture built out of seeds
	 * 0..63 measures that scramble instead of this arm.
	 */
	@Test
	void severalCandidatesAreAUniformDraw(@TempDir Path pack) throws IOException {
		Offices table = castellanNaming(pack, HAMMERER, LASHER);
		World world = new World();
		FigureId hammerer = world.member(BORN_LONG_AGO).id();
		FigureId lasher = world.member(BORN_LONG_AGO).id();
		List<Seat> standing =
				List.of(seat(HAMMERER, 1).install(hammerer), seat(LASHER, 2).install(lasher));

		Set<FigureId> seated = new LinkedHashSet<>();
		RandomSource random = RandomSource.create(SEED);

		for (int draw = 0; draw < 64; draw++) {
			ByPositionArm.fill(opening(table.get(CASTELLAN).orElseThrow(), standing), world, PEOPLES,
					table, random).ifPresent(seated::add);
		}

		assertEquals(Set.of(hammerer, lasher), seated,
				"64 draws seated " + seated.size() + " of the 2 candidates. A pick that is always "
						+ "the same name is the first-eligible pick §10.2 says this is not");
	}

	/** And the same seed seats the same person, or the pass is not reproducible. */
	@Test
	void theSameSeedSeatsTheSamePerson(@TempDir Path pack) throws IOException {
		Offices table = castellanNaming(pack, HAMMERER, LASHER);
		World world = new World();
		List<Seat> standing = List.of(seat(HAMMERER, 1).install(world.member(BORN_LONG_AGO).id()),
				seat(LASHER, 2).install(world.member(BORN_LONG_AGO).id()));

		Optional<FigureId> once = ByPositionArm.fill(
				opening(table.get(CASTELLAN).orElseThrow(), standing), world, PEOPLES, table,
				RandomSource.create(SEED));

		assertEquals(once, ByPositionArm.fill(opening(table.get(CASTELLAN).orElseThrow(), standing),
				world, PEOPLES, table, RandomSource.create(SEED)));
		assertTrue(once.isPresent(), "the fixture seated nobody twice, which agrees for the wrong "
				+ "reason");
	}

	/**
	 * A seat naming a holder the ledger can no longer produce is skipped, not thrown over: the
	 * drain's own degrade, one table across (§S2.3).
	 */
	@Test
	void aHolderTheLedgerCannotProduceIsSkipped(@TempDir Path pack) throws IOException {
		Offices table = castellanNaming(pack, HAMMERER, LASHER);
		World world = new World();
		FigureId forgotten = FigureId.of(REGION, 4096);
		FigureId known = world.member(BORN_LONG_AGO).id();

		assertEquals(Optional.of(known),
				ByPositionArm.fill(
						opening(table.get(CASTELLAN).orElseThrow(),
								List.of(seat(HAMMERER, 1).install(forgotten),
										seat(LASHER, 2).install(known))),
						world, PEOPLES, table, RandomSource.create(SEED)),
				"a figure the world cannot produce either aborted the arm or was counted as a "
						+ "candidate; resolution always answers and may answer with nothing (§S2.3)");
	}

	/**
	 * An office naming itself is refused by the load. The arm would require a candidate to already
	 * hold the seat being filled and the precedence gate refuses the equal rank, so the declaration
	 * reads as a rule and seats nobody — the silent unfillable seat §7.1's guard exists for.
	 */
	@Test
	void anOfficeNamingItselfFailsTheLoad(@TempDir Path pack) throws IOException {
		write(pack, "castellan", "{\"precedence\": 30, \"population_threshold\": 0, "
				+ "\"by_position\": [\"dwarfcraft:castellan\"]}");

		IllegalStateException thrown = assertThrows(IllegalStateException.class,
				() -> ShippedOffices.load(List.of(TestPacks.SHIPPED, pack)));

		assertTrue(thrown.getMessage().contains("office/castellan.json"), thrown.getMessage());
		assertTrue(thrown.getMessage().contains("names itself"), thrown.getMessage());
	}

	/**
	 * The field is a list of ids in the file and the set the arm reads, and the loader is what makes
	 * one the other — so the fixtures above are packs rather than constructor calls.
	 */
	@Test
	void theSourceIsLoadedFromTheFileRatherThanNamedInJava(@TempDir Path pack) throws IOException {
		Office castellan = castellanNaming(pack, HAMMERER, LASHER).get(CASTELLAN).orElseThrow();

		assertEquals(Set.of(HAMMERER, LASHER), castellan.byPosition(),
				"the by-position source did not survive the load, so every fixture below it is "
						+ "asserting against an office that names nothing");
	}

	/** The pack office, loaded over the shipped table, naming {@code source} by position. */
	private static Offices castellanNaming(Path pack, Identifier... source) throws IOException {
		List<String> quoted = new ArrayList<>();

		for (Identifier office : source) {
			quoted.add("\"" + office + "\"");
		}

		write(pack, "castellan", "{\"precedence\": 30, \"population_threshold\": 0, "
				+ "\"by_position\": [" + String.join(", ", quoted) + "]}");

		return ShippedOffices.load(List.of(TestPacks.SHIPPED, pack));
	}

	private static void write(Path pack, String office, String json) throws IOException {
		Path file = pack.resolve("data/dwarfcraft/dwarfcraft/office/" + office + ".json");
		Files.createDirectories(file.getParent());
		Files.writeString(file, json);
	}

	/** The vacancy being filled at index 0, with {@code standing} already seated beside it. */
	private static Opening opening(Office office, List<Seat> standing) {
		Seat.Vacant vacancy = seat(office.id(), 0);
		List<Seat> seats = new ArrayList<>();

		seats.add(vacancy);
		seats.addAll(standing);

		return new Opening(vacancy, office, seats, YEAR);
	}

	private static Seat.Vacant seat(Identifier office, int index) {
		return Seat.materialised(MOUNTAINHOME, office, index).activated();
	}

	private static Identifier dwarfcraft(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}

	/**
	 * The ledger the fixtures are minted out of, and the {@link Candidates} seam the arm reads them
	 * back through — so a seat's holder is somebody the mint made and the ties are the ones the
	 * founding writes, rather than a record assembled for the assertion.
	 */
	private static final class World implements Candidates {
		private static final Name NAME = new Name(dwarfcraft("dwarvish"), dwarfcraft("person"),
				List.of(new Name.Part(dwarfcraft("iron"), dwarfcraft("noun"))));

		private final PopulationPoolData pools = new PopulationPoolData();
		private final FigureLedger figures;
		private final Map<FigureId, Candidate> known = new HashMap<>();

		private int minted;

		private World() {
			pools.establish(ORIGIN, TestRaces.DWARF, 4096);
			figures = new FigureLedger(new FigureLedgerData(), new TombstoneLedgerData(),
					new PooledRegionStorage(pools));
		}

		@Override
		public Optional<Candidate> at(FigureId figure) {
			return Optional.ofNullable(known.get(figure));
		}

		/** Somebody the founding wrote a membership of the mountainhome for. */
		private Candidate member(int birthYear) {
			Figure figure = mint(birthYear);

			return remember(new Candidate(figure,
					List.of(FigureEntityLink.member(figure.id(), MOUNTAINHOME))));
		}

		/** Somebody the history holds no tie for, which is what the member gate refuses. */
		private Candidate stranger(int birthYear) {
			return remember(Candidate.of(mint(birthYear)));
		}

		private Candidate remember(Candidate candidate) {
			known.put(candidate.id(), candidate);
			return candidate;
		}

		private Figure mint(int birthYear) {
			return new ProfessionMint(figures).professionTaken(ORIGIN,
					FigureDraft.living(FigureId.of(REGION, minted++), NAME, TestRaces.DWARF,
							birthYear, ActorDrafts.UNEXPLAINED, Optional.of(ORIGIN), Genome.EMPTY));
		}
	}
}
