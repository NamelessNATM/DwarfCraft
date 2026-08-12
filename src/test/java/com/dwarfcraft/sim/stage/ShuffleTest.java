package com.dwarfcraft.sim.stage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorCategories;
import com.dwarfcraft.sim.actor.ActorRoster;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;
import com.dwarfcraft.sim.worklist.WorkListRegistry;
import com.dwarfcraft.sim.worklist.WorkListScope;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * §A5: every work-list is shuffled every year, inside a seeded scope.
 *
 * <p>The claim being tested is not "the order varies" — it is that <b>nobody is favoured</b>. A
 * stable order is systematically biased in a way that is invisible year to year and decisive over
 * three centuries: whoever sits early always acts first, always gets first pick of mates, targets
 * and opportunities, and low-ordinal figures quietly end up owning the history. So the tests below
 * measure position, not variety, and every one of them is run against an unshuffled machine as a
 * control — a fairness test that cannot detect the unfair case is not evidence of anything.
 *
 * <p>Nothing here is flaky. The streams are addressed by {@code (scope, year, stage)} and seeded, so
 * these three hundred years are the same three hundred years on every run and on every machine; a
 * failure is a change in behaviour, never a bad roll.
 */
class ShuffleTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, 3, -2);

	private static final int CAST = 24;
	private static final int YEARS = 300;
	private static final int FIRST_YEAR = 1;

	/** The cast, in mint order — which is the order an unshuffled list would come back in. */
	private static final List<FigureId> CAST_BY_ORDINAL = cast();

	/**
	 * χ² at 23 degrees of freedom, p = 0.001. A fair shuffle exceeds this once in a thousand
	 * worlds; the biased case below exceeds it by four orders of magnitude.
	 */
	private static final double CHI_SQUARED_CRITICAL = 49.73;

	/** §A5, and A3's first done criterion: the same seed and year give the same order, always. */
	@Test
	void theSameSeedAndYearProduceTheSameOrder() {
		List<List<FigureId>> once = orders(true, SEED);
		List<List<FigureId>> again = orders(true, SEED);

		assertEquals(once, again, "three hundred years replayed differently from the same seed");
		assertEquals(YEARS, once.size());
	}

	/** And a different world is a different history: the seed reaches the shuffle. */
	@Test
	void aDifferentSeedProducesADifferentOrder() {
		assertNotEquals(orders(true, SEED), orders(true, SEED ^ 0xFFFF_FFFFL));
	}

	/** Every year is a permutation of the cast: shuffling reorders, it never drops or repeats. */
	@Test
	void everyYearHoldsTheWholeCast() {
		for (List<FigureId> year : orders(true, SEED)) {
			assertEquals(CAST, year.size());
			assertEquals(Set.copyOf(CAST_BY_ORDINAL), Set.copyOf(year));
		}
	}

	/**
	 * <b>The done criterion.</b> Over three hundred simulated years, no figure acts first more often
	 * than chance — and in particular the low-ordinal figures do not.
	 *
	 * <p>Counted over first position rather than mean rank because first position is what the bias
	 * actually buys: first pick of mates, targets and opportunities.
	 */
	@Test
	void noFigureActsFirstMoreOftenThanChance() {
		double shuffled = chiSquaredOverFirstPlace(orders(true, SEED));

		assertTrue(shuffled < CHI_SQUARED_CRITICAL,
			() -> "first place is not uniform across the cast over " + YEARS + " years: χ² = "
					+ shuffled + " against a p=0.001 critical value of " + CHI_SQUARED_CRITICAL);

		// The control. Without the shuffle stage the same measurement must fail loudly, or the test
		// above is passing for a reason that has nothing to do with fairness.
		double stable = chiSquaredOverFirstPlace(orders(false, SEED));

		assertTrue(stable > CHI_SQUARED_CRITICAL * 10,
			() -> "an unshuffled machine passed the fairness measurement; χ² = " + stable);
	}

	/**
	 * And no figure is favoured by position in general, not only at the front. A shuffle that put
	 * the low ordinals in the top third every year would pass a first-place count and still hand
	 * them three centuries of advantage.
	 */
	@Test
	void noFigureSitsHighInTheOrderMoreOftenThanChance() {
		Map<FigureId, Double> means = meanPositions(orders(true, SEED));

		double expected = (CAST - 1) / 2.0;

		// Standard error of a mean of YEARS draws from a uniform rank over CAST positions. Four of
		// them is a wide net on purpose: this test must fail for bias, not for a seed.
		double tolerance = 4 * Math.sqrt((CAST * CAST - 1) / 12.0 / YEARS);

		means.forEach((figure, mean) -> assertTrue(Math.abs(mean - expected) < tolerance,
			() -> figure.display() + " sits at mean position " + mean + ", not " + expected
					+ " ± " + tolerance));

		// Control: unshuffled, the first-minted figure sits at position 0 in all three centuries.
		Map<FigureId, Double> stable = meanPositions(orders(false, SEED));

		assertEquals(0.0, stable.get(CAST_BY_ORDINAL.getFirst()),
			"the control is not actually running in mint order");
	}

	/**
	 * The bias §A5 is about is specifically a correlation with id ordinal. Measured directly:
	 * across the whole run, mean position must not trend with the order figures were minted in.
	 */
	@Test
	void meanPositionDoesNotTrendWithMintOrder() {
		double shuffled = Math.abs(correlationOfOrdinalWithPosition(orders(true, SEED)));

		assertTrue(shuffled < 0.2,
			() -> "mean position correlates with mint ordinal at r = " + shuffled
					+ "; low-ordinal figures are acting early");

		// Unshuffled, ordinal n sits at position n in every year: perfect positive correlation.
		assertEquals(1.0, correlationOfOrdinalWithPosition(orders(false, SEED)), 1e-9,
			"the control should correlate perfectly: mint order is mint order");
	}

	/** Two years must not draw the same permutation from the same stream (§S5.3). */
	@Test
	void eachYearShufflesFromItsOwnStream() {
		List<List<FigureId>> years = orders(true, SEED);

		assertTrue(Set.copyOf(years).size() > YEARS * 0.9,
			"years are repeating their order; they are sharing a stream");
	}

	/**
	 * §A5 says every list, not every actor list. A site list left in mint order would hand the
	 * low-ordinal sites first pick of whatever the per-site step ever distributes.
	 */
	@Test
	void theSiteListIsShuffledToo() {
		List<SiteId> sites = new ArrayList<>();

		for (int ordinal = 0; ordinal < CAST; ordinal++) {
			sites.add(SiteId.of(REGION, ordinal));
		}

		List<List<SiteId>> orders = new ArrayList<>();

		run(true, SEED, sites, context ->
			orders.add(List.copyOf(context.lists().get(WorkListKeys.SITE).members())));

		assertTrue(Set.copyOf(orders).size() > YEARS * 0.9, "the site list is not being shuffled");

		for (List<SiteId> year : orders) {
			assertEquals(Set.copyOf(sites), Set.copyOf(year));
		}
	}

	/** χ² over how often each figure took first place, against a uniform expectation. */
	private static double chiSquaredOverFirstPlace(List<List<FigureId>> orders) {
		Map<FigureId, Integer> firsts = new HashMap<>();

		for (List<FigureId> year : orders) {
			firsts.merge(year.getFirst(), 1, Integer::sum);
		}

		double expected = (double) orders.size() / CAST;
		double chiSquared = 0;

		for (FigureId figure : CAST_BY_ORDINAL) {
			double observed = firsts.getOrDefault(figure, 0);
			chiSquared += Math.pow(observed - expected, 2) / expected;
		}

		return chiSquared;
	}

	private static Map<FigureId, Double> meanPositions(List<List<FigureId>> orders) {
		Map<FigureId, Long> totals = new HashMap<>();

		for (List<FigureId> year : orders) {
			for (int position = 0; position < year.size(); position++) {
				totals.merge(year.get(position), (long) position, Long::sum);
			}
		}

		Map<FigureId, Double> means = new HashMap<>();
		totals.forEach((figure, total) -> means.put(figure, (double) total / orders.size()));
		return means;
	}

	/** Pearson's r between a figure's mint ordinal and their mean position over the run. */
	private static double correlationOfOrdinalWithPosition(List<List<FigureId>> orders) {
		Map<FigureId, Double> means = meanPositions(orders);
		double meanOrdinal = (CAST - 1) / 2.0;
		double meanPosition = 0;

		for (FigureId figure : CAST_BY_ORDINAL) {
			meanPosition += means.get(figure);
		}

		meanPosition /= CAST;

		double covariance = 0;
		double ordinalVariance = 0;
		double positionVariance = 0;

		for (int ordinal = 0; ordinal < CAST; ordinal++) {
			double dx = ordinal - meanOrdinal;
			double dy = means.get(CAST_BY_ORDINAL.get(ordinal)) - meanPosition;
			covariance += dx * dy;
			ordinalVariance += dx * dx;
			positionVariance += dy * dy;
		}

		return positionVariance == 0 ? 0 : covariance / Math.sqrt(ordinalVariance * positionVariance);
	}

	/** The civ_actor list as each of {@link #YEARS} years saw it, shuffled or not. */
	private static List<List<FigureId>> orders(boolean shuffled, long seed) {
		List<List<FigureId>> orders = new ArrayList<>(YEARS);

		run(shuffled, seed, List.of(), context ->
			orders.add(List.copyOf(context.lists().get(WorkListKeys.CIV_ACTOR).members())));

		return orders;
	}

	/**
	 * Runs {@link #YEARS} years of the shipped build phase and hands each year's lists to
	 * {@code reader}. With {@code shuffled} false the shuffle stage is left out, which is the
	 * stable order §A5 rejects — the control every measurement above is checked against.
	 */
	private static void run(boolean shuffled, long seed, List<SiteId> sites,
			java.util.function.Consumer<StageContext> reader) {
		WorkListRegistry registry = AnnualCycle.registry();

		List<Stage> stages = new ArrayList<>();
		stages.add(new BuildListsStage("build_entity_lists", registry,
				List.<WorkListKey<?>>of(WorkListKeys.SITE)));
		stages.add(new BuildListsStage("build_actor_lists", registry,
				List.<WorkListKey<?>>of(WorkListKeys.BEAST, WorkListKeys.CIV_ACTOR,
						WorkListKeys.PLOTTER)));

		if (shuffled) {
			stages.add(new ShuffleStage());
		}

		stages.add(new Stage() {
			@Override
			public String name() {
				return "reader";
			}

			@Override
			public StagePhase phase() {
				return StagePhase.STEP;
			}

			@Override
			public void run(StageContext context) {
				reader.accept(context);
			}
		});

		stages.add(new AdvanceYearStage());

		StageMachine machine = StageMachine.of(stages);
		WorkListScope scope = WorkListScope.of("region:3,-2", CAST_BY_ORDINAL, sites, everyone());

		try (RandomScope root = RandomScope.root(seed, "region:3,-2")) {
			for (int year = FIRST_YEAR; year < FIRST_YEAR + YEARS; year++) {
				try (RandomScope yearStream = root.push("year:" + year)) {
					machine.runYear(scope, year, yearStream);
				}
			}
		}
	}

	private static List<FigureId> cast() {
		List<FigureId> figures = new ArrayList<>(CAST);

		for (int ordinal = 0; ordinal < CAST; ordinal++) {
			figures.add(FigureId.of(REGION, ordinal));
		}

		return List.copyOf(figures);
	}

	/** Everyone in the cast is a civilized actor from year zero, so the list is the whole cast. */
	private static ActorRoster everyone() {
		ActorRoster roster = ActorRoster.EMPTY;

		for (FigureId figure : CAST_BY_ORDINAL) {
			roster = roster.with(figure, ActorCategories.CIV_ACTOR, 0);
		}

		return roster;
	}
}
