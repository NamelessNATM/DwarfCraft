package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

/**
 * V4.2's done-criterion (§6, §10.1): the pick over what the heir walk answers with, and the
 * fall-through when it answers with nobody.
 *
 * <p>Three claims and one shape. One heir is taken deterministically and <b>spends nothing</b> —
 * DF's {@code n <= 1} branch never reaching the generator, not a uniform draw over a pool of one.
 * Several are a uniform draw over the generation the walk stopped at. Zero is not an answer to the
 * caller at all: it is {@link ByPositionArm}'s opening, which is why that arm was built first (§1.6).
 *
 * <h2>The two traps this file is written around</h2>
 *
 * <p><b>The single-candidate case is asserted by stream position, not by outcome.</b> A pool of one
 * answers with the same person whether or not a draw was spent on it, so an assertion on the
 * returned id measures nothing: the arm is handed a source, and that source is afterwards compared
 * against an untouched one of the same seed. A draw spent anywhere inside the arm moves it.
 *
 * <p><b>The uniform draw is asserted by advancing one stream, not by varying seeds.</b> V4.3 hit
 * this already: a legacy source's <em>first</em> value is not spread over a two-element pool for
 * small seeds at all, so a fixture built out of seeds 0..63 measures that scramble and reports a
 * uniform draw as a first-eligible pick. One stream, run forward, is the arm's own sequence.
 *
 * <p>And the fall-through is asserted where it happens rather than inferred from an empty return. An
 * empty answer is what a dry search <em>and</em> a bare return of the empty gather both look like
 * from outside, so what is asserted is that the by-position arm resolved its own pool — through the
 * {@link Candidates} seam, for somebody the walk never reaches — and, on the complement, that it did
 * not, because an heir was found.
 *
 * <h2>The gate is a test predicate and the office is a pack</h2>
 *
 * <p>The walk's gate refuses exactly the people the fixture names, for {@link HeirGate}'s reason:
 * driving it through §6.2 would refuse a candidate for being nine or being a stranger, and the
 * assertions here are about where the pick sits rather than about who passes. The fall-through's
 * gate list is the real one, because that is the arm being fallen into — and its office is loaded
 * from a pack, because a by-position source is a thing only a datapack declares
 * ({@link OfficeLoaderTest}).
 */
class TheHeirPickSpendsNothingOnOneAndFallsThroughOnNoneTest {
	private static final long SEED = 0x4A2_B10DL;

	private static final RegionId REGION = RegionId.of(SEED, 3, -1);
	private static final SiteId ORIGIN = SiteId.of(REGION, 0);
	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);

	private static final Identifier CASTELLAN = dwarfcraft("castellan");
	private static final Identifier HAMMERER = dwarfcraft("hammerer");
	private static final Identifier MONARCH = dwarfcraft("monarch");

	private static final Offices SHIPPED = ShippedOffices.load();

	private static final Races PEOPLES = ShippedRaces.load();
	private static final Race DWARVES = PEOPLES.get(TestRaces.DWARF).orElseThrow();

	private static final int YEAR = 240;
	private static final int BORN = 100;

	/**
	 * <b>§10.1, and the whole of the finding: one heir consumes no draw at all.</b> Asserted as
	 * stream parity — the arm's source is compared against an untouched one of the same seed after
	 * the fill — because the outcome is the same either way and an assertion on it would pass for an
	 * arm that drew.
	 */
	@Test
	void oneHeirIsTakenAndSpendsNothing() {
		World world = new World();
		FigureId king = world.alive();
		FigureId heir = world.alive();

		world.begets(king, heir);

		RandomSource spent = RandomSource.create(SEED);

		assertEquals(Optional.of(heir), world.fill(king, spent),
				"the one qualifying child did not take the seat");
		assertEquals(RandomSource.create(SEED).nextInt(Integer.MAX_VALUE),
				spent.nextInt(Integer.MAX_VALUE),
				"the arm spent a draw on a generation of one. A single candidate is taken "
						+ "deterministically — DF's n <= 1 branch never calls the generator — and "
						+ "§11's parity census measures a world where that is every seat (§10.1)");
	}

	/**
	 * And one <em>surviving</em> heir out of a generation of three is still one: the pool the pick
	 * sees is what the gate admitted, so the two refused siblings cost nothing either.
	 */
	@Test
	void oneAdmittedChildOutOfSeveralStillSpendsNothing() {
		World world = new World();
		FigureId king = world.alive();
		FigureId heir = world.alive();

		world.begets(king, world.refused(), heir, world.refused());

		RandomSource spent = RandomSource.create(SEED);

		assertEquals(Optional.of(heir), world.fill(king, spent));
		assertEquals(RandomSource.create(SEED).nextInt(Integer.MAX_VALUE),
				spent.nextInt(Integer.MAX_VALUE),
				"the arm drew over the generation rather than over the candidates it admitted");
	}

	/**
	 * <b>§10.2: several heirs are a uniform draw.</b> Two qualifying children and one stream run
	 * forward 64 times — one stream rather than 64 seeds, which is V4.3's trap: a legacy source's
	 * first value over a two-element pool is constant across small seeds, so a seed-varying fixture
	 * reports a first-eligible pick as uniform and a uniform draw as first-eligible, depending on
	 * which way the scramble fell.
	 */
	@Test
	void severalHeirsAreAUniformDraw() {
		World world = new World();
		FigureId king = world.alive();
		FigureId elder = world.alive();
		FigureId younger = world.alive();

		world.begets(king, elder, younger);

		Set<FigureId> seated = new LinkedHashSet<>();
		RandomSource random = RandomSource.create(SEED);

		for (int draw = 0; draw < 64; draw++) {
			world.fill(king, random).ifPresent(seated::add);
		}

		assertEquals(Set.of(elder, younger), seated,
				"64 draws down one stream seated " + seated.size() + " of the 2 heirs. A pick that "
						+ "is always the same name is the eldest-first pick §10.2 says this is not");
	}

	/** And a generation of two spends a draw — the counterpart of the one that does not. */
	@Test
	void severalHeirsSpendADraw() {
		World world = new World();
		FigureId king = world.alive();

		world.begets(king, world.alive(), world.alive());

		RandomSource spent = RandomSource.create(SEED);

		assertTrue(world.fill(king, spent).isPresent());
		assertTrue(
				RandomSource.create(SEED).nextInt(Integer.MAX_VALUE) != spent
						.nextInt(Integer.MAX_VALUE),
				"the arm took one of two heirs without touching the stream, so the pick is "
						+ "positional rather than a draw (§10.2)");
	}

	/**
	 * The draw is over the generation the walk stopped at, whichever one that is: two qualifying
	 * grandchildren under a generation that all failed are two candidates, not a descent that picks
	 * a branch first.
	 */
	@Test
	void aGrandchildGenerationIsDrawnOverWhole() {
		World world = new World();
		FigureId king = world.alive();
		FigureId son = world.refused();
		FigureId daughter = world.refused();
		FigureId first = world.alive();
		FigureId second = world.alive();

		world.begets(king, son, daughter);
		world.begets(son, first);
		world.begets(daughter, second);

		Set<FigureId> seated = new LinkedHashSet<>();
		RandomSource random = RandomSource.create(SEED);

		for (int draw = 0; draw < 64; draw++) {
			world.fill(king, random).ifPresent(seated::add);
		}

		assertEquals(Set.of(first, second), seated,
				"the pick ran over one failed child's descendants rather than over the generation. "
						+ "A generation is walked whole before the exit is tested precisely so that "
						+ "two qualifying grandchildren are two candidates (§1.6)");
	}

	/** The same seed seats the same heir, or the pass is not reproducible (§11). */
	@Test
	void theSameSeedSeatsTheSameHeir() {
		World world = new World();
		FigureId king = world.alive();

		world.begets(king, world.alive(), world.alive());

		Optional<FigureId> once = world.fill(king, RandomSource.create(SEED));

		assertEquals(once, world.fill(king, RandomSource.create(SEED)));
		assertTrue(once.isPresent(),
				"the fixture seated nobody twice, which agrees for the wrong reason");
	}

	/**
	 * <b>Zero heirs land in the by-position arm, and the landing is what is asserted.</b> The king
	 * is childless; a hammerer who is no relation of his holds the office the castellan's source
	 * names. What says the fall-through happened is that the arm <em>resolved the hammerer</em> — a
	 * figure the walk cannot reach through any lineage, so the only thing that could have asked for
	 * him is the by-position pool — rather than that something came back.
	 */
	@Test
	void aDrySearchLandsInTheByPositionArm(@TempDir Path pack) throws IOException {
		World world = new World();
		Offices table = castellanNaming(pack, HAMMERER);
		FigureId king = world.alive();
		FigureId hammerer = world.alive();

		Optional<FigureId> seated =
				world.fill(king, table, List.of(seat(HAMMERER, 1).install(hammerer)),
						RandomSource.create(SEED));

		assertEquals(1, world.resolutions(hammerer),
				"the heir search came up dry and the by-position arm never built a pool. An empty "
						+ "gather is that arm's opening and not an answer to the caller — the "
						+ "fall-through of §1.6, which is why V4.3 landed before this (§6)");
		assertEquals(Optional.of(hammerer), seated,
				"the arm fell through and then seated somebody else");
	}

	/**
	 * And it lands there even when that arm declines too: the hammerer is a child by his people's
	 * own {@code adult_age}, the real gate list refuses him, and the seat is left for the residue
	 * cascade. Still asserted on the resolve rather than on the empty return, which is the one
	 * result a bare {@code return heirs} would produce for free.
	 */
	@Test
	void aDrySearchTheByPositionArmAlsoDeclinesStillReachesIt(@TempDir Path pack) throws IOException {
		World world = new World();
		Offices table = castellanNaming(pack, HAMMERER);
		FigureId king = world.alive();
		FigureId child = world.child();

		Optional<FigureId> seated = world.fill(king, table,
				List.of(seat(HAMMERER, 1).install(child)), RandomSource.create(SEED));

		assertEquals(1, world.resolutions(child),
				"nothing resolved the holder of the named office, so the empty answer below is the "
						+ "gather being handed back rather than the by-position arm declining");
		assertEquals(Optional.empty(), seated,
				"a dwarf under their people's adult age was seated by the arm the heir search fell "
						+ "through into (§6.2)");
	}

	/**
	 * <b>The complement, and it is the half that says the fall-through is a fall-through.</b> The
	 * same office naming the same source, an eligible hammerer standing in the same seat — and a
	 * living heir. The heir takes it and the by-position pool is never built, asserted the same way:
	 * nothing ever asked the world to produce the hammerer.
	 */
	@Test
	void anHeirIsFoundAndTheByPositionArmIsNeverReached(@TempDir Path pack) throws IOException {
		World world = new World();
		Offices table = castellanNaming(pack, HAMMERER);
		FigureId king = world.alive();
		FigureId heir = world.alive();
		FigureId hammerer = world.alive();

		world.begets(king, heir);

		assertEquals(Optional.of(heir), world.fill(king, table,
				List.of(seat(HAMMERER, 1).install(hammerer)), RandomSource.create(SEED)));
		assertEquals(0, world.resolutions(hammerer),
				"the by-position pool was built although the heir search answered. The second arm "
						+ "is the fall-through from the first and not a second opinion on it (§6)");
	}

	/**
	 * A line that is all dead is dry the same way a line that never existed is: the walk's own
	 * liveness test, not the gates, and the fall-through is the same one.
	 */
	@Test
	void aLineThatIsAllDeadFallsThroughToo(@TempDir Path pack) throws IOException {
		World world = new World();
		Offices table = castellanNaming(pack, HAMMERER);
		FigureId king = world.alive();
		FigureId hammerer = world.alive();

		world.begets(king, world.dead(), world.dead());

		assertEquals(Optional.of(hammerer), world.fill(king, table,
				List.of(seat(HAMMERER, 1).install(hammerer)), RandomSource.create(SEED)));
	}

	/**
	 * The fall-through is handed the stream unspent: the walk answered with nobody, and a walk
	 * spends nothing. So a by-position pool of one seats its holder for free through both arms at
	 * once, which is what §11 measures a world of single candidates against.
	 */
	@Test
	void theFallThroughIsHandedTheStreamUnspent(@TempDir Path pack) throws IOException {
		World world = new World();
		Offices table = castellanNaming(pack, HAMMERER);
		FigureId king = world.alive();
		FigureId hammerer = world.alive();
		RandomSource spent = RandomSource.create(SEED);

		assertEquals(Optional.of(hammerer),
				world.fill(king, table, List.of(seat(HAMMERER, 1).install(hammerer)), spent));
		assertEquals(RandomSource.create(SEED).nextInt(Integer.MAX_VALUE),
				spent.nextInt(Integer.MAX_VALUE),
				"a draw was spent across a dry heir search and a by-position pool of one, neither "
						+ "of which spends one (§10.1)");
	}

	/**
	 * The pack castellan naming {@code source} by position, loaded over the shipped table — because
	 * a by-position source is a thing only a datapack declares, and an office built by calling a
	 * constructor would be a shape no pack can author ({@link OfficeLoaderTest}).
	 */
	private static Offices castellanNaming(Path pack, Identifier... source) throws IOException {
		List<String> quoted = new ArrayList<>();

		for (Identifier office : source) {
			quoted.add("\"" + office + "\"");
		}

		Path file = pack.resolve("data/dwarfcraft/dwarfcraft/office/castellan.json");
		Files.createDirectories(file.getParent());
		Files.writeString(file, "{\"precedence\": 30, \"population_threshold\": 0, "
				+ "\"by_position\": [" + String.join(", ", quoted) + "]}");

		return ShippedOffices.load(List.of(TestPacks.SHIPPED, pack));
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
	 * The tree, the ledger and both seams — V4.1's fixture with the resolution record kept, because
	 * "the by-position arm ran" is asserted as "something asked the world for a figure the walk
	 * cannot reach".
	 */
	private final class World implements Candidates, Lineage {
		private static final Name NAME = new Name(dwarfcraft("dwarvish"), dwarfcraft("person"),
				List.of(new Name.Part(dwarfcraft("iron"), dwarfcraft("noun"))));

		private final PopulationPoolData pools = new PopulationPoolData();
		private final FigureLedger figures;
		private final Map<FigureId, Candidate> known = new HashMap<>();
		private final Map<FigureId, List<FigureId>> children = new HashMap<>();
		private final Map<FigureId, Integer> resolutions = new HashMap<>();
		private final Set<FigureId> refused = new LinkedHashSet<>();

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
			return children.getOrDefault(figure, List.of());
		}

		/**
		 * The arm over the shipped throne, which names no by-position source — so a dry search falls
		 * through, that arm answers with nobody without touching the stream, and what is left under
		 * measurement is the pick alone.
		 */
		private Optional<FigureId> fill(FigureId departing, RandomSource random) {
			return fill(departing, MONARCH, SHIPPED, List.of(), random);
		}

		/** The arm over the pack castellan, whose source the fall-through has something to read. */
		private Optional<FigureId> fill(FigureId departing, Offices table, List<Seat> standing,
				RandomSource random) {
			return fill(departing, CASTELLAN, table, standing, random);
		}

		private Optional<FigureId> fill(FigureId departing, Identifier office, Offices table,
				List<Seat> standing, RandomSource random) {
			return HeirArm.fill(opening(table.get(office).orElseThrow(), standing), departing, this,
					this, candidate -> !refused.contains(candidate.id()), PEOPLES, table, random);
		}

		private void begets(FigureId parent, FigureId... born) {
			children.put(parent, List.of(born));
		}

		private int resolutions(FigureId figure) {
			return resolutions.getOrDefault(figure, 0);
		}

		/** Somebody the fixture's gate admits and the real gate list does too. */
		private FigureId alive() {
			return mint(BORN);
		}

		/** Somebody the fixture's gate refuses, for no reason the gate list would recognise. */
		private FigureId refused() {
			FigureId figure = alive();
			refused.add(figure);
			return figure;
		}

		/** Somebody under their people's own adult age, which is what §6.2 refuses. */
		private FigureId child() {
			return mint(YEAR - DWARVES.adultAge() + 1);
		}

		private FigureId dead() {
			return remember(mint(FigureDraft
					.living(next(), NAME, TestRaces.DWARF, BORN, ActorDrafts.UNEXPLAINED,
							Optional.of(ORIGIN), Genome.EMPTY)
					.died(YEAR - 1, dwarfcraft("old_age"))));
		}

		private FigureId mint(int birthYear) {
			return remember(mint(FigureDraft.living(next(), NAME, TestRaces.DWARF, birthYear,
					ActorDrafts.UNEXPLAINED, Optional.of(ORIGIN), Genome.EMPTY)));
		}

		private Figure mint(FigureDraft draft) {
			return new ProfessionMint(figures).professionTaken(ORIGIN, draft);
		}

		private FigureId remember(Figure figure) {
			known.put(figure.id(),
					new Candidate(figure, List.of(FigureEntityLink.member(figure.id(), MOUNTAINHOME))));
			return figure.id();
		}

		private FigureId next() {
			return FigureId.of(REGION, minted++);
		}
	}
}
