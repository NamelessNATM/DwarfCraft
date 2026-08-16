package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;

import net.minecraft.util.RandomSource;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The generation copy budget (§2.4): how many attempts a place's scribes get in one pass.
 *
 * <p>Over a library that answers {@link Library#held} and nothing else, because the budget is a
 * default over exactly that — a test through the region library would be testing the region library.
 *
 * <p>The claim under all of these is that <b>the budget reads the destination</b>. Reading the
 * source instead is the same arithmetic and the opposite behaviour, and the world it produces looks
 * similar enough that only a test naming the difference will catch it.
 */
class CopyBudgetTest {
	private static final RegionId REGION = RegionId.of(0xB0_0C, 1, 1);

	private static final SiteId DESTINATION = SiteId.of(REGION, 0);
	private static final SiteId SOURCE = SiteId.of(REGION, 1);

	/** A place with nothing still gets to try, or nowhere would ever acquire a first book. */
	@Test
	void anEmptyCollectionStillGetsOneAttempt() {
		assertEquals(1, new Shelves().copyBudget(DESTINATION),
			"a place holding nothing got no attempts, so it could never come to hold anything");
	}

	/** One more attempt per three works held, which is what makes a large collection grow faster. */
	@Test
	void theBudgetGrowsWithWhatTheDestinationHolds() {
		assertEquals(1, budgetHolding(2));
		assertEquals(2, budgetHolding(3));
		assertEquals(2, budgetHolding(5));
		assertEquals(3, budgetHolding(6));
		assertEquals(11, budgetHolding(30));
	}

	/**
	 * <b>Capped.</b> Not a tuning nicety: the budget feeds back on itself through the copies it
	 * makes, and an uncapped one would let the cost of a year grow with three centuries of holdings.
	 */
	@Test
	void theBudgetIsCapped() {
		assertEquals(Library.COPY_BUDGET_CAP, budgetHolding(57));
		assertEquals(Library.COPY_BUDGET_CAP, budgetHolding(1_000),
			"a library of a thousand works bought more attempts than the cap allows");

		assertTrue(Library.COPY_BUDGET_CAP > 1,
			"a cap of one is the flat spread this replaced, dressed as a budget");
	}

	/**
	 * <b>The inversion guard.</b> A tiny library copying from a vast one gets a tiny budget: what
	 * the source holds is not an input, and a budget that read it would report the source's here.
	 */
	@Test
	void theSourcesHoldingsAreNotAnInput() {
		Shelves shelves = new Shelves();
		shelves.hold(DESTINATION, 3);
		shelves.hold(SOURCE, 300);

		assertEquals(2, shelves.copyBudget(DESTINATION),
			"a new library next door to a great one was granted the great one's budget");
		assertTrue(shelves.copyBudget(SOURCE) > shelves.copyBudget(DESTINATION),
			"the place with the larger collection did not get the larger budget");
	}

	private static int budgetHolding(int works) {
		Shelves shelves = new Shelves();
		shelves.hold(DESTINATION, works);
		return shelves.copyBudget(DESTINATION);
	}

	/** A library that is only shelves: what a place holds, and no opinion about anything else. */
	private static final class Shelves implements Library {
		private final Map<SiteId, List<WorkId>> held = new LinkedHashMap<>();

		private long nextWork;

		private void hold(SiteId site, int works) {
			List<WorkId> shelf = held.computeIfAbsent(site, key -> new ArrayList<>());

			for (int i = 0; i < works; i++) {
				shelf.add(WorkId.of(REGION, nextWork++));
			}
		}

		@Override
		public Collection<WorkId> held(SiteId site) {
			return held.getOrDefault(site, List.of());
		}

		@Override
		public Optional<WorkId> wanted(SiteId site, RandomSource random) {
			return Optional.empty();
		}

		@Override
		public Optional<WrittenContent> compose(com.dwarfcraft.sim.id.FigureId author, int practice,
				SiteId site, int year, RandomSource random) {
			return Optional.empty();
		}

		@Override
		public void copy(WorkId work, SiteId site, int year) {
			throw new UnsupportedOperationException("a shelf-only library was asked to copy");
		}

		@Override
		public List<WrittenContent> works() {
			return List.of();
		}

		@Override
		public List<CompositionEvent> compositions() {
			return List.of();
		}

		@Override
		public int copies(WorkId work) {
			return 0;
		}

		@Override
		public int copies(WorkId work, SiteId site) {
			return 0;
		}

		@Override
		public List<CopyEvent> copyEvents() {
			return List.of();
		}
	}
}
