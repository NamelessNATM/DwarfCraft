package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.history.PlacementPool.Placement;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.race.CivTemplate;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.sizing.CivilizationCount;
import com.dwarfcraft.sim.region.RegionPos;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * T2.5: §S3.2.3's placement loop — the countdown, the refill, and the stall detector that ends a
 * founding the terrain cannot support.
 *
 * <p>The refill path is tested as an ordinary case rather than an edge one, because at three
 * templates it is: a cycle is three pairs, so any dial above three crosses a refill and the shipped
 * default of nine crosses three of them.
 */
class CivPlacementTest {
	private static final long SEED = 0xC1F5;

	private static final Identifier DWARF = id("dwarf");
	private static final Identifier ELF = id("elf");
	private static final Identifier GOBLIN = id("goblin");

	/**
	 * The ordinary founding: the shipped default of nine over a pool of three pairs, which is three
	 * cycles and two refills that had to happen mid-founding.
	 */
	@Test
	void aFoundingCrossesRefillsAndSeatsTheWholeDial() {
		PlacementPool pool = shipped();
		CivPlacement.Report report = place(CivilizationCount.CAP, pool);

		assertEquals(CivilizationCount.CAP, report.placed().size(), "the dial was not seated");
		assertEquals(0, report.shortfall());
		assertFalse(report.stalled());
		assertEquals(ShortfallCause.SEATED_IN_FULL, report.cause(),
				"a founding that seated its dial reported a reason for falling short of it");
		assertEquals(0, report.unseated());
		assertEquals(3, report.refills(), "nine civilizations out of a three-pair pool is three cycles");

		assertEquals(List.of(3, 3, 3), List.of(pool.placedCount(template(pool, "mountain")),
				pool.placedCount(template(pool, "forest")), pool.placedCount(template(pool, "evil"))),
				"a dealt pool seats each template evenly; a sampled one would not");
	}

	/** The refill is not an edge case: one more than a cycle already needs one. */
	@Test
	void theRefillPathRunsInAnOrdinaryWorld() {
		assertEquals(1, place(3, shipped()).refills(), "a dial of exactly one cycle refills once");
		assertEquals(2, place(4, shipped()).refills(), "one civilization more crosses a refill");
	}

	/** The dial at its bottom. A world asked for no civilizations is not a world that fell short. */
	@Test
	void aDialOfNoneFoundsNothingAndIsNotAStall() {
		PlacementPool pool = shipped();
		CivPlacement.Report report = place(CivilizationCount.NONE, pool);

		assertTrue(report.placed().isEmpty());
		assertFalse(report.stalled(), "zero placed against zero asked is a founding that succeeded");
		assertEquals(0, report.refills(), "a dial of zero never touches the pool");
		assertTrue(pool.isEmpty(), "nor its stream: the pool was never dealt");
	}

	/**
	 * The stall detector, on the exhaustion path. Every template spent, a dial still asking for more:
	 * the founding ends after exactly one barren cycle rather than spinning against an empty refill.
	 */
	@Test
	void aWorldThatSpendsEveryQuotaGivesUpAfterOneBarrenCycle() {
		PlacementPool pool = shipped(1);
		CivPlacement.Report report = place(CivilizationCount.CAP, pool);

		assertEquals(3, report.placed().size(), "a quota of one over three templates seats three");
		assertEquals(CivilizationCount.CAP - 3, report.shortfall());
		assertTrue(report.stalled());
		assertEquals(ShortfallCause.NO_CANDIDATE_PEOPLES, report.cause(),
				"a quota that ran out is nobody left to place, not ground nobody would stand on");
		assertEquals(0, report.unseated(), "no mint was even offered a pair in the barren cycle");
		assertEquals(2, report.refills(), "one cycle that placed three, and one that placed nothing");
	}

	/**
	 * The stall detector, on the mint path, and this is the one that says it is not an attempt limit:
	 * the founder never succeeds, and the loop stops after the single cycle that proved it — not
	 * after some bounded number of tries.
	 */
	@Test
	void aFounderThatNeverSucceedsStallsAfterOneCycle() {
		PlacementPool pool = shipped();
		List<Placement> attempts = new ArrayList<>();

		CivPlacement.Report report = CivPlacement.place(CivilizationCount.MAX, pool,
				RandomSource.create(SEED), (placement, ordinal) -> {
					attempts.add(placement);
					return Optional.empty();
				});

		assertTrue(report.placed().isEmpty());
		assertEquals(CivilizationCount.MAX, report.shortfall());
		assertEquals(ShortfallCause.NOWHERE_TO_STAND, report.cause(),
				"pairs were dealt and none could be seated; that is the world's doing, not the packs'");
		assertEquals(3, report.unseated(), "three pairs were offered and none of them landed");
		assertEquals(1, report.refills(), "one cycle placed nothing, and that ends it");
		assertEquals(3, attempts.size(), "a dial of 300 tried three pairs; a stall is not an attempt "
				+ "limit and it does not scale with the count either");

		for (CivTemplate template : pool.templates()) {
			assertEquals(0, pool.placedCount(template), "a failed mint spent a quota");
		}
	}

	/**
	 * §S3.2.4's second failure reason — no entity definitions — arrives here with no branch written
	 * for it. A pool with nothing in it refills empty, and the second look at that emptiness is a
	 * stall like any other.
	 */
	@Test
	void aPoolWithNoCandidatesStallsWithoutASpecialCase() {
		PlacementPool pool = PlacementPool.of(ShippedRaces.load(), CivTemplates.of(Map.of()));

		assertTrue(pool.candidates().isEmpty(), "the premise: a pack that ships no templates");

		CivPlacement.Report report = place(5, pool);

		assertTrue(report.placed().isEmpty());
		assertEquals(5, report.shortfall());
		assertEquals(ShortfallCause.NO_CANDIDATE_PEOPLES, report.cause());
		assertEquals(0, report.unseated(), "nothing was drawn, so nothing failed to be seated");
		assertEquals(1, report.refills(), "the empty refill is dealt once, then read as a stall");
	}

	/**
	 * The decrement rule, from the failing side: a mint that fails costs the pair it drew and nothing
	 * else. The goblins never found, and the world still seats its whole dial out of the other two.
	 */
	@Test
	void aFailedMintSpendsNeitherTheCountdownNorTheQuota() {
		PlacementPool pool = shipped();
		CivPlacement.Report report = place(CivilizationCount.CAP, pool, refusing(GOBLIN));

		assertEquals(CivilizationCount.CAP, report.placed().size(),
				"the countdown was decremented by a placement that did not happen");
		assertFalse(report.stalled());

		// The reason `unseated` is a count for the report and not the verdict: this founding failed
		// mints all the way through and still seated every civilization it was asked for.
		assertTrue(report.unseated() > 0, "the goblins were refused and nothing counted it");
		assertEquals(ShortfallCause.SEATED_IN_FULL, report.cause());
		assertEquals(0, pool.placedCount(template(pool, "evil")), "a refused mint tallied anyway");

		assertTrue(report.placed().stream().noneMatch(civ -> civ.race().equals(GOBLIN)));

		int mountains = pool.placedCount(template(pool, "mountain"));
		int forests = pool.placedCount(template(pool, "forest"));

		assertEquals(CivilizationCount.CAP, mountains + forests, "the seats went somewhere else");
		assertTrue(Math.abs(mountains - forests) <= 1, "a dealt pool splits the seats evenly between "
				+ "the two templates that could found; " + mountains + " and " + forests
				+ " is a sampled pool");
	}

	/**
	 * The ordinal is the count of <em>completed</em> civilizations, so a world's civilizations are
	 * numbered densely however many mints failed on the way. It is what a {@link CivId} is derived
	 * from, and a gap in it would be an id nothing holds.
	 */
	@Test
	void theOrdinalCountsCompletedCivilizationsAndNothingElse() {
		List<Integer> offered = new ArrayList<>();
		List<Integer> completedSoFar = new ArrayList<>();
		int[] completed = {0};

		CivPlacement.Report report = CivPlacement.place(6, shipped(), RandomSource.create(SEED),
				(placement, ordinal) -> {
					offered.add(ordinal);
					completedSoFar.add(completed[0]);

					if (placement.people().id().equals(GOBLIN)) {
						return Optional.empty();
					}

					completed[0]++;
					return Optional.of(civ(placement, ordinal));
				});

		assertTrue(offered.size() > report.placed().size(),
				"no mint failed, so this proves nothing about what a failure costs");
		assertEquals(completedSoFar, offered,
				"an ordinal was advanced by a mint that did not complete");

		List<CivId> ids = report.placed().stream().map(Civilization::id).toList();

		assertEquals(List.of(CivId.of(SEED, 0), CivId.of(SEED, 1), CivId.of(SEED, 2),
				CivId.of(SEED, 3), CivId.of(SEED, 4), CivId.of(SEED, 5)), ids,
				"a world's civilizations are numbered densely; a gap is an id nothing holds");
	}

	/**
	 * The divergence T2.4 left open, made load-bearing. Our pool drops a spent template at the next
	 * <em>refill</em>; DF erases one over-quota pair at a time and re-tests the new front. Inside the
	 * cycle a template spends its quota in, only DF's mechanism applies — and without it the second
	 * pair of that template is an over-quota placement the pool refuses outright.
	 */
	@Test
	void aPairWhoseTemplateSpentItsQuotaMidCycleIsDiscardedRatherThanPlaced() {
		CivTemplate shared = naming(id("forest"), List.of(ELF, DWARF));
		PlacementPool pool = PlacementPool.of(ShippedRaces.load(), tableOf(shared), 1);

		assertEquals(2, pool.candidates().size(), "the premise: two pairs of one template in a cycle");

		CivPlacement.Report report = place(2, pool);

		assertEquals(1, report.placed().size(), "one quota seats one civilization, whatever the pool "
				+ "still holds of the template that spent it");
		assertEquals(1, report.shortfall());
		assertEquals(ShortfallCause.NO_CANDIDATE_PEOPLES, report.cause(),
				"a pair discarded for its template's quota is not a pair the world had nowhere to put");
		assertEquals(0, report.unseated());
		assertEquals(2, report.refills(), "the second pair was discarded, so its cycle placed nothing "
				+ "beyond the first, and the refill after it is barren");
	}

	/** One seed, one world: the shuffle is the refill's and the loop adds no draw of its own. */
	@Test
	void oneSeedFoundsOneWorld() {
		assertEquals(order(SEED), order(SEED), "one seed founded two different worlds");
		assertNotEquals(order(SEED), order(SEED + 1),
				"two seeds founded the same world; the refill is not reading the stream");
	}

	/**
	 * D11's whole point, from the case that is neither of the pure ones: a world that seats some
	 * civilizations and then cannot seat another is short for a reason about the ground, and it says
	 * so — even though the pool it stalled on still had pairs in it and an earlier cycle had placed
	 * every one it drew.
	 */
	@Test
	void aWorldThatSeatsSomeAndThenNoneBlamesTheGroundAndNotThePacks() {
		PlacementPool pool = shipped();

		// The founder seats the first three and refuses everything after them, which is a people
		// whose founding biomes this world has none of (F1.4) seen from outside the founder.
		CivPlacement.Report report = CivPlacement.place(CivilizationCount.CAP, pool,
				RandomSource.create(SEED), (placement, ordinal) -> ordinal < 3
						? Optional.of(civ(placement, ordinal))
						: Optional.empty());

		assertEquals(3, report.placed().size());
		assertTrue(report.stalled());
		assertEquals(ShortfallCause.NOWHERE_TO_STAND, report.cause());
		assertFalse(pool.candidates().isEmpty(),
				"the premise: the packs still had people to offer, so this was never their failure");
	}

	/**
	 * The count and the reason are one statement. A report that could carry a cause disagreeing with
	 * its own arithmetic would be the second answer §S3.6.4 keeps refusing, and it is refused where
	 * the record is built rather than wherever it is next read.
	 */
	@Test
	void aReportMayNotDisagreeWithItsOwnCause() {
		assertThrows(IllegalArgumentException.class, () -> new CivPlacement.Report(List.of(), 3, 1, 0,
				ShortfallCause.SEATED_IN_FULL), "three short and nothing to explain it");

		assertThrows(IllegalArgumentException.class, () -> new CivPlacement.Report(
				List.of(civ()), 1, 1, 0, ShortfallCause.NOWHERE_TO_STAND),
				"a full founding with a reason for falling short of nothing");
	}

	@Test
	void aNegativeCountIsRefused() {
		PlacementPool pool = shipped();
		RandomSource random = RandomSource.create(SEED);

		assertThrows(IllegalArgumentException.class,
				() -> CivPlacement.place(-1, pool, random, CivPlacementTest::founds));
	}

	/** The peoples of a founding, in the order they were seated. */
	private static List<Identifier> order(long seed) {
		return CivPlacement.place(CivilizationCount.CAP, shipped(), RandomSource.create(seed),
				CivPlacementTest::founds).placed().stream().map(Civilization::race).toList();
	}

	private static CivPlacement.Report place(int asked, PlacementPool pool) {
		return place(asked, pool, people -> true);
	}

	private static CivPlacement.Report place(int asked, PlacementPool pool,
			Predicate<Identifier> founds) {
		return CivPlacement.place(asked, pool, RandomSource.create(SEED), (placement, ordinal) ->
				founds.test(placement.people().id())
						? Optional.of(civ(placement, ordinal))
						: Optional.empty());
	}

	/** A founder that cannot seat {@code people} anywhere — §S3.3's mint failing, from the outside. */
	private static Predicate<Identifier> refusing(Identifier people) {
		return candidate -> !candidate.equals(people);
	}

	/**
	 * What the loop is handed back: a complete civilization or nothing. The name is a placeholder —
	 * composition is §S10.3's and no founder ships yet — and the record is otherwise the real one.
	 */
	/** A founder that can seat anything it is dealt. */
	private static Optional<Civilization> founds(Placement placement, int ordinal) {
		return Optional.of(civ(placement, ordinal));
	}

	private static Civilization civ(Placement placement, int ordinal) {
		return Civilization.founded(CivId.of(SEED, ordinal), placement.template().id(),
				placement.people().id(), new Name(placement.people().language(), id("civilization"),
						List.of(new Name.Part(id("iron"), id("noun")))), 1);
	}

	/** One civilization, for the cases that need a list of the right length and nothing else. */
	private static Civilization civ() {
		return Civilization.founded(CivId.of(SEED, 0), id("mountain"), DWARF,
				new Name(id("dwarvish"), id("civilization"),
						List.of(new Name.Part(id("iron"), id("noun")))), 1);
	}

	private static CivTemplate template(PlacementPool pool, String path) {
		return pool.templates().stream().filter(template -> template.id().getPath().equals(path))
				.findFirst().orElseThrow(() -> new AssertionError("no " + path + " template"));
	}

	private static CivTemplate naming(Identifier template, List<Identifier> races) {
		CivTemplate shipped = ShippedCivTemplates.load().get(template).orElseThrow();

		return new CivTemplate(shipped.id(), shipped.defaultSiteType(), shipped.siteShaping(),
				shipped.ethics(), shipped.values(), shipped.positions(), races, shipped.evil());
	}

	private static CivTemplates tableOf(CivTemplate... templates) {
		Map<Identifier, CivTemplate> byId = new LinkedHashMap<>();

		for (CivTemplate template : templates) {
			byId.put(template.id(), template);
		}

		return CivTemplates.of(byId);
	}

	private static PlacementPool shipped() {
		return PlacementPool.of(ShippedRaces.load(), ShippedCivTemplates.load());
	}

	private static PlacementPool shipped(int quota) {
		return PlacementPool.of(ShippedRaces.load(), ShippedCivTemplates.load(), quota);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
